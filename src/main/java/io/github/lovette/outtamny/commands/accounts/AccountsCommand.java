package io.github.lovette.outtamny.commands.accounts;

import static io.github.lovette.outtamny.SharedUtils.orderedMapOf;

import io.github.lovette.outtamny.CommandUsageMixin;
import io.github.lovette.outtamny.SharedUtils.Verbosity;
import io.github.lovette.outtamny.UserFacingException;
import io.github.lovette.outtamny.commands.AccountLedger;
import io.github.lovette.outtamny.commands.AccountLedgerOptions;
import io.github.lovette.outtamny.commands.BankingAccountLedger;
import io.github.lovette.outtamny.commands.ExportableCommand;
import io.github.lovette.outtamny.commands.FilterOptionsMixin;
import io.github.lovette.outtamny.commands.InvestmentAccountLedger;
import io.github.lovette.outtamny.commands.MnyFileMixin;
import io.github.lovette.outtamny.commands.OutPath;
import io.github.lovette.outtamny.commands.OutputFields;
import io.github.lovette.outtamny.commands.SubcommandBase;
import io.github.lovette.outtamny.mnyobject.MnyAccount;
import io.github.lovette.outtamny.mnyobject.MnyFile;
import io.github.lovette.outtamny.mnyobject.MnyInvestmentAccount;
import io.github.spannm.jackcess.Database;
import io.github.spannm.jackcess.encrypt.InvalidCredentialsException;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.nio.file.Path;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import picocli.CommandLine.ArgGroup;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Spec;

@Command(name = "accounts", description = "Export accounts summary as CSV, JSON and JSONL.")
public class AccountsCommand extends SubcommandBase implements Callable<Integer>, ExportableCommand {

    // ------------------------------------------------------------------------
    // Mixins

    @Mixin
    @Nullable
    CommandUsageMixin usageMixin;

    @Mixin
    private FilterOptionsMixin filters = new FilterOptionsMixin();

    @Mixin
    private MnyFileMixin mny = new MnyFileMixin();

    // ------------------------------------------------------------------------
    // Command line options and arguments

    @ArgGroup(heading = "%nAccounts Options:%n", validate = false, order = 5)
    public AccountsOptions cmdOptions = new AccountsOptions();

    public static class AccountsOptions {
        @Option(
                names = {"-f", "--format"},
                paramLabel = "format",
                description = "Output format. Valid values: ${COMPLETION-CANDIDATES}.",
                completionCandidates = FormatOutputFormat.class,
                order = 2)
        private OutputFormat outputFormat = OutputFormat.CSV;
    }

    // ------------------------------------------------------------------------
    // Static classes

    static class FormatOutputFormat extends LowercaseEnumCandidates<OutputFormat> {
        FormatOutputFormat() {
            super(OutputFormat.class);
        }
    }

    // ------------------------------------------------------------------------
    // Static properties

    // Field labels for JSON output.
    // Labels can also be used with --field option.
    // Map <field, label>
    private static final Map<String, String> FIELD_LABELS_JSON = Map.ofEntries(
            Map.entry(MnyAccount.FIELD_ACCT_TYPE_SZ, OutputFields.Account.ACCOUNT_TYPE),
            Map.entry(MnyAccount.FIELD_BALANCE_SZ, OutputFields.Account.BALANCE),
            Map.entry(MnyAccount.FIELD_HACCT, OutputFields.Account.ID),
            Map.entry(MnyAccount.FIELD_HACCTREL_SZ, OutputFields.Account.RELATED_ACCOUNT),
            Map.entry(MnyAccount.FIELD_HACCTREL_TYPE_SZ, OutputFields.Account.RELATED_ACCOUNT_TYPE),
            Map.entry(MnyAccount.FIELD_NAME_SZ, OutputFields.Account.NAME),
            Map.entry(MnyAccount.FIELD_OPEN_AMT_SZ, OutputFields.Account.OPENING_AMOUNT),
            Map.entry(MnyAccount.FIELD_STATUS_SZ, OutputFields.Account.STATUS));

    // Column header labels for CSV output.
    // Map <field, header>
    private static final Map<String, String> FIELD_LABELS_CSV = OutputFields.csv(FIELD_LABELS_JSON);

    // Default output columns
    private static final List<String> DEFAULT_FIELDS = List.of(
            MnyAccount.FIELD_NAME_SZ,
            MnyAccount.FIELD_ACCT_TYPE_SZ,
            MnyAccount.FIELD_STATUS_SZ,
            MnyAccount.FIELD_BALANCE_SZ);

