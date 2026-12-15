package io.github.lovette.outtamny.commands.accounts;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class FilterTests extends AccountsCommandTestBase {

    @Test
    @DisplayName("accounts --account-status closed")
    void testFilterAccountClosed() {
        executeAccountsCommand(1, OUT_STDOUT, "--account-status", "closed");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("No accounts match all filter criteria.");
    }

    @Test
    @DisplayName("accounts --account '42'")
    @SuppressWarnings("java:S5976")
    void testFilterAccountSolo() {
        executeAccountsCommand(OUT_STDOUT, "--account", "42");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(2);
    }

    @Test
    @DisplayName("accounts --account '42' --account '39'")
    void testFilterAccountDuo() {
        executeAccountsCommand(OUT_STDOUT, "--account", "42", "--account", "39");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(3);
    }

    @Test
    @DisplayName("accounts --account-type bank --account '42' --account '39'")
    void testFilterAccountDuoBank() {
        executeAccountsCommand(OUT_STDOUT, "--account-type", "bank", "--account", "42", "--account", "39");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(4);
    }

    @Test
    @DisplayName("accounts --account-type bank --account '42' --account '39' --rollup none")
    void testFilterAccountDuoBankNoRollup() {
        executeAccountsCommand(
                OUT_STDOUT, "--account-type", "bank", "--account", "42", "--account", "39", "--rollup", "none");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(4);
    }

    @Test
    @DisplayName("accounts --account-type !bank --account '42' --account '39'")
    void testFilterAccountDuoNotBank() {
        executeAccountsCommand(OUT_STDOUT, "--account-type", "!bank", "--account", "42", "--account", "39");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(3);
    }

    @Test
    @DisplayName("accounts --account-type loan --account '42'")
    void testFilterLoanPlus() {
        executeAccountsCommand(OUT_STDOUT, "--account-type", "loan", "--account", "42");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(3);
    }

    @Test
    @DisplayName("accounts --account-type creditcard --account '!74'")
    void testFilterBankExcept() {
        executeAccountsCommand(OUT_STDOUT, "--account-type", "creditcard", "--account", "!74");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(3);
    }

    @Test
    @DisplayName("accounts --account-status open --account '42'")
    void testFilterOpen() {
        executeAccountsCommand(OUT_STDOUT, "--account-status", "open", "--account", "42");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(16);
    }

    @Test
    @DisplayName("accounts --account-status open --account '42' --rollup none")
    void testFilterOpenNoRollup() {
        executeAccountsCommand(OUT_STDOUT, "--account-status", "open", "--account", "42", "--rollup", "none");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(23);
    }

    @Test
    @DisplayName("accounts --account-status open --account '!42'")
    void testFilterOpenExcept() {
        executeAccountsCommand(OUT_STDOUT, "--account-status", "open", "--account", "!42");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(15);
    }

    @Test
    @DisplayName("accounts --account-status open --account '!42' --rollup none")
    void testFilterOpenExceptNoRollup() {
        executeAccountsCommand(OUT_STDOUT, "--account-status", "open", "--account", "!42", "--rollup", "none");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(22);
    }

    @Test
    @DisplayName("accounts --account-status closed --account '42'")
    void testFilterClosed() {
        executeAccountsCommand(OUT_STDOUT, "--account-status", "closed", "--account", "42");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(2);
    }

    @Test
    @DisplayName("accounts --account-type asset,liability")
    void testFilterAssetLiability() {
        executeAccountsCommand(OUT_STDOUT, "--account-type", "asset,liability");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(3);
    }

    @Test
    @DisplayName("accounts --account-type asset,liability --account '!19")
    void testFilterAssetLiabilityExcept() {
        executeAccountsCommand(OUT_STDOUT, "--account-type", "asset,liability", "--account", "!19");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(2);
    }

    @Test
    @DisplayName("accounts --account-type investment")
    void testFilterInvestment() {
        executeAccountsCommand(OUT_STDOUT, "--account-type", "investment");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(8);
    }

    @Test
    @DisplayName("accounts --account-type investment")
    void testFilterInvestmentIncludeWatched() {
        executeAccountsCommand(OUT_STDOUT, "--account-type", "investment", "--include-watched");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(9);
    }

    @Test
    @DisplayName("accounts --account-class asset")
    void testFilterAsset() {
        executeAccountsCommand(OUT_STDOUT, "--account-class", "asset");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(12);
    }

    @Test
    @DisplayName("accounts --account-class liability")
    void testFilterLiability() {
        executeAccountsCommand(OUT_STDOUT, "--account-classification", "liability");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(5);
    }

    @ParameterizedTest
    @CsvSource({
        "--favorite, 5",
        "--retirement, 2",
        "--taxable, 14",
        "--no-favorite, 12",
        "--no-retirement, 15",
        "--no-taxable, 3",
    })
    void testFavoriteRetirementTaxable(String opt, int expectedLines) {
        executeAccountsCommand(OUT_STDOUT, opt);

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(expectedLines);
    }

    @ParameterizedTest
    @CsvSource({
        "--favorite, 6",
        "--retirement, 3",
        "--taxable, 20",
        "--no-favorite, 18",
        "--no-retirement, 21",
        "--no-taxable, 4",
    })
    void testRollupFavoriteRetirementTaxable(String opt, int expectedLines) {
        executeAccountsCommand(OUT_STDOUT, opt, "--rollup", "none");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(expectedLines);
    }
}
