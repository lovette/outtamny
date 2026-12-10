package io.github.lovette.outtamny.commands.payees;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.CommandTestBase;
import io.github.lovette.outtamny.mnyobject.MnyPayee;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class PlainTests extends PayeesCommandTestBase {
    @Test
    @DisplayName("payees --format plain --out FILE")
    void testPayeesPlainNoFields() throws IOException {
        String fileName = "file.txt";
        Path file = tempOutDir.resolve(fileName);

        executePayeesCommand(file, "-vv");

        assertThat(stderr()).startsWith("Exporting payees").containsIgnoringNewLines(fileName);
        assertThat(listOutDirContents()).containsOnly(fileName);

        List<String> lines = CommandTestBase.readAllLines(file);
        assertThat(lines).hasSize(166);
        assertThat(lines.get(0)).doesNotMatch("\\d+");
    }

    @Test
    @DisplayName("payees --format plain --out FILE --field hcat")
    void testPayeesPlainAccountId() throws IOException {
        String fileName = "file.txt";
        Path file = tempOutDir.resolve(fileName);

        executePayeesCommand(file, "-vv", "--field", MnyPayee.FIELD_HPAY);

        assertThat(stderr()).startsWith("Exporting payees").containsIgnoringNewLines(fileName);
        assertThat(listOutDirContents()).containsOnly(fileName);

        List<String> lines = CommandTestBase.readAllLines(file);
        assertThat(lines).hasSize(166);
        assertThat(lines.get(0)).matches("\\d+");
    }

    @Test
    @DisplayName("payees --format plain --out FILE --field name")
    void testPayeesPlainAccountName() throws IOException {
        String fileName = "file.txt";
        Path file = tempOutDir.resolve(fileName);

        executePayeesCommand(file, "-vv", "--field", MnyPayee.FIELD_NAME_SZ);

        assertThat(stderr()).startsWith("Exporting payees").containsIgnoringNewLines(fileName);
        assertThat(listOutDirContents()).containsOnly(fileName);

        List<String> lines = CommandTestBase.readAllLines(file);
        assertThat(lines).hasSize(166);
        assertThat(lines.get(0)).doesNotMatch("\\d+");
    }

    @Test
    @DisplayName("payees --format plain --out FILE --field name --field default")
    void testPayeesPlainTooManyFields() {
        String fileName = "file.txt";
        Path file = tempOutDir.resolve(fileName);

        executePayeesCommand(1, file, "-vv", "--field", "default");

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
