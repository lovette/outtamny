package io.github.lovette.outtamny.commands.accounts;

import static io.github.lovette.outtamny.SharedUtils.orderedMapOf;

import io.github.lovette.outtamny.CommandUsageMixin;
import io.github.lovette.outtamny.SharedUtils.Verbosity;
import io.github.lovette.outtamny.UserFacingException;
import io.github.lovette.outtamny.commands.ExportableCommand;
import io.github.lovette.outtamny.commands.FilterOptionsMixin;
import io.github.lovette.outtamny.commands.MnyFileMixin;
import io.github.lovette.outtamny.commands.OutPath;
import io.github.lovette.outtamny.commands.OutputFields;
import io.github.lovette.outtamny.commands.SubcommandBase;
import io.github.lovette.outtamny.mnyobject.MnyAccount;
import io.github.lovette.outtamny.mnyobject.MnyFile;
import io.github.lovette.outtamny.mnyobject.MnyTrn;
import io.github.lovette.outtamny.mnyobject.MnyTrnGrfttFlags;
import io.github.spannm.jackcess.Database;
import io.github.spannm.jackcess.encrypt.InvalidCredentialsException;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.Predicate;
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

    public record PrepareResult(
            @Nullable Integer idFirstPredicateMatch, int indexFirstPredicateMatch, int numPredicateMatches) {}

    public static class PrepareOutputContext {
        public final AccountsOutputOptions opts;

        public PrepareOutputContext(AccountsOutputOptions opts) {
            this.opts = opts;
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
            AccountsOutputOptions opts = createAcctOutputOptions(mnyFile);

            validateOutputOption(opts);

            prepareOutput(accts, opts);

            exportAccountsSummary(outDirOrFilePath, accts, opts);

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
    private void validateOutputOption(AccountsOutputOptions opts) {
        if (plainOutput && opts.getOutputFields().size() != 1) {
            throw new UserFacingException("Plain output format requires exactly one filter field.");
        }
    }

    /**
     * Creates and configures a AccountsOutputOptions instance for accounts.
     *
     * @param mnyFile The Money file.
     * @return A configured AccountsOutputOptions instance for accounts.
     */
    AccountsOutputOptions createAcctOutputOptions(MnyFile mnyFile) {
        AccountsOutputOptions opts = new AccountsOutputOptions(
                DEFAULT_FIELDS, MnyAccount.getSchemaFields(), MnyAccount.getExtraFields(), FIELD_LABELS_JSON);

        filters.applyFilterOptions(mnyFile, opts);

        // Plain text output defaults to a simple list of account names.
        if (!filters.hasFilterFields() && plainOutput) {
            opts.setFilterFields(List.of(MnyAccount.FIELD_NAME_SZ));
        }

        return opts;
    }

    public Map<Integer, PrepareOutputContext> prepareOutput(Collection<MnyAccount> accts, AccountsOutputOptions opts) {
        Map<Integer, PrepareOutputContext> accountContexts = LinkedHashMap.newLinkedHashMap(accts.size());

        // Set output options before exporting (options apply to the account summary too.)
        for (MnyAccount acct : accts) {
            prepareOutput(acct, opts);

            if (acct.isInvestmentAccount() || acct.isLoan()) {
                // Don't show balances we don't properly calculate.
                acct.hideBalance(true);
            }

            accountContexts.put(acct.getId(), new PrepareOutputContext(opts));
        }
        return accountContexts;
    }

    /**
     * Prepares transactions to be output for an account.
     *
     * @param acct The account whose transactions are to be prepared.
     * @param opts The output options to use for preparation.
     * @return The result of preparing the output.
     */
    public PrepareResult prepareOutput(MnyAccount acct, AccountsOutputOptions opts) {
        int nIndex = 0;
        int indexFirstPredicateMatch = 0;
        int numPredicateMatches = 0;
        BigDecimal afterBalance = acct.getOpenAmount();
        MnyTrn trnFirstPredicateMatch = null;
        Predicate<MnyTrn> predicate = opts.getFilterPredicate();

        for (MnyTrn trn : acct.getTrns()) {
            BigDecimal priorBalance = afterBalance;
            MnyTrnGrfttFlags trnFlags = trn.getFlags();

            if (trnFlags.isVoid() || trn.isSplitChild() || trn.isInvestmentXfer()) {
                continue;
            }

            nIndex++;
            afterBalance = priorBalance.add(trn.getAmount());

            if (!predicate.test(trn)) {
                trn.removeIndex();
                continue;
            }

            numPredicateMatches++;

            if (trnFirstPredicateMatch == null) {
                trnFirstPredicateMatch = trn;
                indexFirstPredicateMatch = nIndex;
            }

            trn.setIndex(nIndex);
        }

        acct.setBalance(afterBalance);

        return new PrepareResult(
                (trnFirstPredicateMatch != null) ? trnFirstPredicateMatch.getId() : null,
                indexFirstPredicateMatch,
                numPredicateMatches);
    }

    /**
     * Exports a summary of the specified accounts to the output.
     *
     * @param mnyFile The Money file instance containing the accounts.
     * @param accts The collection of accounts to be exported.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    private void exportAccountsSummary(
            OutPath outDirOrFilePath, Collection<MnyAccount> accts, AccountsOutputOptions opts) throws IOException {

        Map<String, String> outputColumns = getOutputFields(opts);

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
    public Map<String, String> getOutputFields(AccountsOutputOptions opts) {
        Map<String, String> defaultLabels =
                cmdOptions.outputFormat == OutputFormat.CSV ? FIELD_LABELS_CSV : FIELD_LABELS_JSON;
        return opts.getOutputFields(defaultLabels);
    }
}
