.PHONY: help doctor lint skills trace audit check skill-triggers link-skills ablation-dry-run

help:
	@echo "make doctor | lint | skills | trace | audit | check | skill-triggers | ablation-dry-run"

doctor:
	@python3 --version
	@java -version
	@test -f ./gradlew && echo "gradlew: ok" || (echo "нет gradlew" && exit 1)

lint:
	python3 tools/lint_tests.py src/test/java/tests/_bad_examples/BadLintExamplesTest.java --expect

skills: link-skills
	python3 tools/check_skills.py

link-skills:
	sh tools/link-skills.sh

trace:
	python3 tools/trace.py

audit:
	python3 tools/audit_instructions.py --md

check: lint skills skill-triggers trace
	@echo "check: ok (без живых Gradle-тестов)"

skill-triggers:
	@python3 -c "import json,subprocess as sp; \
	a=json.loads(sp.check_output(['python3','tools/skill_prompt_match.py','напиши API-тест на DIP-10'])); \
	b=json.loads(sp.check_output(['python3','tools/skill_prompt_match.py','добавь автотест на DIP-12'])); \
	c=json.loads(sp.check_output(['python3','tools/skill_prompt_match.py','обнови README проекта'])); \
	assert a['skills']==['diplom-create-test'], a; \
	assert b['skills']==['diplom-create-test'], b; \
	assert c['skills']==[], c"
	@echo "skill-triggers: ok"

ablation-dry-run:
	python3 bench/run_ablation.py --dry-run