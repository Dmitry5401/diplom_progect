package diplom.tools;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public final class Io {
    private Io() {}

    public static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    public static void write(Path path, String text) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Files.writeString(path, text, StandardCharsets.UTF_8);
    }

    public static List<Path> walkFiles(Path root) throws IOException {
        List<Path> out = new ArrayList<>();
        if (!Files.exists(root)) {
            return out;
        }
        try (Stream<Path> stream = Files.walk(root)) {
            stream.filter(Files::isRegularFile).forEach(out::add);
        }
        out.sort(Path::compareTo);
        return out;
    }

    public static String rel(Path root, Path path) {
        Path absRoot = root.toAbsolutePath().normalize();
        Path abs = path.toAbsolutePath().normalize();
        if (abs.startsWith(absRoot)) {
            return absRoot.relativize(abs).toString().replace('\\', '/');
        }
        return abs.toString();
    }
}
