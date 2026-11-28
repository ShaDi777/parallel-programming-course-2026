package lab3.stage1;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lab3.stage1.routes.FlightIndex;
import lab3.stage1.routes.Route;
import lab3.stage1.routes.RouteSearch;
import lab3.stage1.routes.SearchResult;
import lab3.stage1.search.Ceiling;
import lab3.stage1.search.ForkJoinSearch;
import lab3.stage1.search.PoolSearch;
import lab3.stage1.search.Search;
import lab3.stage1.search.SequentialSearch;

public final class Stage1Main {
    private static final Path DATA = Path.of("../data");
    private static final int WARMUPS = 2;
    private static final int RUNS = 5;

    private static final String USAGE = """
        --impl seq|pool|forkjoin|ceiling
        --threads N
        --task-size N
        --queries all|1,2,6
        --csv FILE
        --thread-time-csv FILE
        """;

    public static void main(String[] args) throws Exception {
        Options options = Options.parse(args);
        FlightIndex index = FlightIndex.load(DATA.resolve("schedule.bin"));
        for (Query query : Query.read(DATA.resolve("queries.txt"), options.queries())) {
            measure(index, query, options);
        }
    }

    private static void measure(FlightIndex index, Query query, Options options) throws Exception {
        RouteSearch search = new RouteSearch(index, query.from(), query.to(), query.day());
        for (int i = 0; i < WARMUPS; i++) {
            run(options, search, new ThreadTime());
        }

        double[] millis = new double[RUNS];
        SearchResult result = null;
        ThreadTime lastRun = null;
        for (int i = 0; i < millis.length; i++) {
            lastRun = new ThreadTime();
            long start = System.nanoTime();
            result = run(options, search, lastRun);
            millis[i] = (System.nanoTime() - start) / 1_000_000.0;
        }

        System.out.printf(
            "Q%d %s %s %d count=%d ms=%.0f%n",
            query.number(), query.from(), query.to(), query.day(), result.count(), median(millis)
        );
        for (Route route : result.top()) {
            System.out.println("  " + route);
        }

        String setup = "%s,%d,%d,Q%d".formatted(options.impl(), options.threads(), options.taskSize(), query.number());
        List<String> runs = new ArrayList<>();
        for (int i = 0; i < millis.length; i++) {
            runs.add(setup + "," + (i + 1) + "," + millis[i]);
        }
        append(options.csv(), "impl,threads,taskSize,query,run,ms", runs);

        List<String> threads = new ArrayList<>();
        for (Map.Entry<Thread, Long> thread : lastRun.busiestFirst()) {
            threads.add(
                setup + "," + thread.getKey().getName() + "," + thread.getValue() + "," + millis[millis.length - 1]);
        }
        append(options.threadTimeCsv(), "impl,threads,taskSize,query,thread,busyMs,queryMs", threads);
    }

    private static SearchResult run(Options options, RouteSearch search, ThreadTime threadTime) throws Exception {
        Search version = switch (options.impl()) {
            case "seq" -> new SequentialSearch(search);
            case "pool" -> new PoolSearch(search, options.threads(), options.taskSize(), threadTime);
            case "forkjoin" -> new ForkJoinSearch(search, options.threads(), options.taskSize(), threadTime);
            case "ceiling" -> new Ceiling(new SequentialSearch(search), options.threads());
            default -> throw new IllegalArgumentException("--impl must be seq, pool, forkjoin or ceiling\n" + USAGE);
        };
        return version.search();
    }

    private static double median(double[] values) {
        double[] sorted = values.clone();
        Arrays.sort(sorted);
        return sorted[sorted.length / 2];
    }

    private static void append(Path file, String header, List<String> rows) throws IOException {
        if (file == null || rows.isEmpty()) {
            return;
        }
        if (Files.notExists(file)) {
            Files.writeString(file, header + "\n", StandardCharsets.UTF_8);
        }
        Files.writeString(
            file, String.join("\n", rows) + "\n", StandardCharsets.UTF_8, StandardOpenOption.APPEND);
    }

    private record Query(int number, String from, String to, int day) {
        static List<Query> read(Path file, Set<Integer> wanted) throws IOException {
            List<Query> queries = new ArrayList<>();
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (!line.isBlank()) {
                    String[] words = line.trim().split("\\s+");
                    queries.add(new Query(queries.size() + 1, words[0], words[1], Integer.parseInt(words[2])));
                }
            }
            return queries.stream().filter(query -> wanted.isEmpty() || wanted.contains(query.number())).toList();
        }
    }

    private record Options(
        String impl,
        int threads,
        int taskSize,
        Set<Integer> queries,
        Path csv,
        Path threadTimeCsv
    ) {
        static Options parse(String[] args) {
            Map<String, String> values = new HashMap<>();
            for (int i = 0; i < args.length; i += 2) {
                if (i + 1 == args.length || !args[i].startsWith("--")) {
                    throw new IllegalArgumentException("options must be paired\n" + USAGE);
                }
                values.put(args[i].substring(2), args[i + 1]);
            }
            String impl = values.getOrDefault("impl", "seq");
            Set<Integer> queries = new LinkedHashSet<>();
            if (!values.getOrDefault("queries", "all").equals("all")) {
                for (String number : values.get("queries").split(",")) {
                    queries.add(Integer.parseInt(number));
                }
            }
            return new Options(
                impl,
                number(values, "threads", Runtime.getRuntime().availableProcessors()),
                number(values, "task-size", impl.equals("forkjoin") ? 1024 : 1),
                queries,
                values.containsKey("csv") ? Path.of(values.get("csv")) : null,
                values.containsKey("thread-time-csv") ? Path.of(values.get("thread-time-csv")) : null
            );
        }

        private static int number(Map<String, String> values, String name, int fallback) {
            return values.containsKey(name) ? Integer.parseInt(values.get(name)) : fallback;
        }
    }
}
