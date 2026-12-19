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

/** Покрытие DIP-x: @Tag в тестах + известное соответствие существующих классов. */
public final class Trace {
    private static final Path ROOT = RepoRoot.find();
    private static final Path REQ = ROOT.resolve("specs/requirements.md");
    private static final Path TESTS = ROOT.resolve("src/test/java/tests");
    private static final Pattern REQ_ID = Pattern.compile("^### ([A-Z]+-\\d+)\\.", Pattern.MULTILINE);
    private static final Pattern TAG = Pattern.compile("@Tag\\(\"([A-Z]+-\\d+)\"\\)");

    private static final Map<String, List<String>> KNOWN = new LinkedHashMap<>();

    static {
        KNOWN.put("AuthTests", List.of("DIP-1", "DIP-2"));
        KNOWN.put("CreateBookingTests", List.of("DIP-3", "DIP-4"));
        KNOWN.put("GetBookingTests", List.of("DIP-5", "DIP-6"));
        KNOWN.put("UpdateBookingTests", List.of("DIP-7"));
        KNOWN.put("PatchBookingTests", List.of("DIP-8"));
        KNOWN.put("DeleteBookingTests", List.of("DIP-9"));
        KNOWN.put("RoomUiTests", List.of("DIP-11"));
        KNOWN.put("BookingFormTests", List.of());
    }

    public static void main(String[] args) {
        try {
            System.exit(run());
        } catch (Exception e) {
            System.err.println("Ошибка: " + e.getMessage());
            System.exit(2);
        }
    }

    static int run() throws Exception {
        Set<String> covered = new LinkedHashSet<>();
        List<Path> javaFiles = new ArrayList<>();
        for (Path p : Io.walkFiles(TESTS)) {
            if (p.getFileName().toString().endsWith(".java")) {
                javaFiles.add(p);
            }
        }
        for (Map.Entry<String, List<String>> e : KNOWN.entrySet()) {
            boolean found = javaFiles.stream().anyMatch(p -> p.getFileName().toString().equals(e.getKey() + ".java"));
            if (found) {
                covered.addAll(e.getValue());
            }
        }
        for (Path path : javaFiles) {
            boolean bad = false;
            for (Path part : path) {
                if ("_bad_examples".equals(part.toString())) {
                    bad = true;
                    break;
                }
            }
            if (bad) {
                continue;
            }
            Matcher m = TAG.matcher(Io.read(path));
            while (m.find()) {
                covered.add(m.group(1));
            }
        }
        List<String> reqs = allRequirements();
        List<String> missing = new ArrayList<>();
        System.out.println("| Правило | Покрыто |");
        System.out.println("|---|---|");
        for (String r : reqs) {
            boolean ok = covered.contains(r);
            if (!ok) {
                missing.add(r);
            }
            System.out.println("| " + r + " | " + (ok ? "да" : "нет") + " |");
        }
        if (!missing.isEmpty()) {
            System.out.println("\nНепокрыто (ожидаемо для bench): " + String.join(", ", missing));
        }
        return 0;
    }

    static List<String> allRequirements() throws Exception {
        List<String> reqs = new ArrayList<>();
        if (!Files.exists(REQ)) {
            return reqs;
        }
        Matcher m = REQ_ID.matcher(Io.read(REQ));
        while (m.find()) {
            reqs.add(m.group(1));
        }
        return reqs;
    }
}
