.PHONY: help doctor lint lint-clients skills trace audit check skill-triggers link-skills ablation-dry-run

RUN = sh tools/run.sh

help:
	@echo "make doctor | lint | lint-clients | skills | trace | audit | check | skill-triggers | ablation-dry-run"

doctor:
	@java -version
	@javac -version
	@test -f ./gradlew && echo "gradlew: ok" || (echo "нет gradlew" && exit 1)

lint:
	$(RUN) lint src/test/java/tests/_bad_examples/BadLintExamplesTest.java --expect

# Решение 1 из specs/test-strategy.md: в рабочих тестах не должно быть J010.
# Полный lint рабочих тестов сейчас красный из-за унаследованных J004/J008/J009.
lint-clients:
	@out="$$( $(RUN) lint src/test/java/tests || true )"; \
	hits="$$(printf '%s\n' "$$out" | grep ' J010 ' || true)"; \
	if [ -n "$$hits" ]; then \
		printf '%s\n' "$$hits"; \
		echo "lint-clients: в тесте есть HTTP мимо клиента (J010)"; \
		exit 1; \
	fi; \
	echo "lint-clients: J010 нет"

skills: link-skills
	$(RUN) skills

link-skills:
	sh tools/link-skills.sh

trace:
	$(RUN) trace

audit:
	$(RUN) audit --md

check: lint skills skill-triggers trace audit
	@echo "check: ok (без живых Gradle-тестов)"

skill-triggers:
	$(RUN) skill-match --check-default

ablation-dry-run:
	$(RUN) ablation --dry-run
