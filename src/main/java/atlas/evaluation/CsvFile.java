package atlas.evaluation;

import java.io.Closeable;
import java.io.IOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.stream.Collectors;

/**
 * A new CSV file in UTF-8 with a header, commas, decimal points and line feeds, whatever the computer's
 * settings are. Numbers are written in full, so that reading them gives exactly the same values.
 */
final class CsvFile implements Closeable {
    private final Writer writer;
    private final int columns;

    /** @throws java.nio.file.FileAlreadyExistsException instead of overwriting anything */
    CsvFile(Path file, List<String> header) throws IOException {
        writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW,
                StandardOpenOption.WRITE);
        columns = header.size();
        row(header);
    }

    /** @param values one for each column, where a list stands for all of its entries */
    void row(Object... values) throws IOException {
        List<Object> row = new ArrayList<>();
        for (Object value : values) {
            if (value instanceof List<?> several) row.addAll(several);
            else row.add(value);
        }
        if (row.size() != columns)
            throw new IllegalArgumentException(row.size() + " values for " + columns + " columns: " + row);
        writer.write(row.stream().map(CsvFile::text).collect(Collectors.joining(",", "", "\n")));
    }

    /** Empty for a missing value. */
    static String text(Object value) {
        return switch (value) {
            case null -> "";
            case OptionalDouble number -> number.isPresent() ? text(number.getAsDouble()) : "";
            case Double number -> BigDecimal.valueOf(number).stripTrailingZeros().toPlainString();
            case Enum<?> constant -> constant.name().toLowerCase(Locale.ROOT);
            default -> quoted(value.toString());
        };
    }

    private static String quoted(String text) {
        return text.matches("[^,\"\\r\\n]*") ? text : '"' + text.replace("\"", "\"\"") + '"';
    }

    @Override public void close() throws IOException {
        writer.close();
    }
}
