package diplom.bench;

import diplom.tools.Io;
import diplom.tools.Json;
import diplom.tools.Proc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Абляция: нужен ли текст для агента? Одна задача, несколько наборов текстов.
 *
 * Запуск:
 *   sh tools/run.sh ablation --dry-run
 *   sh tools/run.sh ablation
 *   sh tools/run.sh ablation --conditions C-minimal --repeats 1
 */
public final class RunAblation {
    public static void main(String[] args) {
        try {
            System.exit(run(args));
        } catch (Exception e) {
            System.err.println("Ошибка: " + e.getMessage());
            e.printStackTrace();
            System.exit(2);
        }
    }

    static int run(String[] args) throws Exception {
        Path configPath = AblationCopy.BENCH.resolve("ablation.toml");
        List<String> conditionsArg = new ArrayList<>();
        Integer repeatsArg = null;
        boolean dryRun = false;
        boolean keep = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--config" -> configPath = Path.of(args[++i]);
                case "--conditions" -> {
                    while (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                        conditionsArg.add(args[++i]);
                    }
                }
                case "--repeats" -> repeatsArg = Integer.parseInt(args[++i]);
                case "--dry-run" -> dryRun = true;
                case "--keep" -> keep = true;
                default -> throw new IllegalArgumentException("неизвестный флаг " + args[i]);
            }
        }
        Map<String, Object> config = Toml.load(configPath);
        Map<String, Object> runCfg = Toml.map(config, "run");
        List<String> names = conditionsArg;
        if (names.isEmpty()) {
            names = Toml.strings(runCfg, "conditions");
        }
        if (names.isEmpty()) {
            names = new ArrayList<>();
            try (var stream = Files.list(AblationCopy.BENCH.resolve("conditions"))) {
                stream.filter(Files::isDirectory).map(p -> p.getFileName().toString()).sorted().forEach(names::add);
            }
        }
        int repeats = repeatsArg != null ? repeatsArg : Toml.integer(runCfg, "repeats", 3);
        Map<String, Map<String, Object>> conditions = new LinkedHashMap<>();
        for (String n : names) {
            conditions.put(n, Toml.load(AblationCopy.BENCH.resolve("conditions").resolve(n).resolve("condition.toml")));
        }
        String prompt = AblationCopy.taskPrompt(AblationCopy.ROOT.resolve(Toml.str(runCfg, "task", "bench/task.md")));

        if (dryRun) {
            String preview = prompt.length() > 120 ? prompt.substring(0, 120) : prompt;
            System.out.println("Задача: " + preview + "...");
            System.out.println("Повторов на условие: " + repeats + ", всего запусков агента: " + (repeats * names.size()));
            Map<String, Object> agent = Toml.map(config, "agent");
            for (String name : names) {
                Map<String, Object> cond = conditions.get(name);
                List<String> removed = new ArrayList<>(Toml.strings(cond, "remove"));
                for (String extra : AblationCopy.ALWAYS_REMOVED) {
                    if (!removed.contains(extra)) {
                        removed.add(extra);
                    }
                }
                removed.sort(String::compareTo);
                System.out.println();
                System.out.println("[" + name + "] " + Toml.str(cond, "title", ""));
                System.out.println("  копия проекта во временной папке ablation-" + name
                        + "-<повтор>-*, без: " + String.join(", ", removed));
                for (Map.Entry<String, Object> e : Toml.map(cond, "strip_sections").entrySet()) {
                    System.out.println("  " + e.getKey() + ": убрать разделы " + e.getValue());
                }
                for (Map.Entry<String, Object> e : Toml.map(cond, "keep_sections").entrySet()) {
                    System.out.println("  " + e.getKey() + ": оставить только разделы " + e.getValue());
                }
                System.out.println("  команда: " + String.join(" ", quote(agentCommand(agent, "<задача>"))));
                List<String> testFiles = Toml.strings(runCfg, "test_files");
                System.out.println("  оценка: bench/Score " + String.join(" ", testFiles) + " --label " + name + " ");
            }
            return 0;
        }

        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path csvPath = AblationCopy.BENCH.resolve("results").resolve("ablation-" + stamp + ".csv");
        List<Object> log = new ArrayList<>();
        for (int repeat = 1; repeat <= repeats; repeat++) {
            for (String name : names) {
                System.out.println("[" + name + " #" + repeat + "] запускаю агента...");
                Map<String, Object> item = runOne(name, conditions.get(name), repeat, config, csvPath, keep);
                log.add(item);
                System.out.println("  -> " + item.get("status") + ", " + item.get("seconds")
                        + " c, код агента " + item.get("agent_exit"));
            }
        }
        Io.write(
                AblationCopy.BENCH.resolve("results").resolve("ablation-" + stamp + ".log.json"),
                Json.pretty(log) + "\n"
        );
        System.out.println("\nРезультаты: " + csvPath + "\nОтчет: sh tools/run.sh report " + csvPath);
        return 0;
    }

    static Map<String, Object> runOne(
            String name, Map<String, Object> condition, int repeat, Map<String, Object> config,
            Path csvPath, boolean keep
    ) throws Exception {
        Map<String, Object> agent = Toml.map(config, "agent");
        Map<String, Object> runCfg = Toml.map(config, "run");
        Path work = Files.createTempDirectory("ablation-" + name + "-" + repeat + "-");
        AblationCopy.buildCopy(condition, work);
        String prompt = AblationCopy.taskPrompt(
                AblationCopy.ROOT.resolve(Toml.str(runCfg, "task", "bench/task.md")));
        long started = System.nanoTime();
        String stdout;
        Object code;
        int timeout = Toml.integer(agent, "timeout_s", 1800);
        Proc result = Proc.run(work, agentCommand(agent, prompt), Map.of(), timeout * 1000L);
        if (result.code == -1) {
            stdout = result.stdout;
            code = "timeout";
        } else {
            stdout = result.stdout;
            code = result.code;
        }
        double elapsed = Math.round((System.nanoTime() - started) / 1e8) / 10.0;
        Io.write(work.resolve("agent-output.txt"), stdout == null ? "" : stdout);
        Map<String, Object> stats = parseStats(Toml.str(agent, "stats", "none"), stdout == null ? "" : stdout);
        List<String> testFiles = Toml.strings(runCfg, "test_files");
        if (testFiles.isEmpty()) {
            testFiles = List.of("src/test/java/tests/api/BenchAblationTests.java");
        }
        List<String> files = new ArrayList<>();
        for (String f : testFiles) {
            if (Files.exists(work.resolve(f))) {
                files.add(f);
            }
        }
        Path runner = work.resolve("tools/run.sh");
        if (!Files.exists(runner)) {
            runner = diplom.tools.RepoRoot.fromClass(RunAblation.class).resolve("tools/run.sh");
        }
        List<String> scoreArgs = new ArrayList<>();
        scoreArgs.add("sh");
        scoreArgs.add(runner.toString());
        scoreArgs.add("score");
        if (files.isEmpty()) {
            scoreArgs.add(testFiles.get(0));
        } else {
            scoreArgs.addAll(files);
        }
        scoreArgs.add("--label");
        scoreArgs.add(name);
        scoreArgs.add("--csv");
        scoreArgs.add(csvPath.toString());
        scoreArgs.add("--cost-usd");
        scoreArgs.add(String.valueOf(stats.getOrDefault("cost_usd", "")));
        scoreArgs.add("--tokens");
        scoreArgs.add(String.valueOf(stats.getOrDefault("tokens", "")));
        Object duration = stats.get("duration_s");
        scoreArgs.add("--duration-s");
        scoreArgs.add(duration == null || "".equals(duration) ? String.valueOf(elapsed) : String.valueOf(duration));
        scoreArgs.add("--req");
        List<String> req = Toml.strings(runCfg, "req");
        if (req.isEmpty()) {
            req = List.of("DIP-10", "DIP-12");
        }
        scoreArgs.addAll(req);
        String booker = env("BENCH_BOOKER_PASSWORD");
        String platform = env("BENCH_PLATFORM_PASSWORD");
        if (!booker.isEmpty()) {
            scoreArgs.add("--booker-password");
            scoreArgs.add(booker);
        }
        if (!platform.isEmpty()) {
            scoreArgs.add("--platform-password");
            scoreArgs.add(platform);
        }
        Proc score = Proc.run(work, scoreArgs);
        String status = files.isEmpty() ? "агент не создал файл теста" : "ok";
        if (!keep) {
            Score.deleteTree(work);
        }
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("condition", name);
        item.put("repeat", repeat);
        item.put("agent_exit", code);
        item.put("seconds", elapsed);
        item.put("status", status);
        item.put("score_exit", score.code);
        item.put("workdir", keep ? work.toString() : "удалена");
        String tail = score.stdout.length() > 600 ? score.stdout.substring(score.stdout.length() - 600) : score.stdout;
        item.put("score_output", score.code != 0 ? tail : "");
        return item;
    }

    static List<String> agentCommand(Map<String, Object> agent, String prompt) {
        List<String> command = Toml.strings(agent, "command");
        String model = Toml.str(agent, "model", "");
        List<String> out = new ArrayList<>();
        for (String part : command) {
            String filled = part.replace("{prompt}", prompt).replace("{model}", model);
            if (!filled.isEmpty()) {
                out.add(filled);
            }
        }
        return out;
    }

    static Map<String, Object> parseStats(String kind, String stdout) {
        Map<String, Object> empty = new LinkedHashMap<>();
        if (!"claude-json".equals(kind)) {
            return empty;
        }
        try {
            String[] lines = stdout.strip().split("\n");
            Map<String, Object> data = Json.parseObject(lines[lines.length - 1]);
            Map<String, Object> usage = Json.obj(data.get("usage"));
            long tokens = 0;
            for (String k : List.of("input_tokens", "output_tokens", "cache_creation_input_tokens", "cache_read_input_tokens")) {
                Object v = usage.get(k);
                if (v instanceof Number n) {
                    tokens += n.longValue();
                }
            }
            Map<String, Object> stats = new LinkedHashMap<>();
            stats.put("cost_usd", data.getOrDefault("total_cost_usd", ""));
            stats.put("tokens", tokens == 0 ? "" : tokens);
            Object durationMs = data.get("duration_ms");
            double duration = durationMs instanceof Number n ? Math.round(n.doubleValue() / 100.0) / 10.0 : 0;
            stats.put("duration_s", duration == 0 ? "" : duration);
            stats.put("is_error", data.getOrDefault("is_error", false));
            return stats;
        } catch (RuntimeException e) {
            return empty;
        }
    }

    static List<String> quote(List<String> parts) {
        List<String> out = new ArrayList<>();
        for (String p : parts) {
            out.add(p.contains(" ") ? "'" + p + "'" : p);
        }
        return out;
    }

    static String env(String key) {
        String v = System.getenv(key);
        return v == null ? "" : v;
    }
}
