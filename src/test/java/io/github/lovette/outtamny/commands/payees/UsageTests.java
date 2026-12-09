package io.github.lovette.outtamny.commands.payees;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class UsageTests extends PayeesCommandTestBase {
    @Test
    @DisplayName("payees no args")
    void testNoArgs() {
        executeCommand(2, "payees");
        assertThat(stdout()).isEmpty();
        assertThat(stderr())
                .startsWith("Missing required parameter: 'MNYFILE'")
                .containsIgnoringNewLines("Usage: outtamny payees");
    }

    @Test
    @DisplayName("payees --help")
    void testHelp() {
        executeCommand("payees", "--help");
        assertThat(stderr()).isEmpty();
        assertThat(stdout())
                .startsWith("Usage: outtamny payees")
                .containsIgnoringNewLines("--password:env")
                .containsIgnoringNewLines("--format")
                .containsIgnoringNewLines("--acct")
                .containsIgnoringNewLines("--help");
    }
}
