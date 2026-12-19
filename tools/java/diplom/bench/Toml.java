package diplom.bench;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import diplom.tools.Io;

/** Разбор TOML-конфигов абляции: таблицы, строки, числа, списки строк. */
public final class Toml {
    private Toml() {}

    @SuppressWarnings("unchecked")
    public static Map<String, Object> load(Path path) throws IOException {
        Map<String, Object> root = new LinkedHashMap<>();
        Map<String, Object> current = root;
        String text = Io.read(path);
        List<String> lines = joinMultiline(text);
        for (String raw : lines) {
            String line = stripComment(raw).strip();
            if (line.isEmpty()) {
                continue;
            }
            if (line.startsWith("[") && line.endsWith("]")) {
                String name = line.substring(1, line.length() - 1).strip();
                current = table(root, name);
                continue;
            }
            int eq = line.indexOf('=');
            if (eq < 0) {
                throw new IOException("TOML: нет '=': " + line);
            }
            String key = unquote(line.substring(0, eq).strip());
            Object value = parseValue(line.substring(eq + 1).strip());
            current.put(key, value);
        }
        return root;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> map(Map<String, Object> cfg, String key) {
        Object v = cfg.get(key);
        return v instanceof Map ? (Map<String, Object>) v : new LinkedHashMap<>();
    }

    public static String str(Map<String, Object> cfg, String key, String fallback) {
        Object v = cfg.get(key);
        return v == null ? fallback : String.valueOf(v);
    }

    public static int integer(Map<String, Object> cfg, String key, int fallback) {
        Object v = cfg.get(key);
        if (v instanceof Number n) {
            return n.intValue();
        }
        if (v == null) {
            return fallback;
        }
        return Integer.parseInt(String.valueOf(v));
    }

    @SuppressWarnings("unchecked")
    public static List<String> strings(Map<String, Object> cfg, String key) {
        Object v = cfg.get(key);
        if (!(v instanceof List<?> list)) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (Object item : list) {
            out.add(String.valueOf(item));
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> table(Map<String, Object> root, String dotted) {
        Map<String, Object> cur = root;
        for (String part : dotted.split("\\.")) {
            Object next = cur.get(part);
            if (!(next instanceof Map)) {
                Map<String, Object> created = new LinkedHashMap<>();
                cur.put(part, created);
                cur = created;
            } else {
                cur = (Map<String, Object>) next;
            }
        }
        return cur;
    }

    private static List<String> joinMultiline(String text) {
        String[] raw = text.split("\n", -1);
        List<String> out = new ArrayList<>();
        StringBuilder buf = new StringBuilder();
        int depth = 0;
        for (String line : raw) {
            String stripped = stripComment(line);
            for (int i = 0; i < stripped.length(); i++) {
                char c = stripped.charAt(i);
                if (c == '[') {
                    depth++;
                } else if (c == ']') {
                    depth--;
                }
            }
            if (buf.length() > 0) {
                buf.append(' ').append(line.strip());
            } else {
                buf.append(line);
            }
            if (depth <= 0) {
                out.add(buf.toString());
                buf.setLength(0);
                depth = 0;
            }
        }
        if (buf.length() > 0) {
            out.add(buf.toString());
        }
        return out;
    }

    private static String stripComment(String line) {
        boolean inStr = false;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"' && (i == 0 || line.charAt(i - 1) != '\\')) {
                inStr = !inStr;
            }
            if (c == '#' && !inStr) {
                break;
            }
            sb.append(c);
        }
        return sb.toString();
    }

    private static Object parseValue(String raw) {
        if (raw.startsWith("[")) {
            return parseArray(raw);
        }
        if (raw.startsWith("\"")) {
            return unquote(raw);
        }
        if ("true".equals(raw) || "false".equals(raw)) {
            return Boolean.parseBoolean(raw);
        }
        if (raw.matches("-?\\d+")) {
            return Long.parseLong(raw);
        }
        if (raw.matches("-?\\d+\\.\\d+")) {
            return Double.parseDouble(raw);
        }
        return raw;
    }

    private static List<Object> parseArray(String raw) {
        String inner = raw.strip();
        if (inner.startsWith("[")) {
            inner = inner.substring(1);
        }
        if (inner.endsWith("]")) {
            inner = inner.substring(0, inner.length() - 1);
        }
        inner = inner.strip();
        List<Object> out = new ArrayList<>();
        if (inner.isEmpty()) {
            return out;
        }
        StringBuilder cur = new StringBuilder();
        boolean inStr = false;
        for (int i = 0; i < inner.length(); i++) {
            char c = inner.charAt(i);
            if (c == '"' && (i == 0 || inner.charAt(i - 1) != '\\')) {
                inStr = !inStr;
                cur.append(c);
                continue;
            }
            if (c == ',' && !inStr) {
                String item = cur.toString().strip();
                if (!item.isEmpty()) {
                    out.add(parseValue(item));
                }
                cur.setLength(0);
                continue;
            }
            cur.append(c);
        }
        String last = cur.toString().strip();
        if (!last.isEmpty()) {
            out.add(parseValue(last));
        }
        return out;
    }

    private static String unquote(String raw) {
        String s = raw.strip();
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            return s.substring(1, s.length() - 1);
        }
        return s;
    }
}
