package io.github.lovette.outtamny.commands.accounts;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class UsageTests extends AccountsCommandTestBase {
    @Test
    @DisplayName("accounts no args")
    void testNoArgs() {
        executeCommand(2, "accounts");
        assertThat(stdout()).isEmpty();
        assertThat(stderr())
                .startsWith("Missing required parameter: 'MNYFILE'")
                .containsIgnoringNewLines("Usage: outtamny accounts");
    }

    @Test
    @DisplayName("accounts --help")
    void testHelp() {
        executeCommand("accounts", "--help");
        assertThat(stderr()).isEmpty();
        assertThat(stdout())
                .startsWith("Usage: outtamny accounts")
                .containsIgnoringNewLines("--password:env")
                .containsIgnoringNewLines("--format")
                .containsIgnoringNewLines("--acct")
                .containsIgnoringNewLines("--help");
    }
}
