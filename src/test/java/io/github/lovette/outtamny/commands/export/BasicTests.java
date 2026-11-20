package io.github.lovette.outtamny.commands.export;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class BasicTests extends ExportCommandTestBase {
    @Test
    @DisplayName("export no args")
    void testNoArgs() {
        executeCommand(2, "export");
        assertThat(stdout()).isEmpty();
        assertThat(stderr())
                .startsWith("Missing required parameter: 'MNYFILE'")
                .containsIgnoringNewLines("Usage: outtamny export");
    }

    @Test
    @DisplayName("export --help")
    void testHelp() {
        executeCommand("export", "--help");
        assertThat(stderr()).isEmpty();
        assertThat(stdout())
                .startsWith("Usage: outtamny export")
                .containsIgnoringNewLines("--password:env")
                .containsIgnoringNewLines("--format")
                .containsIgnoringNewLines("--table")
                .containsIgnoringNewLines("--help");
    }
}
