package diplom.tools;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Проверка скиллов .agents/skills/ (стандарт Agent Skills + правила шаблона). */
public final class CheckSkills {
    private static final Path ROOT = RepoRoot.find();
    private static final Pattern NAME = Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");
    private static final Pattern FRONT = Pattern.compile("^---\n(.*?)\n---\n", Pattern.DOTALL);
    private static final Pattern LINK = Pattern.compile("\\]\\(((?:references|scripts|examples)/[^)]+)\\)");

    public static void main(String[] args) {
        try {
            System.exit(run());
        } catch (Exception e) {
            System.err.println("Ошибка: " + e.getMessage());
            System.exit(1);
        }
    }

    static int run() throws IOException {
        Path skills = ROOT.resolve(".agents/skills");
        List<Path> dirs = listDirs(skills);
        List<String> problems = new ArrayList<>();
        for (Path d : dirs) {
            problems.addAll(check(d));
        }
        Path linked = ROOT.resolve(".cursor/skills");
        boolean linkedOk = Files.exists(linked);
        if (linkedOk) {
            List<String> linkedNames = listDirs(linked).stream().map(p -> p.getFileName().toString()).toList();
            for (Path d : dirs) {
                if (!linkedNames.contains(d.getFileName().toString())) {
                    linkedOk = false;
                    break;
                }
            }
        }
        if (!linkedOk) {
            problems.add(".cursor/skills не видит скиллы: sh tools/link-skills.sh");
        }
        for (String line : problems) {
            System.out.println("- " + line);
        }
        System.out.printf("Скиллов: %d, проблем: %d%n", dirs.size(), problems.size());
        return problems.isEmpty() ? 0 : 1;
    }

    static List<Path> listDirs(Path dir) throws IOException {
        List<Path> dirs = new ArrayList<>();
        if (!Files.isDirectory(dir)) {
            return dirs;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path p : stream) {
                if (Files.isDirectory(p)) {
                    dirs.add(p);
                }
            }
        }
        dirs.sort(Path::compareTo);
        return dirs;
    }

    static Map<String, String> parseFrontmatter(String text) {
        Map<String, String> meta = new LinkedHashMap<>();
        for (String line : text.split("\n", -1)) {
            int sep = line.indexOf(':');
            if (sep < 0 || line.startsWith(" ")) {
                continue;
            }
            String key = line.substring(0, sep).strip();
            String value = line.substring(sep + 1).strip();
            if (value.startsWith("\"")) {
                Object parsed = Json.parse(value);
                meta.put(key, String.valueOf(parsed));
            } else {
                meta.put(key, value);
            }
        }
        return meta;
    }

    static List<String> check(Path skillDir) throws IOException {
        List<String> problems = new ArrayList<>();
        Path skill = skillDir.resolve("SKILL.md");
        if (!Files.exists(skill)) {
            return List.of(skillDir.getFileName() + ": нет SKILL.md");
        }
        String text = Io.read(skill);
        Matcher match = FRONT.matcher(text);
        if (!match.find()) {
            return List.of(skillDir.getFileName() + ": нет frontmatter");
        }
        Map<String, String> meta = parseFrontmatter(match.group(1));
        String name = meta.getOrDefault("name", "");
        String desc = meta.getOrDefault("description", "");
        if (!NAME.matcher(name).matches() || name.length() > 64) {
            problems.add(skillDir.getFileName() + ": name '" + name + "' не по стандарту");
        }
        if (!name.equals(skillDir.getFileName().toString())) {
            problems.add(skillDir.getFileName() + ": name '" + name + "' не совпадает с папкой");
        }
        if (desc.length() < 1 || desc.length() > 1024) {
            problems.add(skillDir.getFileName() + ": description " + desc.length() + " символов, нужно 1-1024");
        }
        if (!desc.contains("НЕ используй для")) {
            problems.add(skillDir.getFileName() + ": в description нет 'НЕ используй для'");
        }
        int lines = text.length() - text.replace("\n", "").length() + 1;
        if (lines > 150) {
            problems.add(skillDir.getFileName() + ": SKILL.md " + lines + " строк, лимит 150");
        }
        if (!text.contains("## Готово, когда")) {
            problems.add(skillDir.getFileName() + ": нет раздела 'Готово, когда'");
        }
        Matcher links = LINK.matcher(text);
        while (links.find()) {
            String link = links.group(1);
            if (!Files.exists(skillDir.resolve(link))) {
                problems.add(skillDir.getFileName() + ": ссылка на несуществующий файл " + link);
            }
        }
        return problems;
    }
}
