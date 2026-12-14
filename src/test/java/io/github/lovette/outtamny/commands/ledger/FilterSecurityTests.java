package io.github.lovette.outtamny.commands.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class FilterSecurityTests extends LedgerCommandTestBase {
    @Test
    @DisplayName("ledger --security no such security")
    void testFilterNoSuchSecurity() {
        executeLedgerCommand(1, "--security", "blah");
        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("There is a problem with '--security': 'blah': No such security.");
    }

    @Test
    @DisplayName("ledger --security ambiguous")
    void testFilterSecurityAmbiguous() {
        executeLedgerCommand(1, "--security", "Co");
        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("There is a problem with '--security': 'Co' is ambiguous");
    }

    @Test
    @DisplayName("ledger --security 'Microsoft'")
    void testFilterSecuritySolo() {
        executeLedgerCommand(OUT_STDOUT, "--security", "Microsoft");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(9);
    }

    @Test
    @DisplayName("ledger --security '!Microsoft'")
    void testFilterNotSecuritySolo() {
        executeLedgerCommand(OUT_STDOUT, "--security", "!Microsoft");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(87);
    }

    @Test
    @DisplayName("ledger --account-type investment --security 'Microsoft' --prices only")
    void testFilterSecurityInvestmentAccountSolo() {
        executeLedgerCommand(OUT_STDOUT, "--account-type", "investment", "--security", "Microsoft", "--prices", "only");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(715);
    }

    @Test
    @DisplayName("ledger --account-type investment --security '!Microsoft' --prices only")
    void testFilterSecurityInvestmentAccountNotSolo() {
        executeLedgerCommand(
                OUT_STDOUT, "--account-type", "investment", "--security", "!Microsoft", "--prices", "only");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(615);
    }

    @Test
    @DisplayName("ledger --account-type investment --security '!Microsoft' --prices only --include-watched")
    void testFilterSecurityInvestmentAccountNotSoloIncludeWatched() {
        executeLedgerCommand(
                OUT_STDOUT,
                "--account-type",
                "investment",
                "--security",
                "!Microsoft",
                "--prices",
                "only",
                "--include-watched");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(1145);
    }
}
