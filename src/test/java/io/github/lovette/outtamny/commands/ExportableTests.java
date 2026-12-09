package io.github.lovette.outtamny.commands;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.mnyobject.MnyPayee;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.MappingIterator;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.deser.std.StdDeserializer;
import tools.jackson.dataformat.csv.CsvMapper;
import tools.jackson.dataformat.csv.CsvReadFeature;
import tools.jackson.dataformat.csv.CsvSchema;

public interface ExportableTests {

    public static final ObjectMapper JSON_MAPPER = new ObjectMapper();
    public static final CsvMapper CSV_MAPPER = new CsvMapper();
    public static final CsvSchema CSV_HEADER_SCHEMA = CsvSchema.emptySchema().withHeader();

    static class AmountDeserializer extends StdDeserializer<BigDecimal> {
        AmountDeserializer() {
            super(BigDecimal.class);
        }

        @Override
        @Nullable
        public BigDecimal deserialize(JsonParser parser, DeserializationContext context) {
            // Parse spreadsheet values that have commas and currency symbols
            String value = parser.getValueAsString();
            return value == null || value.isBlank() ? null : parseAmount(value);
        }
    }

    // Strip currency symbols ($, €, £, etc.), commas, and spaces; keep digits, '.', '-', '+'
    public static final Pattern RE_NON_NUMERIC = Pattern.compile("[^\\d.+-]");

    /**
     * Parses a raw string representing a monetary amount into a BigDecimal.
     * Handles accounting-style negative numbers and strips currency symbols, commas, and spaces.
     * Asserts that the raw and parsed amounts are not null or empty strings.
     *
     * @param raw the raw string representing a monetary amount
     * @return the parsed BigDecimal value
     */
    public static BigDecimal parseAmount(@Nullable String raw) {
        assertThat(raw).isNotBlank();
        Objects.requireNonNull(raw);

        String cleaned = raw.trim();

        // Handle accounting-style negative numbers: "($1,250.00)" -> "-1250.00"
        boolean negate = cleaned.startsWith("(") && cleaned.endsWith(")");
        if (negate) {
            cleaned = cleaned.substring(1, cleaned.length() - 1);
        }

        cleaned = RE_NON_NUMERIC.matcher(cleaned).replaceAll("");

        assertThat(cleaned).isNotBlank();

        BigDecimal value = new BigDecimal(cleaned);
        return negate ? value.negate() : value;
    }

    /**
     * Sums the values of the specified field in a JSON array.
     *
     * @param jsonContent the JSON content as a string
     * @param fieldName the name of the field to sum
     * @return the total sum of the specified field
     * @throws JacksonException if an error occurs while parsing JSON
     */
    public static BigDecimal sumJsonField(String jsonContent, String fieldName) {
        JsonNode root = JSON_MAPPER.readTree(jsonContent);
        BigDecimal fieldTotal = BigDecimal.ZERO;

        int iRow = 0;
        for (JsonNode node : root) {
            fieldTotal = jsonNodeTotal(node, fieldName, iRow, fieldTotal);
            iRow++;
        }

        return fieldTotal;
    }

    /**
     * Sums the values of the specified field in a JSON array.
     *
     * @param jsonContent the JSON content as a string
     * @param fieldName the name of the field to sum
     * @return the total sum of the specified field
     * @throws JacksonException if an error occurs while parsing JSON
     */
    public static BigDecimal sumJsonlField(String jsonContent, String fieldName) {
        MappingIterator<JsonNode> root = JSON_MAPPER.readerFor(JsonNode.class).readValues(jsonContent);
        BigDecimal fieldTotal = BigDecimal.ZERO;

        int iRow = 0;
        while (root.hasNext()) {
            JsonNode node = root.next();
            fieldTotal = jsonNodeTotal(node, fieldName, iRow, fieldTotal);
            iRow++;
        }

        return fieldTotal;
    }

    private static BigDecimal jsonNodeTotal(JsonNode node, String fieldName, int iRow, BigDecimal fieldTotal) {
        JsonNode fieldValue = node.get(fieldName);
        JsonNode payeeValue = node.get(OutputFields.Trn.PAYEE);

        assertThat(fieldValue).isNotNull();

        if (iRow == 0
                && payeeValue != null
                && !payeeValue.isNull()
                && payeeValue.stringValue().startsWith(MnyPayee.PAYEE_OPENING_BALANCE)) {

            JsonNode balanceValue = node.get(OutputFields.Trn.BALANCE);
            if (balanceValue != null && !balanceValue.isNull()) {
                // Opening balance is in the "balance" column and is required to calculate running balance.
                BigDecimal val =
                        balanceValue.isNumber() ? balanceValue.decimalValue() : parseAmount(balanceValue.stringValue());
                fieldTotal = fieldTotal.add(val);
            }
        } else if (fieldValue != null && !fieldValue.isNull()) {
            BigDecimal val = fieldValue.isNumber() ? fieldValue.decimalValue() : parseAmount(fieldValue.stringValue());
            fieldTotal = fieldTotal.add(val);
        }

        return fieldTotal;
    }

