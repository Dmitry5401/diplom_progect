package diplom.bench;

import diplom.tools.Io;
import diplom.tools.Json;
import diplom.tools.RepoRoot;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Создать локальные копии для агентов (gitignore). Артефакты — через trial-artifacts capture. */
public final class PrepareWorkdirs {
    public static void main(String[] args) {
        try {
            System.exit(run());
        } catch (Exception e) {
            System.err.println("Ошибка: " + e.getMessage());
            System.exit(2);
        }
    }

    static int run() throws Exception {
        Path root = RepoRoot.find();
        Map<String, Object> config = Toml.load(AblationCopy.BENCH.resolve("ablation.toml"));
        Map<String, Object> run = Toml.map(config, "run");
        List<String> names = Toml.strings(run, "conditions");
        int repeats = Toml.integer(run, "repeats", 3);
        Path workdirs = AblationCopy.BENCH.resolve("results/workdirs");
        if (Files.exists(workdirs)) {
            Score.deleteTree(workdirs);
        }
        Files.createDirectories(workdirs);
        List<Object> manifest = new ArrayList<>();
        for (int repeat = 1; repeat <= repeats; repeat++) {
            for (String name : names) {
                String slug = name + "-r" + repeat;
                Path work = workdirs.resolve(slug);
                AblationCopy.buildCopy(
                        Toml.load(AblationCopy.BENCH.resolve("conditions").resolve(name).resolve("condition.toml")),
                        work
                );
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("condition", name);
                row.put("repeat", repeat);
                row.put("workdir", Io.rel(root, work));
                manifest.add(row);
            }
        }
        Path out = AblationCopy.BENCH.resolve("results/ablation-workdirs.local.json");
        Io.write(out, Json.pretty(manifest) + "\n");
        System.out.println(out);
        System.out.println("После агента: sh tools/run.sh trial-artifacts capture <workdir> --condition ... --repeat ...");
        return 0;
    }
}
