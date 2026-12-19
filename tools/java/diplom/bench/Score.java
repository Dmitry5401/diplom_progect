package diplom.bench;

import diplom.tools.Io;
import diplom.tools.Json;
import diplom.tools.LintTests;
import diplom.tools.Proc;
import diplom.tools.RepoRoot;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Оценка BenchAblationTests.java (JUnit 5 / Gradle).
 *
 * DIP-10 и DIP-12 гоняются отдельно: Booker и платформа используют один -DadminPassword,
 * но пароли разные.
 */
public final class Score {
    private static final Path HERE = RepoRoot.find();
    private static final String CLASS = "tests.api.BenchAblationTests";
    private static final Pattern TAG = Pattern.compile("@Tag\\(\"([A-Z]+-\\d+)\"\\)");
    private static final Pattern DISPLAY = Pattern.compile("@DisplayName\\(\"([^\"]*)\"\\)");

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
        List<String> filesArg = new ArrayList<>();
        String label = "";
        String duration = "";
        String cost = "";
        String tokens = "";
        String booker = env("BENCH_BOOKER_PASSWORD");
        String platform = env("BENCH_PLATFORM_PASSWORD");
        List<String> req = new ArrayList<>(List.of("DIP-10", "DIP-12"));
        String bugReq = "DIP-12";
        Path csv = HERE.resolve("bench/results/runs.csv");
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            switch (a) {
                case "--label" -> label = args[++i];
                case "--duration-s" -> duration = args[++i];
                case "--cost-usd" -> cost = args[++i];
                case "--tokens" -> tokens = args[++i];
                case "--booker-password" -> booker = args[++i];
                case "--platform-password" -> platform = args[++i];
                case "--bug-req" -> bugReq = args[++i];
                case "--csv" -> csv = Path.of(args[++i]);
                case "--req" -> {
                    req = new ArrayList<>();
                    while (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                        req.add(args[++i]);
                    }
                }
                default -> {
                    if (a.startsWith("--")) {
                        throw new IllegalArgumentException("неизвестный флаг " + a);
                    }
                    filesArg.add(a);
                }
            }
        }
        Path project = Path.of("").toAbsolutePath().normalize();
        List<String> files = new ArrayList<>();
        for (String f : filesArg) {
            if (Files.exists(Path.of(f))) {
                files.add(f);
            }
        }
        if (files.isEmpty()) {
            System.out.println("Нет файлов для оценки: агент не создал BenchAblationTests.java");
        }

        Map<String, List<String>> markers = reqTags(files);
        Set<String> staticTags = new LinkedHashSet<>();
        for (String f : files) {
            Matcher m = TAG.matcher(Io.read(Path.of(f)));
            while (m.find()) {
                staticTags.add(m.group(1));
            }
        }

        String dip10 = methodForRule(files, "DIP-10");
        String dip12 = methodForRule(files, "DIP-12");
        List<Map<String, String>> cases = new ArrayList<>();
        if (!files.isEmpty() && dip10 != null) {
            cases.addAll(runOneMethod(project, dip10, booker, "DIP-10"));
        } else if (!files.isEmpty()) {
            cases.add(caseOf("", "error", ""));
        }
        if (!files.isEmpty() && dip12 != null) {
            cases.addAll(runOneMethod(project, dip12, platform, "DIP-12"));
        } else if (!files.isEmpty()) {
            cases.add(caseOf("", "error", ""));
        }

        int errors = 0;
        boolean initErr = false;
        for (Map<String, String> c : cases) {
            if ("error".equals(c.get("outcome"))) {
                errors++;
            }
            if ("initializationError".equals(c.get("name"))) {
                initErr = true;
            }
        }

        Map<String, List<Map<String, String>>> byRule = new LinkedHashMap<>();
        for (String rule : req) {
            byRule.put(rule, casesForRule(cases, markers, rule));
        }
        List<String> cleanRules = new ArrayList<>();
        for (String r : req) {
            if (!r.equals(bugReq)) {
                cleanRules.add(r);
            }
        }
        List<String> covered = new ArrayList<>();
        for (String r : req) {
            if (staticTags.contains(r)) {
                covered.add(r);
            }
        }

        boolean hasPasswords = !booker.isEmpty() && !platform.isEmpty();
        boolean testsRan = !files.isEmpty()
                && hasPasswords
                && dip10 != null
                && dip12 != null
                && !initErr
                && errors == 0
                && cases.size() >= 2;
        int collectedCount = testsRan ? cases.size() : 0;
        boolean passed = testsRan;
        if (passed) {
            for (String r : cleanRules) {
                List<Map<String, String>> rc = byRule.get(r);
                if (rc == null || rc.isEmpty()) {
                    passed = false;
                    break;
                }
                for (Map<String, String> c : rc) {
                    if (!"passed".equals(c.get("outcome"))) {
                        passed = false;
                    }
                }
            }
        }
        int violations = files.isEmpty() ? -1 : lint(project, files);
        boolean clean = violations == 0 && !files.isEmpty();
        boolean covers = covered.size() == req.size();
        List<Map<String, String>> bugCases = byRule.getOrDefault(bugReq, List.of());
        boolean caught = false;
        if (testsRan) {
            for (Map<String, String> c : bugCases) {
                if ("failed".equals(c.get("outcome"))) {
                    caught = true;
                    break;
                }
            }
        }
        int scorePts = 2 * ((testsRan ? 1 : 0) + (passed ? 1 : 0) + (clean ? 1 : 0) + (covers ? 1 : 0) + (caught ? 1 : 0));
        int passedCount = 0;
        int failedCount = 0;
        for (Map<String, String> c : cases) {
            if ("passed".equals(c.get("outcome"))) {
                passedCount++;
            }
            if ("failed".equals(c.get("outcome"))) {
                failedCount++;
            }
        }

        Map<String, String> row = new LinkedHashMap<>();
        row.put("time", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")));
        row.put("label", label);
        row.put("commit", git(project, "describe", "--tags", "--always", "--dirty"));
        row.put("collected", String.valueOf(collectedCount));
        row.put("collect_errors", String.valueOf(errors + (hasPasswords ? 0 : 1)));
        row.put("passed", String.valueOf(passedCount));
        row.put("failed", String.valueOf(failedCount));
        row.put("lint_violations", String.valueOf(violations));
        row.put("req_covered", String.join(" ", covered));
        row.put("req_target", String.join(" ", req));
        row.put("defect_caught", caught ? "True" : "False");
        row.put("score", String.valueOf(scorePts));
        row.put("cost_usd", cost);
        row.put("tokens", tokens);
        row.put("duration_s", duration);
        row.put("files", String.join(" ", files));

        Files.createDirectories(csv.getParent() == null ? Path.of(".") : csv.getParent());
        boolean neu = !Files.exists(csv);
        StringBuilder csvOut = new StringBuilder();
        if (neu) {
            csvOut.append(String.join(",", row.keySet())).append('\n');
        }
        csvOut.append(csvLine(row)).append('\n');
        Files.writeString(csv, csvOut.toString(), StandardCharsets.UTF_8,
                java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        for (Map.Entry<String, String> e : row.entrySet()) {
            System.out.printf("%-16s %s%n", e.getKey(), e.getValue());
        }
        System.out.println("Записано в " + csv);
        return 0;
    }

    private static String csvLine(Map<String, String> row) {
        List<String> cells = new ArrayList<>();
        for (String v : row.values()) {
            cells.add(csvCell(v));
        }
        return String.join(",", cells);
    }

    private static String csvCell(String v) {
        if (v.contains(",") || v.contains("\"") || v.contains("\n")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    private static List<Map<String, String>> casesForRule(
            List<Map<String, String>> cases, Map<String, List<String>> markers, String rule) {
        List<Map<String, String>> tagged = new ArrayList<>();
        for (Map<String, String> c : cases) {
            if (rule.equals(c.get("rule"))) {
                tagged.add(c);
            }
        }
        if (!tagged.isEmpty()) {
            return tagged;
        }
        List<Map<String, String>> out = new ArrayList<>();
        for (Map<String, String> c : cases) {
            List<String> ids = markers.getOrDefault(c.get("name"), List.of());
            if (ids.contains(rule)) {
                out.add(c);
            }
        }
        return out;
    }

    static Map<String, List<String>> reqTags(List<String> files) throws IOException {
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (String f : files) {
            String text = Io.read(Path.of(f));
            for (String[] block : LintTests.splitTestMethods(text)) {
                List<String> ids = LintTests.tags(block[3]);
                if (ids.isEmpty()) {
                    continue;
                }
                result.put(block[0], ids);
                Matcher d = DISPLAY.matcher(block[3]);
                while (d.find()) {
                    result.put(d.group(1), ids);
                }
            }
        }
        return result;
    }

    static String methodForRule(List<String> files, String rule) throws IOException {
        for (String f : files) {
            for (String[] block : LintTests.splitTestMethods(Io.read(Path.of(f)))) {
                if (LintTests.tags(block[3]).contains(rule)) {
                    return block[0];
                }
            }
        }
        return null;
    }

    static List<Map<String, String>> runOneMethod(Path project, String method, String adminPassword, String rule)
            throws Exception {
        Path resultsDir = project.resolve("build/test-results/test");
        deleteTree(resultsDir);
        if (adminPassword == null || adminPassword.isEmpty()) {
            return List.of(caseOf("initializationError", "error", ""));
        }
        Proc.run(project, List.of(
                "./gradlew", "cleanTest", "test", "--tests", CLASS + "." + method,
                "-DadminPassword=" + adminPassword
        ));
        if (!Files.exists(resultsDir)) {
            return List.of(caseOf("initializationError", "error", ""));
        }
        List<Map<String, String>> cases = new ArrayList<>();
        List<Path> xmls = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(resultsDir, "TEST-*.xml")) {
            for (Path xml : stream) {
                if (xml.getFileName().toString().contains("BenchAblation")) {
                    xmls.add(xml);
                }
            }
        }
        xmls.sort(Comparator.comparing(p -> p.getFileName().toString()));
        for (Path xmlFile : xmls) {
            Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xmlFile.toFile());
            Element root = doc.getDocumentElement();
            NodeList nodes = root.getElementsByTagName("testcase");
            for (int i = 0; i < nodes.getLength(); i++) {
                Element caseEl = (Element) nodes.item(i);
                String outcome = "passed";
                if (caseEl.getElementsByTagName("error").getLength() > 0) {
                    outcome = "error";
                } else if (caseEl.getElementsByTagName("failure").getLength() > 0) {
                    outcome = "failed";
                } else if (caseEl.getElementsByTagName("skipped").getLength() > 0) {
                    outcome = "skipped";
                }
                cases.add(caseOf(caseEl.getAttribute("name"), outcome, rule));
            }
            if (!"0".equals(root.getAttribute("errors")) || !"0".equals(root.getAttribute("failures"))) {
                for (int i = 0; i < nodes.getLength(); i++) {
                    Element caseEl = (Element) nodes.item(i);
                    if ("initializationError".equals(caseEl.getAttribute("name"))
                            || caseEl.getElementsByTagName("error").getLength() > 0) {
                        if (cases.isEmpty()) {
                            cases.add(caseOf("initializationError", "error", ""));
                        }
                    }
                }
            }
        }
        if (cases.isEmpty()) {
            return List.of(caseOf(method, "error", rule));
        }
        return cases;
    }

    static int lint(Path project, List<String> files) throws Exception {
        Path runner = project.resolve("tools/run.sh");
        if (!Files.exists(runner)) {
            runner = RepoRoot.fromClass(Score.class).resolve("tools/run.sh");
        }
        List<String> rel = new ArrayList<>();
        for (String f : files) {
            Path p = Path.of(f);
            if (!p.isAbsolute()) {
                p = project.resolve(p);
            }
            if (Files.exists(p)) {
                rel.add(project.relativize(p.toAbsolutePath().normalize()).toString().replace('\\', '/'));
            }
        }
        if (rel.isEmpty()) {
            return -1;
        }
        List<String> cmd = new ArrayList<>();
        cmd.add("sh");
        cmd.add(runner.toString());
        cmd.add("lint");
        cmd.add("--json");
        cmd.addAll(rel);
        Proc result = Proc.run(project, cmd);
        try {
            Map<String, Object> payload = Json.parseObject(result.stdout);
            return Json.arr(payload.get("violations")).size();
        } catch (RuntimeException e) {
            return -1;
        }
    }

    static String git(Path project, String... args) throws Exception {
        if (!Files.exists(project.resolve(".git"))) {
            return "";
        }
        List<String> cmd = new ArrayList<>();
        cmd.add("git");
        cmd.addAll(List.of(args));
        return Proc.run(project, cmd).stdout.strip();
    }

    static Map<String, String> caseOf(String name, String outcome, String rule) {
        Map<String, String> c = new LinkedHashMap<>();
        c.put("name", name);
        c.put("outcome", outcome);
        c.put("rule", rule);
        return c;
    }

    static String env(String key) {
        String v = System.getenv(key);
        return v == null ? "" : v;
    }

    static void deleteTree(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (var walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        }
    }
}
