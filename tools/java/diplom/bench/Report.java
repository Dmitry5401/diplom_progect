package diplom.bench;

import diplom.tools.Io;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Отчет по абляции: условия x прогоны x метрики, медианы и решение по правилу.
 *
 * Запуск: sh tools/run.sh report bench/results/ablation-<время>.csv [--config bench/ablation.toml]
 */
public final class Report {
    private static final List<String> METRICS = List.of(
            "score", "collected", "passed", "failed", "lint_violations", "defect_caught",
            "cost_usd", "duration_s"
    );

    public static void main(String[] args) {
        try {
            System.exit(run(args));
        } catch (Exception e) {
            System.err.println("Ошибка: " + e.getMessage());
            System.exit(2);
        }
    }

    static int run(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("Укажите CSV");
            return 2;
        }
        Path csv = Path.of(args[0]);
        Path configPath = AblationCopy.BENCH.resolve("ablation.toml");
        for (int i = 1; i < args.length; i++) {
            if ("--config".equals(args[i]) && i + 1 < args.length) {
                configPath = Path.of(args[++i]);
            }
        }
        List<Map<String, String>> rows = readCsv(csv);
        if (rows.isEmpty()) {
            System.out.println("В файле нет прогонов");
            return 2;
        }
        Map<String, Object> config = Toml.load(configPath);
        Map<String, Object> decision = Toml.map(config, "decision");
        String metric = Toml.str(decision, "metric", "score");
        double delta = decision.get("min_delta") instanceof Number n ? n.doubleValue() : 2;
        List<String> order = Toml.strings(Toml.map(config, "run"), "conditions");
        if (order.isEmpty()) {
            order = new ArrayList<>();
            for (Map<String, String> r : rows) {
                if (!order.contains(r.get("label"))) {
                    order.add(r.get("label"));
                }
            }
            order.sort(String::compareTo);
        }
        List<String> present = new ArrayList<>();
        for (String c : order) {
            boolean any = rows.stream().anyMatch(r -> c.equals(r.get("label")));
            if (any) {
                present.add(c);
            }
        }
        order = present;

        System.out.println("## Прогоны\n");
        System.out.println("| Условие | # | Балл | Собрано | Прошло | Упало | Линтер | Правила | Баг пойман | $ | сек |");
        System.out.println("|---|---|---|---|---|---|---|---|---|---|---|");
        for (String cond : order) {
            int i = 1;
            for (Map<String, String> r : rows) {
                if (!cond.equals(r.get("label"))) {
                    continue;
                }
                String lint = emptyToDash(r.get("lint_violations"));
                String covered = emptyToDash(r.get("req_covered"));
                String caught = "True".equals(r.get("defect_caught")) ? "да" : "нет";
                String cost = fmt(number(r.getOrDefault("cost_usd", "")));
                String dur = r.getOrDefault("duration_s", "");
                if (dur == null || dur.isEmpty()) {
                    dur = "-";
                }
                System.out.printf("| %s | %d | %s | %s | %s | %s | %s | %s | %s | %s | %s |%n",
                        cond, i++, r.get("score"), r.get("collected"), r.get("passed"),
                        r.get("failed"), lint, covered, caught, cost, dur);
            }
        }

        Map<String, Map<String, Double>> medians = new LinkedHashMap<>();
        for (String c : order) {
            Map<String, Double> mm = new LinkedHashMap<>();
            for (String m : METRICS) {
                List<Double> vals = new ArrayList<>();
                for (Map<String, String> r : rows) {
                    if (c.equals(r.get("label"))) {
                        vals.add(number(r.getOrDefault(m, "")));
                    }
                }
                mm.put(m, median(vals));
            }
            medians.put(c, mm);
        }
        System.out.println("\n## Медианы\n");
        System.out.print("| Условие | Прогонов | ");
        System.out.println(String.join(" | ", METRICS) + " |");
        System.out.print("|---|---|");
        System.out.println("---|" .repeat(METRICS.size()));
        for (String c : order) {
            long runs = rows.stream().filter(r -> c.equals(r.get("label"))).count();
            StringBuilder sb = new StringBuilder("| " + c + " | " + runs + " | ");
            List<String> cells = new ArrayList<>();
            for (String m : METRICS) {
                cells.add(fmt(medians.get(c).get(m)));
            }
            sb.append(String.join(" | ", cells)).append(" |");
            System.out.println(sb);
        }

