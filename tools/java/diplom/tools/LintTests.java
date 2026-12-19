package diplom.tools;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Детерминированные проверки Java-автотестов (JUnit 5).
 *
 * Запуск:
 *   sh tools/run.sh lint [пути...]     по умолчанию src/test/java/tests без _bad_examples
 *   sh tools/run.sh lint --json
 *   sh tools/run.sh lint --expect PATH   сверка с // expect: J001
 * Коды выхода: 0 — нет нарушений, 1 — есть, 2 — ошибка.
 */
public final class LintTests {
    private static final Path ROOT = RepoRoot.find();
    private static final Path REQUIREMENTS = ROOT.resolve("specs/requirements.md");
    private static final Path DEFAULT_ROOT = ROOT.resolve("src/test/java/tests");

    private static final Map<String, String> RULES = new LinkedHashMap<>();

    static {
        RULES.put("J001", "Thread.sleep в тесте: жди условие через Selenide/REST Assured, а не время");
        RULES.put("J002", "бессмысленная проверка (assertTrue(true) и аналоги)");
        RULES.put("J003", "try/catch в тесте глушит падение");
        RULES.put("J004", "нет @Tag(\"DIP-x\") на методе @Test");
        RULES.put("J005", "@Tag ссылается на правило, которого нет в specs/requirements.md");
        RULES.put("J006", "в тесте нет проверки (assertThat, assertEquals, assertTrue с выражением)");
        RULES.put("J007", "условная логика if в теле теста: один тест — один сценарий");
        RULES.put("J008", "запрещённое слово в @DisplayName");
        RULES.put("J009", "@DisplayName не по формуле «Объект: условие - результат»");
        RULES.put("J010", "HTTP-вызов мимо клиента: given()/RestAssured. в теле метода @Test/@ParameterizedTest");
        RULES.put("J011", "нет @DisplayName у @Test");
        RULES.put("J012", "assert с || в одном выражении — прячет падение");
        RULES.put("J013", "литерал id бронирования/комнаты в тесте (зависимость от чужих данных)");
        RULES.put("J014", "XPath в локаторе ($x, By.xpath, xpath=)");
    }

    private static final List<String> FORBIDDEN_TITLE = List.of(
            "корректн", "правильн", "успешн", "проверка", "проверить", "работает", "тест ", "test",
            "->", "→", "—", "–", "«", "»"
    );
    private static final Pattern TITLE_RE = Pattern.compile("^[^:]+: .+ - .+$");
    private static final Pattern TAG_RE = Pattern.compile("@Tag\\(\"([A-Z]+-\\d+)\"\\)");
    private static final Pattern DISPLAY_RE = Pattern.compile("@DisplayName\\(\"([^\"]*)\"\\)");
    private static final Pattern TEST_ANN = Pattern.compile("@(?:Parameterized)?Test\\b");
    private static final Pattern VOID_METHOD = Pattern.compile("\\bvoid\\s+(\\w+)\\s*\\(");
    private static final Pattern ID_PATTERN = Pattern.compile(
            "\\b(getBooking|deleteBooking|findRoomIdByName|openReservation)\\s*\\(\\s*(\\d+)\\s*\\)"
    );
    private static final Pattern REQ_ID = Pattern.compile("^### ([A-Z]+-\\d+)\\.", Pattern.MULTILINE);
    private static final int NOT_FOUND_ID_MIN = 100_000;

    public record Violation(String path, int line, String test, String rule, String message) {}

    public static void main(String[] args) {
        try {
            System.exit(run(args));
        } catch (Exception e) {
            System.err.println("Ошибка: " + e.getMessage());
            System.exit(2);
        }
    }

