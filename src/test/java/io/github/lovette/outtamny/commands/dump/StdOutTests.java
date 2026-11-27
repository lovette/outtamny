package io.github.lovette.outtamny.commands.dump;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class StdOutTests extends DumpCommandTestBase {

    @Test
    @DisplayName("schema --verbose --out -")
    void testStdoutWithVerbose() {
        executeExportCommand(1, OUT_STDOUT, "-vv");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).isEqualTo("Error: Verbosity level must be quiet when output is to stdout.");
    }

    @Test
    @DisplayName("dump stdout too many tables")
    void testDumpStdoutTooManyTables() {
        executeCommand(1, "dump", "--out", "-", mnyPath.toString());

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("'--out' must be an existing directory when exporting multiple tables.");
    }

    @Test
    @DisplayName("dump stdout single table CSV")
    void testDumpStdOut() {
        executeExportCommand(OUT_STDOUT, "--table", "PAY", "--format", "csv");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(166);
        assertThat(lines.get(0)).startsWith("hpay,");
    }

    @Test
    @DisplayName("dump stdout single table JSON")
    void testDumpStdOutJson() {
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
    @DisplayName("dump stdout single table JSONL")
    void testDumpStdOutJsonl() {
        executeExportCommand(OUT_STDOUT, "--table", "ACCT", "--format", "jsonl");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(23);
        assertThat(lines.get(0)).startsWith("{\"hacct\":").endsWith("}");
    }
}
