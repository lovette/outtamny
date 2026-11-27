package io.github.lovette.outtamny.commands.dump;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class BasicTests extends DumpCommandTestBase {
    @Test
    @DisplayName("dump no args")
    void testNoArgs() {
        executeCommand(2, "dump");
        assertThat(stdout()).isEmpty();
        assertThat(stderr())
                .startsWith("Missing required parameter: 'MNYFILE'")
                .containsIgnoringNewLines("Usage: outtamny dump");
    }

    @Test
    @DisplayName("dump --help")
    void testHelp() {
        executeCommand("dump", "--help");
        assertThat(stderr()).isEmpty();
        assertThat(stdout())
                .startsWith("Usage: outtamny dump")
                .containsIgnoringNewLines("--password:env")
                .containsIgnoringNewLines("--format")
                .containsIgnoringNewLines("--table")
                .containsIgnoringNewLines("--help");
    }
}
