package diplom.bench;

/** Оценить сохранённые артефакты из bench/results/trials/manifest.json. */
public final class ScoreManifest {
    public static void main(String[] args) {
        try {
            System.exit(run());
        } catch (Exception e) {
            System.err.println("Ошибка: " + e.getMessage());
            System.exit(2);
        }
    }

    static int run() throws Exception {
        String booker = env("BENCH_BOOKER_PASSWORD");
        String platform = env("BENCH_PLATFORM_PASSWORD");
        if (booker.isEmpty() || platform.isEmpty()) {
            System.err.println(
                    "Задайте BENCH_BOOKER_PASSWORD и BENCH_PLATFORM_PASSWORD в окружении (не коммитить).");
            return 2;
        }
        System.out.println(TrialArtifacts.scoreAll(null, booker, platform));
        return 0;
    }

    static String env(String key) {
        String v = System.getenv(key);
        return v == null ? "" : v;
    }
}
