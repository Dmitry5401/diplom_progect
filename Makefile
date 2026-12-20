.PHONY: help doctor lint skills trace audit check skill-triggers link-skills ablation-dry-run

RUN = sh tools/run.sh

help:
	@echo "make doctor | lint | skills | trace | audit | check | skill-triggers | ablation-dry-run"

doctor:
	@java -version
	@javac -version
	@test -f ./gradlew && echo "gradlew: ok" || (echo "нет gradlew" && exit 1)

lint:
	$(RUN) lint src/test/java/tests/_bad_examples/BadLintExamplesTest.java --expect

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
