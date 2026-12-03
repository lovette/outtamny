package io.github.lovette.outtamny.commands.ledger;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class PartitionBasicTests extends LedgerCommandTestBase {
    @Test
    @DisplayName("ledger --partition-by invalid")
    void testPartitionInvalid() {
        executeLedgerCommand(2, "-vv", "--partition-by", "invalid");

        assertThat(stdout()).isEmpty();
        assertThat(stderr()).startsWith("Invalid value for option '--partition-by'");
    }
}
