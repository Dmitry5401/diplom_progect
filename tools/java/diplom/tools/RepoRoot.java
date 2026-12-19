package diplom.tools;

import java.nio.file.Files;
import java.nio.file.Path;

/** Корень репозитория: каталог с {@code gradlew} и {@code AGENTS.md}. */
public final class RepoRoot {
    private RepoRoot() {}

    public static Path find() {
        Path start = Path.of("").toAbsolutePath().normalize();
        for (Path cur = start; cur != null; cur = cur.getParent()) {
            if (Files.isRegularFile(cur.resolve("gradlew")) && Files.isRegularFile(cur.resolve("AGENTS.md"))) {
                return cur;
            }
        }
        return start;
    }

    /** Репозиторий, из которого загружены скомпилированные tools (не cwd копии bench). */
    public static Path fromClass(Class<?> type) {
        try {
            var source = type.getProtectionDomain().getCodeSource();
            if (source != null && source.getLocation() != null) {
                Path loc = Path.of(source.getLocation().toURI()).toAbsolutePath().normalize();
                Path cur = Files.isRegularFile(loc) ? loc.getParent() : loc;
                for (; cur != null; cur = cur.getParent()) {
                    if (Files.isRegularFile(cur.resolve("tools/run.sh"))
                            && Files.isRegularFile(cur.resolve("gradlew"))) {
                        return cur;
                    }
                }
            }
        } catch (Exception ignored) {
            // fallback to cwd walk
        }
        return find();
    }
}
