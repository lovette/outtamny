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

public class PartitionByYearTests extends CategoriesCommandTestBase {

    // ------------------------------------------------------------------------
    // Basic partitions

    @Test
    @DisplayName("categories --by year --out -")
    void testStdoutPartitionYear() {
        executeCategoriesCommand(1, OUT_STDOUT, "--by", "year");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Partitioning must be 'none' when output is to stdout.");
    }

    @Test
    @DisplayName("categories --by year --out FILE")
    void testOutFilePartitionYear() {
        Path outPath = tempOutDir.resolve("categories.csv");

        executeCategoriesCommand(1, outPath, "-vv", "--by", "year");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("The selected partition scheme requires an output directory.");
    }

    @Test
    @DisplayName("categories --by year --out DIRECTORY --format json")
    void testOutDirPartitionYear() throws IOException {
        Path outPath = tempOutDir.resolve("categories 1992.json");

        executeCategoriesCommand("-vv", "--by", "year", "--format", "json");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting categories");
        assertThat(listOutDirContents())
                .hasSize(21)
                .contains(outPath.getFileName().toString(), "categories 1993.json");

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).has(OutputFields.Category.FULLNAME)).isTrue();
        assertThat(rows.get(0).has(OutputFields.Category.AMOUNT_SZ)).isTrue();
    }

    // ------------------------------------------------------------------------
    // Partition year, pivot by account

    @Test
    @DisplayName("categories --by year --pivot account --out DIRECTORY")
    void testOutDirPartitionYearPivotAccount() throws IOException {
        Path outPath = tempOutDir.resolve("categories 2005 by account.json");

        executeCategoriesCommand("-vv", "--by", "year", "--pivot", "account", "--format", "json", "--date", "2005");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting categories");
        assertThat(listOutDirContents()).contains(outPath.getFileName().toString());

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(29);
        assertThat(rows.get(0).has(OutputFields.Category.FULLNAME)).isTrue();
        assertThat(rows.get(0).has("Woodgrove Bank Checking")).isTrue();
    }

    // ------------------------------------------------------------------------
    // Partition year, pivot by year

    @Test
    @DisplayName("categories --by year --pivot year --out DIRECTORY")
    void testOutDirPartitionYearPivotYear() {
        executeCategoriesCommand(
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
    @DisplayName("categories --by year --pivot month --out DIRECTORY")
    void testOutDirPartitionYearPivotMonth() throws IOException {
        Path outPath = tempOutDir.resolve("categories 2005 by month.json");

        executeCategoriesCommand("-vv", "--by", "year", "--pivot", "month", "--format", "json", "--date", "2005");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting categories");
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        List<JsonNode> rows = readJsonRows(outPath);
        assertThat(rows).hasSize(29);
        assertThat(rows.get(0).has(OutputFields.Category.FULLNAME)).isTrue();
        assertThat(rows.get(0).has("2005-12")).isTrue();
    }
}
