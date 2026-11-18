package io.github.lovette.outtamny.export;

import static io.github.lovette.outtamny.SharedUtils.getPathSuffix;
import static io.github.lovette.outtamny.SharedUtils.safeFileName;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.github.lovette.outtamny.BaseSubcommand;
import io.github.lovette.outtamny.CommandUsageMixin;
import io.github.lovette.outtamny.SharedUtils.Verbosity;
import io.github.lovette.outtamny.UserFacingException;
import io.github.spannm.jackcess.Column;
import io.github.spannm.jackcess.Database;
import io.github.spannm.jackcess.Row;
import io.github.spannm.jackcess.Table;
import io.github.spannm.jackcess.encrypt.InvalidCredentialsException;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.Writer;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import org.jspecify.annotations.Nullable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.Parameters;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.StreamWriteFeature;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.SequenceWriter;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.std.StdSerializer;
import tools.jackson.databind.type.TypeFactory;
import tools.jackson.dataformat.csv.CsvMapper;
import tools.jackson.dataformat.csv.CsvSchema;

@Command(name = "export", description = "Export Money table data as CSV, JSON and JSONL.")
public class ExportCommand extends BaseSubcommand implements Callable<Integer> {

    @Mixin
    @Nullable
    CommandUsageMixin usageMixin;

    enum OutputFormat {
        CSV,
        JSON,
        JSONL
    }

    @Option(
            names = {"-o", "--out"},
            paramLabel = "DIRECTORY|FILE|-",
            description =
                    "The file name or directory to write, or '-' for stdout. Defaults to MNYFILE's directory and table name.",
            order = 1)
    @Nullable
    private Path outDirOrFilePath;

    @Option(
            names = {"-f", "--format"},
            paramLabel = "format",
            description = "Output format. Valid values: ${COMPLETION-CANDIDATES}.",
            completionCandidates = FormatOutputFormat.class,
            order = 1)
    private OutputFormat outputFormat = OutputFormat.CSV;

    @Option(
            names = {"-t", "--table"},
            paramLabel = "name",
            description = "Limit output to given table. Can be specified multiple times.",
            order = 5)
    @Nullable
    private List<String> filterTables;

    @Parameters(index = "0", paramLabel = "MNYFILE", description = "Money data file (.mny).")
    @Nullable
    private Path mnyPath;

    static class FormatOutputFormat extends LowercaseEnumCandidates<OutputFormat> {
        FormatOutputFormat() {
            super(OutputFormat.class);
        }
    }

    public static class JsonOrderedMapSerializer extends StdSerializer<Map<String, Object>> {
        private final List<String> orderedKeys;

        public JsonOrderedMapSerializer(Collection<String> orderedKeys) {
            super(TypeFactory.createDefaultInstance().constructMapType(Map.class, String.class, Object.class));
            this.orderedKeys = List.copyOf(orderedKeys);
        }

        @Override
        @SuppressFBWarnings("MUI_CONTAINSKEY_BEFORE_GET")
        public void serialize(Map<String, Object> map, JsonGenerator gen, SerializationContext provider) {
            gen.writeStartObject();
            for (String key : orderedKeys) {
                if (map.containsKey(key)) {
                    gen.writePOJOProperty(key, map.get(key));
                }
            }
            gen.writeEndObject();
        }
    }

    static final Map<OutputFormat, String> EXTENSION_FOR_FORMAT = Map.of(
            OutputFormat.CSV, "csv",
            OutputFormat.JSON, "json",
            OutputFormat.JSONL, "jsonl");

    static final Set<String> VALID_EXTENSIONS = Set.copyOf(EXTENSION_FOR_FORMAT.values());
    static final List<String> DEFAULT_EXPORT_TABLES = List.of("ACCT", "CAT", "PAY", "TRN");

