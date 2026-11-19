package io.github.lovette.outtamny;

import java.io.Writer;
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
     * @param outputColumns The columns to include in the output, in the specified order.
     * @return A SequenceWriter for writing the data.
     */
    default SequenceWriter getExportWriter(
            OutputFormat outputFormat, boolean isStdout, Writer out, @Nullable List<String> outputColumns) {

        ObjectWriter ow;

        switch (outputFormat) {
            case OutputFormat.CSV:
                {
                    CsvSchema.Builder schemaBuilder = CsvSchema.builder().setUseHeader(true);

                    if (outputColumns != null) {
                        // Output columns in the order defined.
                        outputColumns.forEach(schemaBuilder::addColumn);
                    }

                    CsvMapper mapper = new CsvMapper();
                    ow = mapper.writer(schemaBuilder.build());
                }
                break;
            case OutputFormat.JSON, OutputFormat.JSONL:
                {
                    JsonMapper.Builder builder = JsonMapper.builder();

                    if (outputColumns != null) {
                        // Output object properties in the order defined.
                        SimpleModule module =
                                new SimpleModule().addSerializer(new JsonOrderedMapSerializer(outputColumns));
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
}
