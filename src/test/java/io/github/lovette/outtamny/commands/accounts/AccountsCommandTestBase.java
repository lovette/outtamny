package io.github.lovette.outtamny.commands.accounts;

import static io.github.lovette.outtamny.commands.ExportableTests.readCsvRows;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.lovette.outtamny.commands.CommandTestBase;
import io.github.lovette.outtamny.commands.ExportableTests;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.annotation.JsonDeserialize;

public class AccountsCommandTestBase extends CommandTestBase implements ExportableTests {
    // A unique, temporary path for every test run
    @TempDir
    protected Path tempOutDir;

    // A property for each column in 'non-investment account balances.csv'
    record LedgerBalanceTestCase(
            Boolean enabled,
            Integer accountId,
            String accountName,

            @JsonDeserialize(using = AmountDeserializer.class)
            BigDecimal openingBalance,

            @JsonDeserialize(using = AmountDeserializer.class)
            BigDecimal currentBalance,

            @JsonDeserialize(using = AmountDeserializer.class)
            BigDecimal sumOfAmount,

            @JsonDeserialize(using = AmountDeserializer.class)
            BigDecimal sumOfAmountSplitInline,

            Integer linesCsvSplitNone, // lines.csv.splits.none
            Integer linesCsvSplitOnly, // lines.csv.splits.only
            Integer linesCsvSplitInline, // lines.csv.splits.inline

            Integer linesJsonSplitNone, // lines.json.splits.none
            Integer linesJsonSplitOnly, // lines.json.splits.only
            Integer linesJsonSplitInline, // lines.json.splits.inline

            Integer linesJsonlSplitNone, // lines.jsonl.splits.none
            Integer linesJsonlSplitOnly, // lines.jsonl.splits.only
            Integer linesJsonlSplitInline) // lines.jsonl.splits.inline
    {

        @Override
        public String toString() {
            // This becomes the {0} in @ParameterizedTest(name = "{0}")
            return accountId.toString();
        }
    }

    @Override
    protected Path getMnyPath() {
        return resourcePath("sunset-sample-pwd.mny");
    }

    /**
     * Executes the accounts command with the default temporary output directory and the specified
     * arguments. Asserts that the exit code is zero and 'stderr' is empty.
     *
     * @param args additional command arguments
     */
    protected void executeAccountsCommand(String... args) {
        executeAccountsCommand(tempOutDir, args);
    }

    /**
     * Executes the accounts command with the specified output file or directory and arguments. The
     * MNYFILE argument is automatically appended at the end of the command. Asserts that the exit
     * code is zero and 'stderr' is empty.
     *
     * @param out the output file or directory
     * @param args additional command arguments
     */
    protected void executeAccountsCommand(Path out, String... args) {
        executeAccountsCommand(0, out, args);
    }

    /**
     * Executes the accounts command with the default temporary output directory and the specified
     * expected exit code and arguments. 'stdout' and 'stderr' are not checked.
     *
     * @param expectedExitCode the expected exit code of the command
     * @param args additional command arguments
     */
    protected void executeAccountsCommand(int expectedExitCode, String... args) {
        executeAccountsCommand(expectedExitCode, tempOutDir, args);
    }

    /**
     * Executes the accounts command with the specified expected exit code, output file or directory,
     * and arguments. 'stdout' and 'stderr' are not checked.
     *
     * @param expectedExitCode the expected exit code of the command
     * @param out the output file or directory
     * @param args additional command arguments
     */
    protected void executeAccountsCommand(int expectedExitCode, Path out, String... args) {
        super.executeCommand(expectedExitCode, buildCommandArgs(out, args));
    }

    /**
     * Builds the command-line arguments for the accounts command, including the output directory and
     * the MNYFILE path.
     *
     * @param out absolute path to output file or directory or "-" for stdout
     * @param args additional command arguments
     * @return the complete array of command-line arguments
     */
    protected String[] buildCommandArgs(Path out, String... args) {
        List<String> newArgs = new ArrayList<>();

        if (args != null) {
            Collections.addAll(newArgs, args);
        }

        if (out != null) {
            Collections.addAll(newArgs, "--out", out.toString());
        }

        return super.buildCommandArgs("accounts", newArgs.toArray(String[]::new));
    }

    /**
     * Lists the contents of the the temporary output directory.
     *
     * @return a set of file and directory names. Directories are suffixed with a '/'.
     * @throws IOException if an I/O error occurs
     */
    protected List<String> listOutDirContents() throws IOException {
        return listOutContents(tempOutDir, null);
    }

    /**
     * Creates a Map of ledger balance test cases from the CSV file.
     *
     * @return a map where the keys are the account IDs and the values are the corresponding test cases
     * @throws IOException if an error occurs while reading the file
     * @see streamLedgerBalanceTestCases
     */
    protected static Map<Integer, LedgerBalanceTestCase> readLedgerBalanceTestCases() throws IOException {
        Path csvPath = resourcePath("non-investment account balances.csv");
        List<Map<String, String>> rows = readCsvRows(csvPath);
        Map<Integer, LedgerBalanceTestCase> tcById = LinkedHashMap.newLinkedHashMap(rows.size());

        for (Map<String, String> row : rows) {
            LedgerBalanceTestCase tc = JSON_MAPPER.convertValue(row, LedgerBalanceTestCase.class);
            tcById.put(tc.accountId(), tc);
        }

        assertThat(tcById).isNotEmpty();

        return Collections.unmodifiableMap(tcById);
    }

    /**
     * Streams ledger balance test cases from the CSV file.
     *
     * @return a stream of ledger balance test cases
     * @throws IOException if an error occurs while reading the test cases
     * @see readLedgerBalanceTestCases
     */
    protected static Stream<LedgerBalanceTestCase> streamLedgerBalanceTestCases() throws IOException {
        return readLedgerBalanceTestCases().values().stream();
    }
}
