package io.github.lovette.outtamny.commands.categories;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.OutputFields;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class BasicTests extends CategoriesCommandTestBase {
    @Test
    @DisplayName("categories no such directory")
    void testCategoriesNoSuchDirectory() {
        Path nosd = tempOutDir.resolve("no-such-dir");
        executeCommand(1, "categories", "--out", nosd.toString(), mnyPath.toString());

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Error:").endsWith(": No such directory.");
    }

    @Test
    @DisplayName("categories --out FILE")
    void testCategoriesFileMultiple() throws IOException {
        String fileName = "file.csv";
        Path file = tempOutDir.resolve(fileName);
        executeCategoriesCommand(file, "-vv");

        assertThat(stderr()).startsWith("Exporting categories").containsIgnoringNewLines(fileName);
        assertThat(listOutDirContents()).containsOnly(fileName);
    }

    @Test
    @DisplayName("categories --out FILE --acct")
    void testCategoriesToFileSingle() throws IOException {
        String fileName = "file.csv";
        Path file = tempOutDir.resolve(fileName);
        executeCategoriesCommand(file, "-vv", "--account", "42");

        assertThat(stderr()).startsWith("Exporting categories").containsIgnoringNewLines(fileName);
        assertThat(listOutDirContents()).containsOnly(fileName);
    }

    @Test
    @DisplayName("categories --out FILE --acct --totals")
    void testCategoriesToFileSingleGrandTotal() throws IOException {
        String fileName = "file.csv";
        Path file = tempOutDir.resolve(fileName);
        executeCategoriesCommand(file, "-vv", "--account", "42", "--totals");

        assertThat(stderr()).startsWith("Exporting categories").containsIgnoringNewLines(fileName);
        assertThat(listOutDirContents()).containsOnly(fileName);
    }

    @Test
    @DisplayName("categories --out FILE --acct --totals")
    void testCategoriesToDirGrandTotal() throws IOException {
        executeCategoriesCommand("-vv", "--account", "42", "--totals");

        assertThat(stderr()).startsWith("Exporting categories");
        assertThat(listOutDirContents()).hasSize(1);
    }

    @Test
    @DisplayName("categories --out FILE no such file")
    void testCategoriesNoSuchFile() {
        Path file = tempOutDir.resolve("/no-such-dir/file.csv");
        executeCommand(
                1,
                "categories",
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
    @DisplayName("categories --out -")
    void testCategoriesStdoutWithVerbose() {
        executeCategoriesCommand(1, OUT_STDOUT, "-vv");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).isEqualTo("Error: Verbosity level must be quiet when output is to stdout.");
    }

    @Test
    @DisplayName("categories --out - --fields categoryIds")
    void testCategoriesStdoutWithBadField() {
        executeCategoriesCommand(1, OUT_STDOUT, "--fields", "categoryIds");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Error: Unknown field: 'categoryIds'");
    }

    @Test
    @DisplayName("categories --out - --fields categoryId")
    void testCategoriesStdoutWith1FieldWithBom() {
        executeCategoriesCommand(OUT_STDOUT, "--fields", "categoryId", "--bom");

        String out = stdout();
        assertThat(out).startsWith("\uFEFF");
    }

    @Test
    @DisplayName("categories --out - --fields categoryId")
    void testCategoriesStdoutWith1Field() {
        executeCategoriesCommand(OUT_STDOUT, "--fields", "categoryId");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(64);
        assertThat(lines.get(0)).startsWith(OutputFields.csv(OutputFields.Category.ID));
    }

    @Test
    @DisplayName("categories --out - --fields categoryId,amount")
    void testCategoriesStdoutWith2Fields() {
        executeCategoriesCommand(OUT_STDOUT, "--fields", "categoryId,amount");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(64);
        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Category.ID) + ","
                        + OutputFields.csv(OutputFields.Category.AMOUNT_SZ));
    }

    @Test
    @DisplayName("categories --out - --fields name, fullname, amount")
    void testCategoriesStdoutWith3Fields() {
        executeCategoriesCommand(
                OUT_STDOUT,
                "--fields",
                String.join(
                        " ,  ",
                        OutputFields.Category.NAME_SZ,
                        OutputFields.Category.FULLNAME,
                        OutputFields.Category.AMOUNT_SZ));

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(64);
        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Category.NAME_SZ) + ","
                        + OutputFields.csv(OutputFields.Category.FULLNAME) + ","
                        + OutputFields.csv(OutputFields.Category.AMOUNT_SZ));
    }

    @Test
    @DisplayName("categories --out - --fields categoryId=MYID,amount=AMT")
    void testCategoriesRenameFields() {
        executeCategoriesCommand(OUT_STDOUT, "--fields", "categoryId=MYID,amount=AMT");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(64);
        assertThat(lines.get(0)).startsWith("MYID,AMT");
    }
}
