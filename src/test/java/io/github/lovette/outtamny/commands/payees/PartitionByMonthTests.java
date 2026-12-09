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

public class PartitionByMonthTests extends PayeesCommandTestBase {

    // ------------------------------------------------------------------------
    // Basic partitions

    @Test
    @DisplayName("payees --by month --out -")
    void testStdoutPartitionMonth() {
        executePayeesCommand(1, OUT_STDOUT, "--by", "month");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Partitioning must be 'none' when output is to stdout.");
    }

    @Test
    @DisplayName("payees --by month --out FILE")
    void testOutFilePartitionMonth() {
        Path outPath = tempOutDir.resolve("payees.csv");

        executePayeesCommand(1, outPath, "-vv", "--by", "month");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("The selected partition scheme requires an output directory.");
    }

    @Test
    @DisplayName("payees --by month --out DIRECTORY --format json")
    void testOutDirPartitionMonth() throws IOException {
        Path outPath = tempOutDir.resolve("payees 2005-01.json");

        executePayeesCommand("-vv", "--by", "month", "--format", "json", "--date", "2005");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting payees");
        assertThat(listOutDirContents())
                .hasSize(12)
                .contains(outPath.getFileName().toString());

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(13);
        assertThat(rows.get(0).has(OutputFields.Payee.NAME)).isTrue();
        assertThat(rows.get(0).has(OutputFields.Payee.AMOUNT_SZ)).isTrue();
    }

    // ------------------------------------------------------------------------
    // Partition month, pivot by account

    @Test
    @DisplayName("payees --by month --pivot account --out DIRECTORY")
    void testOutDirPartitionMonthPivotAccount() throws IOException {
        Path outPath = tempOutDir.resolve("payees 2005-01 by account.json");

        executePayeesCommand("-vv", "--by", "month", "--pivot", "account", "--format", "json", "--date", "2005");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting payees");
        assertThat(listOutDirContents()).contains(outPath.getFileName().toString());

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(13);
        assertThat(rows.get(0).has(OutputFields.Payee.NAME)).isTrue();
        assertThat(rows.get(0).has("Woodgrove Bank Checking")).isTrue();
    }

    // ------------------------------------------------------------------------
    // Partition month, pivot by year

    @Test
    @DisplayName("payees --by month --pivot year --out DIRECTORY")
    void testOutDirPartitionMonthPivotYear() {
        executePayeesCommand(
                1,
                tempOutDir,
                "-vv",
                "--by",
                "month",
                "--pivot",
                "year",
                "--format",
                "json",
                "--totals",
                "--category",
                "expense",
                "--date",
                "2005");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Cannot partition by 'month' and pivot by 'year'");
    }

    // ------------------------------------------------------------------------
    // Partition month, pivot by month

    @Test
    @DisplayName("payees --by month --pivot month --out DIRECTORY")
    void testOutDirPartitionMonthPivotMonth() {
        executePayeesCommand(
                1, tempOutDir, "-vv", "--by", "month", "--pivot", "month", "--format", "json", "--date", "2005");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Partitioning and pivot cannot both be 'month'");
    }
}
