# kotlin-nats-jetstream-chat

A Kotlin/Spring Boot **WebSocket fanout service** that turns a 3-node NATS
JetStream cluster + Redis into a horizontally-scalable real-time delivery
plane. Clients open a JWT-authenticated WebSocket, `SUBSCRIBE` to a topic,
and receive server-side fan-out for every message a peer `PUBLISH`es —
persisted through JetStream so pods can restart without losing the stream.

---

## Architecture

```mermaid
flowchart LR
    subgraph clients [Clients]
        C1[Browser / mobile WS]
    end

    subgraph lb [Ingress]
        LB[Load balancer / k8s Service]
    end

    subgraph pods [kotlin-nats-jetstream-chat pods]
        A1[realtimeapp pod A]
        A2[realtimeapp pod B]
    end

    subgraph infra [Stateful plane]
        JS[(NATS JetStream<br/>3-node cluster<br/>3x replication)]
        R[(Redis<br/>sessions / subs / heartbeat)]
        PG[(Postgres<br/>Flyway migrations)]
    end

    C1 -- wss + JWT --> LB
    LB --> A1
    LB --> A2

    A1 -- publish PUBLISH cmd --> JS
    A2 -- publish PUBLISH cmd --> JS
    JS -- per-instance durable<br/>consumer --> A1
    JS -- per-instance durable<br/>consumer --> A2

    A1 <-- session / subscription TTLs --> R
    A2 <-- session / subscription TTLs --> R
    A1 <-- read/write --> PG
    A2 <-- read/write --> PG

    A1 -- WS broadcast --> C1
```

