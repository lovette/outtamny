package io.github.lovette.outtamny.commands.export;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class ExportTests extends ExportCommandTestBase {

    protected String mnyPassword = "123@abc!";

    @Override
    protected Path getMnyPath() {
        return resourcePath("sunset-sample-pwd.mny");
    }

    @Test
    @DisplayName("export no such directory")
    void testExportNoSuchDirectory() {
        Path nosd = tempOutDir.resolve("no-such-dir");
        executeCommand(1, "export", "--password:pw", mnyPassword, "--out", nosd.toString(), mnyPath.toString());

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Error:").endsWith(": No such directory.");
    }

    @Test
    @DisplayName("export file not allowed")
    void testExportFileNotAllowed() {
        Path file = tempOutDir.resolve("file.csv");
        executeCommand(1, "export", "--password:pw", mnyPassword, "--out", file.toString(), mnyPath.toString());

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("'--out' must be an existing directory when exporting multiple tables.");
    }

    @Test
    @DisplayName("export file not allowed")
    void testExportNoSuchFile() {
        Path file = tempOutDir.resolve("/no-such-dir/file.csv");
        executeCommand(
                1,
                "export",
                "--password:pw",
                mnyPassword,
                "--out",
                file.toString(),
                "--table",
                "ACCT",
                mnyPath.toString());

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Error:").endsWith(": No such file.");
    }

    @Test
    @DisplayName("export to file")
    void testExportToFile() throws IOException {
        String fileName = "file.csv";
        Path file = tempOutDir.resolve(fileName);
        executeExportCommand(file, "-vv", "--table", "ACCT");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines(fileName);
        assertThat(listOutDirContents()).containsOnly(fileName);
    }

    @Test
    @DisplayName("export")
    void testExportDefaultOut() throws IOException {
        executeExportCommand("-vv");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines("ACCT.csv");
        assertThat(listOutDirContents()).containsOnly("ACCT.csv", "CAT.csv", "PAY.csv", "TRN.csv");
    }

    @Test
    @DisplayName("export csv")
    void testExportCsvOut() throws IOException {
        executeExportCommand("-vv", "--format", "csv");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines("ACCT.csv");
        assertThat(listOutDirContents()).containsOnly("ACCT.csv", "CAT.csv", "PAY.csv", "TRN.csv");
    }

    @Test
    @DisplayName("export json")
    void testExportJsonOut() throws IOException {
        executeExportCommand("-vv", "--format", "json");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines("ACCT.json");
        assertThat(listOutDirContents()).containsOnly("ACCT.json", "CAT.json", "PAY.json", "TRN.json");
    }

    @Test
    @DisplayName("export jsonl")
    void testExportJsonlOut() throws IOException {
        executeExportCommand("-vv", "--format", "jsonl");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines("ACCT.jsonl");
        assertThat(listOutDirContents()).containsOnly("ACCT.jsonl", "CAT.jsonl", "PAY.jsonl", "TRN.jsonl");
    }

    @Test
    @DisplayName("export --table ACCT")
    void testExportTableAcct() throws IOException {
        executeExportCommand("-vv", "--table", "ACCT");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines("ACCT.csv");
        assertThat(listOutDirContents()).containsOnly("ACCT.csv");
    }

    @Test
    @DisplayName("export --table ACCT --table PAY")
    void testExportTableAcctPay() throws IOException {
        executeExportCommand("-vv", "--table", "ACCT", "--table", "PAY");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines("ACCT.csv", "PAY.csv");
        assertThat(listOutDirContents()).containsOnly("ACCT.csv", "PAY.csv");
    }

    @Test
    @DisplayName("export ACCT.csv line count")
    void testExportTableAcctCsvLineCount() throws IOException {
        executeExportCommand("-vv", "--format", "csv", "--table", "ACCT");

        Path csv = tempOutDir.resolve("ACCT.csv");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines("ACCT.csv");
        assertThat(listOutDirContents()).containsOnly("ACCT.csv");
        assertThat(csv).isRegularFile();

        List<String> lines = Files.readAllLines(csv);

        assertThat(lines).hasSize(24);
        assertThat(lines.get(0)).startsWith("hacct,");
    }

    @Test
    @DisplayName("export PAY.json line count")
    void testExportTablePayJsonLineCount() throws IOException {
        executeExportCommand("-vv", "--format", "json", "--table", "PAY");

        Path json = tempOutDir.resolve("PAY.json");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines("PAY.json");
        assertThat(listOutDirContents()).containsOnly("PAY.json");
        assertThat(json).isRegularFile();

        List<String> lines = Files.readAllLines(json);

        assertThat(lines).hasSize(6931);
        assertThat(lines.get(0)).startsWith("[ {");
        assertThat(lines.get(lines.size() - 1)).isEqualTo("} ]");
    }

    @Test
    @DisplayName("export ACCT.jsonl line count")
    void testExportTableAcctJsonlLineCount() throws IOException {
        executeExportCommand("-vv", "--format", "jsonl", "--table", "ACCT");

        Path jsonl = tempOutDir.resolve("ACCT.jsonl");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines("ACCT.jsonl");
        assertThat(listOutDirContents()).containsOnly("ACCT.jsonl");
        assertThat(jsonl).isRegularFile();

        List<String> lines = Files.readAllLines(jsonl);

        assertThat(lines).hasSize(23);
        assertThat(lines.get(0)).startsWith("{\"hacct\":").endsWith("}");
    }

    /**
     * Builds the command-line arguments for the export command,
     * including the password, output directory and the MNYFILE path.
     *
     * @param out absolute path to output file or directory or "-" for stdout
     * @param args additional command arguments
     * @return the complete array of command-line arguments
     */
    @Override
    protected String[] buildCommandArgs(Path out, String... args) {
        List<String> newArgs = new ArrayList<>();

        Collections.addAll(newArgs, "--password:pw", mnyPassword);

        if (args != null) {
            Collections.addAll(newArgs, args);
        }

        return super.buildCommandArgs(out, newArgs.toArray(String[]::new));
    }
}
