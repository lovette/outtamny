package io.github.lovette.outtamny.commands.payees;

import static io.github.lovette.outtamny.commands.ExportableTests.readCsvRows;
import static io.github.lovette.outtamny.commands.ExportableTests.readJsonRows;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.CommandTestBase;
import io.github.lovette.outtamny.commands.OutputFields;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

public class PartitionByNoneTests extends PayeesCommandTestBase {

    // ------------------------------------------------------------------------
    // Basic partitions

    @Test
    @DisplayName("payees --by none --out -")
    void testStdoutPartitionNone() {
        executePayeesCommand(OUT_STDOUT, "--by", "none");

        String out = stdout();
        assertThat(stderr()).isEmpty();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(53);
    }

    @Test
    @DisplayName("payees --by none --out FILE")
    void testOutFilePartitionNone() throws IOException {
        Path outPath = tempOutDir.resolve("blah.csv");

        executePayeesCommand(outPath, "-vv", "--by", "none");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting payees");
        assertThat(listOutDirContents())
                .hasSize(1)
                .contains(outPath.getFileName().toString());
    }

    @Test
    @DisplayName("payees --by none --out DIRECTORY")
    void testOutDirPartitionNone() throws IOException {
        Path outPath = tempOutDir.resolve("payees.csv");

        executePayeesCommand("-vv", "--by", "none");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting payees");
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        List<String> lines = CommandTestBase.readAllLines(outPath);
        assertThat(lines).hasSize(53);
        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Payee.NAME) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Payee.AMOUNT_SZ));
    }

    // ------------------------------------------------------------------------
    // Partition none, pivot by account

    @Test
    @DisplayName("payees --by none --pivot account --out -")
    void testStdoutPartitionNonePivotAccount() {
        executePayeesCommand(OUT_STDOUT, "--by", "none", "--pivot", "account");

        String out = stdout();
        assertThat(stderr()).isEmpty();
        assertThat(out).isNotEmpty();

        List<Map<String, String>> rows = readCsvRows(out);
        assertThat(rows).hasSize(52);
        assertThat(rows.get(0)).containsKey(OutputFields.csv(OutputFields.Payee.NAME));
        assertThat(rows.get(0)).containsKey("Woodgrove Bank Checking");
    }

    @Test
    @DisplayName("payees --by none --pivot account --out FILE")
    void testOutFilePartitionNonePivotAccount() throws IOException {
        Path outPath = tempOutDir.resolve("blah.csv");

        executePayeesCommand(outPath, "-vv", "--by", "none", "--pivot", "account");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting payees");
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        List<Map<String, String>> rows = readCsvRows(outPath);
        assertThat(rows).hasSize(52);
        assertThat(rows.get(0)).containsKey(OutputFields.csv(OutputFields.Payee.NAME));
        assertThat(rows.get(0)).containsKey("Woodgrove Bank Checking");
    }

    @Test
    @DisplayName("payees --by none --pivot account --out DIRECTORY")
    void testOutDirPartitionNonePivotAccount() throws IOException {
        Path outPath = tempOutDir.resolve("payees by account.json");

        executePayeesCommand("-vv", "--by", "none", "--pivot", "account", "--format", "json");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting payees");
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(52);
        assertThat(rows.get(0).has(OutputFields.Payee.NAME)).isTrue();
        assertThat(rows.get(0).has("Woodgrove Bank Credit Card")).isTrue();
    }

    @Test
    @DisplayName("payees --pivot account --out DIRECTORY")
    void testOutFilePartitionDefaultPivotAccount() throws IOException {
        Path outPath = tempOutDir.resolve("payees by account.csv");

        executePayeesCommand("-vv", "--pivot", "account");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting payees");
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        List<Map<String, String>> rows = readCsvRows(outPath);
        assertThat(rows).hasSize(52);
    }

    // ------------------------------------------------------------------------
    // Partition none, pivot by year

    @Test
    @DisplayName("payees --by none --pivot year --out DIRECTORY")
    void testOutDirPartitionNonePivotYear() throws IOException {
        Path outPath = tempOutDir.resolve("payees by year.json");

        executePayeesCommand(
                "-vv", "--by", "none", "--pivot", "year", "--format", "json", "--totals", "--category", "expense");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting payees");
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(45);
        assertThat(rows.get(0).has(OutputFields.Payee.NAME)).isTrue();
        assertThat(rows.get(0).has("2002")).isTrue();
        assertThat(rows.get(0).has(OutputFields.FIELD_PIVOT_TOTAL)).isTrue();
    }

    // ------------------------------------------------------------------------
    // Partition none, pivot by month

    @Test
    @DisplayName("payees --by none --pivot month --out DIRECTORY")
    void testOutDirPartitionNonePivotMonth() throws IOException {
        Path outPath = tempOutDir.resolve("payees by month.json");

        executePayeesCommand("-vv", "--by", "none", "--pivot", "month", "--format", "json", "--date", "2005");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting payees");
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(17);
        assertThat(rows.get(0).has(OutputFields.Payee.NAME)).isTrue();
        assertThat(rows.get(0).has("2005-12")).isTrue();
    }
}