    /**
     * Sums the values of the specified column in a CSV content.
     *
     * @param csvContent the CSV content as a string
     * @param columnName the name of the column to sum
     * @return the total sum of the specified column
     * @throws JacksonException if an error occurs while parsing JSON
     */
    public static BigDecimal sumCsvColumn(String csvContent, String columnName) {
        BigDecimal columnTotal = BigDecimal.ZERO;

        try (MappingIterator<Map<String, String>> it = CSV_MAPPER
                .readerFor(Map.class)
                .with(CSV_HEADER_SCHEMA)
                .with(CsvReadFeature.FAIL_ON_MISSING_HEADER_COLUMNS)
                .readValues(csvContent)) {

            // Parse header row by advancing the iterator once
            it.hasNext();

            CsvSchema parsedSchema = (CsvSchema) it.parserSchema();

            assertThat(parsedSchema)
                    .withFailMessage("CSV file is missing a header row")
                    .isNotNull();
            assertThat(parsedSchema.size())
                    .withFailMessage("CSV header row is empty")
                    .isGreaterThan(0);
            assertThat(parsedSchema.column(columnName))
                    .withFailMessage(() -> "CSV header is missing expected column '" + columnName + "'. Found headers: "
                            + parsedSchema.getColumnNames())
                    .isNotNull();

            int iRow = 0;
            while (it.hasNext()) {
                Map<String, String> row = it.next();
                String payeeValue = row.get(OutputFields.csv(OutputFields.Trn.PAYEE));
                String columnValue = row.get(columnName);

                assertThat(columnValue).isNotNull();

                if (iRow == 0 && payeeValue != null && payeeValue.startsWith(MnyPayee.PAYEE_OPENING_BALANCE)) {
                    // Opening balance is in the "balance" column and is required to calculate running balance.
                    String balance = row.get(OutputFields.csv(OutputFields.Trn.BALANCE));
                    if (balance != null && !balance.isEmpty()) {
                        columnTotal = columnTotal.add(parseAmount(balance));
                    }
                } else if (columnValue != null && !columnValue.isEmpty()) {
                    columnTotal = columnTotal.add(parseAmount(columnValue));
                }

                iRow++;
            }
        }

        return columnTotal;
    }

    /**
     * Sums the values of the specified field in a JSON file.
     *
     * @param jsonFile the path to the JSON file
     * @param fieldName the name of the field to sum
     * @return the total sum of the specified field
     * @throws IOException if an error occurs while reading the file
     * @throws JacksonException if an error occurs while parsing JSON
     */
    public static BigDecimal sumJsonField(Path jsonFile, String fieldName) throws IOException {
        return sumJsonField(CommandTestBase.readString(jsonFile), fieldName);
    }

    /**
     * Sums the values of the specified field in a JSONL file.
     *
     * @param jsonFile the path to the JSON file
     * @param fieldName the name of the field to sum
     * @return the total sum of the specified field
     * @throws IOException if an error occurs while reading the file
     * @throws JacksonException if an error occurs while parsing JSON
     */
    public static BigDecimal sumJsonlField(Path jsonFile, String fieldName) throws IOException {
        return sumJsonlField(CommandTestBase.readString(jsonFile), fieldName);
    }

    /**
     * Sums the values of the specified column in a CSV file.
     *
     * @param csvFile the path to the CSV file
     * @param columnName the name of the column to sum
     * @return the total sum of the specified column
     * @throws IOException if an error occurs while reading the file
     * @throws JacksonException if an error occurs while parsing CSV
     */
    public static BigDecimal sumCsvColumn(Path csvFile, String columnName) throws IOException {
        return sumCsvColumn(CommandTestBase.readString(csvFile), columnName);
    }

    /**
     * Reads all rows from a CSV string into a list of maps, where each map represents a row with column names as keys.
     *
     * @param csvString the CSV string
     * @return an unmodifiable list of maps representing the rows in the CSV file
     */
    public static List<Map<String, String>> readCsvRows(String csvString) {
        List<Map<String, String>> rows = new ArrayList<>();

        try (MappingIterator<Map<String, String>> it = CSV_MAPPER
                .readerFor(Map.class)
                .with(CSV_HEADER_SCHEMA)
                .with(CsvReadFeature.FAIL_ON_MISSING_HEADER_COLUMNS)
                .with(CsvReadFeature.EMPTY_UNQUOTED_STRING_AS_NULL)
                .readValues(csvString)) {

            while (it.hasNext()) {
                rows.add(it.next());
            }
        }

        return Collections.unmodifiableList(rows);
    }

    /**
     * Reads all rows from a CSV file into a list of maps, where each map represents a row with column names as keys.
     *
     * @param csvPath the path to the CSV file
     * @return an unmodifiable of maps representing the rows in the CSV file
     * @throws IOException if an error occurs while reading the file
     */
    public static List<Map<String, String>> readCsvRows(Path csvPath) throws IOException {
        return readCsvRows(CommandTestBase.readString(csvPath));
    }

