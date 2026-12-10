package io.github.lovette.outtamny.commands.payees;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class FilterTests extends PayeesCommandTestBase {
    @Test
    @DisplayName("payees --payee no such payee")
    void testFilterNoSuchPayee() {
        executePayeesCommand(1, "--payee", "blah");
        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("There is a problem with '--payee': 'blah': No such payee.");
    }

    @Test
    @DisplayName("payees --payee ambiguous")
    void testFilterPayeeAmbiguous() {
        executePayeesCommand(1, "--payee", "Contoso");
        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("There is a problem with '--payee': 'Contoso' is ambiguous");
    }

    @Test
    @DisplayName("payees --payee 'Graphic Design Institute'")
    void testFilterPayeeSolo() {
        executePayeesCommand(OUT_STDOUT, "--payee", "Graphic Design Institute");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(2);
    }

    @Test
    @DisplayName("payees --payee '!Graphic Design Institute'")
    void testFilterNotPayeeSolo() {
        executePayeesCommand(OUT_STDOUT, "--payee", "!Graphic Design Institute");

        assertThat(stderr()).isEmpty();

        String out = stdout();
        assertThat(out).isNotEmpty();

        List<String> lines = out.lines().toList();
        assertThat(lines).hasSize(52);
    }
}
