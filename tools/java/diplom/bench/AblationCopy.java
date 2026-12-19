package diplom.bench;

import diplom.tools.Io;
import diplom.tools.Proc;
import diplom.tools.RepoRoot;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Изолированная копия проекта для условия абляции. */
public final class AblationCopy {
    public static final Path ROOT = RepoRoot.find();
    public static final Path BENCH = ROOT.resolve("bench");
    public static final List<String> ALWAYS_REMOVED = List.of("bench", "examples", "docs/instructor");

    private AblationCopy() {}

    public static String taskPrompt(Path path) throws IOException {
        String text = Io.read(path);
        String[] parts = text.split("\n---\n", -1);
        return parts.length >= 3 ? parts[1].strip() : text.strip();
    }

    public static List<String> projectFiles() throws IOException, InterruptedException {
        Proc p = Proc.run(ROOT, List.of("git", "ls-files", "-co", "--exclude-standard"));
        if (p.code != 0) {
            throw new IOException("git ls-files: " + p.stderr);
        }
        List<String> out = new ArrayList<>();
        for (String line : p.stdout.split("\n")) {
            if (!line.isEmpty()) {
                out.add(line);
            }
        }
        return out;
    }

    public static List<String[]> sections(String text) {
        List<String[]> result = new ArrayList<>();
        String title = "";
        StringBuilder buf = new StringBuilder();
        Pattern heading = Pattern.compile("## (.+)");
        String[] lines = text.split("(?<=\n)", -1);
        if (text.isEmpty()) {
            result.add(new String[]{"", ""});
            return result;
        }
        for (String line : lines) {
            if (line.isEmpty() && buf.isEmpty() && result.isEmpty() && !text.contains("\n")) {
                // одиночная строка без перевода
            }
            Matcher m = heading.matcher(line.endsWith("\n") ? line.substring(0, line.length() - 1) : line);
            if (m.matches()) {
                result.add(new String[]{title, buf.toString()});
                title = m.group(1).strip();
                buf.setLength(0);
            }
            buf.append(line);
        }
        result.add(new String[]{title, buf.toString()});
        return result;
    }

    public static String stripSections(String text, List<String> drop) {
        StringBuilder sb = new StringBuilder();
        for (String[] sec : sections(text)) {
            if (!drop.contains(sec[0])) {
                sb.append(sec[1]);
            }
        }
        return sb.toString();
    }

    public static String keepSections(String text, List<String> keep) {
        StringBuilder sb = new StringBuilder();
        for (String[] sec : sections(text)) {
            if (sec[0].isEmpty() || keep.contains(sec[0])) {
                sb.append(sec[1]);
            }
        }
        return sb.toString();
    }

    public static Map<String, Object> buildCopy(Map<String, Object> condition, Path dest)
            throws IOException, InterruptedException {
        List<String> removed = new ArrayList<>(Toml.strings(condition, "remove"));
        for (String extra : ALWAYS_REMOVED) {
            if (!removed.contains(extra)) {
                removed.add(extra);
            }
        }
        for (String rel : projectFiles()) {
            if (removedMatch(rel, removed)) {
                continue;
            }
            Path src = ROOT.resolve(rel);
            Path dst = dest.resolve(rel);
            if (!Files.exists(src) && !Files.isSymbolicLink(src)) {
                continue;
            }
            Files.createDirectories(dst.getParent());
            if (Files.isSymbolicLink(src)) {
                Files.createSymbolicLink(dst, Files.readSymbolicLink(src));
            } else {
                Files.copy(src, dst, StandardCopyOption.COPY_ATTRIBUTES, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        applySectionMap(dest, Toml.map(condition, "strip_sections"), true);
        applySectionMap(dest, Toml.map(condition, "keep_sections"), false);
        for (List<String> cmd : List.of(
                List.of("git", "init", "-q"),
                List.of("git", "add", "-A"),
                List.of("git", "-c", "user.name=bench", "-c", "user.email=bench@example.invalid",
                        "commit", "-qm", "bench copy")
        )) {
            Proc p = Proc.run(dest, cmd);
            if (p.code != 0) {
                throw new IOException("git в копии: " + p.stderr);
            }
        }
        Map<String, Object> info = new LinkedHashMap<>();
        removed.sort(String::compareTo);
        info.put("removed", removed);
        info.put("strip", Toml.map(condition, "strip_sections"));
        info.put("keep", Toml.map(condition, "keep_sections"));
        return info;
    }

    private static void applySectionMap(Path dest, Map<String, Object> spec, boolean strip) throws IOException {
        for (Map.Entry<String, Object> e : spec.entrySet()) {
            Path path = dest.resolve(e.getKey());
            List<String> names = new ArrayList<>();
            if (e.getValue() instanceof List<?> list) {
                for (Object item : list) {
                    names.add(String.valueOf(item));
                }
            }
            String text = Io.read(path);
            Io.write(path, strip ? stripSections(text, names) : keepSections(text, names));
        }
    }

    static boolean removedMatch(String rel, List<String> removed) {
        for (String r : removed) {
            String prefix = r.endsWith("/") ? r.substring(0, r.length() - 1) : r;
            if (rel.equals(r) || rel.equals(prefix) || rel.startsWith(prefix + "/")) {
                return true;
            }
        }
        return false;
    }
}
