#!/usr/bin/env bash
#
# soak-rolling-restart.sh
#
# Validates the "zero message loss across rolling deploys" claim:
#   1. Boots the docker-compose stack (if not already up).
#   2. Fetches a JWT via the mock-token endpoint.
#   3. Starts a receiver WebSocket that subscribes to a bench topic and logs
#      every received sequence id to a file.
#   4. Starts a producer that sends messages 1..N sequentially at a moderate rate.
#   5. Halfway through, runs `docker compose restart realtimeapp` to force a
#      rolling restart.
#   6. At the end, verifies every id from 1..N appears in the receiver log.
#      Duplicates from JetStream redelivery are allowed and counted — the
#      failure condition is a MISSING id.
#
set -euo pipefail

# -------- config (overridable) --------
DURATION_SEC="${DURATION_SEC:-60}"
RATE_MSGS_PER_SEC="${RATE_MSGS_PER_SEC:-25}"
TOPIC="${TOPIC:-realtime.chat.soak}"
BASE_URL="${BASE_URL:-http://localhost:8080/api}"
WS_URL="${WS_URL:-ws://localhost:8080/api/ws}"
NATS_URL="${NATS_URL:-nats://127.0.0.1:4222,nats://127.0.0.1:4223,nats://127.0.0.1:4224}"
RECEIVER_USER_ID="${RECEIVER_USER_ID:-900001}"
PRODUCER_USER_ID="${PRODUCER_USER_ID:-900002}"  # unused when producing via JetStream directly
OUTPUT_DIR="${OUTPUT_DIR:-scripts/soak-output}"
COMPOSE_UP="${COMPOSE_UP:-1}"

# Command used to force a mid-flight restart of the service. Defaults to the
# docker-compose flow so the script "just works" for anyone running the public
# stack. Override for local dev, e.g.
#   RESTART_CMD="kill $(cat .pid) && (start-cmd &)"
RESTART_CMD="${RESTART_CMD:-docker compose restart realtimeapp}"

TOTAL_MSGS=$(( DURATION_SEC * RATE_MSGS_PER_SEC ))
RESTART_AT_SEC=$(( DURATION_SEC / 2 ))

mkdir -p "$OUTPUT_DIR"
RECV_LOG="$OUTPUT_DIR/received.log"
SENT_LOG="$OUTPUT_DIR/sent.log"
: > "$RECV_LOG"
: > "$SENT_LOG"

need() {
  command -v "$1" >/dev/null 2>&1 || { echo "missing dependency: $1" >&2; exit 3; }
}
need curl
need docker
need python3

if [[ "$COMPOSE_UP" == "1" ]]; then
  echo ">>> ensuring docker compose stack is up"
  docker compose up -d --build
fi

echo ">>> waiting for /actuator/health to report UP..."
UP=0
for i in $(seq 1 90); do
  if curl -sf "$BASE_URL/actuator/health" | grep -q '"UP"'; then
    UP=1; break
  fi
  sleep 2
done
if [[ "$UP" != "1" ]]; then
  echo "service never came UP" >&2
  exit 4
fi

fetch_token() {
  local uid="$1"
  curl -sf "$BASE_URL/auth/mock-token?userId=${uid}&username=soak${uid}" | \
    python3 -c 'import json,sys; print(json.load(sys.stdin)["token"])'
}

echo ">>> fetching receiver token"
RECV_TOKEN="$(fetch_token "$RECEIVER_USER_ID")"

# -------- receiver (background) --------
cat > "$OUTPUT_DIR/receiver.py" <<'PY'
import json, os, sys, time
try:
    from websocket import create_connection
except ImportError:
    print("websocket-client missing; install with: pip install websocket-client", file=sys.stderr)
    sys.exit(11)

ws_url  = os.environ["WS_URL"]
token   = os.environ["TOKEN"]
topic   = os.environ["TOPIC"]
outpath = os.environ["OUT"]

# Reconnect loop: JetStream will redeliver anything unacked after a restart,
# so as long as the receiver reconnects promptly and keeps its userId stable,
# it should never miss an id.
while True:
    try:
        ws = create_connection(f"{ws_url}?token={token}", timeout=10)
        ws.send(json.dumps({"action": "SUBSCRIBE", "topic": topic}))
        with open(outpath, "a", buffering=1) as f:
            while True:
                msg = ws.recv()
                if not msg:
                    break
                # ignore PING and control frames
                if '"action":"PING"' in msg or '"status"' in msg:
                    continue
                try:
                    j = json.loads(msg)
                    seq = j.get("seq")
                    if seq is not None:
                        f.write(f"{seq}\n")
                except Exception:
                    pass
    except Exception as e:
        print(f"receiver reconnecting after: {e}", file=sys.stderr)
        time.sleep(1)
PY

cat > "$OUTPUT_DIR/producer.py" <<'PY'
# JetStream-direct producer: mirrors what a backend event source would do —
# publish to NATS JetStream and wait for the broker's PubAck before advancing
# the sequence. That's what the "zero message loss" claim actually depends on:
# once JetStream ACKs the publish, redelivery is the broker's job even if the
# fanout pod restarts mid-flight.
import asyncio, json, os, sys

try:
    import nats
    from nats.errors import TimeoutError as NatsTimeout
except ImportError:
    print("nats-py missing; install with: pip install nats-py", file=sys.stderr)
    sys.exit(11)

