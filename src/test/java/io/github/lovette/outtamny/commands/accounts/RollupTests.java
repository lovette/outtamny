package io.github.lovette.outtamny.commands.accounts;

import static io.github.lovette.outtamny.commands.ExportableTests.sumCsvColumn;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.OutputFields;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class RollupTests extends AccountsCommandTestBase {

    private static final BigDecimal BALANCE_GRAND_TOTAL = new BigDecimal("377078.55");

    @ParameterizedTest
    @CsvSource({
        ", 16",
        "none, 23",
        "sweep, 16",
        "type, 6",
        "class, 3",
        "net, 2",
    })
    void testRollupMethod(String rollup, int expectedLines) {
        if (rollup == null || rollup.isEmpty()) {
            executeAccountsCommand(OUT_STDOUT);
        } else {
            executeAccountsCommand(OUT_STDOUT, "--rollup", rollup);
        }

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(expectedLines);

        BigDecimal currentBalance = sumCsvColumn(out, OutputFields.csv(OutputFields.Account.BALANCE));
        assertThat(currentBalance).isEqualByComparingTo(BALANCE_GRAND_TOTAL);
    }

    @ParameterizedTest
    @CsvSource({
        "bank, none, 3",
        "bank, sweep, 3",
        "bank, type, 2",
        "bank, class, 2",
        "bank, net, 2",
        "sweep, none, 8",
        "sweep, sweep, 8",
        "sweep, type, 2",
        "sweep, net, 2",
        "investment, none, 8",
        "investment, sweep, 8",
        "investment, type, 2",
        "investment, net, 2",
        "creditcard, none, 4",
        "creditcard, sweep, 4",
        "creditcard, type, 2",
        "creditcard, net, 2",
    })
    void testRollupByAccountType(String accountType, String rollup, int expectedLines) {
        executeAccountsCommand(OUT_STDOUT, "--rollup", rollup, "--account-type", accountType);

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(expectedLines);
    }
}
