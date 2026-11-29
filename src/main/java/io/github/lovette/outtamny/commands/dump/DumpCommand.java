package io.github.lovette.outtamny.commands.dump;

import static io.github.lovette.outtamny.SharedUtils.getPathSuffix;
import static io.github.lovette.outtamny.SharedUtils.safeFileName;

import io.github.lovette.outtamny.CommandUsageMixin;
import io.github.lovette.outtamny.SharedUtils.Verbosity;
import io.github.lovette.outtamny.UserFacingException;
import io.github.lovette.outtamny.commands.ExportableCommand;
import io.github.lovette.outtamny.commands.SubcommandBase;
import io.github.spannm.jackcess.Column;
import io.github.spannm.jackcess.Database;
import io.github.spannm.jackcess.Row;
import io.github.spannm.jackcess.Table;
import io.github.spannm.jackcess.encrypt.InvalidCredentialsException;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.Writer;
import java.lang.invoke.MethodHandles;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.Parameters;
import tools.jackson.databind.SequenceWriter;

@Command(name = "dump", description = "Extract raw Money table data as CSV, JSON and JSONL.")
public class DumpCommand extends SubcommandBase implements Callable<Integer>, ExportableCommand {

    @Mixin
    @Nullable
    CommandUsageMixin usageMixin;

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

    static final List<String> DEFAULT_EXPORT_TABLES = List.of("ACCT", "CAT", "PAY", "TRN");

    private static final Logger logger =
            LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());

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
            logger.error("Invalid password for the Money data file.");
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

    private void writeTable(Table t, Writer out) {
        List<String> outputColumns =
                t.getColumns().stream().map(Column::getName).toList();

        try (SequenceWriter w = getExportWriter(outputFormat, isOutputStdout(), out, outputColumns)) {
            for (Row row : t) {
                w.write(row);
            }
        }
    }
}
