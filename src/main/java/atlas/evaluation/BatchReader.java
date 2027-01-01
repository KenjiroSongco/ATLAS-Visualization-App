package atlas.evaluation;

import atlas.evaluation.EvaluationBatch.Controller;
import atlas.evaluation.EvaluationBatch.Scenario;
import atlas.road.Approach;
import atlas.simulation.ArmDemand;
import atlas.simulation.ControlPolicy;
import atlas.simulation.ControlPolicy.Method;
import atlas.simulation.Surge;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Reads a batch from strict JSON. Settings that are unknown, missing, given twice or of the wrong type are
 * errors, as otherwise an experiment could differ from what its file seems to say.
 */
final class BatchReader {
    static final int MAX_BYTES = 1 << 20;
    private static final int MAX_ENTRIES = EvaluationBatch.MAX_RUNS;
    /** Always fits an int. */
    private static final Pattern WHOLE_NUMBER = Pattern.compile("0|-?[1-9][0-9]{0,8}");

    private interface Value<T> {
        T read() throws IOException, BatchException;
    }

    /** One setting of an object. */
    private static final class Field<T> {
        final String name;
        final Value<T> reader;
        final boolean required;
        boolean seen;
        T value;

        Field(String name, Value<T> reader, boolean required, T absent) {
            this.name = name;
            this.reader = reader;
            this.required = required;
            value = absent;
        }

        void read() throws IOException, BatchException {
            seen = true;
            value = reader.read();
        }
    }

    private static <T> Field<T> required(String name, Value<T> reader) {
        return new Field<>(name, reader, true, null);
    }

    private static <T> Field<T> optional(String name, Value<T> reader, T absent) {
        return new Field<>(name, reader, false, absent);
    }

    private final JsonReader reader;

    private BatchReader(String json) {
        reader = new JsonReader(new StringReader(json));
        reader.setStrictness(Strictness.STRICT);
    }

