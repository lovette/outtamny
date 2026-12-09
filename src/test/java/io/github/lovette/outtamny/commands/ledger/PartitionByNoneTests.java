package io.github.lovette.outtamny.commands.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.CommandTestBase;
import io.github.lovette.outtamny.commands.OutputFields;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class PartitionByNoneTests extends LedgerCommandTestBase {
    @Test
    @DisplayName("ledger --by none --out -")
    void testLedgerPartitionNoneStdout() {
        executeLedgerCommand(OUT_STDOUT, "--by", "none");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(4576);
        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Trn.ACCT_NAME) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.AMOUNT));
        assertThat(lines.get(1)).doesNotContain("Opening Balance");
    }

    @Test
    @DisplayName("ledger --by none --out - --running-balance PRIOR")
    void testLedgerPartitionNoneStdoutRunningBalance() {
        executeLedgerCommand(1, OUT_STDOUT, "--by", "none", "--running-balance", "PRIOR");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Running balance requires a single account or partition by 'account'.");
    }

    @Test
    @DisplayName("ledger --by none --out - --running-balance NONE")
    void testLedgerPartitionNoneStdoutNoRunningBalance() {
        executeLedgerCommand(OUT_STDOUT, "--by", "none", "--running-balance", "NONE");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(4576);
        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Trn.ACCT_NAME) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.AMOUNT));
        assertThat(lines.get(1)).doesNotContain("Opening Balance");
    }

    @Test
    @DisplayName("ledger --by none --out - --opening-balance")
    void testLedgerPartitionNoneStdoutOpeningBalance() {
        executeLedgerCommand(1, OUT_STDOUT, "--by", "none", "--opening-balance");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Opening balance requires a single account or partition by 'account'.");
    }

    @Test
    @DisplayName("ledger --by none --out - --no-opening-balance")
    void testLedgerPartitionNoneStdoutNoOpeningBalance() {
        executeLedgerCommand(OUT_STDOUT, "--by", "none", "--no-opening-balance");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(4576);
        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Trn.ACCT_NAME) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.AMOUNT));
        assertThat(lines.get(1)).doesNotContain("Opening Balance");
    }

    @Test
    @DisplayName("ledger --by none --out FILE")
    void testLedgerPartitionNoneFile() throws IOException {
        Path outPath = tempOutDir.resolve("file.csv");

        executeLedgerCommand(outPath, "--by", "none");

        assertThat(stdout()).isEmpty();

        List<String> lines = CommandTestBase.readAllLines(outPath);
        assertThat(lines).hasSize(4576);
        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Trn.ACCT_NAME) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.AMOUNT));
        assertThat(lines.get(1)).doesNotContain("Opening Balance");
    }

    @Test
    @DisplayName("ledger --by none")
    void testPartitionNone() throws IOException {
        String outName = "ledger.csv";
        Path outPath = tempOutDir.resolve(outName);

        executeLedgerCommand("-vv", "--partition-by", "none");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting ledger");
        assertThat(listOutDirContents()).hasSize(1).contains(outName);

        List<String> lines = CommandTestBase.readAllLines(outPath);
        assertThat(lines).hasSize(4576);
        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Trn.ACCT_NAME) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.AMOUNT));
        assertThat(lines.get(1)).doesNotContain("Opening Balance");
    }

    @Test
    @DisplayName("ledger --by none --account-type bank")
    void testPartitionNoneTypeBank() throws IOException {
        String outName = "ledger.csv";
        Path outPath = tempOutDir.resolve(outName);

        executeLedgerCommand("-vv", "--partition-by", "none", "--account-type", "bank");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting ledger");
        assertThat(listOutDirContents()).hasSize(1).contains(outName);

        List<String> lines = CommandTestBase.readAllLines(outPath);
        assertThat(lines).hasSize(3600);
        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Trn.ACCT_NAME) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.AMOUNT));
        assertThat(lines.get(1)).doesNotContain("Opening Balance");
    }

    @Test
    @DisplayName("ledger --by none --account 42")
    void testPartitionNoneSingle() throws IOException {
        String outName = "ledger Woodgrove Bank Checking.csv";
        Path outPath = tempOutDir.resolve(outName);

        executeLedgerCommand("-vv", "--partition-by", "none", "--account", "42");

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
    @DisplayName("ledger --by none --account 42 --no-opening-balance")
    void testPartitionNoneSingleNoOpeningBalance() throws IOException {
        String outName = "ledger Woodgrove Bank Checking.csv";
        Path outPath = tempOutDir.resolve(outName);

        executeLedgerCommand("-vv", "--partition-by", "none", "--account", "42", "--no-opening-balance");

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
    @DisplayName("ledger --by none --account 42 --running-balance NONE")
    void testPartitionNoneSingleNoRunningBalance() throws IOException {
        String outName = "ledger Woodgrove Bank Checking.csv";
        Path outPath = tempOutDir.resolve(outName);

        executeLedgerCommand("-vv", "--partition-by", "none", "--account", "42", "--running-balance", "NONE");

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
    @DisplayName("ledger --by none --account 42 --acount 39")
    void testPartitionNoneDouble() throws IOException {
        executeLedgerCommand("-vv", "--partition-by", "none", "--account", "42", "--account", "39");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting ledger");
        assertThat(listOutDirContents()).hasSize(1).containsOnly("ledger.csv");
    }

    @Test
    @DisplayName("ledger --by none --account 42 --acount 39 --out-template '{account}'")
    void testPartitionNoneDoubleTemplate() {
        executeLedgerCommand(
                1,
                "-vv",
                "--partition-by",
                "none",
                "--account",
                "42",
                "--account",
                "39",
                "--out-template",
                "{account}");

        assertThat(stdout()).isEmpty();
        assertThat(stderr())
                .startsWith("Error resolving file name template: '{account}.{ext}': 'account' is not available.");
    }
}
