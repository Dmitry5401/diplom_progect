package diplom.tools;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

public final class Proc {
    public final int code;
    public final String stdout;
    public final String stderr;

    public Proc(int code, String stdout, String stderr) {
        this.code = code;
        this.stdout = stdout;
        this.stderr = stderr;
    }

    public static Proc run(Path cwd, List<String> cmd) throws IOException, InterruptedException {
        return run(cwd, cmd, Map.of(), null);
    }

    public static Proc run(Path cwd, List<String> cmd, Map<String, String> extraEnv, Long timeoutMs)
            throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(cmd);
        if (cwd != null) {
            pb.directory(cwd.toFile());
        }
        if (extraEnv != null && !extraEnv.isEmpty()) {
            pb.environment().putAll(extraEnv);
        }
        Process p = pb.start();
        p.getOutputStream().close();
        StreamGobbler out = new StreamGobbler(p.getInputStream());
        StreamGobbler err = new StreamGobbler(p.getErrorStream());
        out.start();
        err.start();
        boolean finished;
        if (timeoutMs == null) {
            p.waitFor();
            finished = true;
        } else {
            finished = p.waitFor(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS);
        }
        if (!finished) {
            p.destroyForcibly();
            out.join();
            err.join();
            return new Proc(-1, out.text(), err.text());
        }
        out.join();
        err.join();
        return new Proc(p.exitValue(), out.text(), err.text());
    }

    private static final class StreamGobbler extends Thread {
        private final InputStream in;
        private final ByteArrayOutputStream buf = new ByteArrayOutputStream();

        StreamGobbler(InputStream in) {
            this.in = in;
        }

        @Override
        public void run() {
            try {
                in.transferTo(buf);
            } catch (IOException ignored) {
                // процесс мог закрыть поток
            }
        }

        String text() {
            return buf.toString(StandardCharsets.UTF_8);
        }
    }
}
