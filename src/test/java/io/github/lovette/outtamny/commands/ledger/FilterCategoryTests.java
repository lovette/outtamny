package io.github.lovette.outtamny.commands.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.CommandTestBase;
import io.github.lovette.outtamny.commands.OutputFields;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class FilterCategoryTests extends LedgerCommandTestBase {
    @Test
    @DisplayName("ledger --category ' '")
    void testFilterCategoryBlank() {
        executeLedgerCommand(1, "-vv", "--category", " ");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("There is a problem with '--category':").contains("cannot be blank");
    }

    @Test
    @DisplayName("ledger --category a:b:c:d")
    void testFilterCategoryTooDeep() {
        executeLedgerCommand(1, "-vv", "--category", "a:b:c:d");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("There is a problem with '--category':").endsWith("No such category.");
    }

    @Test
    @DisplayName("ledger --category ambiguous")
    void testFilterCategoryAmbiguous() {
        executeLedgerCommand(1, "-vv", "--category", "Woodgrove Bank Checking");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("There is a problem with '--category':").contains("is ambiguous");
    }

    @Test
    @DisplayName("ledger --category EXPEnSE")
    void testFilterCategoryTopmostStdout() {
        executeLedgerCommand(OUT_STDOUT, "--category", "EXPEnSE");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(2046);
        assertThat(lines.get(0)).startsWith(OutputFields.csv(OutputFields.Trn.ACCT_NAME) + ",");
    }

    @Test
    @DisplayName("ledger --category income --out FILE")
    void testFilterCategoryTopmostFile() throws IOException {
        String outName = "Test.csv";
        Path outPath = tempOutDir.resolve(outName);

        executeLedgerCommand(outPath, "-vv", "--category", "income");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting ledger").endsWith(outName + "'.");
        assertThat(listOutDirContents()).hasSize(1).contains(outName);

        List<String> lines = CommandTestBase.readAllLines(outPath);
        assertThat(lines).hasSize(591);
        assertThat(lines.get(0)).startsWith(OutputFields.csv(OutputFields.Trn.ACCT_NAME) + ",");
    }
}
