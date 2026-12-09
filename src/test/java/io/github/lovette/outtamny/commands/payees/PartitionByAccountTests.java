package io.github.lovette.outtamny.commands.payees;

import static io.github.lovette.outtamny.commands.ExportableTests.readJsonRows;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.OutputFields;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

public class PartitionByAccountTests extends PayeesCommandTestBase {

    // ------------------------------------------------------------------------
    // Basic partitions

    @Test
    @DisplayName("payees --by account --out -")
    void testStdoutPartitionAccount() {
        executePayeesCommand(1, OUT_STDOUT, "--by", "account");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Partitioning must be 'none' when output is to stdout.");
    }

    @Test
    @DisplayName("payees --by account --out FILE")
    void testOutFilePartitionAccount() {
        Path outPath = tempOutDir.resolve("payees.csv");

        executePayeesCommand(1, outPath, "-vv", "--by", "account");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("The selected partition scheme requires an output directory.");
    }

    @Test
    @DisplayName("payees --by account --out DIRECTORY --format json")
    void testOutDirPartitionAccount() throws IOException {
        Path outPath = tempOutDir.resolve("Woodgrove Bank Checking.json");

        executePayeesCommand("-vv", "--by", "account", "--format", "json", "--out-template", "{by.account}");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting payees");
        assertThat(listOutDirContents())
                .hasSize(19)
                .contains(outPath.getFileName().toString());

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(27);
        assertThat(rows.get(0).has(OutputFields.Payee.NAME)).isTrue();
        assertThat(rows.get(0).has(OutputFields.Payee.AMOUNT_SZ)).isTrue();
    }

    // ------------------------------------------------------------------------
    // Partition account, pivot by account

    @Test
    @DisplayName("payees --by account --pivot account --out DIRECTORY")
    void testOutDirPartitionAccountPivotAccount() {
        executePayeesCommand(1, tempOutDir, "-vv", "--by", "account", "--pivot", "account", "--format", "json");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Partitioning and pivot cannot both be 'account'");
    }

    // ------------------------------------------------------------------------
    // Partition account, pivot by year

    @Test
    @DisplayName("payees --by account --pivot year --out DIRECTORY")
    void testOutDirPartitionAccountPivotYear() throws IOException {
        Path outPath = tempOutDir.resolve("payees Woodgrove Bank Checking by year.json");

        executePayeesCommand(
                "-vv", "--by", "account", "--pivot", "year", "--format", "json", "--totals", "--category", "expense");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting payees");
        assertThat(listOutDirContents()).contains(outPath.getFileName().toString());

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(22);
        assertThat(rows.get(0).has(OutputFields.Payee.NAME)).isTrue();
        assertThat(rows.get(0).has("2002")).isTrue();
        assertThat(rows.get(0).has(OutputFields.FIELD_PIVOT_TOTAL)).isTrue();
    }

    // ------------------------------------------------------------------------
    // Partition account, pivot by month

    @Test
    @DisplayName("payees --by account --pivot month --out DIRECTORY")
    void testOutDirPartitionAccountPivotMonth() throws IOException {
        Path outPath = tempOutDir.resolve("payees Woodgrove Bank Checking by month.json");

        executePayeesCommand("-vv", "--by", "account", "--pivot", "month", "--format", "json", "--date", "2005");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting payees");
        assertThat(listOutDirContents()).contains(outPath.getFileName().toString());

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(17);
        assertThat(rows.get(0).has(OutputFields.Payee.NAME)).isTrue();
        assertThat(rows.get(0).has("2005-12")).isTrue();
    }
}
