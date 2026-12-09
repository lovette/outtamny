package io.github.lovette.outtamny.commands;

import io.github.lovette.outtamny.mnyobject.MnyObject;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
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

    // ------------------------------------------------------------------------
    // Enums

    enum OutputFormat {
        PLAIN,
        CSV,
        JSON,
        JSONL
    }

    // ------------------------------------------------------------------------
    // Static properties

    static final Map<OutputFormat, String> EXTENSION_FOR_FORMAT = Map.of(
            OutputFormat.PLAIN, "txt",
            OutputFormat.CSV, "csv",
            OutputFormat.JSON, "json",
            OutputFormat.JSONL, "jsonl");

    static final Set<String> VALID_EXTENSIONS = Set.copyOf(EXTENSION_FOR_FORMAT.values());

    // ------------------------------------------------------------------------
    // Methods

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
            case OutputFormat.PLAIN, OutputFormat.CSV:
                {
                    CsvMapper.Builder builder = CsvMapper.builder();

                    if (module != null) {
                        // Output columns in the order defined.
                        builder = builder.addModule(module);
                    }

                    CsvMapper mapper = builder.build();
                    CsvSchema.Builder schemaBuilder =
                            CsvSchema.builder().setUseHeader(outputFormat == OutputFormat.CSV);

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

    /**
     * Outputs a collection of MnyObject to the specified file using the provided columns mapping.
     *
     * @param outPath The path of the file to output.
     * @param objs The collection of MnyObject to output.
     * @param outputColumns A mapping of column names to output column names.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    public default void outputCollection(
            OutputFormat outputFormat,
            Path outPath,
            Collection<? extends MnyObject> objs,
            Map<String, String> outputColumns,
            boolean includeBom)
            throws IOException {

        outputCollection(outputFormat, outPath, objs.stream(), outputColumns, includeBom);
    }

    /**
     * Outputs a stream of MnyObject to the specified file using the provided columns mapping.
     *
     * @param outPath The path of the file to output.
     * @param objs The stream of MnyObject to output.
     * @param outputColumns A mapping of column names to output column names.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    public default void outputCollection(
            OutputFormat outputFormat,
            Path outPath,
            Stream<? extends MnyObject> objs,
            Map<String, String> outputColumns,
            boolean includeBom)
            throws IOException {

        try (Writer fileWriter = Files.newBufferedWriter(outPath)) {
            writeObjects(outputFormat, false, objs, fileWriter, outputColumns, includeBom);
        }
    }

    /**
     * Outputs a stream of MnyObject to the specified PrintWriter using the provided columns mapping.
     *
     * @param outputFormat The format in which to export the data.
     * @param writer The PrintWriter to which the data will be written (typically stdOut()).
     * @param objs The stream of MnyObject to output.
     * @param outputColumns A mapping of column names to output column names.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    public default void outputCollection(
            OutputFormat outputFormat,
            PrintWriter writer,
            Stream<? extends MnyObject> objs,
            Map<String, String> outputColumns,
            boolean includeBom)
            throws IOException {

        writeObjects(outputFormat, true, objs, writer, outputColumns, includeBom);

        if (outputFormat == OutputFormat.JSON || outputFormat == OutputFormat.JSONL) {
            writer.println();
        }
    }

    /**
     * Outputs a collection of MnyObject to the specified PrintWriter using the provided columns mapping.
     *
     * @param outputFormat The format in which to export the data.
     * @param writer The PrintWriter to which the data will be written (typically stdOut()).
     * @param objs The stream of MnyObject to output.
     * @param outputColumns A mapping of column names to output column names.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    public default void outputCollection(
            OutputFormat outputFormat,
            PrintWriter writer,
            Collection<? extends MnyObject> objs,
            Map<String, String> outputColumns,
            boolean includeBom)
            throws IOException {

        outputCollection(outputFormat, writer, objs.stream(), outputColumns, includeBom);
    }

    /**
     * Writes a stream of MnyObject to the specified output using the provided columns mapping.
     *
     * @param outputFormat The format in which to export the data.
     * @param isStdout Indicates if the output is directed to stdout.
     * @param objs The stream of MnyObject to write.
     * @param out The writer to which the objects will be written.
     * @param outputColumns A mapping of column names to output column names.
     */
    public default void writeObjects(
            OutputFormat outputFormat,
            boolean isStdout,
            Stream<? extends MnyObject> objs,
            Writer out,
            Map<String, String> outputColumns,
            boolean includeBom)
            throws IOException {

        if (outputFormat == OutputFormat.CSV && includeBom) {
            out.write('\uFEFF');
        }
        try (SequenceWriter w = getExportWriter(outputFormat, isStdout, out, outputColumns)) {
            objs.forEach(w::write);
        }
    }

    /**
     * Writes a collection of MnyObject to the specified output using the provided columns mapping.
     *
     * @param outputFormat The format in which to export the data.
     * @param isStdout Indicates if the output is directed to stdout.
     * @param objs The collection of MnyObject to write.
     * @param out The writer to which the objects will be written.
     * @param outputColumns A mapping of column names to output column names.
     */
    public default void writeObjects(
            OutputFormat outputFormat,
            boolean isStdout,
            Collection<? extends MnyObject> objs,
            Writer out,
            Map<String, String> outputColumns,
            boolean includeBom)
            throws IOException {

        writeObjects(outputFormat, isStdout, objs.stream(), out, outputColumns, includeBom);
    }
}
