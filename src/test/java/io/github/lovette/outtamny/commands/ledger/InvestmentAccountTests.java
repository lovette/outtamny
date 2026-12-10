package io.github.lovette.outtamny.commands.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.CommandTestBase;
import io.github.lovette.outtamny.commands.OutputFields;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class InvestmentAccountTests extends LedgerCommandTestBase {

    // ------------------------------------------------------------------------
    // Stdout

    @Test
    @DisplayName("ledger --account 72")
    void testSingleInvestmentAccountStdout() {
        executeLedgerCommand(OUT_STDOUT, "--account", "72");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(12);

        // Single investment account should have default investments columns
        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Trn.DATE_SZ) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.INV_AMOUNT_SZ));
    }

    @Test
    @DisplayName("ledger --account 72 --account 2")
    void testDuoInvestmentAccountStdout() {
        executeLedgerCommand(OUT_STDOUT, "--account", "72", "--account", "2");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(56);

        // Two investment accounts should have default investments columns
        // plus one for the account name.
        assertThat(lines.get(0))
                .contains(OutputFields.csv(OutputFields.Trn.INV_NAME) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.INV_AMOUNT_SZ));
    }

    @Test
    @DisplayName("ledger --account-type investment")
    void testInvestmentAccountTypeStdout() {
        executeLedgerCommand(OUT_STDOUT, "--account-type", "investment");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(104);

        // Two investment accounts should have default investments columns
        // plus one for the account name.
        assertThat(lines.get(0))
                .contains(OutputFields.csv(OutputFields.Trn.INV_NAME) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.INV_AMOUNT_SZ));
    }

    @Test
    @DisplayName("ledger --account 2 --account 3")
    void testInvestmentAndCashAccountStdout() {
        executeLedgerCommand(OUT_STDOUT, "--account", "2", "--account", "3");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(89);

        // Mixed accounts should have default ledger columns
        // plus one for the account name.
        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Trn.ACCT_NAME) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.AMOUNT));
    }

    // ------------------------------------------------------------------------
    // TempDir

    @Test
    @DisplayName("ledger --account 72")
    void testSingleInvestmentAccountDir() throws IOException {
        executeLedgerCommand("-vv", "--account", "72");

        String outNameInv1 = "ledger Charlie & May’s Joint Investment.csv";

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting ledger");
        assertThat(listOutDirContents()).containsOnly(outNameInv1);

        // Investment account should have investment ledger columns.
        Path outPathInv = tempOutDir.resolve(outNameInv1);
        List<String> lines = CommandTestBase.readAllLines(outPathInv);
        assertThat(lines).hasSize(12);
        assertThat(lines.get(0))
                .contains(OutputFields.csv(OutputFields.Trn.INV_NAME) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.INV_AMOUNT_SZ));
    }

    @Test
    @DisplayName("ledger --account 72 --account 2")
    void testDuoInvestmentAccountDir() throws IOException {
        executeLedgerCommand("-vv", "--account", "72", "--account", "2");

        String outNameInv1 = "ledger Woodgrove Investments.csv";
        String outNameInv2 = "ledger Charlie & May’s Joint Investment.csv";

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting ledger");
        assertThat(listOutDirContents()).containsOnly(outNameInv1, outNameInv2);

        // Investment account should have investment ledger columns.
        Path outPathInv = tempOutDir.resolve(outNameInv1);
        List<String> lines = CommandTestBase.readAllLines(outPathInv);
        assertThat(lines).hasSize(45);
        assertThat(lines.get(0))
                .contains(OutputFields.csv(OutputFields.Trn.INV_NAME) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.INV_AMOUNT_SZ));

        // Cash account should have default ledger columns.
        Path outPathCash = tempOutDir.resolve(outNameInv2);
        lines = CommandTestBase.readAllLines(outPathCash);
        assertThat(lines).hasSize(12);
        assertThat(lines.get(0))
                .contains(OutputFields.csv(OutputFields.Trn.INV_NAME) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.INV_AMOUNT_SZ));
    }

    @Test
    @DisplayName("ledger --account 2 --account 3")
    void testInvestmentAndCashAccountDir() throws IOException {
        executeLedgerCommand("-vv", "--account", "2", "--account", "3");

        String outNameInv = "ledger Woodgrove Investments.csv";
        String outNameCash = "ledger Woodgrove Investments (Cash).csv";

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Exporting ledger");
        assertThat(listOutDirContents()).containsOnly(outNameInv, outNameCash);

        // Investment account should have investment ledger columns.
        Path outPathInv = tempOutDir.resolve(outNameInv);
        List<String> lines = CommandTestBase.readAllLines(outPathInv);
        assertThat(lines).hasSize(45);
        assertThat(lines.get(0))
                .contains(OutputFields.csv(OutputFields.Trn.INV_NAME) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.INV_AMOUNT_SZ));

        // Cash account should have default ledger columns.
        Path outPathCash = tempOutDir.resolve(outNameCash);
        lines = CommandTestBase.readAllLines(outPathCash);
        assertThat(lines).hasSize(46);
        assertThat(lines.get(0))
                .contains(OutputFields.csv(OutputFields.Trn.PAYEE) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.BALANCE));
    }
}
