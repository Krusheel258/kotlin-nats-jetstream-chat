# wsbench

`wsbench` is a self-contained Kotlin CLI that measures publish→receive latency
and delivery ratio through the `kotlin-nats-jetstream-chat` WebSocket fanout path
(WS PUBLISH → JetStream → WS broadcast).

## Layout

```
bench/
├── build.gradle.kts            standalone Gradle module (Kotlin 2.2.21, OkHttp)
├── src/main/kotlin/wsbench/
│   ├── Main.kt                 CLI entry, orchestration, summary writer
│   ├── Clients.kt              OkHttp SubscriberClient + PublisherClient
│   ├── LatencyRecorder.kt      lock-free reservoir + percentile summary
│   └── Args.kt                 --key=value / --key value parser
└── results/
    ├── latest.txt              latest measured run (committed)
    ├── sample.txt              reference numbers for reviewers
    └── soak.txt                latest soak-rolling-restart run (committed)
```

## Build

```
./gradlew :bench:installDist
```

or via the top-level Makefile:

```
make build-bench
```

That produces `bench/build/install/wsbench/bin/wsbench`.

## Run

The kotlin-nats-jetstream-chat stack must be up and healthy on the target URL
(see the repo `README.md` for `docker compose up`). Then:

```
make bench                             # sensible defaults, writes bench/results/latest.txt
```

or explicitly:

```
bench/build/install/wsbench/bin/wsbench \
  --url        ws://127.0.0.1:8081/api/ws \
  --token-url  http://127.0.0.1:8081/api/auth/mock-token \
  --topic      realtime.chat.bench \
  --clients    1000 \
  --rate       10 \
  --duration   60 \
  --output     bench/results/latest.txt
```

### CLI reference

| flag            | default                                     | meaning                                    |
| --------------- | ------------------------------------------- | ------------------------------------------ |
| `--url`         | `ws://localhost:8080/api/ws`                | WebSocket base URL                         |
| `--token-url`   | `http://localhost:8080/api/auth/mock-token` | Mock-token endpoint                        |
| `--topic`       | `realtime.chat.bench`                       | Subject clients subscribe to               |
| `--clients`     | `1000`                                      | Number of subscriber WS connections        |
| `--rate`        | `100`                                       | Publisher rate (messages/sec)              |
| `--duration`    | `30`                                        | Publish duration (seconds)                 |
| `--tail-wait`   | `5`                                         | Extra receive window after publish stops   |
| `--connect-rate`| `200`                                       | Handshake pacing cap (handshakes/sec)      |
| `--output`      | `bench/results/latest.txt`                  | Summary file path                          |
| `--user-base`   | `100000`                                    | Starting userId for mock-token requests    |

### What it measures

Every published message carries `{seq, ts=System.nanoTime()}`. Each subscriber
records `receiveNanos - ts` as an end-to-end latency sample. The summary reports:

- `connections_established` and `connection_errors`
- `messages_sent` and effective `publish_throughput`
- `messages_received` vs `expected_deliveries` (= `messages_sent × established_clients`)
- `delivery_ratio`
- Latency `min / p50 / p95 / p99 / max` in milliseconds

## Sweeping the parameter space

The bench is deliberately parameter-driven so the same binary answers:

- **Fan-out ceiling** — hold `--rate 10` and step `--clients` (100, 500, 1000, 5000).
  Look for the point where `delivery_ratio` drops below ~99% or p95 leaves your SLO.
- **Publish throughput** — hold `--clients 100` and step `--rate` (10, 100, 1000).
  This isolates the inbound path (PublisherService → JetStream) from fan-out.
- **Latency vs load** — hold total fan-out roughly constant (e.g. clients × rate ≈ 10k/s)
  and vary the split to see whether the tail is dominated by connect count or publish rate.

All three sweeps write to the same summary schema, so results can be diffed
directly.

## Reproducing `bench/results/latest.txt`

The committed run was executed on a single MacBook (Apple silicon) with the
whole stack co-located: app JVM + 3-node NATS JetStream cluster + Postgres +
Redis + bench harness. Commands:

```
docker compose up -d
./gradlew clean bootJar
# App started on port 8081 to avoid the local nginx squatting :8080
SERVER_PORT=8081 java -jar build/libs/realtimeapp.jar &
make build-bench
bench/build/install/wsbench/bin/wsbench \
  --url ws://127.0.0.1:8081/api/ws \
  --token-url http://127.0.0.1:8081/api/auth/mock-token \
  --clients 1000 --rate 10 --duration 60
```

## Notes and caveats

- OkHttp's default `Dispatcher` caps `maxRequestsPerHost = 5`, which will pin
  concurrent WebSocket connections at 5. `Main.kt` explicitly raises both
  `maxRequests` and `maxRequestsPerHost` to `Int.MAX_VALUE`; do the same in any
  fork.
- Reported `messages_received` counts fan-out deliveries, not distinct sequence
  numbers. `delivery_ratio` is therefore `received / (sent × clients)`.
- Numbers are single-machine. On a real cluster the JetStream RTT and network
  fan-out change the shape — treat the committed p95 as a floor, not a headline.
