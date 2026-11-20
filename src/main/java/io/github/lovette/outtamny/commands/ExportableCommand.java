package io.github.lovette.outtamny.commands;

import java.io.Writer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.StreamWriteFeature;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.SequenceWriter;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.dataformat.csv.CsvMapper;
import tools.jackson.dataformat.csv.CsvSchema;

/**
 * Interface for commands that support exporting data in various formats.
 */
public interface ExportableCommand {

    enum OutputFormat {
        CSV,
        JSON,
        JSONL
    }

    static final Map<OutputFormat, String> EXTENSION_FOR_FORMAT = Map.of(
            OutputFormat.CSV, "csv",
            OutputFormat.JSON, "json",
            OutputFormat.JSONL, "jsonl");

    static final Set<String> VALID_EXTENSIONS = Set.copyOf(EXTENSION_FOR_FORMAT.values());

    /**
     * Returns a SequenceWriter for writing data in the specified output format.
     *
     * @param outputFormat The format in which to export the data.
     * @param isStdout Whether the output is directed to stdout.
     * @param out The Writer to which the data will be written.
     * @param outputColumns Map of column names and headers to include in the output, in the specified order.
     * @return A SequenceWriter for writing the data.
     */
    default SequenceWriter getExportWriter(
            OutputFormat outputFormat, boolean isStdout, Writer out, @Nullable Map<String, String> outputColumns) {

        ObjectWriter ow;
        SimpleModule module = (outputColumns != null)
                ? new SimpleModule().addSerializer(new JsonOrderedMapSerializer(outputColumns))
                : null;

        switch (outputFormat) {
            case OutputFormat.CSV:
                {
                    CsvMapper.Builder builder = CsvMapper.builder();

                    if (module != null) {
                        // Output columns in the order defined.
                        builder = builder.addModule(module);
                    }

                    CsvMapper mapper = builder.build();
                    CsvSchema.Builder schemaBuilder = CsvSchema.builder().setUseHeader(true);

                    if (outputColumns != null) {
                        // Output columns in the order defined.
                        outputColumns.values().forEach(schemaBuilder::addColumn);
                    }

                    ow = mapper.writer(schemaBuilder.build());
                }
                break;
            case OutputFormat.JSON, OutputFormat.JSONL:
                {
                    JsonMapper.Builder builder = JsonMapper.builder();

                    if (module != null) {
                        // Output object properties in the order defined.
                        builder.addModule(module);
                    }

                    JsonMapper mapper = builder.build();
                    ow = mapper.writer().withRootValueSeparator("\n");

                    if (outputFormat == OutputFormat.JSON) {
                        ow = ow.withDefaultPrettyPrinter();
                    }
                }
                break;
            default:
                throw new IllegalArgumentException("Unsupported output format: " + outputFormat);
        }

        if (isStdout) {
            // Do not close stdout writer when stream is complete.
            ow = ow.without(StreamWriteFeature.AUTO_CLOSE_TARGET);
        }

        return (outputFormat == OutputFormat.JSON) ? ow.writeValuesAsArray(out) : ow.writeValues(out);
    }

    /**
     * Returns a SequenceWriter for writing data in the specified output format.
     *
     * @param outputFormat The format in which to export the data.
     * @param isStdout Whether the output is directed to stdout.
     * @param out The Writer to which the data will be written.
     * @param outputColumns List of columns to include in the output, in the specified order.
     * @return A SequenceWriter for writing the data.
     */
    default SequenceWriter getExportWriter(
            OutputFormat outputFormat, boolean isStdout, Writer out, @Nullable List<String> outputColumns) {

        Map<String, String> outputMapping;

        if (outputColumns != null) {
            outputMapping = LinkedHashMap.newLinkedHashMap(outputColumns.size());
            for (String col : outputColumns) {
                outputMapping.put(col, col);
            }
        } else {
            outputMapping = null;
        }

        return getExportWriter(outputFormat, isStdout, out, outputMapping);
    }
}
