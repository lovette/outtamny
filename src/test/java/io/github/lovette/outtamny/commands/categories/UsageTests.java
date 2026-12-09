package io.github.lovette.outtamny.commands.categories;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class UsageTests extends CategoriesCommandTestBase {
    @Test
    @DisplayName("categories no args")
    void testNoArgs() {
        executeCommand(2, "categories");
        assertThat(stdout()).isEmpty();
        assertThat(stderr())
                .startsWith("Missing required parameter: 'MNYFILE'")
                .containsIgnoringNewLines("Usage: outtamny categories");
    }

    @Test
    @DisplayName("categories --help")
    void testHelp() {
        executeCommand("categories", "--help");
        assertThat(stderr()).isEmpty();
        assertThat(stdout())
                .startsWith("Usage: outtamny categories")
                .containsIgnoringNewLines("--password:env")
                .containsIgnoringNewLines("--format")
                .containsIgnoringNewLines("--acct")
                .containsIgnoringNewLines("--help");
    }
}
