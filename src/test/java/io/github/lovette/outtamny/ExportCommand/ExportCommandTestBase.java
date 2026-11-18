package io.github.lovette.outtamny.ExportCommand;

import io.github.lovette.outtamny.CommandTestBase;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

public class ExportCommandTestBase extends CommandTestBase {
    // A unique, temporary path for every test run
    @TempDir
    protected Path tempOutDir;

    @BeforeEach
    void setMnyPath() {
        mnyPath = resourcePath("sunset-sample-pwd.mny");
    }

    /**
     * Executes the export command with the default temporary output directory and the specified
     * arguments. Asserts that the exit code is zero and 'stderr' is empty.
     *
     * @param args additional command arguments
     */
    protected void executeExportCommand(String... args) {
        executeExportCommand(tempOutDir, args);
    }

    /**
     * Executes the export command with the specified output file or directory and arguments. The
     * MNYFILE argument is automatically appended at the end of the command. Asserts that the exit
     * code is zero and 'stderr' is empty.
     *
     * @param out the output file or directory
     * @param args additional command arguments
     */
    protected void executeExportCommand(Path out, String... args) {
        executeExportCommand(0, out, args);
    }

    /**
     * Executes the export command with the default temporary output directory and the specified
     * expected exit code and arguments. 'stdout' and 'stderr' are not checked.
     *
     * @param expectedExitCode the expected exit code of the command
     * @param args additional command arguments
     */
    protected void executeExportCommand(int expectedExitCode, String... args) {
        executeExportCommand(expectedExitCode, tempOutDir, args);
    }

    /**
     * Executes the export command with the specified expected exit code, output file or directory,
     * and arguments. 'stdout' and 'stderr' are not checked.
     *
     * @param expectedExitCode the expected exit code of the command
     * @param out the output file or directory
     * @param args additional command arguments
     */
    protected void executeExportCommand(int expectedExitCode, Path out, String... args) {
        super.executeCommand(expectedExitCode, buildCommandArgs(out, args));
    }

    /**
     * Builds the command-line arguments for the export command, including the output directory and
     * the MNYFILE path.
     *
     * @param out absolute path to output file or directory or "-" for stdout
     * @param args additional command arguments
     * @return the complete array of command-line arguments
     */
    protected String[] buildCommandArgs(Path out, String... args) {
        List<String> newArgs = new ArrayList<>();

        if (args != null) {
            Collections.addAll(newArgs, args);
        }

        if (out != null) {
            Collections.addAll(newArgs, "--out", out.toString());
        }

        return super.buildCommandArgs("export", newArgs.toArray(String[]::new));
    }

    /**
     * Lists the contents of the the temporary output directory.
     *
     * @return a set of file and directory names. Directories are suffixed with a '/'.
     * @throws IOException if an I/O error occurs
     */
    protected List<String> listOutDirContents() throws IOException {
        return listOutContents(tempOutDir, null);
    }
}