    static int run(String[] args) throws IOException {
        boolean json = false;
        boolean expect = false;
        List<String> paths = new ArrayList<>();
        for (String arg : args) {
            if ("--json".equals(arg)) {
                json = true;
            } else if ("--expect".equals(arg)) {
                expect = true;
            } else if (arg.startsWith("-")) {
                System.err.println("Неизвестный флаг: " + arg);
                return 2;
            } else {
                paths.add(arg);
            }
        }
        Set<String> rules = knownRules();
        List<Path> files = collect(paths);
        if (files.isEmpty()) {
            System.err.println("Нет файлов для проверки");
            return 2;
        }
        List<Violation> violations = new ArrayList<>();
        for (Path path : files) {
            violations.addAll(lintFile(path, rules));
        }

        if (expect) {
            Set<String> want = new LinkedHashSet<>();
            for (Path path : files) {
                want.addAll(expected(path));
            }
            Set<String> got = new LinkedHashSet<>();
            for (Violation v : violations) {
                got.add(v.test + "\0" + v.rule);
            }
            List<String> missed = new ArrayList<>();
            List<String> extra = new ArrayList<>();
            for (String item : want) {
                if (!got.contains(item)) {
                    missed.add(item);
                }
            }
            for (String item : got) {
                if (!want.contains(item)) {
                    extra.add(item);
                }
            }
            missed.sort(String::compareTo);
            extra.sort(String::compareTo);
            for (String item : missed) {
                String[] parts = item.split("\0", 2);
                System.out.println("НЕ НАЙДЕНО: " + parts[0] + " " + parts[1]);
            }
            for (String item : extra) {
                String[] parts = item.split("\0", 2);
                System.out.println("ЛИШНЕЕ: " + parts[0] + " " + parts[1]);
            }
            System.out.printf(
                    "Самопроверка линтера: ожидалось %d, найдено %d, пропущено %d, лишних %d%n",
                    want.size(), got.size(), missed.size(), extra.size()
            );
            return missed.isEmpty() && extra.isEmpty() ? 0 : 1;
        }

        if (json) {
            List<Object> items = new ArrayList<>();
            for (Violation v : violations) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("path", v.path);
                row.put("line", v.line);
                row.put("test", v.test);
                row.put("rule", v.rule);
                row.put("message", v.message);
                items.add(row);
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("files", files.size());
            payload.put("violations", items);
            System.out.println(Json.pretty(payload));
        } else {
            for (Violation v : violations) {
                System.out.printf("%s:%d %s %s %s%n", v.path, v.line, v.test, v.rule, v.message);
            }
            System.out.printf("Файлов: %d, нарушений: %d%n", files.size(), violations.size());
        }
        return violations.isEmpty() ? 0 : 1;
    }

    static Set<String> knownRules() throws IOException {
        if (!Files.exists(REQUIREMENTS)) {
            return Set.of();
        }
        Set<String> ids = new LinkedHashSet<>();
        Matcher m = REQ_ID.matcher(Io.read(REQUIREMENTS));
        while (m.find()) {
            ids.add(m.group(1));
        }
        return ids;
    }

    public static List<String[]> splitTestMethods(String text) {
        String[] lines = text.split("\n", -1);
        if (lines.length > 0 && lines[lines.length - 1].isEmpty() && text.endsWith("\n")) {
            String[] trimmed = new String[lines.length - 1];
            System.arraycopy(lines, 0, trimmed, 0, trimmed.length);
            lines = trimmed;
        }
        List<String[]> result = new ArrayList<>();
        int i = 0;
        while (i < lines.length) {
            if (!TEST_ANN.matcher(lines[i]).find()) {
                i++;
                continue;
            }
            int start = i;
            while (start > 0 && (
                    lines[start - 1].strip().startsWith("@")
                            || lines[start - 1].strip().startsWith("//")
                            || lines[start - 1].strip().isEmpty()
            )) {
                start--;
            }
            int j = i;
            while (j < lines.length && !VOID_METHOD.matcher(lines[j]).find()) {
                j++;
            }
            if (j >= lines.length) {
                break;
            }
            Matcher nameM = VOID_METHOD.matcher(lines[j]);
            if (!nameM.find()) {
                i++;
                continue;
            }
            String name = nameM.group(1);
            int brace = 0;
            int bodyStart = j;
            int k = j;
            boolean closed = false;
            while (k < lines.length) {
                brace += count(lines[k], '{') - count(lines[k], '}');
                if (brace == 0 && k > bodyStart && lines[k].contains("}")) {
                    result.add(new String[]{
                            name,
                            String.valueOf(start + 1),
                            String.valueOf(k + 1),
                            String.join("\n", java.util.Arrays.copyOfRange(lines, start, k + 1))
                    });
                    i = k + 1;
                    closed = true;
                    break;
                }
                k++;
            }
            if (!closed) {
                i++;
            }
        }
        return result;
    }

