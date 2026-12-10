package io.github.lovette.outtamny.commands.categories;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.CommandTestBase;
import io.github.lovette.outtamny.mnyobject.MnyCategory;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class PlainTests extends CategoriesCommandTestBase {
    @Test
    @DisplayName("categories --format plain --out FILE")
    void testCategoriesPlainNoFields() throws IOException {
        String fileName = "file.txt";
        Path file = tempOutDir.resolve(fileName);

        executeCategoriesCommand(file, "-vv");

        assertThat(stderr()).startsWith("Exporting categories").containsIgnoringNewLines(fileName);
        assertThat(listOutDirContents()).containsOnly(fileName);

        List<String> lines = CommandTestBase.readAllLines(file);
        assertThat(lines).hasSize(141);
        assertThat(lines.get(0)).doesNotMatch("\\d+");
    }

    @Test
    @DisplayName("categories --format plain --out FILE --field hcat")
    void testCategoriesPlainAccountId() throws IOException {
        String fileName = "file.txt";
        Path file = tempOutDir.resolve(fileName);

        executeCategoriesCommand(file, "-vv", "--field", MnyCategory.FIELD_HCAT);

        assertThat(stderr()).startsWith("Exporting categories").containsIgnoringNewLines(fileName);
        assertThat(listOutDirContents()).containsOnly(fileName);

        List<String> lines = CommandTestBase.readAllLines(file);
        assertThat(lines).hasSize(141);
        assertThat(lines.get(0)).matches("\\d+");
    }

    @Test
    @DisplayName("categories --format plain --out FILE --field name")
    void testCategoriesPlainAccountName() throws IOException {
        String fileName = "file.txt";
        Path file = tempOutDir.resolve(fileName);

        executeCategoriesCommand(file, "-vv", "--field", MnyCategory.FIELD_QUALIFIED);

        assertThat(stderr()).startsWith("Exporting categories").containsIgnoringNewLines(fileName);
        assertThat(listOutDirContents()).containsOnly(fileName);

        List<String> lines = CommandTestBase.readAllLines(file);
        assertThat(lines).hasSize(141);
        assertThat(lines.get(0)).doesNotMatch("\\d+");
    }

    @Test
    @DisplayName("categories --format plain --out FILE --field name --field default")
    void testCategoriesPlainTooManyFields() {
        String fileName = "file.txt";
        Path file = tempOutDir.resolve(fileName);

        executeCategoriesCommand(1, file, "-vv", "--field", "default");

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
