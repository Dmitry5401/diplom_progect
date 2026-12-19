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
}
