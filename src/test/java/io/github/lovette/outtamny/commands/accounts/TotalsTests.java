package io.github.lovette.outtamny.commands.accounts;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.OutputFields;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class TotalsTests extends AccountsCommandTestBase {

    @Test
    @DisplayName("accounts")
    void testNoTotals() {
        executeAccountsCommand(OUT_STDOUT);

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(16);
        assertThat(lines.get(lines.size() - 1))
                .doesNotStartWith("\"" + OutputFields.FIELD_PIVOT_TOTAL_ROW_NAME + "\",");
    }

    @Test
    @DisplayName("accounts --totals")
    void testTotals() {
        executeAccountsCommand(OUT_STDOUT, "--totals");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(17);
        assertThat(lines.get(lines.size() - 1)).startsWith("\"" + OutputFields.FIELD_PIVOT_TOTAL_ROW_NAME + "\",");
    }
}
