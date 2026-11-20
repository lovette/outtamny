package io.github.lovette.outtamny.commands.export;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class StdOutTests extends ExportTests {

    private static final Path OUT_STDOUT = Paths.get("-");

    @Test
    @DisplayName("schema --verbose --out -")
    void testStdoutWithVerbose() {
        executeExportCommand(1, OUT_STDOUT, "-vv");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).isEqualTo("Error: Verbosity level must be quiet when output is to stdout.");
    }

    @Test
    @DisplayName("export stdout too many tables")
    void testExportStdoutTooManyTables() {
        executeCommand(1, "export", "--password:pw", mnyPassword, "--out", "-", mnyPath.toString());

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("'--out' must be an existing directory when exporting multiple tables.");
    }

    @Test
    @DisplayName("export stdout single table CSV")
    void testExportStdOut() {
        executeExportCommand(OUT_STDOUT, "--table", "PAY", "--format", "csv");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(166);
        assertThat(lines.get(0)).startsWith("hpay,");
    }

    @Test
    @DisplayName("export stdout single table JSON")
    void testExportStdOutJson() {
        executeExportCommand(OUT_STDOUT, "--table", "ACCT", "--format", "json");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(2876);
        assertThat(lines.get(0)).isEqualTo("[ {");
        assertThat(lines.get(1)).startsWith("  \"hacct\" :");
        assertThat(lines.get(lines.size() - 1)).isEqualTo("} ]");
    }

    @Test
    @DisplayName("export stdout single table JSONL")
    void testExportStdOutJsonl() {
        executeExportCommand(OUT_STDOUT, "--table", "ACCT", "--format", "jsonl");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(23);
        assertThat(lines.get(0)).startsWith("{\"hacct\":").endsWith("}");
    }
}