    private static int count(String s, char c) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == c) {
                n++;
            }
        }
        return n;
    }

    public static List<String> tags(String block) {
        List<String> out = new ArrayList<>();
        Matcher m = TAG_RE.matcher(block);
        while (m.find()) {
            out.add(m.group(1));
        }
        return out;
    }

    static List<Map.Entry<Integer, String>> displayNames(String block) {
        List<Map.Entry<Integer, String>> out = new ArrayList<>();
        String[] lines = block.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            Matcher m = DISPLAY_RE.matcher(lines[i]);
            while (m.find()) {
                out.add(Map.entry(i + 1, m.group(1)));
            }
        }
        return out;
    }

    static boolean hasAssertion(String body) {
        if (Pattern.compile("assertThat\\s*\\(").matcher(body).find()) {
            return true;
        }
        if (Pattern.compile("assert\\w*\\s*\\(").matcher(body).find()
                && !body.replace(" ", "").contains("assertTrue(true")) {
            return true;
        }
        if (Pattern.compile("\\.should\\s*\\(").matcher(body).find()) {
            return true;
        }
        return Pattern.compile("\\.check[A-Z]\\w*\\s*\\(").matcher(body).find();
    }

    static List<Violation> checkBlock(String path, String name, int startLine, String block, Set<String> rules) {
        List<Violation> out = new ArrayList<>();
        String[] bodyLines = block.split("\n", -1);
        for (int off = 0; off < bodyLines.length; off++) {
            String line = bodyLines[off];
            int lineno = startLine + off;
            if (line.contains("Thread.sleep")) {
                add(out, path, lineno, name, "J001", "");
            }
            if (Pattern.compile("assertTrue\\s*\\(\\s*true\\s*\\)").matcher(line).find()) {
                add(out, path, lineno, name, "J002", "");
            }
            if (line.strip().startsWith("try") || line.contains(" catch ")) {
                add(out, path, lineno, name, "J003", "");
            }
            if (Pattern.compile("\\s*if\\s*\\(").matcher(line).lookingAt()
                    || Pattern.compile("^\\s*if\\s*\\(").matcher(line).find()) {
                add(out, path, lineno, name, "J007", "");
            }
            if (line.contains("||") && line.toLowerCase(Locale.ROOT).contains("assert")) {
                add(out, path, lineno, name, "J012", "");
            }
            if (Pattern.compile("\\bgiven\\s*\\(").matcher(line).find() || line.contains("RestAssured.")) {
                add(out, path, lineno, name, "J010", line.strip());
            }
            if (line.contains("$x(") || line.contains("By.xpath") || line.toLowerCase(Locale.ROOT).contains("xpath=")) {
                add(out, path, lineno, name, "J014", line.strip());
            }
            Matcher idm = ID_PATTERN.matcher(line);
            while (idm.find()) {
                int val = Integer.parseInt(idm.group(2));
                if (val < NOT_FOUND_ID_MIN) {
                    add(out, path, lineno, name, "J013", idm.group(1) + "(" + val + ")");
                }
            }
        }

        List<String> reqIds = tags(block);
        if (reqIds.isEmpty()) {
            add(out, path, startLine, name, "J004", "");
        } else if (!rules.isEmpty()) {
            for (String rid : reqIds) {
                if (!rules.contains(rid)) {
                    add(out, path, startLine, name, "J005", rid);
                }
            }
        }

        if (!hasAssertion(block)) {
            add(out, path, startLine, name, "J006", "");
        }

        List<Map.Entry<Integer, String>> titles = displayNames(block);
        if (titles.isEmpty()) {
            add(out, path, startLine, name, "J011", "");
        }
        for (Map.Entry<Integer, String> title : titles) {
            String low = title.getValue().toLowerCase(Locale.ROOT);
            List<String> bad = new ArrayList<>();
            for (String w : FORBIDDEN_TITLE) {
                if (low.contains(w)) {
                    bad.add(w);
                }
            }
            if (!bad.isEmpty()) {
                List<String> quoted = new ArrayList<>();
                for (String w : bad) {
                    quoted.add("'" + w + "'");
                }
                add(out, path, startLine + title.getKey() - 1, name, "J008", String.join(", ", quoted));
            }
            if (!TITLE_RE.matcher(title.getValue()).matches()) {
                add(out, path, startLine + title.getKey() - 1, name, "J009", "'" + title.getValue() + "'");
            }
        }
        return out;
    }

    private static void add(List<Violation> out, String path, int line, String test, String rule, String extra) {
        String message = RULES.get(rule) + (extra == null || extra.isEmpty() ? "" : ": " + extra);
        out.add(new Violation(path, line, test, rule, message));
    }

    static List<Violation> lintFile(Path path, Set<String> rules) throws IOException {
        String text = Io.read(path);
        String rel = Io.rel(ROOT, path);
        List<Violation> violations = new ArrayList<>();
        for (String[] method : splitTestMethods(text)) {
            violations.addAll(checkBlock(rel, method[0], Integer.parseInt(method[1]), method[3], rules));
        }
        return violations;
    }

    static List<Path> collect(List<String> paths) throws IOException {
        List<Path> files = new ArrayList<>();
        List<String> raws = paths.isEmpty() ? List.of(DEFAULT_ROOT.toString()) : paths;
        for (String raw : raws) {
            Path path = Path.of(raw);
            if (!path.isAbsolute()) {
                path = ROOT.resolve(path);
            }
            if (Files.isRegularFile(path)) {
                files.add(path);
            } else if (Files.isDirectory(path)) {
                boolean explicit = false;
                for (Path part : path) {
                    if ("_bad_examples".equals(part.toString())) {
                        explicit = true;
                        break;
                    }
                }
                List<Path> found = new ArrayList<>();
                for (Path p : Io.walkFiles(path)) {
                    if (!p.getFileName().toString().endsWith(".java")) {
                        continue;
                    }
                    boolean bad = false;
                    for (Path part : p) {
                        if ("_bad_examples".equals(part.toString())) {
                            bad = true;
                            break;
                        }
                    }
                    if (explicit || !bad) {
                        found.add(p);
                    }
                }
                found.sort(Path::compareTo);
                files.addAll(found);
            }
        }
        return files;
    }

    static Set<String> expected(Path path) throws IOException {
        Set<String> result = new LinkedHashSet<>();
        List<String> pending = new ArrayList<>();
        for (String line : Io.read(path).split("\n", -1)) {
            Matcher m = Pattern.compile("\\s*// expect:\\s*(.+)").matcher(line);
            if (m.matches()) {
                pending = new ArrayList<>();
                for (String c : m.group(1).split(",")) {
                    pending.add(c.strip());
                }
                continue;
            }
            Matcher fn = VOID_METHOD.matcher(line);
            if (fn.find() && !pending.isEmpty()) {
                for (String code : pending) {
                    result.add(fn.group(1) + "\0" + code);
                }
                pending = new ArrayList<>();
            }
        }
        return result;
    }
}