nats_url  = os.environ["NATS_URL"]        # e.g. nats://127.0.0.1:4222,nats://127.0.0.1:4223,nats://127.0.0.1:4224
topic     = os.environ["TOPIC"]           # e.g. realtime.chat.soak
total     = int(os.environ["TOTAL"])
rate      = int(os.environ["RATE"])
sent_log  = os.environ["SENT_LOG"]

period = 1.0 / rate if rate > 0 else 0.0

async def main():
    servers = [s.strip() for s in nats_url.split(",") if s.strip()]
    nc = await nats.connect(
        servers=servers,
        max_reconnect_attempts=-1,
        reconnect_time_wait=1,
        connect_timeout=10,
    )
    js = nc.jetstream()
    loop = asyncio.get_event_loop()
    with open(sent_log, "w", buffering=1) as sf:
        next_at = loop.time()
        for seq in range(1, total + 1):
            now = loop.time()
            if now < next_at:
                await asyncio.sleep(next_at - now)
            body = json.dumps({"seq": seq}).encode()
            # Retry until PubAck is received — a broker-side ack is the only
            # thing that lets us claim the message is durable.
            attempt = 0
            while True:
                try:
                    ack = await js.publish(topic, body, timeout=5.0)
                    sf.write(f"{seq}\n")
                    break
                except (NatsTimeout, Exception) as e:
                    attempt += 1
                    if attempt >= 60:
                        print(f"producer GAVE UP on seq={seq}: {e}", file=sys.stderr)
                        break
                    print(f"producer retry seq={seq} attempt={attempt}: {e}", file=sys.stderr)
                    await asyncio.sleep(0.5)
            next_at += period
    await nc.drain()
    print(f"producer done: sent {total} messages")

asyncio.run(main())
PY

# Ensure python client libs are available (soft check).
if ! python3 -c "import websocket" 2>/dev/null; then
  echo ">>> installing websocket-client for python3..."
  python3 -m pip install --quiet --user websocket-client
fi
if ! python3 -c "import nats.aio.client" 2>/dev/null; then
  echo ">>> installing nats-py for python3..."
  python3 -m pip install --quiet --user nats-py
fi

echo ">>> starting receiver"
WS_URL="$WS_URL" TOKEN="$RECV_TOKEN" TOPIC="$TOPIC" OUT="$RECV_LOG" \
  python3 "$OUTPUT_DIR/receiver.py" >"$OUTPUT_DIR/receiver.err" 2>&1 &
RECV_PID=$!

# Give the receiver a moment to subscribe so it doesn't miss early messages.
sleep 2

echo ">>> starting producer (jetstream-direct, total=${TOTAL_MSGS}, rate=${RATE_MSGS_PER_SEC}/s, duration~${DURATION_SEC}s)"
NATS_URL="$NATS_URL" TOPIC="$TOPIC" TOTAL="$TOTAL_MSGS" \
  RATE="$RATE_MSGS_PER_SEC" SENT_LOG="$SENT_LOG" \
  python3 "$OUTPUT_DIR/producer.py" >"$OUTPUT_DIR/producer.err" 2>&1 &
PROD_PID=$!

# Schedule the rolling restart mid-flight.
(
  sleep "$RESTART_AT_SEC"
  echo ">>> restarting realtimeapp mid-run: $RESTART_CMD"
  eval "$RESTART_CMD"
) &
RESTART_PID=$!

wait "$PROD_PID"
echo ">>> producer finished; draining receiver for 15s..."
sleep 15
kill "$RECV_PID" 2>/dev/null || true
wait "$RESTART_PID" 2>/dev/null || true

# -------- verify --------
SENT_COUNT=$(wc -l < "$SENT_LOG" | tr -d ' ')
RECV_COUNT=$(wc -l < "$RECV_LOG" | tr -d ' ')
UNIQUE_RECV=$(sort -u -n "$RECV_LOG" | wc -l | tr -d ' ')
DUPES=$(( RECV_COUNT - UNIQUE_RECV ))

echo
echo "=========================================="
echo " soak result"
echo "=========================================="
echo " sent:            $SENT_COUNT"
echo " received (raw):  $RECV_COUNT"
echo " received (uniq): $UNIQUE_RECV"
echo " duplicates:      $DUPES"

# find missing ids in the range 1..SENT_COUNT
MISSING_FILE="$OUTPUT_DIR/missing.txt"
sort -u -n "$RECV_LOG" > "$OUTPUT_DIR/received.sorted"
python3 - "$SENT_COUNT" "$OUTPUT_DIR/received.sorted" "$MISSING_FILE" <<'PY'
import sys
total = int(sys.argv[1])
seen = set()
with open(sys.argv[2]) as f:
    for line in f:
        line = line.strip()
        if line:
            try: seen.add(int(line))
            except ValueError: pass
missing = [i for i in range(1, total + 1) if i not in seen]
with open(sys.argv[3], "w") as out:
    for m in missing:
        out.write(f"{m}\n")
print(f" missing:         {len(missing)}")
sys.exit(0 if not missing else 5)
PY
RC=$?

if [[ "$RC" == "0" ]]; then
  echo " result:          PASS (0 missing, $DUPES duplicates)"
  exit 0
else
  echo " result:          FAIL"
  echo " first 20 missing ids: $(head -20 "$MISSING_FILE" | tr '\n' ' ')"
  exit 1
fi
