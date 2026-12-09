package io.github.lovette.outtamny.commands.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.CommandTestBase;
import io.github.lovette.outtamny.commands.OutputFields;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class OutTemplateTests extends LedgerCommandTestBase {
    @ParameterizedTest
    @CsvSource({
        "/absolute/path, cannot be an absolute path",
        "../relative/path, cannot contain path traversal",
        "path/, name part cannot be empty",
    })
    void testOutTemplateInvalid(String template, String err) {
        executeLedgerCommand(2, "-vv", "--out-template", template);

        assertThat(stdout()).isEmpty();
        assertThat(stderr())
                .startsWith("There is a problem with '--out-template':")
                .contains(err);
    }

    @Test
    @DisplayName("ledger --out-template ' '")
    void testOutTemplateBlank() {
        executeLedgerCommand(2, "-vv", "--out-template", " ");

        assertThat(stdout()).isEmpty();
        assertThat(stderr())
                .startsWith("There is a problem with '--out-template':")
                .contains("cannot be blank");
    }

    @Test
    @DisplayName("ledger --out-template FILE")
    void testPartitionAccountOutTemplateFile() throws IOException {
        String outName = "Woodgrove Bank Checking ledger.csv";
        Path outPath = tempOutDir.resolve(outName);

        executeLedgerCommand(
                "-vv", "--partition-by", "account", "--account-type", "bank", "--out-template", "{account} ledger.csv");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting ledger");
        assertThat(listOutDirContents()).hasSize(9).contains(outName);

        List<String> lines = CommandTestBase.readAllLines(outPath);
        assertThat(lines).hasSize(3146);
        assertThat(lines.get(0)).startsWith(OutputFields.csv(OutputFields.Trn.CHECK_NUM) + ",");
    }

    @Test
    @DisplayName("ledger --out-template DIRECTORY")
    void testPartitionAccountOutTemplateDir() throws IOException {
        String outName = "Woodgrove Bank Checking";
        Path outPath = tempOutDir.resolve(outName);

        executeLedgerCommand(
                "-vv", "--partition-by", "account", "--account-type", "bank", "--out-template", "{account}/ledger");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting ledger");
        assertThat(listOutDirContents()).hasSize(9).contains(outName + "/");

        List<String> lines = CommandTestBase.readAllLines(outPath.resolve("ledger.csv"));
        assertThat(lines).hasSize(3146);
        assertThat(lines.get(0)).startsWith(OutputFields.csv(OutputFields.Trn.CHECK_NUM) + ",");
    }
}
