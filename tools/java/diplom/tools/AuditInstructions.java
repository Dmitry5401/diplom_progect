package diplom.tools;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Инвентаризация текстов, которые видит агент: сколько их и во что они обходятся.
 *
 * Запуск: sh tools/run.sh audit [--json | --md]
 * Коды выхода: 0 - отчет построен, 2 - ошибка.
 */
public final class AuditInstructions {
    private static final Path ROOT = RepoRoot.find();
    private static final String ALWAYS = "всегда";
    private static final String ON_DEMAND = "по требованию";
    private static final String DOCS = "документация";
    private static final Set<String> SKIP_DIRS = Set.of(".git", ".venv", "node_modules", "examples", "_bad_examples");
    private static final Pattern FRONT = Pattern.compile("^---\n(.*?)\n---\n", Pattern.DOTALL);
    private static final Pattern DOC_REF = Pattern.compile("docs/[\\w./-]*");

    record Item(String path, String kind, int bytes, int tokens, String note) {}

    public static void main(String[] args) {
        try {
            System.exit(run(args));
        } catch (Exception e) {
            System.err.println("Ошибка: " + e.getMessage());
            System.exit(2);
        }
    }

    static int run(String[] args) throws Exception {
        boolean json = false;
        boolean md = false;
        for (String arg : args) {
            if ("--json".equals(arg)) {
                json = true;
            } else if ("--md".equals(arg)) {
                md = true;
            }
        }
        List<Item> items = inventory();
        Map<String, Integer> sums = totals(items);
        if (json) {
            List<Object> files = new ArrayList<>();
            for (Item i : items) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("path", i.path);
                row.put("kind", i.kind);
                row.put("bytes", i.bytes);
                row.put("tokens", i.tokens);
                row.put("note", i.note);
                files.add(row);
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("files", files);
            payload.put("totals", sums);
            System.out.println(Json.pretty(payload));
        } else {
            System.out.println(asTable(items, sums, md));
        }
        return 0;
    }

    static int tokens(int bytes) {
        return (int) Math.ceil(bytes / 4.0);
    }

    static List<Path> walk(String fileName) throws Exception {
        List<Path> out = new ArrayList<>();
        if (!Files.exists(ROOT)) {
            return out;
        }
        for (Path p : Io.walkFiles(ROOT)) {
            if (!p.getFileName().toString().equals(fileName) && !matchesGlob(fileName, p)) {
                continue;
            }
            if (skipped(p)) {
                continue;
            }
            out.add(p);
        }
        out.sort(Path::compareTo);
        return out;
    }

    static boolean matchesGlob(String pattern, Path p) {
        if ("SKILL.md".equals(pattern)) {
            return p.getFileName().toString().equals("SKILL.md")
                    && Io.rel(ROOT, p).startsWith(".agents/skills/");
        }
        if ("*.md".equals(pattern)) {
            String rel = Io.rel(ROOT, p);
            return rel.startsWith("specs/") && rel.endsWith(".md");
        }
        return false;
    }

    static boolean skipped(Path p) {
        for (Path part : ROOT.relativize(p.toAbsolutePath().normalize())) {
            if (SKIP_DIRS.contains(part.toString())) {
                return true;
            }
        }
        return false;
    }

    static String frontmatter(String text) {
        Matcher m = FRONT.matcher(text);
        return m.find() ? m.group(1) : "";
    }

    static Set<Path> referencedDocs(List<Path> agentsFiles) throws Exception {
        Set<Path> found = new LinkedHashSet<>();
        for (Path file : agentsFiles) {
            Matcher m = DOC_REF.matcher(Io.read(file));
            while (m.find()) {
                String ref = m.group().replaceAll("[.,]+$", "");
                Path target = ROOT.resolve(ref);
                if (Files.isRegularFile(target) && target.getFileName().toString().endsWith(".md")) {
                    found.add(target);
                } else if (Files.isDirectory(target)) {
                    for (Path p : Io.walkFiles(target)) {
                        if (p.getFileName().toString().endsWith(".md")) {
                            found.add(p);
                        }
                    }
                }
            }
        }
        return found;
    }

