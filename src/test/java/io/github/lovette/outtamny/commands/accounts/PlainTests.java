package io.github.lovette.outtamny.commands.accounts;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.CommandTestBase;
import io.github.lovette.outtamny.mnyobject.MnyAccount;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class PlainTests extends AccountsCommandTestBase {
    @Test
    @DisplayName("accounts --format plain --out FILE")
    void testAccountsPlainNoFields() throws IOException {
        String fileName = "file.txt";
        Path file = tempOutDir.resolve(fileName);

        executeAccountsCommand(file, "-vv");

        assertThat(stderr()).startsWith("Exporting summary").containsIgnoringNewLines(fileName);
        assertThat(listOutDirContents()).containsOnly(fileName);

        List<String> lines = CommandTestBase.readAllLines(file);
        assertThat(lines).hasSize(23);
        assertThat(lines.get(0)).doesNotMatch("\\d+");
    }

    @Test
    @DisplayName("accounts --format plain --out FILE --field hacct")
    void testAccountsPlainAccountId() throws IOException {
        String fileName = "file.txt";
        Path file = tempOutDir.resolve(fileName);

        executeAccountsCommand(file, "-vv", "--field", MnyAccount.FIELD_HACCT);

        assertThat(stderr()).startsWith("Exporting summary").containsIgnoringNewLines(fileName);
        assertThat(listOutDirContents()).containsOnly(fileName);

        List<String> lines = CommandTestBase.readAllLines(file);
        assertThat(lines).hasSize(23);
        assertThat(lines.get(0)).matches("\\d+");
    }

    @Test
    @DisplayName("accounts --format plain --out FILE --field name")
    void testAccountsPlainAccountName() throws IOException {
        String fileName = "file.txt";
        Path file = tempOutDir.resolve(fileName);

        executeAccountsCommand(file, "-vv", "--field", MnyAccount.FIELD_NAME_SZ);

        assertThat(stderr()).startsWith("Exporting summary").containsIgnoringNewLines(fileName);
        assertThat(listOutDirContents()).containsOnly(fileName);

        List<String> lines = CommandTestBase.readAllLines(file);
        assertThat(lines).hasSize(23);
        assertThat(lines.get(0)).doesNotMatch("\\d+");
    }

    @Test
    @DisplayName("accounts --format plain --out FILE --field name --field default")
    void testAccountsPlainTooManyFields() {
        String fileName = "file.txt";
        Path file = tempOutDir.resolve(fileName);

        executeAccountsCommand(1, file, "-vv", "--field", "default");

        assertThat(stderr()).isEqualTo("Plain output format requires exactly one filter field.");
    }

    @Override
    protected String[] buildCommandArgs(Path out, String... args) {
        List<String> newArgs = new ArrayList<>();

        newArgs.addAll(List.of("--format", "plain"));

        if (args != null) {
            Collections.addAll(newArgs, args);
        }

        return super.buildCommandArgs(out, newArgs.toArray(String[]::new));
    }
}
