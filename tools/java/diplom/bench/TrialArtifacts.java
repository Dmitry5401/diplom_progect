package diplom.bench;

import diplom.tools.Io;
import diplom.tools.Json;
import diplom.tools.Proc;
import diplom.tools.RepoRoot;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Сохранённые артефакты прогона абляции и оценка без /tmp.
 *
 * После агента в локальной копии:
 *   sh tools/run.sh trial-artifacts capture <workdir> --condition A-full --repeat 1
 *
 * Оценка всех сохранённых прогонов (пароли только в окружении):
 *   sh tools/run.sh score-manifest
 */
public final class TrialArtifacts {
    private static final Path ROOT = RepoRoot.find();
    private static final Path BENCH = ROOT.resolve("bench");
    private static final Path TRIALS = BENCH.resolve("results/trials");
    private static final Path MANIFEST = TRIALS.resolve("manifest.json");
    private static final String TEST_REL = "src/test/java/tests/api/BenchAblationTests.java";

    public static void main(String[] args) {
        try {
            System.exit(run(args));
        } catch (Exception e) {
            System.err.println("Ошибка: " + e.getMessage());
            System.exit(2);
        }
    }

    static int run(String[] args) throws Exception {
        if (args.length == 0 || !"capture".equals(args[0])) {
            System.err.println("usage: trial-artifacts capture <workdir> --condition NAME --repeat N");
            return 2;
        }
        Path workdir = null;
        String condition = null;
        Integer repeat = null;
        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
                case "--condition" -> condition = args[++i];
                case "--repeat" -> repeat = Integer.parseInt(args[++i]);
                default -> workdir = Path.of(args[i]);
            }
        }
        if (workdir == null || condition == null || repeat == null) {
            System.err.println("нужны workdir, --condition и --repeat");
            return 2;
        }
        Path dest = capture(workdir, condition, repeat);
        System.out.println(dest);
        return 0;
    }

    static Path trialDir(String condition, int repeat) {
        return TRIALS.resolve(condition + "-r" + repeat);
    }

    static Path capture(Path workdir, String condition, int repeat) throws Exception {
        workdir = workdir.toAbsolutePath().normalize();
        if (!Files.exists(workdir.resolve(TEST_REL))) {
            throw new IllegalStateException("Нет " + TEST_REL + " в " + workdir);
        }
        Path dest = trialDir(condition, repeat);
        if (Files.exists(dest)) {
            Score.deleteTree(dest);
        }
        Files.createDirectories(dest);
        Proc diff = Proc.run(workdir, List.of("git", "diff", "--name-only", "HEAD"));
        Proc untracked = Proc.run(workdir, List.of("git", "ls-files", "--others", "--exclude-standard"));
        if (diff.code != 0 || untracked.code != 0) {
            throw new IllegalStateException("git в workdir: " + diff.stderr + untracked.stderr);
        }
        Set<String> rels = new LinkedHashSet<>();
        for (String line : (diff.stdout + "\n" + untracked.stdout).split("\n")) {
            if (!line.isBlank()) {
                rels.add(line.strip());
            }
        }
        List<String> relPaths = new ArrayList<>(rels);
        relPaths.sort(String::compareTo);
        if (!relPaths.contains(TEST_REL)) {
            relPaths.add(0, TEST_REL);
        }
        for (String rel : relPaths) {
            Path src = workdir.resolve(rel);
            if (!Files.exists(src)) {
                continue;
            }
            Path out = dest.resolve(rel);
            Files.createDirectories(out.getParent());
            Files.copy(src, out, StandardCopyOption.COPY_ATTRIBUTES, StandardCopyOption.REPLACE_EXISTING);
        }
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("condition", condition);
        meta.put("repeat", repeat);
        meta.put("captured_from", workdir.toString());
        meta.put("files", relPaths);
        Io.write(dest.resolve("meta.json"), Json.pretty(meta));
        updateManifest(condition, repeat, dest);
        return dest;
    }

    static void updateManifest(String condition, int repeat, Path dest) throws Exception {
        Files.createDirectories(TRIALS);
        List<Object> entries = new ArrayList<>();
        if (Files.exists(MANIFEST)) {
            entries.addAll(Json.arr(Json.parse(Io.read(MANIFEST))));
        }
        String rel = Io.rel(ROOT, dest);
        List<Object> kept = new ArrayList<>();
        for (Object e : entries) {
            Map<String, Object> map = Json.obj(e);
            boolean same = condition.equals(Json.str(map, "condition"))
                    && repeat == ((Number) map.get("repeat")).intValue();
            if (!same) {
                kept.add(e);
            }
        }
        Map<String, Object> neu = new LinkedHashMap<>();
        neu.put("condition", condition);
        neu.put("repeat", repeat);
        neu.put("artifact_dir", rel);
        kept.add(neu);
        kept.sort((a, b) -> {
            Map<String, Object> ma = Json.obj(a);
            Map<String, Object> mb = Json.obj(b);
            int c = Json.str(ma, "condition").compareTo(Json.str(mb, "condition"));
            if (c != 0) {
                return c;
            }
            return Integer.compare(((Number) ma.get("repeat")).intValue(), ((Number) mb.get("repeat")).intValue());
        });
        Io.write(MANIFEST, Json.pretty(kept) + "\n");
    }

    static Path materializeTrial(Map<String, Object> entry) throws Exception {
        Map<String, Object> condition = Toml.load(
                BENCH.resolve("conditions").resolve(Json.str(entry, "condition")).resolve("condition.toml"));
        Path artifact = ROOT.resolve(Json.str(entry, "artifact_dir"));
        Map<String, Object> meta = Json.parseObject(Io.read(artifact.resolve("meta.json")));
        Path work = Files.createTempDirectory(
                "score-" + Json.str(entry, "condition") + "-r" + ((Number) entry.get("repeat")).intValue() + "-");
        AblationCopy.buildCopy(condition, work);
        for (Object relObj : Json.arr(meta.get("files"))) {
            String rel = String.valueOf(relObj);
            Path src = artifact.resolve(rel);
            if (Files.exists(src)) {
                Path dst = work.resolve(rel);
                Files.createDirectories(dst.getParent());
                Files.copy(src, dst, StandardCopyOption.COPY_ATTRIBUTES, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        return work;
    }

    static Path scoreAll(Path csvPath, String booker, String platform) throws Exception {
        if (!Files.exists(MANIFEST)) {
            throw new IllegalStateException(
                    "Нет bench/results/trials/manifest.json — сначала capture артефактов прогонов.");
        }
        List<Object> entries = Json.arr(Json.parse(Io.read(MANIFEST)));
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path out = csvPath != null ? csvPath : BENCH.resolve("results").resolve("ablation-" + stamp + ".csv");
        Files.createDirectories(out.getParent());
        Path runner = ROOT.resolve("tools/run.sh");
        for (Object raw : entries) {
            Map<String, Object> entry = Json.obj(raw);
            Path work = materializeTrial(entry);
            try {
                Proc.run(work, List.of(
                        "sh", runner.toString(), "score", TEST_REL,
                        "--label", Json.str(entry, "condition"),
                        "--csv", out.toAbsolutePath().toString(),
                        "--booker-password", booker,
                        "--platform-password", platform
                ));
            } finally {
                Score.deleteTree(work);
            }
        }
        return out;
    }
}
