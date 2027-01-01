package atlas.evaluation;

import static org.junit.jupiter.api.Assertions.*;

import atlas.evaluation.EvaluationBatch.Controller;
import atlas.evaluation.EvaluationBatch.Scenario;
import atlas.road.Approach;
import atlas.simulation.ArmDemand;
import atlas.simulation.ControlPolicy;
import atlas.simulation.Surge;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** What a batch file may contain. */
class BatchReaderTest {
    private static final String ARM = "{\"queue\": 2, \"startVehiclesPerHour\": 300, \"endVehiclesPerHour\": 400}";
    /** Small enough to be run in tests. */
    static final String SMALL = """
            {"formatVersion": 1, "road": "STANDARD_URBAN", "phases": "SEQUENTIAL", "vehicles": "CITY_STREETS",
             "observationSeconds": 130, "deadlineSeconds": 600, "seeds": [54],
             "scenarios": [{"name": "quiet", "arms": {"north": ARM, "east": ARM, "south": ARM, "west": ARM}}],
             "controllers": [{"id": "fixed", "method": "FIXED"},
              {"id": "historical", "method": "HISTORICAL"},
              {"id": "d03", "method": "D03", "alpha": 0.5, "speedLossPercent": 20}]}
            """.replace("ARM", ARM);

    private static EvaluationBatch parse(String json) throws BatchException {
        return BatchReader.parse(json.getBytes(StandardCharsets.UTF_8));
    }

    private static String refusal(String json) {
        return assertThrows(BatchException.class, () -> parse(json)).getMessage();
    }

    private static Map<Approach, ArmDemand> arms(ArmDemand northSouth, ArmDemand eastWest) {
        return Map.of(Approach.NORTH, northSouth, Approach.SOUTH, northSouth, Approach.EAST, eastWest,
                Approach.WEST, eastWest);
    }

    @Test void theShippedBatchIsTheAgreedExperiment() throws Exception {
        EvaluationBatch batch;
        try (var in = EvaluationMain.class.getResourceAsStream("/atlas/evaluation/m6-batch.json")) {
            batch = BatchReader.parse(in.readAllBytes());
        }
        assertEquals(135, batch.runs());
        assertEquals(900, batch.observationSeconds());
        assertEquals(1800, batch.deadlineSeconds());
        assertEquals(List.of(54, 55, 56, 57, 58), batch.seeds());
        ArmDemand even = new ArmDemand(6, 360, 360, Map.of());
        Surge none = new Surge(0, 1, 0);
        assertEquals(List.of(new Scenario("balanced", arms(even, even), none),
                new Scenario("directional", arms(new ArmDemand(10, 600, 600, Map.of()),
                        new ArmDemand(3, 180, 180, Map.of())), none),
                new Scenario("surge", arms(even, even), new Surge(40, 100, 200))), batch.scenarios());
        assertEquals(List.of(ControlPolicy.fixed(), ControlPolicy.historical(0), ControlPolicy.d03(0, 0),
                ControlPolicy.d03(0.25, 0), ControlPolicy.d03(0.5, 0), ControlPolicy.d03(0.75, 0),
                ControlPolicy.d03(1, 0), ControlPolicy.d03(0.5, 20), ControlPolicy.d03(0.5, 100)),
                batch.controllers().stream().map(Controller::policy).toList());
        assertEquals(List.of("North", "East", "South", "West"), EvaluationBatch.roadScenario(
                batch.scenarios().getFirst(), 54).phases().stream().map(phase -> phase.label()).toList());
    }

    @Test void aSmallBatchOfOnesOwn() throws BatchException {
        EvaluationBatch batch = parse(SMALL);
        assertEquals(3, batch.runs());
        assertEquals(new ArmDemand(2, 300, 400, Map.of()),
                batch.scenarios().getFirst().arms().get(Approach.WEST));
        assertEquals(EvaluationBatch.NO_SURGE, batch.scenarios().getFirst().surge());
    }

