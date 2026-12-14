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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public class SummaryTests extends AccountsCommandTestBase {
    @ParameterizedTest
    @ValueSource(strings = {"non-investment account balances.csv", "investment account balances.csv"})
    void testBankingAccountSummary(String csvName) throws IOException {
        executeAccountsCommand(
                "-vv", "--format", "csv", "--fields", "+accountId", "--rollup", "none", "--include-watched");

        Path csvPath = resourcePath(csvName);
        Path outFile = tempOutDir.resolve("accounts.csv");

        assertThat(stderr()).startsWith("Exporting summary");
        assertThat(listOutDirContents()).containsOnly("accounts.csv");

        Map<Integer, Map<String, String>> actualById =
                readCsvRowsById(outFile, OutputFields.csv(OutputFields.Account.ID));

        for (LedgerBalanceTestCase tc : readLedgerBalanceTestCases(csvPath).values().stream()
                .filter(tc -> tc.currentBalance() != null)
                .toList()) {

            Map<String, String> actualRow = actualById.get(tc.accountId());

            assertThat(actualRow)
                    .withFailMessage("Account(%d); Actual does not contain expected row", tc.accountId())
                    .isNotNull();
            Objects.requireNonNull(actualRow);

            String actualBalanceStr = actualRow.get(OutputFields.csv(OutputFields.Account.BALANCE));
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
