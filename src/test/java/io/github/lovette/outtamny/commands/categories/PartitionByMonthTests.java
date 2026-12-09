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

public class PartitionByMonthTests extends CategoriesCommandTestBase {

    // ------------------------------------------------------------------------
    // Basic partitions

    @Test
    @DisplayName("categories --by month --out -")
    void testStdoutPartitionMonth() {
        executeCategoriesCommand(1, OUT_STDOUT, "--by", "month");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Partitioning must be 'none' when output is to stdout.");
    }

    @Test
    @DisplayName("categories --by month --out FILE")
    void testOutFilePartitionMonth() {
        Path outPath = tempOutDir.resolve("categories.csv");

        executeCategoriesCommand(1, outPath, "-vv", "--by", "month");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("The selected partition scheme requires an output directory.");
    }

    @Test
    @DisplayName("categories --by month --out DIRECTORY --format json")
    void testOutDirPartitionMonth() throws IOException {
        Path outPath = tempOutDir.resolve("categories 2005-01.json");

        executeCategoriesCommand("-vv", "--by", "month", "--format", "json", "--date", "2005");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting categories");
        assertThat(listOutDirContents())
                .hasSize(12)
                .contains(outPath.getFileName().toString());

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(24);
        assertThat(rows.get(0).has(OutputFields.Category.FULLNAME)).isTrue();
        assertThat(rows.get(0).has(OutputFields.Category.AMOUNT_SZ)).isTrue();
    }

    // ------------------------------------------------------------------------
    // Partition month, pivot by account

    @Test
    @DisplayName("categories --by month --pivot account --out DIRECTORY")
    void testOutDirPartitionMonthPivotAccount() throws IOException {
        Path outPath = tempOutDir.resolve("categories 2005-01 by account.json");

        executeCategoriesCommand("-vv", "--by", "month", "--pivot", "account", "--format", "json", "--date", "2005");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting categories");
        assertThat(listOutDirContents()).contains(outPath.getFileName().toString());

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(24);
        assertThat(rows.get(0).has(OutputFields.Category.FULLNAME)).isTrue();
        assertThat(rows.get(0).has("Woodgrove Bank Checking")).isTrue();
    }

    // ------------------------------------------------------------------------
    // Partition month, pivot by year

    @Test
    @DisplayName("categories --by month --pivot year --out DIRECTORY")
    void testOutDirPartitionMonthPivotYear() {
        executeCategoriesCommand(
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
    @DisplayName("categories --by month --pivot month --out DIRECTORY")
    void testOutDirPartitionMonthPivotMonth() {
        executeCategoriesCommand(
                1, tempOutDir, "-vv", "--by", "month", "--pivot", "month", "--format", "json", "--date", "2005");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Partitioning and pivot cannot both be 'month'");
    }
}