    /** Each replaces the first place where something occurs, and expects a part of the message. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "\"formatVersion\": 1| \"formatVersion\": 2| version 2 is not supported",
            "\"formatVersion\": 1,| ``| \"formatVersion\" is missing",
            "\"seeds\"| \"seed\"| unknown setting \"seed\"",
            "\"seeds\": [54]| \"seeds\": [54], \"seeds\": [55]| \"seeds\" is given twice",
            "[54]| [54, 54]| more than one seed 54",
            "[54]| []| at least one seed",
            "[54]| 54| $.seeds: must be a list",
            "[54]| [-1]| The seed must be 0 to 999999: -1",
            "[54]| [1000000]| The seed must be 0 to 999999",
            "[54]| [54.0]| $.seeds[0]: must be a whole number",
            "[54]| [5e1]| must be a whole number",
            "[54]| [99999999999]| must be a whole number",
            "[54]| [\"54\"]| must be a whole number",
            "[54]| [null]| must be a whole number",
            "[54]| [54,]| not valid JSON",
            "[54]| [054]| not valid JSON",
            "\"observationSeconds\": 130| \"observationSeconds\": 0| observationSeconds must be 1 to 3600",
            "\"deadlineSeconds\": 600| \"deadlineSeconds\": 129| deadlineSeconds must be from",
            "\"deadlineSeconds\": 600| \"deadlineSeconds\": 7201| deadlineSeconds must be from",
            "STANDARD_URBAN| RESIDENTIAL| $.road: must be \"STANDARD_URBAN\"",
            "SEQUENTIAL| OPPOSING| $.phases: must be",
            "\"quiet\"| \"=cmd\"| is not a possible name",
            "\"quiet\"| \"../up\"| is not a possible name",
            "\"quiet\"| \"all\"| used for the pooled results",
            "\"quiet\"| 7| $.scenarios[0].name: must be a text",
            "\"north\"| \"North\"| $.scenarios[0].arms: unknown setting \"North\"",
            "\"queue\": 2| \"queue\": 61| $.scenarios[0].arms.north: Waiting vehicles must be 0 to 60",
            "\"startVehiclesPerHour\": 300| \"startVehiclesPerHour\": 3601| Arrivals per hour must be 0 to 3600",
            "\"name\": \"quiet\"| \"name\": \"quiet\", \"surge\": {\"fromSeconds\": 9, \"toSeconds\": 9, \"extraPercent\": 5}| It must end later",
            "\"method\": \"FIXED\"| \"method\": \"HISTORICAL\"| first controller must be FIXED",
            "\"method\": \"FIXED\"| \"method\": \"fixed\"| unknown method \"fixed\"",
            "\"method\": \"FIXED\"| \"method\": \"FIXED\", \"alpha\": 0| Only D03 has an alpha",
            "\"id\": \"historical\"| \"id\": \"fixed\"| more than one controller fixed",
            "\"alpha\": 0.5, | ``| D03 needs an alpha",
            "\"alpha\": 0.5| \"alpha\": 1.5| alpha must be from 0 to 1",
            "\"alpha\": 0.5| \"alpha\": 1e999| alpha must be from 0 to 1",
            "\"alpha\": 0.5| \"alpha\": NaN| not valid JSON",
            "\"speedLossPercent\": 20| \"speedLossPercent\": 101| must be 0 to 100 percent"
    })
    void wrongSettingsAreRefusedWithAReason(String part, String replacement, String reason) {
        int at = SMALL.indexOf(part);
        assertTrue(at >= 0, part);
        String changed = SMALL.substring(0, at) + replacement + SMALL.substring(at + part.length());
        String message = refusal(changed);
        assertTrue(message.contains(reason), message);
    }

    @Test void malformedFilesAreRefused() {
        assertTrue(refusal("").contains("not valid JSON"));
        assertTrue(refusal("[]").contains("$: must be an object"));
        assertTrue(refusal(SMALL.substring(0, SMALL.length() / 2)).contains("not valid JSON"));
        assertThrows(BatchException.class, () -> parse(SMALL + "{}"));
        assertThrows(BatchException.class, () -> parse("// a comment\n" + SMALL));
        byte[] latin = SMALL.replace("quiet", "qui\u00e9t").getBytes(StandardCharsets.ISO_8859_1);
        assertTrue(assertThrows(BatchException.class, () -> BatchReader.parse(latin)).getMessage()
                .contains("UTF-8"));
    }

    @Test void messagesCannotControlTheTerminal() {
        String message = refusal(SMALL.replaceFirst("\"seeds\"", "\"\\\\u001b[31m\\\\nseeds\""));
        assertTrue(message.contains("unknown setting"), message);
        assertTrue(message.chars().noneMatch(Character::isISOControl), message);
    }

    @Test void tooManyRunsAreRefused() {
        StringBuilder seeds = new StringBuilder("[0");
        for (int i = 1; i <= 200; i++) seeds.append(", ").append(i);
        assertTrue(refusal(SMALL.replace("[54]", seeds.append("]"))).contains("603 runs"));
    }

    @Test void filesMustExistAndBeSmall(@TempDir Path folder) throws IOException {
        assertThrows(BatchException.class, () -> BatchReader.load(folder));
        assertThrows(BatchException.class, () -> BatchReader.load(folder.resolve("none.json")));
        Path large = Files.write(folder.resolve("large.json"), new byte[BatchReader.MAX_BYTES + 1]);
        assertTrue(assertThrows(BatchException.class, () -> BatchReader.load(large)).getMessage()
                .contains("larger than"));
    }
}
