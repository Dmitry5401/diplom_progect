package diplom.tools;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Какой скилл проекта подходит под текст запроса (по фразам в description).
 *
 * Запуск: sh tools/run.sh skill-match "напиши API-тест на DIP-10"
 * Код выхода: 0 — ok; 1 — для контрольной фразы «чужого» запроса скилл бы сработал.
 */
public final class SkillPromptMatch {
    private static final Path ROOT = RepoRoot.find();
    private static final Path SKILLS = ROOT.resolve(".agents/skills");
    private static final Pattern FRONT = Pattern.compile("^---\n(.*?)\n---\n", Pattern.DOTALL);

    public static void main(String[] args) {
        try {
            System.exit(run(args));
        } catch (Exception e) {
            System.err.println("Ошибка: " + e.getMessage());
            System.exit(2);
        }
    }

    static int run(String[] args) throws IOException {
        if (args.length == 1 && "--check-default".equals(args[0])) {
            return checkDefault();
        }
        String prompt = String.join(" ", args).strip();
        if (prompt.isEmpty()) {
            System.err.println("Укажите текст запроса");
            return 2;
        }
        Map<String, List<String>> triggers = loadTriggers();
        List<String> hit = matchPrompt(prompt, triggers);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("prompt", prompt);
        payload.put("skills", hit);
        Map<String, Object> trig = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> e : triggers.entrySet()) {
            trig.put(e.getKey(), e.getValue());
        }
        payload.put("triggers", trig);
        System.out.println(Json.pretty(payload));
        String foreign = "обнови readme проекта";
        if (prompt.toLowerCase(Locale.ROOT).equals(foreign) && !hit.isEmpty()) {
            return 1;
        }
        return 0;
    }

    static int checkDefault() throws IOException {
        Map<String, List<String>> triggers = loadTriggers();
        List<String> a = matchPrompt("напиши API-тест на DIP-10", triggers);
        List<String> b = matchPrompt("добавь автотест на DIP-12", triggers);
        List<String> c = matchPrompt("обнови README проекта", triggers);
        if (!a.equals(List.of("diplom-create-test"))
                || !b.equals(List.of("diplom-create-test"))
                || !c.isEmpty()) {
            System.err.println("skill-triggers mismatch: " + a + " / " + b + " / " + c);
            return 1;
        }
        System.out.println("skill-triggers: ok");
        return 0;
    }

    static Map<String, List<String>> loadTriggers() throws IOException {
        Map<String, List<String>> out = new LinkedHashMap<>();
        for (Path d : CheckSkills.listDirs(SKILLS)) {
            Path skill = d.resolve("SKILL.md");
            if (!Files.exists(skill)) {
                continue;
            }
            String text = Io.read(skill);
            Matcher m = FRONT.matcher(text);
            if (!m.find()) {
                continue;
            }
            String desc = "";
            for (String line : m.group(1).split("\n", -1)) {
                if (line.startsWith("description:")) {
                    String raw = line.split(":", 2)[1].strip();
                    desc = raw.startsWith("\"") ? String.valueOf(Json.parse(raw)) : raw;
                }
            }
            String low = desc.toLowerCase(Locale.ROOT);
            String block = "";
            if (low.contains("когда просят:")) {
                block = low.split("когда просят:", 2)[1];
            }
            if (block.contains("не используй")) {
                block = block.split("не используй", 2)[0];
            }
            List<String> phrases = new ArrayList<>();
            for (String p : block.split("[,;.]")) {
                String t = p.strip();
                if (!t.isEmpty()) {
                    phrases.add(t);
                }
            }
            out.put(d.getFileName().toString(), phrases);
        }
        return out;
    }

    static List<String> matchPrompt(String prompt, Map<String, List<String>> triggers) {
        String p = prompt.toLowerCase(Locale.ROOT);
        List<String> hit = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : triggers.entrySet()) {
            for (String phrase : e.getValue()) {
                if (!phrase.isEmpty() && p.contains(phrase)) {
                    hit.add(e.getKey());
                    break;
                }
            }
        }
        return hit;
    }
}
