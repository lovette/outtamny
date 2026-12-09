package io.github.lovette.outtamny.commands.accounts;

import static io.github.lovette.outtamny.commands.ExportableTests.parseAmount;
import static io.github.lovette.outtamny.commands.ExportableTests.readCsvRowsById;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.OutputFields;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class SummaryTests extends AccountsCommandTestBase {
    @Test
    @DisplayName("Account balances summary")
    void testAccountSummary() throws IOException {
        executeAccountsCommand("-vv", "--format", "csv", "--fields", "+accountId");

        Path accountsFile = tempOutDir.resolve("accounts.csv");

        assertThat(stderr()).startsWith("Exporting summary");
        assertThat(listOutDirContents()).containsOnly("accounts.csv");

        Map<Integer, Map<String, String>> actualById =
                readCsvRowsById(accountsFile, OutputFields.csv(OutputFields.Account.ID));

        for (LedgerBalanceTestCase tc : streamLedgerBalanceTestCases()
                .filter(tc -> tc.currentBalance() != null)
                .toList()) {

            Map<String, String> actualRow = actualById.get(tc.accountId());

            assertThat(actualRow)
                    .withFailMessage("Account(%d); Actual does not contain expected row", tc.accountId())
                    .isNotNull();
            Objects.requireNonNull(actualRow);

            String actualBalanceStr = actualRow.get(OutputFields.csv(OutputFields.Trn.BALANCE));
            if (actualBalanceStr == null) {
                continue; // skip accounts that don't have a balance we can verify yet
            }

            BigDecimal actualBalance = parseAmount(actualBalanceStr);

            assertThat(actualBalance)
                    .withFailMessage(
                            "Account(%d): Expected currentBalance: %s; Actual: %s",
                            tc.accountId(), tc.currentBalance(), actualBalance)
                    .isEqualByComparingTo(tc.currentBalance());
        }
    }
}
