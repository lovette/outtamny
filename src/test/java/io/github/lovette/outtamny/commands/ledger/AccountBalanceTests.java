package io.github.lovette.outtamny.commands.ledger;

import static io.github.lovette.outtamny.commands.ExportableTests.sumCsvColumn;
import static io.github.lovette.outtamny.commands.ExportableTests.sumJsonField;
import static io.github.lovette.outtamny.commands.ExportableTests.sumJsonlField;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.CommandTestBase;
import io.github.lovette.outtamny.commands.OutputFields;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

public class AccountBalanceTests extends LedgerCommandTestBase {
    // ------------------------------------------------------------------------
    // #region --splits only stdout
    // ------------------------------------------------------------------------

    @ParameterizedTest(name = "--format csv --splits only --acct {0}")
    @MethodSource("testAccountBalanceTestCases")
    void testAccountBalanceCsvSplitsOnly(LedgerBalanceTestCase tc) throws IOException {
        executeLedgerCommand(
                "-vv",
                "--account",
                tc.accountId().toString(),
                "--format",
                "csv",
                "--splits",
                "only",
                "--no-opening-balance",
                "--out-template",
                "{account} Ledger");

        String accountName = tc.accountName();
        Path outPath = tempOutDir.resolve(accountName + " Ledger.csv");

        assertThat(stderr()).startsWith("Exporting ledger").containsIgnoringNewLines(accountName);
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        assertTestAccountBalance(
                "csv",
                outPath,
                tc.accountId(),
                tc.linesCsvSplitOnly(),
                tc.sumOfAmount(),
                OutputFields.csv(OutputFields.Trn.CHECK_NUM) + ",",
                null);
    }

    @ParameterizedTest(name = "--format json --splits only --acct {0}")
    @MethodSource("testAccountBalanceTestCases")
    void testAccountBalanceJsonSplitsOnly(LedgerBalanceTestCase tc) throws IOException {
        executeLedgerCommand(
                "-vv",
                "--account",
                tc.accountId().toString(),
                "--format",
                "json",
                "--splits",
                "only",
                "--no-opening-balance",
                "--out-template",
                "{account} Ledger");

        String accountName = tc.accountName();
        Path outPath = tempOutDir.resolve(accountName + " Ledger.json");

        assertThat(stderr()).startsWith("Exporting ledger").containsIgnoringNewLines(accountName);
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        assertTestAccountBalance(
                "json", outPath, tc.accountId(), tc.linesJsonSplitOnly(), tc.sumOfAmount(), "[ ", " ]");
    }

    @ParameterizedTest(name = "--format jsonl --splits only --acct {0}")
    @MethodSource("testAccountBalanceTestCases")
    void testAccountBalanceJsonlSplitsOnly(LedgerBalanceTestCase tc) throws IOException {
        String accountName = tc.accountName();
        Path outPath = tempOutDir.resolve("ledger " + accountName + ".jsonl");

        executeLedgerCommand(
                "-vv",
                "--account",
                tc.accountId().toString(),
                "--format",
                "jsonl",
                "--splits",
                "only",
                "--no-opening-balance");

        assertThat(stderr()).startsWith("Exporting ledger").containsIgnoringNewLines(accountName);
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        assertTestAccountBalance(
                "jsonl", outPath, tc.accountId(), tc.linesJsonlSplitOnly(), tc.sumOfAmount(), "{\"num", "\"}");
    }

    // #endregion

    // ------------------------------------------------------------------------
    // #region --splits none stdout
    // ------------------------------------------------------------------------

    @ParameterizedTest(name = "--format csv --splits none --acct {0} --out -")
    @MethodSource("testAccountBalanceTestCases")
    void testAccountBalanceCsvSplitsNone(LedgerBalanceTestCase tc) {
        executeLedgerCommand(
                OUT_STDOUT,
                "--account",
                tc.accountId().toString(),
                "--format",
                "csv",
                "--splits",
                "none",
                "--no-opening-balance");

        assertTestAccountBalance(
                "csv",
                stdout(),
                tc.accountId(),
                tc.linesCsvSplitNone(),
                tc.sumOfAmount(),
                OutputFields.csv(OutputFields.Trn.CHECK_NUM) + ",",
                null);
    }

    @ParameterizedTest(name = "--format json --splits none --acct {0} --out -")
    @MethodSource("testAccountBalanceTestCases")
    void testAccountBalanceJsonSplitsNone(LedgerBalanceTestCase tc) {
        executeLedgerCommand(
                OUT_STDOUT,
                "--account",
                tc.accountId().toString(),
                "--format",
                "json",
                "--splits",
                "none",
                "--no-opening-balance");

        List<String> lines = stdout().lines().toList();
        String beginLine = "[ ]";
        String endLine = "[ ]";

        if (lines.size() > 1) {
            beginLine = "[ {";
            endLine = "} ]";
        }

        assertTestAccountBalance(
                "json", stdout(), tc.accountId(), tc.linesJsonSplitNone(), tc.sumOfAmount(), beginLine, endLine);
    }

