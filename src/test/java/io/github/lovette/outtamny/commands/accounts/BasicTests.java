package io.github.lovette.outtamny.commands.accounts;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class BasicTests extends AccountsCommandTestBase {
    @Test
    @DisplayName("accounts no such directory")
    void testAccountsNoSuchDirectory() {
        Path nosd = tempOutDir.resolve("no-such-dir");
        executeCommand(1, "accounts", "--out", nosd.toString(), mnyPath.toString());

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Error:").endsWith(": No such directory.");
    }

    @Test
    @DisplayName("accounts --out FILE")
    void testAccountsFileMultiple() throws IOException {
        String fileName = "file.csv";
        Path file = tempOutDir.resolve(fileName);
        executeAccountsCommand(file, "-vv");

        assertThat(stderr()).startsWith("Exporting summary").containsIgnoringNewLines(fileName);
        assertThat(listOutDirContents()).containsOnly(fileName);
    }

    @Test
    @DisplayName("accounts --out FILE --acct")
    void testAccountsToFileSingle() throws IOException {
        String fileName = "file.csv";
        Path file = tempOutDir.resolve(fileName);
        executeAccountsCommand(file, "-vv", "--account", "42");

        assertThat(stderr()).startsWith("Exporting summary").containsIgnoringNewLines(fileName);
        assertThat(listOutDirContents()).containsOnly(fileName);
    }

    @Test
    @DisplayName("accounts --out FILE no such file")
    void testAccountsNoSuchFile() {
        Path file = tempOutDir.resolve("/no-such-dir/file.csv");
        executeCommand(
                1,
                "accounts",
                "--password:pw",
                mnyPassword,
                "--out",
                file.toString(),
                "--account",
                "42",
                mnyPath.toString());

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Error:").endsWith(": No such directory.");
    }

    @Test
    @DisplayName("accounts --out -")
    void testAccountsStdoutWithVerbose() {
        executeAccountsCommand(1, OUT_STDOUT, "-vv");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).isEqualTo("Error: Verbosity level must be quiet when output is to stdout.");
    }
}
