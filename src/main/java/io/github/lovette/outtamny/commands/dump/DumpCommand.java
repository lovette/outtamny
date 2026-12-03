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
import picocli.CommandLine.ArgGroup;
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

    // ------------------------------------------------------------------------
    // Command line options and arguments

    @ArgGroup(heading = "%nDump Options:%n", validate = false, order = 5)
    public DumpOptions cmdOptions = new DumpOptions();

    public static class DumpOptions {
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
    }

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
            throw new FileNotFoundException("'" + mnyPath + "': No such file.");
        }

        if (cmdOptions.filterTables == null) {
            cmdOptions.filterTables = DEFAULT_EXPORT_TABLES;
        }

        if (isOutputStdout()) {
            Objects.requireNonNull(cmdOptions.outDirOrFilePath);

            if (getVerbosityLevel().isMoreThan(Verbosity.ERROR)) {
                String err = "Error: Verbosity level must be quiet when output is to stdout.";
                throw new UserFacingException(err);
            }
        } else {
            if (cmdOptions.outDirOrFilePath == null) {
                cmdOptions.outDirOrFilePath = mnyPath.getParent();
                if (cmdOptions.outDirOrFilePath == null) {
                    throw new IllegalStateException("Error: '" + mnyPath + "': No parent directory?");
                }
            } else {
                cmdOptions.outDirOrFilePath =
                        cmdOptions.outDirOrFilePath.toAbsolutePath().normalize();
            }

            if (!Files.isDirectory(cmdOptions.outDirOrFilePath)) {
                if (VALID_EXTENSIONS.contains(
                        getPathSuffix(cmdOptions.outDirOrFilePath).toLowerCase())) {
                    if (Files.exists(cmdOptions.outDirOrFilePath)) {
                        String err = "Error: '" + cmdOptions.outDirOrFilePath
                                + "': Already exists and will not be overwritten.";
                        throw new FileAlreadyExistsException(err);
                    }
                } else {
                    String err = "Error: '" + cmdOptions.outDirOrFilePath + "': No such directory.";
                    throw new FileNotFoundException(err);
                }
            }
        }

        if (cmdOptions.filterTables.size() > 1 && !Files.isDirectory(cmdOptions.outDirOrFilePath)) {
            String err = "'--out' must be an existing directory when exporting multiple tables.";
            throw new UserFacingException(err);
        }

        try (Database db = openMnyFile(mnyPath)) {
            exportTables(db, getMnyTableNames(db, cmdOptions.filterTables));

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
        return cmdOptions.outDirOrFilePath != null && OUT_STDOUT.equals(cmdOptions.outDirOrFilePath.toString());
    }

    private void exportTables(Database db, Collection<String> tableNames) throws IOException {
        for (String tableName : tableNames) {
            Table t = db.getTable(tableName);
            exportTable(t);
        }
    }

    private void exportTable(Table t) throws IOException {
        Objects.requireNonNull(cmdOptions.outDirOrFilePath);

        if (isOutputStdout()) {
            writeTable(t, stdOut());
            stdOut().println();
        } else {
            String fileName = safeFileName(t.getName()) + "." + EXTENSION_FOR_FORMAT.get(cmdOptions.outputFormat);
            Path outPath = Files.isDirectory(cmdOptions.outDirOrFilePath)
                    ? cmdOptions.outDirOrFilePath.resolve(fileName)
                    : cmdOptions.outDirOrFilePath;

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

        try (SequenceWriter w = getExportWriter(cmdOptions.outputFormat, isOutputStdout(), out, outputColumns)) {
            for (Row row : t) {
                w.write(row);
            }
        }
    }
}
