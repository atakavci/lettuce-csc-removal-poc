# POC: does Spring Data Redis still compile and run when Lettuce 8.0 drops io.lettuce.core.support.caching?
# See README.md. Pinned inputs live in poc.lock.

SHELL := /bin/bash
LINE ?=

.PHONY: help all setup run report exp2 exp2-report redis-down clean distclean

help:
	@echo "make setup            clone Lettuce + SDR lines, build and install the baseline and trimmed jars"
	@echo "make run              baseline x2 + trimmed for every SDR line, then coverage check, verdicts, summary"
	@echo "make run LINE=sdr-4.2.x   the same for one line"
	@echo "make report           rebuild verdicts and summary from the output of a local run (no builds, no Docker)"
	@echo "make all              setup + run"
	@echo "make exp2             experiment 2: released SDR binaries with swapped Lettuce jars (needs make setup)"
	@echo "make exp2-report      rebuild the experiment 2 reports from the output of a local run"
	@echo "make redis-down       stop the Redis containers of an interrupted run"
	@echo "make clean            remove raw run output (work/raw)"
	@echo "make distclean        remove work/ entirely (clones and raw output)"

all: setup run

setup:
	scripts/setup.sh

run:
	scripts/run-all.sh $(LINE)

report:
	@source scripts/lib.sh; for l in $$(sdr_lines | cut -d' ' -f1); do \
	  [ -d "results/$$l/trimmed-run" ] && python3 scripts/compare.py $$l; done; true
	@python3 scripts/summary.py

exp2:
	exp2-released-binaries/run.sh $(SDR)

exp2-report:
	@python3 exp2-released-binaries/report.py

redis-down:
	@source scripts/lib.sh; f="$$WORK/$$COMPOSE_FALLBACK_LINE/src/test/resources/docker-env/docker-compose.yml"; \
	  [ -f "$$f" ] && IMAGE=$$REDIS_IMAGE docker compose -f "$$f" down -v --remove-orphans || echo "no checkout in work/, nothing to stop"; \
	  docker compose -f exp2-released-binaries/docker/docker-compose.yml down -v --remove-orphans

clean:
	rm -rf work/raw

distclean:
	rm -rf work