        System.out.println("\n## Решение по правилу\n");
        System.out.println("Метрика `" + metric + "`, порог " + fmt(delta)
                + ": больший набор текста остается, только если его медиана выше хотя бы на порог.\n");
        for (int i = 0; i < order.size() - 1; i++) {
            String bigger = order.get(i);
            String smaller = order.get(i + 1);
            Double a = medians.get(bigger).get(metric);
            Double b = medians.get(smaller).get(metric);
            if (a == null || b == null) {
                System.out.println("- " + bigger + " против " + smaller + ": недостаточно данных");
                continue;
            }
            String verdict = (a - b >= delta)
                    ? "оставить " + bigger + ": медиана выше на " + fmt(a - b)
                    : bigger + " пользы не доказал (разница " + fmt(a - b) + " < " + fmt(delta)
                    + "): достаточно " + smaller + ", лишнее убрать или перевести в проверки";
            System.out.println("- " + bigger + " (" + fmt(a) + ") против " + smaller + " (" + fmt(b) + "): " + verdict);
        }
        List<String> few = new ArrayList<>();
        for (String c : order) {
            long runs = rows.stream().filter(r -> c.equals(r.get("label"))).count();
            if (runs < 3) {
                few.add(c);
            }
        }
        if (!few.isEmpty()) {
            System.out.println("\nВнимание: меньше 3 прогонов у " + String.join(", ", few) + " - вывод ненадежен.");
        }
        return 0;
    }

    static String emptyToDash(String v) {
        return v == null || v.isEmpty() ? "-" : v;
    }

    static Double number(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        if ("True".equals(value) || "False".equals(value)) {
            return "True".equals(value) ? 1.0 : 0.0;
        }
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static Double median(List<Double> values) {
        List<Double> clean = new ArrayList<>();
        for (Double v : values) {
            if (v != null) {
                clean.add(v);
            }
        }
        if (clean.isEmpty()) {
            return null;
        }
        clean.sort(Double::compareTo);
        int n = clean.size();
        if (n % 2 == 1) {
            return clean.get(n / 2);
        }
        return (clean.get(n / 2 - 1) + clean.get(n / 2)) / 2.0;
    }

    static String fmt(Double value) {
        if (value == null) {
            return "-";
        }
        if (value == Math.rint(value)) {
            return String.valueOf(value.intValue());
        }
        return String.format("%.2f", value);
    }

    static List<Map<String, String>> readCsv(Path csv) throws Exception {
        String text = Io.read(csv);
        String[] lines = text.split("\n");
        List<Map<String, String>> rows = new ArrayList<>();
        if (lines.length == 0) {
            return rows;
        }
        String[] header = splitCsv(lines[0]);
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].isBlank()) {
                continue;
            }
            String[] cells = splitCsv(lines[i]);
            Map<String, String> row = new LinkedHashMap<>();
            for (int c = 0; c < header.length; c++) {
                row.put(header[c], c < cells.length ? cells[c] : "");
            }
            rows.add(row);
        }
        return rows;
    }

    static String[] splitCsv(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQ = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (inQ) {
                if (ch == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        cur.append('"');
                        i++;
                    } else {
                        inQ = false;
                    }
                } else {
                    cur.append(ch);
                }
            } else if (ch == '"') {
                inQ = true;
            } else if (ch == ',') {
                out.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(ch);
            }
        }
        out.add(cur.toString());
        return out.toArray(String[]::new);
    }
}
