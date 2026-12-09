package io.github.lovette.outtamny.commands.categories;

import static io.github.lovette.outtamny.commands.ExportableTests.readJsonRows;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.OutputFields;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

public class PartitionByAccountTests extends CategoriesCommandTestBase {

    // ------------------------------------------------------------------------
    // Basic partitions

    @Test
    @DisplayName("categories --by account --out -")
    void testStdoutPartitionAccount() {
        executeCategoriesCommand(1, OUT_STDOUT, "--by", "account");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Partitioning must be 'none' when output is to stdout.");
    }

    @Test
    @DisplayName("categories --by account --out FILE")
    void testOutFilePartitionAccount() {
        Path outPath = tempOutDir.resolve("categories.csv");

        executeCategoriesCommand(1, outPath, "-vv", "--by", "account");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("The selected partition scheme requires an output directory.");
    }

    @Test
    @DisplayName("categories --by account --out DIRECTORY --format json")
    void testOutDirPartitionAccount() throws IOException {
        Path outPath = tempOutDir.resolve("Woodgrove Bank Checking.json");

        executeCategoriesCommand("-vv", "--by", "account", "--format", "json", "--out-template", "{by.account}");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting categories");
        assertThat(listOutDirContents())
                .hasSize(19)
                .contains(outPath.getFileName().toString());

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(29);
        assertThat(rows.get(0).has(OutputFields.Category.FULLNAME)).isTrue();
        assertThat(rows.get(0).has(OutputFields.Category.AMOUNT_SZ)).isTrue();
    }

    // ------------------------------------------------------------------------
    // Partition account, pivot by account

    @Test
    @DisplayName("categories --by account --pivot account --out DIRECTORY")
    void testOutDirPartitionAccountPivotAccount() {
        executeCategoriesCommand(1, tempOutDir, "-vv", "--by", "account", "--pivot", "account", "--format", "json");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Partitioning and pivot cannot both be 'account'");
    }

    // ------------------------------------------------------------------------
    // Partition account, pivot by year

    @Test
    @DisplayName("categories --by account --pivot year --out DIRECTORY")
    void testOutDirPartitionAccountPivotYear() throws IOException {
        Path outPath = tempOutDir.resolve("categories Woodgrove Bank Checking by year.json");

        executeCategoriesCommand(
                "-vv", "--by", "account", "--pivot", "year", "--format", "json", "--totals", "--category", "expense");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting categories");
        assertThat(listOutDirContents()).contains(outPath.getFileName().toString());

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(22);
        assertThat(rows.get(0).has(OutputFields.Category.FULLNAME)).isTrue();
        assertThat(rows.get(0).has("2002")).isTrue();
        assertThat(rows.get(0).has(OutputFields.FIELD_PIVOT_TOTAL)).isTrue();
    }

    // ------------------------------------------------------------------------
    // Partition account, pivot by month

    @Test
    @DisplayName("categories --by account --pivot month --out DIRECTORY")
    void testOutDirPartitionAccountPivotMonth() throws IOException {
        Path outPath = tempOutDir.resolve("categories Woodgrove Bank Checking by month.json");

        executeCategoriesCommand("-vv", "--by", "account", "--pivot", "month", "--format", "json", "--date", "2005");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting categories");
        assertThat(listOutDirContents()).contains(outPath.getFileName().toString());

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(22);
        assertThat(rows.get(0).has(OutputFields.Category.FULLNAME)).isTrue();
        assertThat(rows.get(0).has("2005-12")).isTrue();
    }
}
