package diplom.tools.hooks;

import diplom.tools.Json;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Блокирует git commit и git push без ALLOW_GIT_WRITE=1 (окружение хука или префикс команды). */
public final class GuardGit {
    private static final Pattern GIT_WRITE = Pattern.compile(
            "(?:^|[;&|(`\\s])(?:[^\\s;&|(`]+/)?git(?:\\s+-[Cc]\\s+\\S+|\\s+--?[\\w-]+(?:=\\S+)?)*\\s+(commit|push)(?![\\w-])"
    );

    public static void main(String[] args) {
        System.exit(run());
    }

    static int run() {
        String command = commandFromStdin();
        Matcher match = GIT_WRITE.matcher(command);
        boolean allowed = "1".equals(System.getenv("ALLOW_GIT_WRITE"))
                || command.contains("ALLOW_GIT_WRITE=1");
        if (!match.find() || allowed) {
            return 0;
        }
        System.err.println(
                "BLOCKED: git " + match.group(1) + " запрещён (AGENTS.md, раздел Границы). "
                        + "Сообщи человеку; хук tools/hooks (GuardGit)"
        );
        return 2;
    }

    static String commandFromStdin() {
        String raw;
        try {
            raw = new String(System.in.readAllBytes());
        } catch (Exception e) {
            return "";
        }
        if (raw.isBlank()) {
            return "";
        }
        Map<String, Object> data;
        try {
            data = Json.parseObject(raw);
        } catch (RuntimeException e) {
            return "";
        }
        for (String key : new String[]{"command", "tool_input"}) {
            Object block = data.get(key);
            if (block instanceof String s) {
                return s;
            }
            if (block instanceof Map<?, ?>) {
                Map<String, Object> map = Json.obj(block);
                String cmd = Json.str(map, "command");
                if (!cmd.isEmpty()) {
                    return cmd;
                }
                return Json.str(map, "cmd");
            }
        }
        String shell = Json.str(data, "shellCommand");
        return shell;
    }
}
