
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public class Config {

    final int seed;
    final int jobs;
    final int producers;
    final int consumers;
    final int capacity;
    final int delayMs;

    private Config(Map<String, Integer> values) {
        seed = values.get("seed");
        jobs = values.get("jobs");
        producers = values.get("producers");
        consumers = values.get("consumers");
        capacity = values.get("capacity");
        delayMs = values.get("delay_ms");
    }

    public static Config load(String filename)
            throws IOException {

        Map<String, int[]> ranges = Map.of(
            "seed", new int[]{0, 9999},
            "jobs", new int[]{0, 10000},
            "producers", new int[]{1, 8},
            "consumers", new int[]{1, 8},
            "capacity", new int[]{1, 64},
            "delay_ms", new int[]{0, 10}
        );

        Map<String, Integer> values = new HashMap<>();

        for (String raw : Files.readAllLines(Path.of(filename))) {

            String line = raw.trim();

            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }

            String[] parts = line.split("=", -1);

            if (parts.length != 2) {
                throw new IllegalArgumentException(
                    "Invalid configuration line: " + line);
            }

            String key = parts[0].trim();
            String text = parts[1].trim();

            if (!ranges.containsKey(key)) {
                throw new IllegalArgumentException(
                    "Unknown key: " + key);
            }

            if (values.containsKey(key)) {
                throw new IllegalArgumentException(
                    "Duplicate key: " + key);
            }

            int value;

            try {
                value = Integer.parseInt(text);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(
                    "Invalid integer for " + key);
            }

            int[] range = ranges.get(key);

            if (value < range[0] || value > range[1]) {
                throw new IllegalArgumentException(
                    "Out-of-range value for " + key);
            }

            values.put(key, value);
        }

        for (String key : ranges.keySet()) {
            if (!values.containsKey(key)) {
                throw new IllegalArgumentException(
                    "Missing key: " + key);
            }
        }

        return new Config(values);
    }

    public static void main(String[] args) {
        try {
            if (args.length != 1) {
                throw new IllegalArgumentException(
                    "Usage: java Config <config-file>");
            }

            Config config = load(args[0]);

            System.out.println("Configuration accepted");
            System.out.println("seed=" + config.seed);
            System.out.println("jobs=" + config.jobs);
            System.out.println("producers=" + config.producers);
            System.out.println("consumers=" + config.consumers);
            System.out.println("capacity=" + config.capacity);
            System.out.println("delay_ms=" + config.delayMs);

        } catch (IOException | IllegalArgumentException e) {
            System.err.println("ERROR: " + e.getMessage());
            System.exit(1);
        }
    }
}