    /** The contents of a batch file, which may still be wrong. */
    static byte[] load(Path file) throws IOException, BatchException {
        if (!Files.isRegularFile(file)) throw new BatchException("There is no batch file " + file);
        try (var in = Files.newInputStream(file)) {
            byte[] bytes = in.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES)
                throw new BatchException(file + " is larger than " + MAX_BYTES + " bytes");
            return bytes;
        }
    }

    static EvaluationBatch parse(byte[] bytes) throws BatchException {
        String json;
        try {
            // Unlike new String, this does not replace what is malformed.
            json = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new BatchException("The batch file is not valid UTF-8");
        }
        try {
            BatchReader batch = new BatchReader(json);
            EvaluationBatch result = batch.batch();
            if (batch.reader.peek() != JsonToken.END_DOCUMENT)
                throw new BatchException("There is more after the end of the batch");
            return result;
        } catch (IOException malformed) {
            // The reader names the place. Further lines only link to its manual.
            throw new BatchException("The batch file is not valid JSON: "
                    + String.valueOf(malformed.getMessage()).lines().findFirst().orElse("no details"));
        }
    }

    private static BatchException error(String path, String message) {
        return new BatchException(path + ": " + message);
    }

    /** Makes something from values that have been read, and says where they are if they cannot be used. */
    private static <T> T make(String path, Supplier<T> maker) throws BatchException {
        try {
            return maker.get();
        } catch (IllegalArgumentException unusable) {
            throw error(path, unusable.getMessage());
        }
    }

    private void expect(JsonToken token, String what) throws IOException, BatchException {
        if (reader.peek() != token) throw error(reader.getPath(), "must be " + what);
    }

    private void object(Field<?>... fields) throws IOException, BatchException {
        expect(JsonToken.BEGIN_OBJECT, "an object");
        String path = reader.getPath();
        reader.beginObject();
        while (reader.hasNext()) {
            String name = reader.nextName();
            Field<?> field = Arrays.stream(fields).filter(known -> known.name.equals(name)).findFirst()
                    .orElseThrow(() -> error(path, "unknown setting \"" + name + "\""));
            if (field.seen) throw error(path, "\"" + name + "\" is given twice");
            field.read();
        }
        reader.endObject();
        for (Field<?> field : fields)
            if (field.required && !field.seen) throw error(path, "\"" + field.name + "\" is missing");
    }

    private <T> List<T> list(Value<T> entry) throws IOException, BatchException {
        expect(JsonToken.BEGIN_ARRAY, "a list");
        String path = reader.getPath();
        reader.beginArray();
        List<T> entries = new ArrayList<>();
        while (reader.hasNext()) {
            if (entries.size() == MAX_ENTRIES) throw error(path, "has more than " + MAX_ENTRIES + " entries");
            entries.add(entry.read());
        }
        reader.endArray();
        return entries;
    }

    private String text() throws IOException, BatchException {
        expect(JsonToken.STRING, "a text in quotes");
        return reader.nextString();
    }

    private int wholeNumber() throws IOException, BatchException {
        String path = reader.getPath();
        expect(JsonToken.NUMBER, "a whole number");
        String text = reader.nextString();
        if (!WHOLE_NUMBER.matcher(text).matches())
            throw error(path, "must be a whole number of at most 9 digits");
        return Integer.parseInt(text);
    }

    private double number() throws IOException, BatchException {
        expect(JsonToken.NUMBER, "a number");
        return Double.parseDouble(reader.nextString());
    }

    /** For settings that have only one possible value in this version, but should be seen in the file. */
    private Value<String> only(Enum<?> value) {
        return () -> {
            String path = reader.getPath();
            String text = text();
            if (!text.equals(value.name()))
                throw error(path, "must be \"" + value.name() + "\", the only choice in this version");
            return text;
        };
    }

    private int version() throws IOException, BatchException {
        String path = reader.getPath();
        int version = wholeNumber();
        if (version != EvaluationBatch.FORMAT_VERSION)
            throw error(path, "version " + version + " is not supported. Use " + EvaluationBatch.FORMAT_VERSION);
        return version;
    }

    private EvaluationBatch batch() throws IOException, BatchException {
        Field<Integer> version = required("formatVersion", this::version);
        Field<String> road = required("road", only(EvaluationBatch.ROAD));
        Field<String> phases = required("phases", only(EvaluationBatch.PHASES));
        Field<String> vehicles = required("vehicles", only(EvaluationBatch.VEHICLES));
        Field<Integer> observation = required("observationSeconds", this::wholeNumber);
        Field<Integer> deadline = required("deadlineSeconds", this::wholeNumber);
        Field<List<Integer>> seeds = required("seeds", () -> list(this::wholeNumber));
        Field<List<Scenario>> scenarios = required("scenarios", () -> list(this::scenario));
        Field<List<Controller>> controllers = required("controllers", () -> list(this::controller));
        object(version, road, phases, vehicles, observation, deadline, seeds, scenarios, controllers);
        return make("$", () -> new EvaluationBatch(observation.value, deadline.value, seeds.value, scenarios.value,
                controllers.value));
    }

    private Scenario scenario() throws IOException, BatchException {
        String path = reader.getPath();
        Field<String> name = required("name", this::text);
        Field<Map<Approach, ArmDemand>> arms = required("arms", this::arms);
        Field<Surge> surge = optional("surge", this::surge, EvaluationBatch.NO_SURGE);
        object(name, arms, surge);
        return make(path, () -> new Scenario(name.value, arms.value, surge.value));
    }

    private Map<Approach, ArmDemand> arms() throws IOException, BatchException {
        Field<ArmDemand> north = required("north", this::arm);
        Field<ArmDemand> east = required("east", this::arm);
        Field<ArmDemand> south = required("south", this::arm);
        Field<ArmDemand> west = required("west", this::arm);
        object(north, east, south, west);
        Map<Approach, ArmDemand> arms = new EnumMap<>(Approach.class);
        arms.put(Approach.NORTH, north.value);
        arms.put(Approach.EAST, east.value);
        arms.put(Approach.SOUTH, south.value);
        arms.put(Approach.WEST, west.value);
        return arms;
    }

    private ArmDemand arm() throws IOException, BatchException {
        String path = reader.getPath();
        Field<Integer> queue = required("queue", this::wholeNumber);
        Field<Integer> start = required("startVehiclesPerHour", this::wholeNumber);
        Field<Integer> end = required("endVehiclesPerHour", this::wholeNumber);
        object(queue, start, end);
        return make(path, () -> new ArmDemand(queue.value, start.value, end.value, Map.of()));
    }

    private Surge surge() throws IOException, BatchException {
        String path = reader.getPath();
        Field<Integer> from = required("fromSeconds", this::wholeNumber);
        Field<Integer> to = required("toSeconds", this::wholeNumber);
        Field<Integer> extra = required("extraPercent", this::wholeNumber);
        object(from, to, extra);
        return make(path, () -> new Surge(from.value, to.value, extra.value));
    }

    private Controller controller() throws IOException, BatchException {
        String path = reader.getPath();
        Field<String> id = required("id", this::text);
        Field<Method> method = required("method", this::method);
        Field<OptionalDouble> alpha = optional("alpha", () -> OptionalDouble.of(number()), OptionalDouble.empty());
        Field<Integer> loss = optional("speedLossPercent", this::wholeNumber, 0);
        object(id, method, alpha, loss);
        return make(path, () -> new Controller(id.value, new ControlPolicy(method.value, alpha.value, loss.value)));
    }

    private Method method() throws IOException, BatchException {
        String path = reader.getPath();
        String text = text();
        for (Method method : Method.values()) if (method.name().equals(text)) return method;
        throw error(path, "unknown method \"" + text + "\". Use one of " + Arrays.toString(Method.values()));
    }
}
