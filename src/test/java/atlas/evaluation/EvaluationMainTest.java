package atlas.evaluation;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The whole way from a batch file to the exported files, with small batches. */
class EvaluationMainTest {
    private static final List<String> FILES = List.of(BatchExport.APPROACHES, BatchExport.BATCH, BatchExport.CYCLES,
            BatchExport.INPUTS, BatchExport.POOLED, BatchExport.RUNS, BatchExport.TRIPS);

    @TempDir Path folder;
    private final ByteArrayOutputStream errors = new ByteArrayOutputStream();

    private int run(String... args) {
        return EvaluationMain.run(args, new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8),
                new PrintStream(errors, true, StandardCharsets.UTF_8));
    }

    private Path evaluate(String json, String name) throws IOException {
        Path batch = Files.writeString(folder.resolve(name + ".json"), json);
        Path results = folder.resolve(name);
        assertEquals(EvaluationMain.DONE, run(batch.toString(), results.toString()), errors.toString());
        return results;
    }

    private static List<String> names(Path folder) throws IOException {
        try (var files = Files.list(folder)) {
            return files.map(file -> file.getFileName().toString()).sorted().toList();
        }
    }

    /** Only for files without quoted values. */
    private static List<Map<String, String>> rows(Path file) throws IOException {
        List<String> lines = Files.readAllLines(file);
        String[] header = lines.getFirst().split(",", -1);
        List<Map<String, String>> rows = new ArrayList<>();
        for (String line : lines.subList(1, lines.size())) {
            String[] values = line.split(",", -1);
            assertEquals(header.length, values.length, line);
            Map<String, String> row = new LinkedHashMap<>();
            for (int i = 0; i < header.length; i++) row.put(header[i], values[i]);
            rows.add(row);
        }
        return rows;
    }

    private static double number(Map<String, String> row, String column) {
        return Double.parseDouble(row.get(column));
    }

    @Test void theExportsAgreeWithEachOther() throws IOException {
        Path results = evaluate(BatchReaderTest.SMALL, "small");
        assertEquals(FILES, names(results));
        assertEquals(BatchReaderTest.SMALL, Files.readString(results.resolve(BatchExport.BATCH)));

        List<Map<String, String>> inputs = rows(results.resolve(BatchExport.INPUTS));
        List<Map<String, String>> trips = rows(results.resolve(BatchExport.TRIPS));
        List<Map<String, String>> runs = rows(results.resolve(BatchExport.RUNS));
        List<Map<String, String>> approaches = rows(results.resolve(BatchExport.APPROACHES));
        assertEquals(List.of("fixed", "historical", "d03"), runs.stream().map(row -> row.get("controller")).toList());
        assertEquals(List.of("north", "east", "south", "west"),
                approaches.stream().limit(4).map(row -> row.get("approach")).toList());
        assertEquals(12, approaches.size());
        double fixedMean = number(runs.getFirst(), "mean_wait_seconds");
        for (Map<String, String> run : runs) {
            String controller = run.get("controller");
            List<Map<String, String>> own = trips.stream()
                    .filter(row -> row.get("controller").equals(controller)).toList();
            for (String column : List.of("vehicle_id", "approach", "arrival_seconds"))
                assertEquals(inputs.stream().map(row -> row.get(column)).toList(),
                        own.stream().map(row -> row.get(column)).toList());
            assertEquals("true", run.get("run_complete"));
            assertEquals(own.size(), number(run, "generated"));
            double sum = own.stream().mapToDouble(row ->
                    number(row, "external_wait_seconds") + number(row, "slow_seconds")).sum();
            assertEquals(sum / own.size(), number(run, "mean_wait_seconds"), 1e-9);
            if (controller.equals("fixed")) {
                assertEquals("", run.get("reduction_percent"));
                assertEquals("baseline", run.get("reduction_status"));
                assertEquals("0", run.get("fallback_cycles"));
            } else {
                assertEquals("computed", run.get("reduction_status"));
                assertEquals(100 * (fixedMean - number(run, "mean_wait_seconds")) / fixedMean,
                        number(run, "reduction_percent"), 1e-9);
                assertTrue(number(run, "fallback_cycles") >= 1, "the first cycle");
            }
            assertEquals(own.size(), approaches.stream().filter(row -> row.get("controller").equals(controller))
                    .mapToDouble(row -> number(row, "generated")).sum());
        }
        List<Map<String, String>> pooled = rows(results.resolve(BatchExport.POOLED));
        assertEquals(List.of("quiet", "quiet", "quiet", "all", "all", "all"),
                pooled.stream().map(row -> row.get("scenario")).toList());
        assertEquals(runs.getLast().get("mean_wait_seconds"), pooled.getLast().get("mean_wait_seconds"));

        List<String> cycles = Files.readAllLines(results.resolve(BatchExport.CYCLES));
        // A slow vehicle may hold a clearance, so the length of the cycle and the hold are left open.
        assertTrue(cycles.get(1).matches("quiet,54,fixed,1,0,[0-9.]+,true,1,north,25,,[0-9.]+,false,"),
                cycles.get(1));
        assertTrue(cycles.stream().anyMatch(line -> line.endsWith(",true,no previous complete cycle")));
    }

    @Test void e02ADeadlineWithABacklogGivesCountsForBothButNoPercentage() throws IOException {
        String json = BatchReaderTest.SMALL.replace("\"deadlineSeconds\": 600", "\"deadlineSeconds\": 130")
                .replace("\"queue\": 2", "\"queue\": 60")
                .replace("\"startVehiclesPerHour\": 300", "\"startVehiclesPerHour\": 1200");
        Path results = evaluate(json, "backlog");
        List<Map<String, String>> runs = rows(results.resolve(BatchExport.RUNS));
        assertEquals(3, runs.size());
        for (Map<String, String> run : runs) {
            assertEquals("false", run.get("run_complete"));
            assertTrue(number(run, "outside") > 0);
            assertTrue(number(run, "on_road") > 0);
            assertEquals(number(run, "generated"),
                    number(run, "completed") + number(run, "outside") + number(run, "on_road"));
            for (String column : List.of("mean_wait_seconds", "max_wait_seconds", "reduction_percent"))
                assertEquals("", run.get(column));
            assertEquals(run.get("controller").equals("fixed") ? "baseline" : "incomplete",
                    run.get("reduction_status"));
        }
        assertEquals("incomplete", rows(results.resolve(BatchExport.POOLED)).getLast().get("reduction_status"));
        assertEquals(List.of("completed", "on_road", "outside"), rows(results.resolve(BatchExport.TRIPS)).stream()
                .map(row -> row.get("status")).distinct().sorted().toList());
    }

    @Test void theSameBatchGivesTheSameFilesInEveryLocale() throws IOException {
        Path first = evaluate(BatchReaderTest.SMALL, "first");
        Locale usual = Locale.getDefault();
        try {
            // Writes decimals with a comma, and the small letter of I without a dot.
            for (String language : List.of("de-DE", "tr-TR", "ar-EG")) {
                Locale.setDefault(Locale.forLanguageTag(language));
                Path second = evaluate(BatchReaderTest.SMALL, language);
                for (String file : FILES)
                    assertEquals(-1, Files.mismatch(first.resolve(file), second.resolve(file)), language + " " + file);
            }
        } finally {
            Locale.setDefault(usual);
        }
    }

    @Test void nothingIsOverwritten() throws IOException {
        Path batch = Files.writeString(folder.resolve("batch.json"), BatchReaderTest.SMALL);
        Path used = Files.createDirectory(folder.resolve("used"));
        Path own = Files.writeString(used.resolve("own.txt"), "mine");
        assertEquals(EvaluationMain.WRONG_INPUT, run(batch.toString(), used.toString()));
        assertTrue(errors.toString(StandardCharsets.UTF_8).contains("is not empty"));
        assertEquals(List.of("own.txt"), names(used));
        assertEquals("mine", Files.readString(own));
        assertEquals(EvaluationMain.WRONG_INPUT, run(batch.toString(), own.toString()));
        assertEquals("mine", Files.readString(own));
    }

    @Test void wrongInputLeavesNoFolderBehind() throws IOException {
        Path batch = Files.writeString(folder.resolve("batch.json"), BatchReaderTest.SMALL.replace("[54]", "[]"));
        Path results = folder.resolve("results");
        assertEquals(EvaluationMain.WRONG_INPUT, run(batch.toString(), results.toString()));
        assertTrue(errors.toString(StandardCharsets.UTF_8).contains("at least one seed"));
        assertEquals(EvaluationMain.WRONG_INPUT, run("none.json", results.toString()));
        assertEquals(EvaluationMain.WRONG_INPUT, run(batch.toString()));
        assertTrue(errors.toString(StandardCharsets.UTF_8).contains("Usage"));
        assertFalse(Files.exists(results));
    }

    @Test void anUnfinishedExportSaysSo() throws Exception {
        Path results = folder.resolve("results");
        new BatchExport(results, new byte[0]).close();
        assertTrue(Files.exists(results.resolve(BatchExport.UNFINISHED)));
    }

    @Test void valuesAreQuotedWhereNeeded() throws IOException {
        assertEquals("\"a, \"\"b\"\"\"", CsvFile.text("a, \"b\""));
        assertEquals("", CsvFile.text(null));
        assertEquals("0.00001", CsvFile.text(0.00001));
        assertEquals("1200", CsvFile.text(1200.0));
        assertEquals("0", CsvFile.text(-0.0));
        Path written = folder.resolve("x.csv");
        try (CsvFile file = new CsvFile(written, List.of("a", "b"))) {
            assertThrows(IllegalArgumentException.class, () -> file.row(1));
            file.row(1, List.of("two\nlines"));
        }
        assertEquals("a,b\n1,\"two\nlines\"\n", Files.readString(written));
    }
}
