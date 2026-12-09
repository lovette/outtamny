package io.github.lovette.outtamny.commands.dump;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.CommandTestBase;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class DumpTests extends DumpCommandTestBase {
    @Test
    @DisplayName("dump no such directory")
    void testDumpNoSuchDirectory() {
        Path nosd = tempOutDir.resolve("no-such-dir");
        executeCommand(1, "dump", "--out", nosd.toString(), mnyPath.toString());

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Error:").endsWith(": No such directory.");
    }

    @Test
    @DisplayName("dump file not allowed")
    void testDumpFileNotAllowed() {
        Path file = tempOutDir.resolve("file.csv");
        executeCommand(1, "dump", "--out", file.toString(), mnyPath.toString());

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("'--out' must be an existing directory when exporting multiple tables.");
    }

    @Test
    @DisplayName("dump file not allowed")
    void testDumpNoSuchFile() {
        Path file = tempOutDir.resolve("/no-such-dir/file.csv");
        executeCommand(
                1,
                "dump",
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
    @DisplayName("dump to file")
    void testDumpToFile() throws IOException {
        String fileName = "file.csv";
        Path file = tempOutDir.resolve(fileName);
        executeExportCommand(file, "-vv", "--table", "ACCT");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines(fileName);
        assertThat(listOutDirContents()).containsOnly(fileName);
    }

    @Test
    @DisplayName("dump")
    void testDumpDefaultOut() throws IOException {
        executeExportCommand("-vv");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines("ACCT.csv");
        assertThat(listOutDirContents()).containsOnly("ACCT.csv", "CAT.csv", "PAY.csv", "TRN.csv");
    }

    @Test
    @DisplayName("dump csv")
    void testDumpCsvOut() throws IOException {
        executeExportCommand("-vv", "--format", "csv");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines("ACCT.csv");
        assertThat(listOutDirContents()).containsOnly("ACCT.csv", "CAT.csv", "PAY.csv", "TRN.csv");
    }

    @Test
    @DisplayName("dump json")
    void testDumpJsonOut() throws IOException {
        executeExportCommand("-vv", "--format", "json");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines("ACCT.json");
        assertThat(listOutDirContents()).containsOnly("ACCT.json", "CAT.json", "PAY.json", "TRN.json");
    }

    @Test
    @DisplayName("dump jsonl")
    void testDumpJsonlOut() throws IOException {
        executeExportCommand("-vv", "--format", "jsonl");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines("ACCT.jsonl");
        assertThat(listOutDirContents()).containsOnly("ACCT.jsonl", "CAT.jsonl", "PAY.jsonl", "TRN.jsonl");
    }

    @Test
    @DisplayName("dump --table ACCT")
    void testDumpTableAcct() throws IOException {
        executeExportCommand("-vv", "--table", "ACCT");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines("ACCT.csv");
        assertThat(listOutDirContents()).containsOnly("ACCT.csv");
    }

    @Test
    @DisplayName("dump --table ACCT --table PAY")
    void testDumpTableAcctPay() throws IOException {
        executeExportCommand("-vv", "--table", "ACCT", "--table", "PAY");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines("ACCT.csv", "PAY.csv");
        assertThat(listOutDirContents()).containsOnly("ACCT.csv", "PAY.csv");
    }

    @Test
    @DisplayName("dump ACCT.csv line count")
    void testDumpTableAcctCsvLineCount() throws IOException {
        executeExportCommand("-vv", "--format", "csv", "--table", "ACCT");

        Path csv = tempOutDir.resolve("ACCT.csv");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines("ACCT.csv");
        assertThat(listOutDirContents()).containsOnly("ACCT.csv");
        assertThat(csv).isRegularFile();

        List<String> lines = CommandTestBase.readAllLines(csv);

        assertThat(lines).hasSize(24);
        assertThat(lines.get(0)).startsWith("hacct,");
    }

    @Test
    @DisplayName("dump PAY.json line count")
    void testDumpTablePayJsonLineCount() throws IOException {
        executeExportCommand("-vv", "--format", "json", "--table", "PAY");

        Path json = tempOutDir.resolve("PAY.json");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines("PAY.json");
        assertThat(listOutDirContents()).containsOnly("PAY.json");
        assertThat(json).isRegularFile();

        List<String> lines = CommandTestBase.readAllLines(json);

        assertThat(lines).hasSize(6931);
        assertThat(lines.get(0)).startsWith("[ {");
        assertThat(lines.get(lines.size() - 1)).isEqualTo("} ]");
    }

    @Test
    @DisplayName("dump ACCT.jsonl line count")
    void testDumpTableAcctJsonlLineCount() throws IOException {
        executeExportCommand("-vv", "--format", "jsonl", "--table", "ACCT");

        Path jsonl = tempOutDir.resolve("ACCT.jsonl");

        assertThat(stdout()).startsWith("Exporting table").containsIgnoringNewLines("ACCT.jsonl");
        assertThat(listOutDirContents()).containsOnly("ACCT.jsonl");
        assertThat(jsonl).isRegularFile();

        List<String> lines = CommandTestBase.readAllLines(jsonl);

        assertThat(lines).hasSize(23);
        assertThat(lines.get(0)).startsWith("{\"hacct\":").endsWith("}");
    }
}