- **JetStream cluster (3× replication, file-backed)** — chat, post, and
  comment streams with per-topic ack-wait tuning and 10-attempt redelivery
  ([application.yaml](src/main/resources/application.yaml#L57-L88)).
- **Per-instance durable consumers** — durable name is
  `${consumer.name}-${APP_INSTANCE_ID}`, so each pod owns its own cursor and
  restarts don't rewind or duplicate for peers
  ([JetStreamSubscriptionManager.kt](src/main/kotlin/com/example/realtimeapp/service/JetStreamSubscriptionManager.kt)).
- **Redis distributed session state** — session / subscription / heartbeat
  keys with TTLs (120s / 120s / 60s)
  ([DistributedSessionService.kt](src/main/kotlin/com/example/realtimeapp/service/DistributedSessionService.kt)).
- **Postgres + Flyway + HikariCP** for durable app data.
- **Graceful shutdown** — 30s wait, 10s drain, health flips DOWN so the
  load balancer stops routing before sockets close
  ([GracefulShutdownManager.kt](src/main/kotlin/com/example/realtimeapp/shutdown/GracefulShutdownManager.kt)).

---

## Quick start (local, docker compose)

Requirements: Docker, Docker Compose v2, JDK 21 (for the bench harness only).

```bash
# 1. Provide the required env vars for local dev.
#    Everything below is a placeholder — replace before running anywhere real.
cat > .env <<'EOF'
SPRING_PROFILES_ACTIVE=dev
DB_NAME=appdb
DB_USER=postgres
DB_PASSWORD=change-me
# Generate a real secret with:  openssl rand -base64 48
APP_JWT_SECRET=replace-me-with-openssl-rand-base64-48
EOF

# 2. Bring up the full stack (3x NATS + Postgres + Redis + app).
docker compose up -d

# 3. Confirm health.
curl -sf http://127.0.0.1:8080/api/actuator/health
```

The app exposes:
- `GET /api/actuator/health` — liveness + readiness
- `GET /api/actuator/prometheus` — Micrometer metrics
- `POST /api/auth/mock-token` — dev-only signed JWT for local testing
- `ws://<host>/api/ws` — WebSocket endpoint (JWT via `?token=…`)

The wire protocol is the sealed command set in
[WebSocketCommands.kt](src/main/kotlin/com/example/realtimeapp/model/dto/WebSocketCommands.kt):
`SUBSCRIBE`, `UNSUBSCRIBE`, `PUBLISH`, `PING`, `PONG`.

---

## Benchmarks — `wsbench`

A standalone Kotlin CLI in [bench/](bench/README.md) measures end-to-end
publish→receive latency and delivery ratio through the WS fan-out path.

```bash
make build-bench
make bench                 # writes bench/results/latest.txt
```

### Measured numbers (single-machine baseline)

The committed run in [bench/results/latest.txt](bench/results/latest.txt)
was executed on a single MacBook (Apple silicon) with the whole stack
co-located (app JVM + 3-node NATS cluster + Postgres + Redis + bench harness):

| Metric                     | Value                        |
| -------------------------- | ---------------------------- |
| Subscriber connections     | 1000 established / 1000 tgt  |
| Publisher rate             | 10 msg/s for 60 s (600 msgs) |
| Fan-out deliveries         | 600,000                      |
| Delivery ratio             | **100.0000 %**               |
| Latency p50                | **38.48 ms**                 |
| Latency p95                | **83.45 ms**                 |
| Latency p99                | **161.12 ms**                |
| Latency max                | **298.53 ms**                |

**How to read this:** the bench pushed 10k end-to-end deliveries per second
across a single fanout topic (1000 sockets × 10 msg/s) with zero loss and
double-digit-millisecond p95. On a real multi-pod cluster with dedicated
NATS nodes, the p95 changes — treat this as a co-located-stack floor, not a
production headline. See [bench/README.md](bench/README.md) for the sweep
recipe (fan-out ceiling, publish throughput, latency vs load).

---

## Rolling-restart soak — `scripts/soak-rolling-restart.sh`

The soak test publishes a monotonically-increasing sequence directly to
JetStream (awaiting PubAck), then restarts the target pod mid-run and
verifies the receiver sees every id at least once. Duplicates are allowed
(they indicate JS redelivery, not loss); missing ids indicate loss.

```bash
COMPOSE_UP=0 \
  BASE_URL=http://127.0.0.1:8081/api \
  WS_URL=ws://127.0.0.1:8081/api/ws \
  NATS_URL=nats://127.0.0.1:4222,nats://127.0.0.1:4223,nats://127.0.0.1:4224 \
  RESTART_CMD="docker compose restart realtimeapp" \
  DURATION_SEC=60 RATE_MSGS_PER_SEC=25 \
  bash scripts/soak-rolling-restart.sh
```

Output goes to `scripts/soak-output/` and the final summary is copied to
[bench/results/soak.txt](bench/results/soak.txt).

### Result on a single-instance local run

- **Status:** FAIL (single-instance run)
- Sent: 1500 · received: 1290 · duplicates: 0 · **missing: 210**

The missing ids form a contiguous block that lines up with the ~8s pod-down
window. The zero-loss property is a **multi-pod** property: a peer must
stay up during the restart so a WebSocket client can be steered to it by the
load balancer while its old pod's durable consumer is inactive. With N=1
there is no peer to hand off to, and any messages that JetStream delivers
to the restarted pod before the sole subscriber reconnects will be acked
against an empty subscriber set. Full details in
[bench/results/soak.txt](bench/results/soak.txt).

To demonstrate PASS, run the same script against a deployment with N ≥ 2
pods behind the load balancer (rolling one at a time).

---

## Design notes

- **JetStream over plain NATS** — chosen for durability, per-consumer
  cursors, and redelivery semantics. Streams are file-backed with 3×
  replication ([NatsConfig.kt](src/main/kotlin/com/example/realtimeapp/config/NatsConfig.kt)).
- **Per-instance durable consumers** — every pod pulls its own consumer
  `${consumer.name}-${APP_INSTANCE_ID}` so restarts don't rewind other
  pods, and horizontal scale-out is a pod-count decision, not a stream
  reconfiguration.
- **Redis for distributed session/subscription state** — pods stay
  stateless enough that the load balancer can freely rebalance; TTLs keep
  the state self-healing.
- **Sealed WS command protocol** — SUBSCRIBE / UNSUBSCRIBE / PUBLISH / PING
  / PONG is the entire client surface, decoded via a sealed class so
  serialization drift becomes a compile error, not a runtime crash
  ([WebSocketCommands.kt](src/main/kotlin/com/example/realtimeapp/model/dto/WebSocketCommands.kt)).
- **Resilience4j + Bucket4j** — circuit-breakers/retries on outbound
  dependencies, Redisson-backed distributed rate limits on inbound
  ([build.gradle.kts](build.gradle.kts)).
- **Micrometer + Prometheus + Brave** for metrics and tracing.
- **Graceful shutdown** — actuator health flips DOWN, load balancer drains,
  in-flight WS sessions get up to 30s of grace, then the JVM exits cleanly.

---

## Failure modes handled

| Failure                              | Behaviour                                                                 |
| ------------------------------------ | ------------------------------------------------------------------------- |
| Pod restart / rolling deploy         | Per-instance durables + graceful drain; peers keep serving traffic.       |
| NATS node failure                    | 3× replication + client reconnect (infinite retries, 1s backoff).         |
| Redis unavailable                    | Circuit-breaker trips; new sessions fail fast, existing WS keeps working. |
| Downstream slow / DB timeout         | Resilience4j time-limiter + retry; caller sees a clean 5xx.               |
| Client abusing PUBLISH               | Bucket4j + Redisson distributed rate limit.                               |
| Client disappears (network drop)     | 30s server-driven ping heartbeat + 120s session TTL cleans up state.      |
| Duplicate JetStream delivery         | Client sequence numbering (see soak script); duplicates are tolerated.    |

---

## Known limitations

- **Single-region.** No multi-region JetStream mirroring; a region loss is
  a full outage.
- **PublisherService uses core NATS publish, not `jetStream.publish()`.**
  Publishes are fire-and-forget from the app's perspective; JetStream still
  captures them via subject binding, but the app does not observe PubAck.
  This is fine for the fan-out use case (delivery is best-effort with
  server-side redelivery on the consumer side), but it means the app cannot
  itself distinguish a stream-full or no-quorum condition — surface it via
  NATS server metrics instead.
- **No client-side replay buffer.** If a client is offline longer than the
  Redis session TTL (120s), it must re-subscribe on reconnect and will
  miss whatever was published in the interim. Add per-topic replay via
  JetStream `DeliverPolicy.ByStartSequence` if you need at-least-once for
  offline clients.
- **Single-instance rolling restart is not zero-loss.** See the soak
  results above — the zero-loss property requires N ≥ 2 pods.
- **Bench is single-machine.** Numbers above should be treated as a floor;
  a proper multi-host bench would separate the JetStream cluster and the
  app pods onto different nodes.

---

## Repo layout

```
build.gradle.kts             root Kotlin/Spring build
settings.gradle.kts          includes :bench as a subproject
Dockerfile                   multi-stage, non-root runtime, healthcheck
docker-compose.yaml          3x NATS + Postgres + Redis + realtimeapp + NUI
Makefile                     help / up / down / logs / health / bench / soak
src/                         application code (Kotlin, Spring Boot 4)
bench/                       standalone wsbench CLI (see bench/README.md)
scripts/                     soak-rolling-restart.sh
.github/workflows/ci.yml     JDK 21 build + test on push / PR
```

---

## License

MIT — see [LICENSE](LICENSE).