    /**
     * Reads all rows from a CSV file into a map keyed by the "id" column.
     *
     * @param csvPath the path to the CSV file
     * @param idColumn the name of the column to use as the key
     * @return a map where the keys are the "id" values and the values are the corresponding row maps
     * @throws IOException if an error occurs while reading the file
     */
    public static Map<Integer, Map<String, String>> readCsvRowsById(Path csvPath, String idColumn) throws IOException {
        List<Map<String, String>> rows = readCsvRows(csvPath);
        Map<Integer, Map<String, String>> rowsMap = LinkedHashMap.newLinkedHashMap(rows.size());

        for (Map<String, String> row : rows) {
            String id = row.get(idColumn);
            assertThat(id)
                    .withFailMessage("The CSV file '" + csvPath.getFileName() + "' does not contain the column '"
                            + idColumn + "'; Actual columns: " + row.keySet())
                    .isNotNull();
            if (id != null) {
                rowsMap.put(Integer.valueOf(id), row);
            }
        }

        return Collections.unmodifiableMap(rowsMap);
    }

    /**
     * Reads all rows from a JSON array string into a list of JsonNode objects.
     *
     * @param jsonContent the JSON array string to read
     * @return a list of JsonNode objects representing the rows in the JSON array
     */
    public static List<JsonNode> readJsonRows(String jsonContent) {
        List<JsonNode> rows = new ArrayList<>();

        for (JsonNode node : JSON_MAPPER.readTree(jsonContent)) {
            rows.add(node);
        }

        return Collections.unmodifiableList(rows);
    }

    /**
     * Reads all rows from a JSON file into a list of JsonNode objects.
     *
     * @param jsonPath the path to the JSON file to read
     * @return a list of JsonNode objects representing the rows in the JSON array
     * @throws IOException if an error occurs while reading the file
     */
    public static List<JsonNode> readJsonRows(Path jsonPath) throws IOException {
        return readJsonRows(CommandTestBase.readString(jsonPath));
    }

    /**
     * Compares two pivoted CSV row maps by column, skipping the specified columns.
     * Throws an assertion error if the keys or values differ for any non-skipped column.
     *
     * @param expectedPivotedRows the expected pivoted CSV rows
     * @param actualPivotedRows the actual pivoted CSV rows
     * @param skipCols the set of column names to skip during comparison
     */
    public static void compareCsvRowsByCol(
            Map<String, Map<String, String>> actualPivotedRows,
            Map<String, Map<String, String>> expectedPivotedRows,
            Set<String> skipCols) {

        assertThat(actualPivotedRows.keySet()).isEqualTo(expectedPivotedRows.keySet());

        for (String col : expectedPivotedRows.keySet()) {
            if (!skipCols.contains(col)) {
                Map<String, String> expectedCol = expectedPivotedRows.get(col);
                Map<String, String> actualCol = actualPivotedRows.get(col);
                Objects.requireNonNull(expectedCol);
                Objects.requireNonNull(actualCol);
                assertThat(actualCol.keySet())
                        .as("Keys for column '%s' differ", col)
                        .isEqualTo(expectedCol.keySet());
                assertThat(actualCol).as("Keys for column '%s' differ", col).isEqualTo(expectedCol);
            }
        }
    }

    /**
     * Pivots the given CSV rows, transforming them from a list of row maps to a map of column lists.
     * Each key in the returned map corresponds to a column name, and the associated value is a list of all values in that column.
     *
     * @param csvRows the list of CSV row maps to pivot
     * @return a map where each key is a column name and the value is a list of all values in that column
     */
    public static Map<String, List<String>> pivotCsvRows(List<Map<String, String>> csvRows) {
        Map<String, String> firstRow = csvRows.get(0);
        Map<String, List<String>> cols = LinkedHashMap.newLinkedHashMap(firstRow.size());

        for (String col : firstRow.keySet()) {
            cols.put(col, new ArrayList<>(csvRows.size()));
            for (Map<String, String> row : csvRows) {
                cols.get(col).add(row.get(col));
            }
        }

        return Collections.unmodifiableMap(cols);
    }

    /**
     * Pivots the given CSV rows using the specified key column, transforming them from a list of row maps to a map of column maps.
     * Each key in the returned map corresponds to a column name, and the associated value is a map from the key column's value to the cell value.
     *
     * @param csvRows the list of CSV row maps to pivot
     * @param key the column name to use as the key for the inner maps
     * @return a map where each key is a column name and the value is a map from the key column's value to the cell value
     */
    public static Map<String, Map<String, String>> pivotCsvRowsWithKey(List<Map<String, String>> csvRows, String key) {
        Map<String, String> firstRow = csvRows.get(0);
        Map<String, Map<String, String>> cols = LinkedHashMap.newLinkedHashMap(firstRow.size());

        for (String col : firstRow.keySet()) {
            cols.put(col, LinkedHashMap.newLinkedHashMap(csvRows.size()));
            for (Map<String, String> row : csvRows) {
                String val = row.get(col);
                if (val == null) {
                    continue; // skip nulls
                }
                cols.get(col).put(row.get(key), val);
            }
        }

        return Collections.unmodifiableMap(cols);
    }
}
