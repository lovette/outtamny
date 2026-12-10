package io.github.lovette.outtamny.commands;

import static io.github.lovette.outtamny.SharedUtils.getPathSuffix;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.github.lovette.outtamny.SharedUtils.Verbosity;
import io.github.lovette.outtamny.UserFacingException;
import io.github.lovette.outtamny.mnyobject.MnyFile;
import io.github.spannm.jackcess.Database;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import picocli.CommandLine.ArgGroup;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParameterException;
import picocli.CommandLine.Parameters;
import picocli.CommandLine.ParseResult;
import picocli.CommandLine.Spec;

public class MnyFileMixin {
    @Spec(Spec.Target.MIXEE)
    @Nullable
    CommandSpec mixee;

    // ------------------------------------------------------------------------
    // Command line options and arguments

    @ArgGroup(heading = "%nOutput Options:%n", validate = false, order = 2)
    public OutputOptions outputOptions = new OutputOptions();

    public static class OutputOptions {
        @Option(
                names = {"-o", "--out"},
                paramLabel = "DIRECTORY|FILE|-",
                description =
                        "Output file, directory, or '-' for stdout. Defaults to the input file's directory; the generated filename depends on the command and output context.",
                order = 2)
        @Nullable
        private Path outDirOrFilePath;

        @Option(
                names = {"--out-template"},
                paramLabel = "pattern",
                description = "The pattern to construct the output file path.",
                order = 4)
        @Nullable
        private String outPathTemplate;

        @Option(
                names = {"--force"},
                description = "Force overwrite of existing output files.",
                order = 6)
        private boolean forceOverwrite;

        @Option(
                names = "--bom",
                negatable = true,
                defaultValue = "true",
                fallbackValue = "true",
                description =
                        "Include UTF-8 BOM when writing CSV files Default: ${DEFAULT-VALUE}; use --no-bom to disable or --bom to force on stdout.",
                order = 8)
        private boolean includeBom;
    }

    @Parameters(index = "0", paramLabel = "MNYFILE", description = "Money data file (.mny).")
    @Nullable
    private Path mnyPath;

    // ------------------------------------------------------------------------
    // Properties

    private Verbosity verbosityLevel = Verbosity.fromLevel(0);

    private final OutPath outPathResolver = new OutPath();

    // ------------------------------------------------------------------------
    // Methods

    /**
     * Initializes the mixin, validating the MNY file path and setting up the output path resolver.
     *
     * @throws IOException
     */
    public void init() throws IOException {
        Objects.requireNonNull(mixee);

        // Same logic as CommandBase.getVerbosityLevel()
        boolean[] verboseOpt = mixee.findOption("verbose").getValue();
        this.verbosityLevel = Verbosity.fromLevel(verboseOpt.length);

        if (mnyPath == null) {
            Objects.requireNonNull(mixee);
            throw new ParameterException(mixee.commandLine(), "Error: MNYFILE path must be specified.");
        }

        mnyPath = mnyPath.toAbsolutePath().normalize();
        if (!Files.isRegularFile(mnyPath)) {
            throw new FileNotFoundException("'" + mnyPath + "': No such file.");
        }

        // Add the command "name" as a path template token
        outPathResolver.addToken("command", mixee.name());

        validateOutDirOrFilePath();
    }

    /**
     * Loads the MNY file using the specified database.
     *
     * @param db The database to use for loading the MNY file.
     * @param toLoad The set of load options.
     * @param invalidStateAction The action to take when an invalid state is encountered.
     * @return The loaded MnyFile instance.
     * @throws IOException If an I/O error occurs during loading.
     */
    public MnyFile load(Database db, Set<MnyFile.LoadOption> toLoad, MnyFile.InvalidStateAction invalidStateAction)
            throws IOException {
        MnyFile mnyFile = new MnyFile(db);
        mnyFile.setInvalidStateAction(invalidStateAction);
        mnyFile.load(toLoad);
        return mnyFile;
    }

    /**
     * Returns the path to the MNY file.
     *
     * @return The absolute, normalized path to the MNY file.
     */
    public Path getMnyPath() {
        Objects.requireNonNull(mnyPath);
        return mnyPath;
    }

    /**
     * Returns the output directory or file path resolver.
     *
     * @return The OutPath instance used for resolving output paths.
     */
    @SuppressFBWarnings("EI_EXPOSE_REP")
    public OutPath getOutPath() {
        Objects.requireNonNull(outPathResolver);
        return outPathResolver;
    }

    /**
     * Returns whether the output should include a BOM (Byte Order Mark).
     *
     * @return True if the output should include a BOM, false otherwise.
     */
    public boolean getIncludeBom() {
        Objects.requireNonNull(mixee);
        Objects.requireNonNull(outputOptions.outDirOrFilePath);

        if (!outputOptions.includeBom) {
            return false;
        }

        ParseResult parse = mixee.commandLine().getParseResult();
        boolean explicitBom = parse.hasMatchedOption("--bom");

        // Don't write BOM to stdout unless explicitly asked to.
        return explicitBom || !OutPath.isPathStdout(outputOptions.outDirOrFilePath);
    }

    /**
     * Sets the output directory or file path based on command line options and MNYFILE.
     *
     * @throws IOException If there is an issue with the output directory or file path.
     */
    private void validateOutDirOrFilePath() throws IOException {
        Objects.requireNonNull(mixee);
        Objects.requireNonNull(mnyPath);

        if (outputOptions.outDirOrFilePath == null) {
            outputOptions.outDirOrFilePath = mnyPath.getParent();
            if (outputOptions.outDirOrFilePath == null) {
                throw new IllegalStateException("Error: '" + mnyPath + "': No parent directory?");
            }
        }

        Objects.requireNonNull(outputOptions.outDirOrFilePath);

        if (OutPath.isPathStdout(outputOptions.outDirOrFilePath)) {
            if (verbosityLevel.isMoreThan(Verbosity.ERROR)) {
                String err = "Error: Verbosity level must be quiet when output is to stdout.";
                throw new UserFacingException(err);
            }
        } else {
            outputOptions.outDirOrFilePath =
                    outputOptions.outDirOrFilePath.toAbsolutePath().normalize();

            if (!Files.isDirectory(outputOptions.outDirOrFilePath)) {
                if (Files.exists(outputOptions.outDirOrFilePath) && !outputOptions.forceOverwrite) {
                    String err = "Error: '" + outputOptions.outDirOrFilePath
                            + "': Already exists and will not be overwritten.";
                    throw new FileAlreadyExistsException(err);
                }

                String suffix = getPathSuffix(outputOptions.outDirOrFilePath).toLowerCase();
                if (!ExportableCommand.VALID_EXTENSIONS.contains(suffix)) {
                    String err = "Error: '" + outputOptions.outDirOrFilePath + "': No such directory.";
                    throw new FileNotFoundException(err);
                }
            }

            if (outputOptions.outPathTemplate != null) {
                try {
                    outPathResolver.setFileName(outputOptions.outPathTemplate);
                } catch (IllegalArgumentException e) {
                    String err = "There is a problem with '--out-template': %s".formatted(e.getMessage());
                    throw new ParameterException(mixee.commandLine(), err, e);
                }
            }
        }

        outPathResolver.setOutDirOrFilePath(outputOptions.outDirOrFilePath);
    }
}