    /** Subcommand entry point. */
    @Override
    public Integer call() throws IOException {
        if (mnyPath == null) {
            Objects.requireNonNull(spec);
            throw new ParameterException(spec.commandLine(), "Error: MNYFILE path must be specified.");
        }

        mnyPath = mnyPath.toAbsolutePath().normalize();
        if (!Files.isRegularFile(mnyPath)) {
            throw new FileNotFoundException("Error: '" + mnyPath + "': No such file.");
        }

        if (filterTables == null) {
            filterTables = DEFAULT_EXPORT_TABLES;
        }

        if (isOutputStdout()) {
            Objects.requireNonNull(outDirOrFilePath);

            if (getVerbosityLevel().isMoreThan(Verbosity.ERROR)) {
                String err = "Error: Verbosity level must be quiet when output is to stdout.";
                throw new UserFacingException(err);
            }
        } else {
            if (outDirOrFilePath == null) {
                outDirOrFilePath = mnyPath.getParent();
                if (outDirOrFilePath == null) {
                    throw new IllegalStateException("Error: '" + mnyPath + "': No parent directory?");
                }
            } else {
                outDirOrFilePath = outDirOrFilePath.toAbsolutePath().normalize();
            }

            if (!Files.isDirectory(outDirOrFilePath)) {
                if (VALID_EXTENSIONS.contains(getPathSuffix(outDirOrFilePath).toLowerCase())) {
                    if (Files.exists(outDirOrFilePath)) {
                        String err = "Error: '" + outDirOrFilePath + "': Already exists and will not be overwritten.";
                        throw new FileAlreadyExistsException(err);
                    }
                } else {
                    String err = "Error: '" + outDirOrFilePath + "': No such directory.";
                    throw new FileNotFoundException(err);
                }
            }
        }

        if (filterTables.size() > 1 && !Files.isDirectory(outDirOrFilePath)) {
            String err = "'--out' must be an existing directory when exporting multiple tables.";
            throw new UserFacingException(err);
        }

        try (Database db = openMnyFile(mnyPath)) {
            exportTables(db, getMnyTableNames(db, filterTables));

        } catch (InvalidCredentialsException _) {
            stdErr().println("Error: Invalid password for the Money data file.");
            return 1;
        }

        return 0;
    }

    /**
     * Determines if the output is directed to standard output.
     *
     * @return true if the output is to standard output, false otherwise.
     */
    private boolean isOutputStdout() {
        return outDirOrFilePath != null && OUT_STDOUT.equals(outDirOrFilePath.toString());
    }

    private void exportTables(Database db, Collection<String> tableNames) throws IOException {
        for (String tableName : tableNames) {
            Table t = db.getTable(tableName);
            exportTable(t);
        }
    }

    private void exportTable(Table t) throws IOException {
        Objects.requireNonNull(outDirOrFilePath);

        if (isOutputStdout()) {
            writeTable(t, stdOut());
            stdOut().println();
        } else {
            String fileName = safeFileName(t.getName()) + "." + EXTENSION_FOR_FORMAT.get(outputFormat);
            Path outPath = Files.isDirectory(outDirOrFilePath) ? outDirOrFilePath.resolve(fileName) : outDirOrFilePath;

            if (getVerbosityLevel().isAtLeast(Verbosity.INFO)) {
                stdOut().println("Exporting table '" + t.getName() + "' to '" + outPath + "'.");
            }

            try (Writer fileWriter = Files.newBufferedWriter(outPath)) {
                writeTable(t, fileWriter);
            }
        }
    }

    private SequenceWriter getSequenceWriter(Writer out, @Nullable List<String> outputColumns) {
        ObjectWriter ow;

        switch (outputFormat) {
            case CSV:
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
            case JSON, JSONL:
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

        if (isOutputStdout()) {
            // Do not close stdout writer when stream is complete.
            ow = ow.without(StreamWriteFeature.AUTO_CLOSE_TARGET);
        }

        return (outputFormat == OutputFormat.JSON) ? ow.writeValuesAsArray(out) : ow.writeValues(out);
    }

    private void writeTable(Table t, Writer out) {
        List<String> outputColumns =
                t.getColumns().stream().map(Column::getName).toList();

        try (SequenceWriter w = getSequenceWriter(out, outputColumns)) {
            for (Row row : t) {
                w.write(row);
            }
        }
    }
}
