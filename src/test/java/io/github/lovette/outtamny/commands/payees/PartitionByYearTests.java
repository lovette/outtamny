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

public class PartitionByYearTests extends PayeesCommandTestBase {

    // ------------------------------------------------------------------------
    // Basic partitions

    @Test
    @DisplayName("payees --by year --out -")
    void testStdoutPartitionYear() {
        executePayeesCommand(1, OUT_STDOUT, "--by", "year");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Partitioning must be 'none' when output is to stdout.");
    }

    @Test
    @DisplayName("payees --by year --out FILE")
    void testOutFilePartitionYear() {
        Path outPath = tempOutDir.resolve("payees.csv");

        executePayeesCommand(1, outPath, "-vv", "--by", "year");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("The selected partition scheme requires an output directory.");
    }

    @Test
    @DisplayName("payees --by year --out DIRECTORY --format json")
    void testOutDirPartitionYear() throws IOException {
        Path outPath = tempOutDir.resolve("payees 1992.json");

        executePayeesCommand("-vv", "--by", "year", "--format", "json");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting payees");
        assertThat(listOutDirContents())
                .hasSize(21)
                .contains(outPath.getFileName().toString(), "payees 1993.json");

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).has(OutputFields.Payee.NAME)).isTrue();
        assertThat(rows.get(0).has(OutputFields.Payee.AMOUNT_SZ)).isTrue();
    }

    // ------------------------------------------------------------------------
    // Partition year, pivot by account

    @Test
    @DisplayName("payees --by year --pivot account --out DIRECTORY")
    void testOutDirPartitionYearPivotAccount() throws IOException {
        Path outPath = tempOutDir.resolve("payees 2005 by account.json");

        executePayeesCommand("-vv", "--by", "year", "--pivot", "account", "--format", "json", "--date", "2005");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting payees");
        assertThat(listOutDirContents()).contains(outPath.getFileName().toString());

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(17);
        assertThat(rows.get(0).has(OutputFields.Payee.NAME)).isTrue();
        assertThat(rows.get(0).has("Woodgrove Bank Checking")).isTrue();
    }

    // ------------------------------------------------------------------------
    // Partition year, pivot by year

    @Test
    @DisplayName("payees --by year --pivot year --out DIRECTORY")
    void testOutDirPartitionYearPivotYear() {
        executePayeesCommand(
                1,
                tempOutDir,
                "-vv",
                "--by",
                "year",
                "--pivot",
                "year",
                "--format",
                "json",
                "--totals",
                "--category",
                "expense");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Partitioning and pivot cannot both be 'year'");
    }

    // ------------------------------------------------------------------------
    // Partition year, pivot by month

    @Test
    @DisplayName("payees --by year --pivot month --out DIRECTORY")
    void testOutDirPartitionYearPivotMonth() throws IOException {
        Path outPath = tempOutDir.resolve("payees 2005 by month.json");

        executePayeesCommand("-vv", "--by", "year", "--pivot", "month", "--format", "json", "--date", "2005");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting payees");
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(17);
        assertThat(rows.get(0).has(OutputFields.Payee.NAME)).isTrue();
        assertThat(rows.get(0).has("2005-12")).isTrue();
    }
}