    @ParameterizedTest(name = "--format jsonl --splits none --acct {0} --out -")
    @MethodSource("testAccountBalanceTestCases")
    void testAccountBalanceJsonlSplitsNone(LedgerBalanceTestCase tc) {
        executeLedgerCommand(
                OUT_STDOUT,
                "--account",
                tc.accountId().toString(),
                "--format",
                "jsonl",
                "--splits",
                "none",
                "--no-opening-balance");

        assertTestAccountBalance(
                "jsonl", stdout(), tc.accountId(), tc.linesJsonlSplitNone(), tc.sumOfAmount(), "{\"num", "\"}");
    }

    // #endregion

    // ------------------------------------------------------------------------
    // #region --splits inline stdout
    // ------------------------------------------------------------------------

    @ParameterizedTest(name = "--format csv --splits inline --acct {0}")
    @MethodSource("testAccountBalanceTestCases")
    void testAccountBalanceCsvSplitsInline(LedgerBalanceTestCase tc) throws IOException {
        executeLedgerCommand(
                "-vv",
                "--account",
                tc.accountId().toString(),
                "--format",
                "csv",
                "--splits",
                "inline",
                "--no-opening-balance",
                "--out-template",
                "{account} Ledger");

        String accountName = tc.accountName();
        Path outPath = tempOutDir.resolve(accountName + " Ledger.csv");

        assertThat(stderr()).startsWith("Exporting ledger").containsIgnoringNewLines(accountName);
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        assertTestAccountBalance(
                "csv",
                outPath,
                tc.accountId(),
                tc.linesCsvSplitInline(),
                tc.sumOfAmountSplitInline(),
                OutputFields.csv(OutputFields.Trn.CHECK_NUM) + ",",
                null);
    }

    @ParameterizedTest(name = "--format json --splits inline --acct {0}")
    @MethodSource("testAccountBalanceTestCases")
    void testAccountBalanceJsonSplitsInline(LedgerBalanceTestCase tc) throws IOException {
        executeLedgerCommand(
                "-vv",
                "--account",
                tc.accountId().toString(),
                "--format",
                "json",
                "--splits",
                "inline",
                "--no-opening-balance",
                "--out-template",
                "{account} Ledger");

        String accountName = tc.accountName();
        Path outPath = tempOutDir.resolve(accountName + " Ledger.json");

        assertThat(stderr()).startsWith("Exporting ledger").containsIgnoringNewLines(accountName);
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        assertTestAccountBalance(
                "json", outPath, tc.accountId(), tc.linesJsonSplitInline(), tc.sumOfAmountSplitInline(), "[ ", " ]");
    }

    @ParameterizedTest(name = "--format jsonl --splits inline --acct {0}")
    @MethodSource("testAccountBalanceTestCases")
    void testAccountBalanceJsonlSplitsInline(LedgerBalanceTestCase tc) throws IOException {
        String accountName = tc.accountName();
        Path outPath = tempOutDir.resolve(accountName + " Ledger.jsonl");

        executeLedgerCommand(
                "-vv",
                "--account",
                tc.accountId().toString(),
                "--format",
                "jsonl",
                "--splits",
                "inline",
                "--no-opening-balance",
                "--out-template",
                "{account} Ledger");

        assertThat(stderr()).startsWith("Exporting ledger").containsIgnoringNewLines(accountName);
        assertThat(listOutDirContents()).containsOnly(outPath.getFileName().toString());

        assertTestAccountBalance(
                "jsonl",
                outPath,
                tc.accountId(),
                tc.linesJsonlSplitInline(),
                tc.sumOfAmountSplitInline(),
                "{\"num",
                "\"}");
    }

    // #endregion

    // ------------------------------------------------------------------------
    // #region --opening-balance
    // ------------------------------------------------------------------------

    @ParameterizedTest(name = "--format csv --splits none --acct {0} --opening-balance")
    @MethodSource("testAccountBalanceTestCases")
    void testAccountBalanceCsvOpeningBalance(LedgerBalanceTestCase tc) throws IOException {
        String accountName = tc.accountName();
        Path outPath = tempOutDir.resolve(accountName + ".csv");

        executeLedgerCommand(
                outPath,
                "--account",
                tc.accountId().toString(),
                "--format",
                "csv",
                "--splits",
                "none",
                "--opening-balance");

        assertTestAccountBalance(
                "csv",
                outPath,
                tc.accountId(),
                null,
                tc.currentBalance(),
                OutputFields.csv(OutputFields.Trn.CHECK_NUM) + ",",
                null);
    }

