# Convenience targets for local dev, benchmarking, and soak testing.

SHELL := /bin/bash

BENCH_CLIENTS ?= 1000
BENCH_RATE    ?= 100
BENCH_DURATION?= 30
BENCH_TOPIC   ?= realtime.chat.bench
BENCH_URL     ?= ws://localhost:8080/api/ws
BENCH_TOKEN_URL ?= http://localhost:8080/api/auth/mock-token
BENCH_OUTPUT  ?= bench/results/latest.txt

SOAK_DURATION ?= 60
SOAK_RATE     ?= 50
SOAK_TOPIC    ?= realtime.chat.soak

.PHONY: help up down logs health build-bench bench soak clean-results

help:
	@echo "Common targets:"
	@echo "  make up            - docker compose up -d (full stack including realtimeapp)"
	@echo "  make down          - docker compose down"
	@echo "  make logs          - tail realtimeapp logs"
	@echo "  make health        - hit /actuator/health"
	@echo "  make build-bench   - build the wsbench distribution"
	@echo "  make bench         - run wsbench against a live stack (writes $(BENCH_OUTPUT))"
	@echo "  make soak          - run scripts/soak-rolling-restart.sh"
	@echo ""
	@echo "Overridable vars: BENCH_CLIENTS BENCH_RATE BENCH_DURATION BENCH_TOPIC"

up:
	docker compose up -d --build

down:
	docker compose down

logs:
	docker compose logs -f realtimeapp

health:
	curl -sf http://localhost:8080/api/actuator/health | jq . || \
		curl -sf http://localhost:8080/api/actuator/health

build-bench:
	cd bench && ./gradlew --no-daemon installDist -q

bench: build-bench
	@echo ">>> waiting for /actuator/health to report UP..."
	@for i in $$(seq 1 60); do \
		if curl -sf http://localhost:8080/api/actuator/health | grep -q '"UP"'; then \
			echo "service is UP"; break; \
		fi; \
		sleep 2; \
	done
	@mkdir -p $$(dirname $(BENCH_OUTPUT))
	./bench/build/install/wsbench/bin/wsbench \
		--url $(BENCH_URL) \
		--token-url $(BENCH_TOKEN_URL) \
		--topic $(BENCH_TOPIC) \
		--clients $(BENCH_CLIENTS) \
		--rate $(BENCH_RATE) \
		--duration $(BENCH_DURATION) \
		--output $(BENCH_OUTPUT)
	@echo ">>> summary written to $(BENCH_OUTPUT)"

soak:
	bash scripts/soak-rolling-restart.sh

clean-results:
	rm -f bench/results/latest.txt scripts/soak-output/*.log
