package io.github.lovette.outtamny.commands.payees;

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

public class TotalsTests extends PayeesCommandTestBase {
    @Test
    @DisplayName("Spending by category")
    void testCategoryTotalsSummary() throws IOException {
        Path expectedCsvPath = resourcePath("payees by account.csv");
        List<Map<String, String>> expectedRows = readCsvRows(expectedCsvPath);

        Path outPath = tempOutDir.resolve("payees by account.csv");

        executePayeesCommand(
                "-vv",
                "--format",
                "csv",
                "--category",
                "Expense",
                "--category",
                "!Expense:Unassigned Split Balance",
                "--flow",
                "outflow",
                "--account-type",
                "!loan, !investment",
                "--totals",
                "--pivot",
                "account");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting payees");
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        List<Map<String, String>> actualRows = readCsvRows(outPath);

        assertThat(actualRows).hasSize(expectedRows.size());
        assertThat(actualRows.get(0)).hasSize(expectedRows.get(0).size());

        Map<String, Map<String, String>> expectedPivotedRows =
                pivotCsvRowsWithKey(expectedRows, OutputFields.csv(OutputFields.Payee.NAME));
        Map<String, Map<String, String>> actualPivotedRows =
                pivotCsvRowsWithKey(actualRows, OutputFields.csv(OutputFields.Payee.NAME));

        // id numbers are not deterministic, so we skip them in the comparison
        compareCsvRowsByCol(expectedPivotedRows, actualPivotedRows, Collections.emptySet());
    }
}
