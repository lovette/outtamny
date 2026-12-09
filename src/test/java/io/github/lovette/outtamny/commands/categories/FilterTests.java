package io.github.lovette.outtamny.commands.categories;

import static io.github.lovette.outtamny.commands.ExportableTests.readCsvRows;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class FilterTests extends CategoriesCommandTestBase {

    // ------------------------------------------------------------------------
    // Category

    @Test
    @DisplayName("categories --category EXPENSE --category '!EXPENSE'")
    void testFilterCategoryNoneSelected() {
        Path outPath = tempOutDir.resolve("categories .csv");

        executeCategoriesCommand(1, outPath, "-vv", "--category", "expense", "--category", "!expense");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("No categories are selected.");
    }

    @Test
    @DisplayName("categories --category EXPENSE --category '!Car Payment'")
    void testFilterCategorySingle() throws IOException {
        Path outPath = tempOutDir.resolve("categories.csv");

        executeCategoriesCommand("-vv", "--category", "expense", "--category", "!Car Payment");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting categories");
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        List<Map<String, String>> rows = readCsvRows(outPath);
        assertThat(rows).hasSize(36);
    }

    // ------------------------------------------------------------------------
    // Account name

    @Test
    @DisplayName("categories --account-type bank --account '!Woodgrove Bank Checking'")
    void testFilterExcludeAccountName() throws IOException {
        Path outPath = tempOutDir.resolve("categories.csv");

        executeCategoriesCommand("-vv", "--account-type", "bank", "--account", "!Woodgrove Bank Checking");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting categories");
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        List<Map<String, String>> rows = readCsvRows(outPath);
        assertThat(rows).hasSize(16);
    }

    // ------------------------------------------------------------------------
    // Account type

    @Test
    @DisplayName("categories --account-type bank --account-type '!bank'")
    void testFilterExcludeAccountTypeNoneSelected() {
        Path outPath = tempOutDir.resolve("categories.csv");

        executeCategoriesCommand(1, outPath, "-vv", "--account-type", "bank", "--account-type", "!bank");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("No accounts match all filter criteria.");
    }

    @Test
    @DisplayName("categories --account-type bank --account '!42'")
    void testFilterExcludeAccountById() throws IOException {
        Path outPath = tempOutDir.resolve("categories.csv");

        executeCategoriesCommand("-vv", "--account-type", "bank", "--account", "!42");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting categories");
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        List<Map<String, String>> rows = readCsvRows(outPath);
        assertThat(rows).hasSize(16);
    }

    // ------------------------------------------------------------------------
    // Account status

    @Test
    @DisplayName("categories --account-status closed")
    void testFilterAccountClosed() {
        Path outPath = tempOutDir.resolve("categories.csv");

        executeCategoriesCommand(1, outPath, "-vv", "--account-status", "closed");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("No accounts match all filter criteria.");
    }

    @Test
    @DisplayName("categories --account-status closed --account '42'")
    void testFilterAccountClosedButOne() throws IOException {
        Path outPath = tempOutDir.resolve("categories.csv");

        executeCategoriesCommand("-vv", "--account-status", "closed", "--account", "42");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting categories");
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        List<Map<String, String>> rows = readCsvRows(outPath);
        assertThat(rows).hasSize(29);
    }
}