    @ParameterizedTest(name = "--format json --splits none --acct {0} --opening-balance")
    @MethodSource("testAccountBalanceTestCases")
    void testAccountBalanceJsonOpeningBalance(LedgerBalanceTestCase tc) throws IOException {
        String accountName = tc.accountName();
        Path outPath = tempOutDir.resolve(accountName + ".json");

        executeLedgerCommand(
                outPath,
                "--account",
                tc.accountId().toString(),
                "--format",
                "json",
                "--splits",
                "none",
                "--opening-balance");

        assertTestAccountBalance("json", outPath, tc.accountId(), null, tc.currentBalance(), "[", "]");
    }

    @ParameterizedTest(name = "--format jsonl --splits none --acct {0} --opening-balance")
    @MethodSource("testAccountBalanceTestCases")
    void testAccountBalanceJsonlOpeningBalance(LedgerBalanceTestCase tc) throws IOException {
        String accountName = tc.accountName();
        Path outPath = tempOutDir.resolve(accountName + ".jsonl");

        executeLedgerCommand(
                outPath,
                "--account",
                tc.accountId().toString(),
                "--format",
                "jsonl",
                "--splits",
                "none",
                "--opening-balance");

        assertTestAccountBalance("jsonl", outPath, tc.accountId(), null, tc.currentBalance(), "{\"num", "\"}");
    }

    // #endregion

    // ------------------------------------------------------------------------
    // #region Helpers
    // ------------------------------------------------------------------------

    /**
     * Asserts that the sum of the "amount" column/field in the output matches the expected values.
     *
     * @param contentType the format of the output (e.g., "json", "jsonl", "csv")
     * @param outPath the path to the output file
     * @param accountId the ID of the account being tested
     * @param expectedLineCount the expected number of lines in the output, or null if not checked
     * @param expectedSumOfAmount the expected sum of amounts in the output
     * @param expectedStart the expected starting string of the first line
     * @param expectedEnd the expected ending string of the last line, or null if not checked
     * @throws IOException
     */
    private void assertTestAccountBalance(
            String contentType,
            Path outPath,
            int accountId,
            @Nullable Integer expectedLineCount,
            BigDecimal expectedSumOfAmount,
            String expectedStart,
            @Nullable String expectedEnd)
            throws IOException {

        assertThat(outPath).isRegularFile();

        assertTestAccountBalance(
                contentType,
                CommandTestBase.readString(outPath),
                accountId,
                expectedLineCount,
                expectedSumOfAmount,
                expectedStart,
                expectedEnd);
    }

    /**
     * Asserts that the sum of the "amount" column/field in the output matches the expected values.
     *
     * @param contentType the format of the output (e.g., "json", "jsonl", "csv")
     * @param out the output content as a string
     * @param accountId the ID of the account being tested
     * @param expectedLineCount the expected number of lines in the output, or null if not checked
     * @param expectedBalance the expected balance of the account
     * @param expectedStart the expected starting string of the first line
     * @param expectedEnd the expected ending string of the last line, or null if not checked
     */
    private void assertTestAccountBalance(
            String contentType,
            String out,
            int accountId,
            @Nullable Integer expectedLineCount,
            BigDecimal expectedBalance,
            String expectedStart,
            @Nullable String expectedEnd) {

        List<String> lines = out.lines().toList();
        Integer actualLineCount = lines.size();
        BigDecimal currentBalance;

        if ("json".equals(contentType)) {
            currentBalance = sumJsonField(out, OutputFields.csv(OutputFields.Trn.AMOUNT));
        } else if ("jsonl".equals(contentType)) {
            currentBalance = sumJsonlField(out, OutputFields.csv(OutputFields.Trn.AMOUNT));
        } else {
            currentBalance = sumCsvColumn(out, OutputFields.csv(OutputFields.Trn.AMOUNT));
        }

        if (expectedLineCount != null) {
            assertThat(actualLineCount)
                    .withFailMessage(
                            "Account(%d): Expected line count: %s; Actual: %s",
                            accountId, expectedLineCount, actualLineCount)
                    .isEqualTo(expectedLineCount);
        }

        if (actualLineCount > 0) {
            assertThat(lines.get(0)).startsWith(expectedStart);
            if (expectedEnd != null) {
                assertThat(lines.get(lines.size() - 1)).endsWith(expectedEnd);
            }
        }

        assertThat(currentBalance)
                .withFailMessage(
                        "Account(%d): Expected balance: %s; Actual: %s", accountId, expectedBalance, currentBalance)
                .isEqualByComparingTo(expectedBalance);
    }

    /**
     * Streams test cases for 'testAccountBalance'.
     *
     * @return a stream of ledger balance test cases
     * @throws IOException if an error occurs while reading the test cases
     */
    protected static Stream<LedgerBalanceTestCase> testAccountBalanceTestCases() throws IOException {
        return streamLedgerBalanceTestCases().filter(tc -> tc.sumOfAmount() != null);
    }

    // #endregion
}
