package io.github.lovette.outtamny.commands.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class UsageTests extends LedgerCommandTestBase {
    @Test
    @DisplayName("ledger no args")
    void testNoArgs() {
        executeCommand(2, "ledger");
        assertThat(stdout()).isEmpty();
        assertThat(stderr())
                .startsWith("Missing required parameter: 'MNYFILE'")
                .containsIgnoringNewLines("Usage: outtamny ledger");
    }

    @Test
    @DisplayName("ledger --help")
    void testHelp() {
        executeCommand("ledger", "--help");
        assertThat(stderr()).isEmpty();
        assertThat(stdout())
                .startsWith("Usage: outtamny ledger")
                .containsIgnoringNewLines("--password:env")
                .containsIgnoringNewLines("--format")
                .containsIgnoringNewLines("--acct")
                .containsIgnoringNewLines("--help");
    }
}
