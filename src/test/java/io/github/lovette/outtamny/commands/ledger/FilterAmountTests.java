package io.github.lovette.outtamny.commands.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class FilterAmountTests extends LedgerCommandTestBase {

    @Test
    @DisplayName("ledger --account 42 --flow debits --min-amount 100 --date 2005")
    void testFilterFlowDebitMinAmount() {
        executeLedgerCommand(
                OUT_STDOUT, "--account", "42", "--flow", "debits", "--min-amount", "100", "--date", "2005");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(147);
    }

    @Test
    @DisplayName("ledger --account 42 --flow debits --max-amount 1000 --date 2005")
    void testFilterFlowDebitMaxAmount() {
        executeLedgerCommand(
                OUT_STDOUT, "--account", "42", "--flow", "debits", "--max-amount", "1000", "--date", "2005");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(248);
    }

    @Test
    @DisplayName("ledger --account 42 --flow debits --min-amount 100.00 --max-amount 150.00 --date 2005")
    void testFilterFlowDebitMinMaxAmount() {
        executeLedgerCommand(
                OUT_STDOUT,
                "--account",
                "42",
                "--flow",
                "debits",
                "--min-amount",
                "100.00",
                "--max-amount",
                "150.00",
                "--date",
                "2005");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(62);
    }

    @Test
    @DisplayName("ledger --account 42 --flow credits --min-amount 100.00 --max-amount 1000.00 --date 2005")
    void testFilterFlowCreditMinMaxAmount() {
        executeLedgerCommand(
                OUT_STDOUT,
                "--account",
                "42",
                "--flow",
                "credits",
                "--min-amount",
                "100.00",
                "--max-amount",
                "1000.00",
                "--date",
                "2005");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(5);
    }
}
