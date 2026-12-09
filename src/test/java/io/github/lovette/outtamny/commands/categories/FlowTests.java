package io.github.lovette.outtamny.commands.categories;

import static io.github.lovette.outtamny.commands.ExportableTests.readCsvRows;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class FlowTests extends CategoriesCommandTestBase {

    @Test
    @DisplayName("categories --flow debits --category expense --pivot account --out DIRECTORY")
    void testFlowDebitsExpensePivotAccount() throws IOException {
        Path outPath = tempOutDir.resolve("categories by account.csv");

        executeCategoriesCommand("-vv", "--flow", "debits", "--category", "expense", "--pivot", "account");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting categories");
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        List<Map<String, String>> rows = readCsvRows(outPath);
        assertThat(rows).hasSize(37);
    }

    @Test
    @DisplayName("categories --flow credits --category expense --pivot account --out DIRECTORY")
    void testFlowCreditsExpensePivotAccount() throws IOException {
        Path outPath = tempOutDir.resolve("categories by account.csv");

        executeCategoriesCommand("-vv", "--flow", "credits", "--category", "expense", "--pivot", "account");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting categories");
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        List<Map<String, String>> rows = readCsvRows(outPath);
        assertThat(rows).hasSize(4);
    }
}
