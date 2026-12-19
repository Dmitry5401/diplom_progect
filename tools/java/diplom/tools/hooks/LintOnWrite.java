package diplom.tools.hooks;

import diplom.tools.Json;
import diplom.tools.Proc;
import diplom.tools.RepoRoot;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** После правки Java-теста в tests/ — прогон линтера для этого файла. */
public final class LintOnWrite {
    private static final Path ROOT = RepoRoot.find();
    private static final Set<String> LEGACY_TEST_FILES = Set.of(
            "AuthTests.java",
            "CreateBookingTests.java",
            "GetBookingTests.java",
            "UpdateBookingTests.java",
            "PatchBookingTests.java",
            "DeleteBookingTests.java",
            "RoomUiTests.java",
            "BookingFormTests.java",
            "TestBase.java",
            "TestData.java",
            "TestDataGenerationSteps.java"
    );

    public static void main(String[] args) {
        try {
            System.exit(run());
        } catch (Exception e) {
            System.err.println(e.getMessage());
            System.exit(2);
        }
    }

    static int run() throws Exception {
        Path file = filePathFromStdin();
        if (file == null || !file.getFileName().toString().endsWith(".java") || !Files.exists(file)) {
            return 0;
        }
        Path root = canonical(ROOT);
        Path abs = canonical(file);
        if (!abs.startsWith(root)) {
            return 0;
        }
        Path rel = root.relativize(abs);
        boolean inTests = false;
        boolean bad = false;
        for (Path part : rel) {
            if ("tests".equals(part.toString())) {
                inTests = true;
            }
            if ("_bad_examples".equals(part.toString())) {
                bad = true;
            }
        }
        if (!inTests || bad) {
            return 0;
        }
        String name = rel.getFileName().toString();
        if (!(name.endsWith("Tests.java") || name.endsWith("Test.java"))) {
            return 0;
        }
        if (LEGACY_TEST_FILES.contains(name)) {
            return 0;
        }
        Path runner = ROOT.resolve("tools/run.sh");
        Proc result = Proc.run(ROOT, List.of("sh", runner.toString(), "lint", abs.toString()));
        if (result.code == 0) {
            return 0;
        }
        System.err.println(
                "Линтер тестов: нарушения в " + rel.toString().replace('\\', '/')
                        + " (src/test/java/tests/AGENTS.md, J001–J014):\n"
                        + result.stdout + result.stderr
        );
        return 2;
    }

    static Path filePathFromStdin() {
        String raw;
        try {
            raw = new String(System.in.readAllBytes());
        } catch (Exception e) {
            return null;
        }
        if (raw.isBlank()) {
            return null;
        }
        Map<String, Object> data;
        try {
            data = Json.parseObject(raw);
        } catch (RuntimeException e) {
            return null;
        }
        String path = firstNonEmpty(
                Json.str(data, "file_path"),
                Json.str(data, "path"),
                Json.str(Json.obj(data.get("tool_input")), "file_path"),
                Json.str(Json.obj(data.get("tool_input")), "path")
        );
        if (path.isEmpty()) {
            return null;
        }
        Path file = Path.of(path);
        return file.isAbsolute() ? file : ROOT.resolve(file);
    }

    private static Path canonical(Path path) {
        try {
            return path.toRealPath();
        } catch (IOException e) {
            return path.toAbsolutePath().normalize();
        }
    }

    private static String firstNonEmpty(String... values) {
        for (String v : values) {
            if (v != null && !v.isEmpty()) {
                return v;
            }
        }
        return "";
    }
}