    private static final Logger logger =
            LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());

    // ------------------------------------------------------------------------
    // Properties

    private boolean plainOutput;

    // ------------------------------------------------------------------------
    // CommandSpec hook

    @Spec
    public void setCommandSpec(CommandSpec spec) {
        // Append a block to the bottom of --help.
        spec.usageMessage().footer(formatFieldsAvailableHelp(FIELD_LABELS_JSON.values()));
    }

    // ------------------------------------------------------------------------
    // Methods

    /** Subcommand entry point. */
    @Override
    public Integer call() throws IOException {
        // Initialize mixins
        mny.init();
        filters.init();

        OutPath outDirOrFilePath = mny.getOutPath();
        plainOutput = cmdOptions.outputFormat == OutputFormat.PLAIN;

        EnumSet<MnyFile.LoadOption> toLoad = EnumSet.of(MnyFile.LoadOption.ACCOUNTS);
        toLoad.addAll(filters.getLoadOptions());

        if (!plainOutput) {
            // We can definitely be more targeted about what is loaded, but for now, load balances if
            // the output format is not a single plain text property.
            toLoad.add(MnyFile.LoadOption.TRNS);
        }

        // Add valid output path template tokens
        outDirOrFilePath.addTokens(orderedMapOf(Map.entry("ext", EXTENSION_FOR_FORMAT.get(cmdOptions.outputFormat))));

        try (Database db = openMnyFile(mny.getMnyPath())) {
            MnyFile mnyFile = mny.load(db, toLoad, invalidStateAction);

            Collection<MnyAccount> accts = filters.getAccountsToOutput(mnyFile);
            AccountLedgerOptions opts = createLedgerOptions(mnyFile);

            validateOutputOption(opts);

            Map<Integer, AccountLedger> ledgers = LinkedHashMap.newLinkedHashMap(accts.size());

            for (MnyAccount acct : accts) {
                AccountLedger ledger = createLedger(mnyFile, acct, opts);
                ledgers.put(acct.getId(), ledger);

                // Iterate through transactions for the account to calculate balances
                // and mark transactions that will be output.
                ledger.update();
            }

            exportAccountsSummary(outDirOrFilePath, ledgers);

        } catch (InvalidCredentialsException _) {
            logger.error("Invalid password for the Money data file.");
            return 1;
        }

        return 0;
    }

    /**
     * Validate chosen output options.
     *
     * @param accts The collection of accounts to be output.
     * @throws UserFacingException If the output options are invalid.
     */
    private void validateOutputOption(AccountLedgerOptions opts) {
        if (plainOutput && opts.getOutputFields().size() != 1) {
            throw new UserFacingException("Plain output format requires exactly one filter field.");
        }
    }

    /**
     * Creates and configures a AccountLedgerOptions instance for accounts.
     *
     * @param mnyFile The Money file.
     * @return A configured AccountLedgerOptions instance for accounts.
     */
    AccountLedgerOptions createLedgerOptions(MnyFile mnyFile) {
        AccountLedgerOptions opts = new AccountLedgerOptions(
                DEFAULT_FIELDS, MnyAccount.getSchemaFields(), MnyAccount.getExtraFields(), FIELD_LABELS_JSON);

        filters.applyFilterOptions(mnyFile, opts);

        // Plain text output defaults to a simple list of account names.
        if (!filters.hasFilterFields() && plainOutput) {
            opts.setFilterFields(List.of(MnyAccount.FIELD_NAME_SZ));
        }

        return opts;
    }

    /**
     * Exports a summary of the specified accounts to the output.
     *
     * @param mnyFile The Money file instance containing the accounts.
     * @param accts The collection of accounts to be exported.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    private void exportAccountsSummary(OutPath outDirOrFilePath, Map<Integer, AccountLedger> ledgers)
            throws IOException {

        // All accounts have the same ledger options.
        AccountLedgerOptions opts = ledgers.values().iterator().next().getOpts();
        Map<String, String> outputColumns = getOutputFields(opts);

        List<MnyAccount> accts =
                ledgers.values().stream().map(AccountLedger::getAccount).toList();

        if (outDirOrFilePath.isStdout()) {
            outputCollection(cmdOptions.outputFormat, stdOut(), accts, outputColumns, mny.getIncludeBom());
        } else {
            Path outPath = outDirOrFilePath.toAbsolutePath();

            if (getVerbosityLevel().isAtLeast(Verbosity.INFO)) {
                logger.info("Exporting summary to '{}'.", outPath);
            }

            outputCollection(cmdOptions.outputFormat, outPath, accts, outputColumns, mny.getIncludeBom());
        }
    }

    /**
     * Returns the output fields based on the output format.
     *
     * @param opts The output options to use.
     * @return A map of output fields with their corresponding labels.
     */
    public Map<String, String> getOutputFields(AccountLedgerOptions opts) {
        Map<String, String> defaultLabels =
                cmdOptions.outputFormat == OutputFormat.CSV ? FIELD_LABELS_CSV : FIELD_LABELS_JSON;
        return opts.getOutputFields(defaultLabels);
    }

    /**
     * Creates an AccountLedger instance for the given account and options.
     *
     * @param mnyFile The Money file containing the account.
     * @param acct The account for which to create the ledger.
     * @param opts The options to use for the ledger.
     * @return An AccountLedger instance for the given account and options.
     */
    public static AccountLedger createLedger(MnyFile mnyFile, MnyAccount acct, AccountLedgerOptions opts) {
        if (acct instanceof MnyInvestmentAccount investmentAcct) {
            return new InvestmentAccountLedger(mnyFile, investmentAcct, opts);
        } else {
            return new BankingAccountLedger(mnyFile, acct, opts);
        }
    }
}
