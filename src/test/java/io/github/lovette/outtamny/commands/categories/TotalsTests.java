package io.github.lovette.outtamny.commands.categories;

import static io.github.lovette.outtamny.commands.ExportableTests.compareCsvRowsByCol;
import static io.github.lovette.outtamny.commands.ExportableTests.pivotCsvRowsWithKey;
import static io.github.lovette.outtamny.commands.ExportableTests.readCsvRows;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.OutputFields;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class TotalsTests extends CategoriesCommandTestBase {
    @Test
    @DisplayName("Spending by category")
    void testCategoryTotalsSummary() throws IOException {
        // "spending by category.csv" with these options mirrors the Money "Spending by category" report.
        // --fields fullname
        // --category Expense
        // --category '!Expense:Unassigned Split Balance'
        // --flow outflow
        // --account-type '!loan'
        // --totals
        // --pivot account
        Path expectedCsvPath = resourcePath("spending by category.csv");
        List<Map<String, String>> expectedRows = readCsvRows(expectedCsvPath);

        Path outPath = tempOutDir.resolve("categories by account.csv");

        executeCategoriesCommand(
                "-vv",
                "--fields",
                OutputFields.Category.FULLNAME,
                "--format",
                "csv",
                "--category",
                "Expense",
                "--category",
                "!Expense:Unassigned Split Balance",
                "--flow",
                "outflow",
                "--account-type",
                "!loan,!investment",
                "--totals",
                "--pivot",
                "account");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting categories");
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        List<Map<String, String>> actualRows = readCsvRows(outPath);

        assertThat(actualRows).hasSize(expectedRows.size());
        assertThat(actualRows.get(0)).hasSize(expectedRows.get(0).size());

        Map<String, Map<String, String>> expectedPivotedRows =
                pivotCsvRowsWithKey(expectedRows, OutputFields.csv(OutputFields.Category.FULLNAME));
        Map<String, Map<String, String>> actualPivotedRows =
                pivotCsvRowsWithKey(actualRows, OutputFields.csv(OutputFields.Category.FULLNAME));

        // id numbers are not deterministic, so we skip them in the comparison
        compareCsvRowsByCol(expectedPivotedRows, actualPivotedRows, Collections.emptySet());
    }

    @Test
    @DisplayName("Categories by non-investment account")
    void testCategoriesByNonInvestmentAccount() throws IOException {
        Path expectedCsvPath = resourcePath("categories by non-investment account.csv");
        List<Map<String, String>> expectedRows = readCsvRows(expectedCsvPath);

        Path outPath = tempOutDir.resolve("categories by account.csv");

        executeCategoriesCommand(
                "-vv",
                "--fields",
                OutputFields.Category.FULLNAME,
                "--format",
                "csv",
                "--account-type",
                "!investment",
                "--totals",
                "--pivot",
                "account");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting categories");
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        List<Map<String, String>> actualRows = readCsvRows(outPath);

        assertThat(actualRows).hasSize(expectedRows.size());
        assertThat(actualRows.get(0)).hasSize(expectedRows.get(0).size());

        Map<String, Map<String, String>> actualPivotedRows =
                pivotCsvRowsWithKey(actualRows, OutputFields.csv(OutputFields.Category.FULLNAME));
        Map<String, Map<String, String>> expectedPivotedRows =
                pivotCsvRowsWithKey(expectedRows, OutputFields.csv(OutputFields.Category.FULLNAME));

        // id numbers are not deterministic, so we skip them in the comparison
        compareCsvRowsByCol(actualPivotedRows, expectedPivotedRows, Collections.emptySet());
    }
}
