package io.github.lovette.outtamny.commands.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.OutputFields;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class SecurityPricesTests extends LedgerCommandTestBase {

    @Test
    @DisplayName("ledger --account-type investment --prices none")
    void testLedgerPricesNone() {
        executeLedgerCommand(OUT_STDOUT, "--account-type", "investment", "--prices", "none");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(95);

        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Trn.ACCT_NAME) + ",")
                .contains(OutputFields.csv(OutputFields.Trn.INV_NAME) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.INV_AMOUNT_SZ));
    }

    @Test
    @DisplayName("ledger --account-type investment --prices only")
    void testLedgerPricesOnly() {
        executeLedgerCommand(OUT_STDOUT, "--account-type", "investment", "--prices", "only");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(1329);

        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Trn.ACCT_NAME) + ",")
                .contains(OutputFields.csv(OutputFields.Trn.INV_NAME) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.MEMO))
                .doesNotContain("," + OutputFields.csv(OutputFields.Trn.INV_QTY_SZ))
                .doesNotContain("," + OutputFields.csv(OutputFields.Trn.INV_AMOUNT_SZ));
        assertThat(lines.get(1)).contains(",\"Price update\",").endsWith(",Buy");
    }

    @Test
    @DisplayName("ledger --account-type investment --prices only --include-watched")
    void testLedgerPricesOnlyIncludeWatched() {
        executeLedgerCommand(OUT_STDOUT, "--account-type", "investment", "--prices", "only", "--include-watched");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(1859);

        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Trn.ACCT_NAME) + ",")
                .contains(OutputFields.csv(OutputFields.Trn.INV_NAME) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.MEMO))
                .doesNotContain("," + OutputFields.csv(OutputFields.Trn.INV_QTY_SZ))
                .doesNotContain("," + OutputFields.csv(OutputFields.Trn.INV_AMOUNT_SZ));
        assertThat(lines.get(1)).contains(",\"Price update\",").endsWith(",Buy");
    }

    @Test
    @DisplayName("ledger --account-type investment --prices inline")
    void testLedgerPricesInline() {
        executeLedgerCommand(OUT_STDOUT, "--account-type", "investment", "--prices", "inline");

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(793);

        assertThat(lines.get(0))
                .startsWith(OutputFields.csv(OutputFields.Trn.ACCT_NAME) + ",")
                .contains(OutputFields.csv(OutputFields.Trn.INV_NAME) + ",")
                .endsWith("," + OutputFields.csv(OutputFields.Trn.INV_AMOUNT_SZ));
        assertThat(lines.get(1)).doesNotContain(",\"Price update\",");
        assertThat(lines.get(2)).contains(",\"Price update\",");
    }
}
