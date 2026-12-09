package io.github.lovette.outtamny.commands.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.CommandTestBase;
import io.github.lovette.outtamny.commands.OutputFields;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class PartitionByAccountTests extends LedgerCommandTestBase {
    @Test
    @DisplayName("ledger --by account --out -")
    void testLedgerStdoutTooManyAccounts() {
        executeLedgerCommand(1, OUT_STDOUT, "--by", "account");

        assertThat(stdout()).isEmpty();
        assertThat(stderr())
                .startsWith("The selected partition scheme requires a single account or an output directory.");
    }

    @Test
    @DisplayName("ledger --by account --out FILE")
    void testLedgerFileNotAllowed() {
        Path outPath = tempOutDir.resolve("file.csv");

        executeLedgerCommand(1, outPath, "--by", "account");

        assertThat(stdout()).isEmpty();
        assertThat(stderr())
                .startsWith("The selected partition scheme requires a single account or an output directory.");
    }

    @Test
    @DisplayName("ledger --by account")
    void testPartitionAccount() throws IOException {
        String outName = "ledger Woodgrove Bank Checking.csv";
        Path outPath = tempOutDir.resolve(outName);

        executeLedgerCommand("-vv", "--partition-by", "account");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting ledger");
        assertThat(listOutDirContents()).hasSize(23).contains(outName);

        List<String> lines = CommandTestBase.readAllLines(outPath);
        assertThat(lines).hasSize(3146);
        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Trn.CHECK_NUM) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.BALANCE));
        assertThat(lines.get(1)).contains(",\"Opening Balance as of 12/30/2001\"");
    }

    @Test
    @DisplayName("ledger --by account --account-type bank")
    void testPartitionAccountTypeBank() throws IOException {
        String outName = "ledger Woodgrove Bank Checking.csv";
        Path outPath = tempOutDir.resolve(outName);

        executeLedgerCommand("-vv", "--partition-by", "account", "--account-type", "bank", "--running-balance", "none");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting ledger");
        assertThat(listOutDirContents()).hasSize(9).contains(outName);

        List<String> lines = CommandTestBase.readAllLines(outPath);
        assertThat(lines).hasSize(3146);
        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Trn.CHECK_NUM) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.AMOUNT));
        assertThat(lines.get(1)).contains(",\"Opening Balance as of 12/30/2001\"");
    }

    @Test
    @DisplayName("ledger --by account --account 42")
    void testPartitionAccountSingle() throws IOException {
        String outName = "ledger Woodgrove Bank Checking.csv";
        Path outPath = tempOutDir.resolve(outName);

        executeLedgerCommand("-vv", "--partition-by", "account", "--account", "42");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting ledger");
        assertThat(listOutDirContents()).hasSize(1).contains(outName);

        List<String> lines = CommandTestBase.readAllLines(outPath);
        assertThat(lines).hasSize(3146);
        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Trn.CHECK_NUM) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.BALANCE));
        assertThat(lines.get(1)).contains(",\"Opening Balance as of 12/30/2001\"");
    }

    @Test
    @DisplayName("ledger --by account --account 42 --no-opening-balance")
    void testPartitionAccountSingleNoOpeningBalance() throws IOException {
        String outName = "ledger Woodgrove Bank Checking.csv";
        Path outPath = tempOutDir.resolve(outName);

        executeLedgerCommand("-vv", "--partition-by", "account", "--account", "42", "--no-opening-balance");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting ledger");
        assertThat(listOutDirContents()).hasSize(1).contains(outName);

        List<String> lines = CommandTestBase.readAllLines(outPath);
        assertThat(lines).hasSize(3145);
        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Trn.CHECK_NUM) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.BALANCE));
        assertThat(lines.get(1)).doesNotContain(",\"Opening Balance as of 12/30/2001\"");
    }

    @Test
    @DisplayName("ledger --by account --account 42 --running-balance NONE")
    void testPartitionAccountSingleNoRunningBalance() throws IOException {
        String outName = "ledger Woodgrove Bank Checking.csv";
        Path outPath = tempOutDir.resolve(outName);

        executeLedgerCommand("-vv", "--partition-by", "account", "--account", "42", "--running-balance", "NONE");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting ledger");
        assertThat(listOutDirContents()).hasSize(1).contains(outName);

        List<String> lines = CommandTestBase.readAllLines(outPath);
        assertThat(lines).hasSize(3146);
        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Trn.CHECK_NUM) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.AMOUNT));
        assertThat(lines.get(1)).contains(",\"Opening Balance as of 12/30/2001\"");
    }

    @Test
    @DisplayName("ledger --by account --account 42 --acount 39")
    void testPartitionAccountDouble() throws IOException {
        executeLedgerCommand("-vv", "--partition-by", "account", "--account", "42", "--account", "39");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting ledger");
        assertThat(listOutDirContents())
                .hasSize(2)
                .containsOnly("ledger Woodgrove Bank Checking.csv", "ledger Woodgrove Bank Credit Card.csv");
    }

    @Test
    @DisplayName("ledger --by account --account 42 --acount 39 --out-template '{account}'")
    void testPartitionAccountDoubleTemplate() throws IOException {
        executeLedgerCommand(
                "-vv",
                "--partition-by",
                "account",
                "--account",
                "42",
                "--account",
                "39",
                "--out-template",
                "{account}");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting ledger");
        assertThat(listOutDirContents())
                .hasSize(2)
                .containsOnly("Woodgrove Bank Checking.csv", "Woodgrove Bank Credit Card.csv");
    }
}