    static List<Item> inventory() throws Exception {
        List<Item> items = new ArrayList<>();
        List<Path> agents = named("AGENTS.md");
        List<Path> claude = named("CLAUDE.md");
        List<Path> both = new ArrayList<>(agents);
        both.addAll(claude);
        both.sort(Path::compareTo);
        for (Path path : both) {
            boolean rootLevel = path.getParent().equals(ROOT);
            int size = (int) Files.size(path);
            items.add(new Item(
                    Io.rel(ROOT, path),
                    rootLevel ? ALWAYS : ON_DEMAND,
                    size,
                    tokens(size),
                    rootLevel ? "корневые правила" : "вложенные правила папки"
            ));
        }
        for (Path skill : walk("SKILL.md")) {
            String text = Io.read(skill);
            String head = frontmatter(text);
            int headBytes = head.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
            items.add(new Item(
                    Io.rel(ROOT, skill) + " (frontmatter)",
                    ALWAYS,
                    headBytes,
                    tokens(headBytes),
                    "имя и описание скилла видны в каждой сессии"
            ));
            String body = text.substring(Math.min(text.length(), head.length()));
            int bodyBytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
            items.add(new Item(Io.rel(ROOT, skill), ON_DEMAND, bodyBytes, tokens(bodyBytes), "тело скилла, грузится при вызове"));
            Path refs = skill.getParent().resolve("references");
            if (Files.isDirectory(refs)) {
                List<Path> mdFiles = new ArrayList<>();
                for (Path ref : Io.walkFiles(refs)) {
                    if (ref.getFileName().toString().endsWith(".md") && ref.getParent().equals(refs)) {
                        mdFiles.add(ref);
                    }
                }
                mdFiles.sort(Path::compareTo);
                for (Path ref : mdFiles) {
                    int size = (int) Files.size(ref);
                    items.add(new Item(Io.rel(ROOT, ref), ON_DEMAND, size, tokens(size), "по ссылке из скилла"));
                }
            }
            Path readme = skill.getParent().resolve("README.md");
            if (Files.exists(readme)) {
                int size = (int) Files.size(readme);
                items.add(new Item(Io.rel(ROOT, readme), DOCS, size, tokens(size), "для людей"));
            }
        }
        for (Path path : walk("*.md")) {
            int size = (int) Files.size(path);
            items.add(new Item(Io.rel(ROOT, path), ON_DEMAND, size, tokens(size), "спека"));
        }
        List<Path> docs = new ArrayList<>(referencedDocs(agents));
        docs.sort(Path::compareTo);
        for (Path path : docs) {
            int size = (int) Files.size(path);
            items.add(new Item(Io.rel(ROOT, path), DOCS, size, tokens(size), "docs по ссылке из AGENTS.md"));
        }
        return items;
    }

    static List<Path> named(String fileName) throws Exception {
        List<Path> out = new ArrayList<>();
        for (Path p : Io.walkFiles(ROOT)) {
            if (p.getFileName().toString().equals(fileName) && !skipped(p)) {
                // pathlib glob ** не заходит в скрытые каталоги
                boolean hidden = false;
                for (Path part : ROOT.relativize(p)) {
                    if (part.toString().startsWith(".") && !part.equals(p.getFileName())) {
                        hidden = true;
                        break;
                    }
                }
                if (!hidden) {
                    out.add(p);
                }
            }
        }
        out.sort(Path::compareTo);
        return out;
    }

    static Map<String, Integer> totals(List<Item> items) {
        int always = 0, onDemand = 0, docs = 0, skills = 0;
        for (Item item : items) {
            switch (item.kind) {
                case ALWAYS -> always += item.tokens;
                case ON_DEMAND -> onDemand += item.tokens;
                case DOCS -> docs += item.tokens;
                default -> {
                }
            }
            if (item.path.startsWith(".agents/skills") && ON_DEMAND.equals(item.kind)) {
                skills += item.tokens;
            }
        }
        Map<String, Integer> sums = new LinkedHashMap<>();
        sums.put("always", always);
        sums.put("on_demand", onDemand);
        sums.put("docs", docs);
        sums.put("skills_on_demand", skills);
        return sums;
    }

    static String asTable(List<Item> items, Map<String, Integer> sums, boolean markdown) {
        List<String> lines = new ArrayList<>();
        if (markdown) {
            lines.add("| Файл | Тип | Байт | ~Токенов | Что это |");
            lines.add("|---|---|---|---|---|");
            for (Item i : items) {
                lines.add("| `" + i.path + "` | " + i.kind + " | " + i.bytes + " | " + i.tokens + " | " + i.note + " |");
            }
        } else {
            int width = items.stream().mapToInt(i -> i.path.length()).max().orElse(4);
            lines.add(String.format("%-" + width + "s  %-13s  %6s  %8s", "Файл", "Тип", "Байт", "~Токенов"));
            for (Item i : items) {
                lines.add(String.format("%-" + width + "s  %-13s  %6d  %8d", i.path, i.kind, i.bytes, i.tokens));
            }
        }
        lines.add("");
        lines.add("Всегда в контексте каждой сессии: ~" + sums.get("always") + " токенов");
        lines.add("По требованию (вложенные правила, тела скиллов, спеки): ~" + sums.get("on_demand")
                + " токенов, из них скиллы ~" + sums.get("skills_on_demand"));
        lines.add("Документация по ссылкам из AGENTS.md: ~" + sums.get("docs") + " токенов");
        lines.add("Оценка грубая: байты / 4. Плюс к этому агент получает системный промпт и описания "
                + "инструментов своей обвязки - их здесь нет.");
        return String.join("\n", lines);
    }
}
