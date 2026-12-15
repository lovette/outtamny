package io.github.lovette.outtamny.commands.accounts;

import static io.github.lovette.outtamny.SharedUtils.orderedMapOf;
import static org.apache.commons.lang3.Validate.validState;

import io.github.lovette.outtamny.CommandUsageMixin;
import io.github.lovette.outtamny.SharedUtils.Verbosity;
import io.github.lovette.outtamny.UserFacingException;
import io.github.lovette.outtamny.commands.AccountLedger;
import io.github.lovette.outtamny.commands.AccountLedgerOptions;
import io.github.lovette.outtamny.commands.AccountMonthlyRollup;
import io.github.lovette.outtamny.commands.BankingAccountLedger;
import io.github.lovette.outtamny.commands.ExportableCommand;
import io.github.lovette.outtamny.commands.FilterOptionsMixin;
import io.github.lovette.outtamny.commands.InvestmentAccountLedger;
import io.github.lovette.outtamny.commands.MnyFileMixin;
import io.github.lovette.outtamny.commands.OutPath;
import io.github.lovette.outtamny.commands.OutputFields;
import io.github.lovette.outtamny.commands.PivotableCommand;
import io.github.lovette.outtamny.commands.SubcommandBase;
import io.github.lovette.outtamny.mnyobject.MnyAccount;
import io.github.lovette.outtamny.mnyobject.MnyAccountType;
import io.github.lovette.outtamny.mnyobject.MnyFile;
import io.github.lovette.outtamny.mnyobject.MnyInvestmentAccount;
import io.github.spannm.jackcess.Database;
import io.github.spannm.jackcess.encrypt.InvalidCredentialsException;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;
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
public class AccountsCommand extends SubcommandBase
        implements Callable<Integer>, ExportableCommand, PivotableCommand<MnyAccount> {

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
    // Enums

    private enum RollupBy {
        NONE,
        SWEEP,
        TYPE,
        CLASS,
        NET,
    }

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

        @Option(
                names = {"--rollup"},
                paramLabel = "scheme",
                description =
                        "Aggregation rollup scheme. Valid values: ${COMPLETION-CANDIDATES}. Default: ${DEFAULT-VALUE}",
                completionCandidates = RollupByCandidates.class,
                defaultValue = "sweep",
                order = 4)
        private RollupBy rollupBy = RollupBy.SWEEP;

        @Option(
                names = {"--totals"},
                description = "Include grand total in the output.",
                negatable = true,
                order = 8)
        private boolean includeGrandTotal;
    }

    // ------------------------------------------------------------------------
    // Static classes

    static class FormatOutputFormat extends LowercaseEnumCandidates<OutputFormat> {
        FormatOutputFormat() {
            super(OutputFormat.class);
        }
    }

    static class RollupByCandidates extends LowercaseEnumCandidates<RollupBy> {
        RollupByCandidates() {
            super(RollupBy.class);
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
            Map.entry(MnyAccount.FIELD_ACCT_CLASS_SZ, OutputFields.Account.CLASSIFICATION),
            Map.entry(MnyAccount.FIELD_STATUS_SZ, OutputFields.Account.STATUS));

    // Column header labels for CSV output.
    // Map <field, header>
    private static final Map<String, String> FIELD_LABELS_CSV = OutputFields.csv(FIELD_LABELS_JSON);

    // Default output columns
    private static final List<String> DEFAULT_FIELDS = List.of(
            MnyAccount.FIELD_NAME_SZ,
            MnyAccount.FIELD_ACCT_TYPE_SZ,
            MnyAccount.FIELD_ACCT_CLASS_SZ,
            MnyAccount.FIELD_STATUS_SZ,
            MnyAccount.FIELD_BALANCE_SZ);

    private static final Logger logger =
            LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());

    // ------------------------------------------------------------------------
    // Properties

    @Nullable
    MnyFile mnyFile;

    private boolean plainOutput;

    @Nullable
    private Map<Integer, AccountLedger> sweepLedgersByAcct;

    @Nullable
    private AccountLedgerOptions outputOptions;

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
            mnyFile = mny.load(db, toLoad, invalidStateAction);

            Collection<MnyAccount> accts = filters.getAccountsToOutput(mnyFile);
            List<MnyAccount> invAccts =
                    accts.stream().filter(MnyAccount::isInvestmentAccount).toList();

            if (cmdOptions.rollupBy == RollupBy.SWEEP && invAccts.isEmpty()) {
                // "--account-type sweep --rollup sweep"
                cmdOptions.rollupBy = RollupBy.NONE;
            }

            outputOptions = createLedgerOptions();
            validateOutputOption(outputOptions);

            Map<Integer, AccountLedger> ledgersByAcct = LinkedHashMap.newLinkedHashMap(accts.size());

            for (MnyAccount acct : accts) {
                AccountLedger ledger = createLedger(acct, outputOptions);
                ledgersByAcct.put(acct.getId(), ledger);

                // Iterate through transactions for the account to calculate balances
                // and mark transactions that will be output.
                ledger.update();
            }

            if (!invAccts.isEmpty()) {
                // Ensure related sweep accounts have a ledger even if they are not directly
                // included in account filters e.g. "--account-type investment --rollup sweep".
                initSweepLedgers(invAccts, ledgersByAcct, outputOptions);
            }

            Collection<AccountLedger> ledgers = rollupLedgers(cmdOptions.rollupBy, ledgersByAcct);
            validState(!ledgers.isEmpty());

            Map<Integer, MnyAccount> acctById = ledgers.stream()
                    .collect(Collectors.toMap(l -> l.getAccount().getId(), AccountLedger::getAccount));

            if (plainOutput) {
                // We can simplify the output if only a plain text account field is output
                doPlainOutput(outDirOrFilePath, acctById.values().stream().toList());
            } else {
                Map<Integer, AccountMonthlyRollup> totalsByAccount = createAccountMonthlyRollups(acctById);
                partitionAndPivot(
                        outDirOrFilePath, PivotablePartitionBy.NONE, PivotablePivotBy.NONE, acctById, totalsByAccount);
            }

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
    AccountLedgerOptions createLedgerOptions() {
        AccountLedgerOptions opts = new AccountLedgerOptions(
                DEFAULT_FIELDS, MnyAccount.getSchemaFields(), MnyAccount.getExtraFields(), FIELD_LABELS_JSON);

        Objects.requireNonNull(mnyFile);
        filters.applyFilterOptions(mnyFile, opts);

        // Plain text output defaults to a simple list of account names.
        if (!filters.hasFilterFields() && plainOutput) {
            opts.setFilterFields(List.of(MnyAccount.FIELD_NAME_SZ));
        }

        // Some rollup types make the fields unnecessary (user can override.)
        switch (cmdOptions.rollupBy) {
            case NONE, SWEEP:
                opts.removeDefaultField(MnyAccount.FIELD_ACCT_CLASS_SZ);
                break;
            case TYPE:
                opts.removeDefaultField(MnyAccount.FIELD_NAME_SZ);
                opts.removeDefaultField(MnyAccount.FIELD_STATUS_SZ);
                opts.removeDefaultField(MnyAccount.FIELD_ACCT_CLASS_SZ);
                break;
            case CLASS:
                opts.removeDefaultField(MnyAccount.FIELD_NAME_SZ);
                opts.removeDefaultField(MnyAccount.FIELD_ACCT_TYPE_SZ);
                opts.removeDefaultField(MnyAccount.FIELD_STATUS_SZ);
                break;
            case NET:
                opts.removeDefaultField(MnyAccount.FIELD_ACCT_TYPE_SZ);
                opts.removeDefaultField(MnyAccount.FIELD_STATUS_SZ);
                opts.removeDefaultField(MnyAccount.FIELD_ACCT_CLASS_SZ);
                break;
        }

        return opts;
    }

    /**
     * Initializes the sweep account ledgers for the given collection of accounts.
     *
     * @param accts The collection of accounts to process.
     * @param ledgersByAcct A map of account IDs to their corresponding ledgers.
     * @param opts The ledger options to use when creating new ledgers.
     */
    private void initSweepLedgers(
            Collection<MnyAccount> accts, Map<Integer, AccountLedger> ledgersByAcct, AccountLedgerOptions opts) {

        sweepLedgersByAcct = LinkedHashMap.newLinkedHashMap(accts.size());

        for (MnyAccount acct : accts) {
            validState(acct.isInvestmentAccount());

            Integer relatedId = acct.getRelatedAccountId();
            if (relatedId == null) {
                continue; // doesn't have a sweep
            }

            Objects.requireNonNull(mnyFile);
            MnyAccount sweep = mnyFile.getAccount(relatedId);
            validState(sweep.isSweepAccount());

            AccountLedger ledger = ledgersByAcct.get(relatedId);
            if (ledger == null) {
                ledger = createLedger(sweep, opts);
                ledger.update();
            }

            sweepLedgersByAcct.put(sweep.getId(), ledger);
        }
    }

    /**
     * Creates monthly rollups for the given collection of accounts.
     *
     * @param accts A map of account IDs to their corresponding accounts.
     * @return A map of account IDs to their corresponding monthly rollups.
     */
    private Map<Integer, AccountMonthlyRollup> createAccountMonthlyRollups(Map<Integer, MnyAccount> accts) {
        Map<Integer, AccountMonthlyRollup> totalsByAccount = LinkedHashMap.newLinkedHashMap(accts.size());

        // AccountMonthlyRollup doesn't fit the account summary perfectly, and partitioning and pivoting is not
        // supported yet, but this is the easiest way to get a "Grand Total" row, and sets us up for pivoting in the
        // future.
        for (MnyAccount acct : accts.values()) {
            AccountMonthlyRollup r = new AccountMonthlyRollup(acct, accts.size());
            r.add(acct);
            totalsByAccount.put(acct.getId(), r);
        }

        return Collections.unmodifiableMap(totalsByAccount);
    }

    /**
     * Outputs accounts using default columns without any transaction rollup, pivoting or partitioning.
     */
    private void doPlainOutput(OutPath outPath, Collection<MnyAccount> accts) throws IOException {
        outputPartition(outPath, accts, Collections.emptyMap());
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
    public AccountLedger createLedger(MnyAccount acct, AccountLedgerOptions opts) {
        Objects.requireNonNull(mnyFile);

        if (acct instanceof MnyInvestmentAccount investmentAcct) {
            return new InvestmentAccountLedger(mnyFile, investmentAcct, opts);
        } else {
            return new BankingAccountLedger(mnyFile, acct, opts);
        }
    }

    /**
     * Rolls up the given account ledgers based on the specified rollup strategy.
     *
     * @param rollupBy The rollup strategy to use.
     * @param ledgersByAcct The collection of account ledgers to roll up.
     * @return A collection of rolled-up account ledgers.
     */
    private Collection<AccountLedger> rollupLedgers(RollupBy rollupBy, Map<Integer, AccountLedger> ledgersByAcct) {
        return switch (rollupBy) {
            case SWEEP -> rollupLedgersBySweep(ledgersByAcct);
            case TYPE -> rollupLedgersByType(ledgersByAcct.values());
            case CLASS -> rollupLedgersByClassification(ledgersByAcct.values());
            case NET -> rollupLedgersByNet(ledgersByAcct.values());
            case NONE -> Collections.unmodifiableCollection(ledgersByAcct.values());
        };
    }

    /**
     * Rolls up the given account ledgers by merging investment with its sweep account.
     *
     * @param mnyFile The Money file containing the accounts.
     * @param ledgersByAcct The collection of account ledgers to roll up.
     * @return A collection of rolled-up account ledgers.
     */
    private Collection<AccountLedger> rollupLedgersBySweep(Map<Integer, AccountLedger> ledgersByAcct) {
        Map<Integer, AccountLedger> newLedgers = LinkedHashMap.newLinkedHashMap(ledgersByAcct.size());

        for (AccountLedger ledger : ledgersByAcct.values()) {
            MnyAccount acct = ledger.getAccount();
            Integer relatedId = acct.getRelatedAccountId();

            if (acct.isSweepAccount()) {
                continue; // skip sweep accounts
            }

            if (acct.isInvestmentAccount() && relatedId != null) {
                Objects.requireNonNull(sweepLedgersByAcct);
                AccountLedger relatedLedger = sweepLedgersByAcct.get(relatedId);
                Objects.requireNonNull(
                        relatedLedger,
                        "Balance is not available for the account related to '" + acct.getName()
                                + "'. Is the account filtered out?");

                ledger = ledger.merge(relatedLedger);
            }

            newLedgers.put(acct.getId(), ledger);
        }

        return Collections.unmodifiableCollection(newLedgers.values());
    }

    /**
     * Rolls up the given account ledgers by account type.
     *
     * @param mnyFile The Money file containing the accounts.
     * @param ledgers The collection of account ledgers to roll up.
     * @return A collection of rolled-up account ledgers.
     */
    private Collection<AccountLedger> rollupLedgersByType(Collection<AccountLedger> ledgers) {
        // Output will be in the order of the enum constants
        EnumMap<MnyAccountType, AccountLedger> ledgerForType = new EnumMap<>(MnyAccountType.class);

        for (AccountLedger ledger : ledgers) {
            MnyAccount acct = ledger.getAccount();
            MnyAccountType accountType = acct.isSweepAccount()
                    ? MnyAccountType.INVESTMENT // Sweep balance is merged with its investment account
                    : acct.getAccountType();
            AccountLedger existingLedger = ledgerForType.get(accountType);

            if (existingLedger != null) {
                ledger = existingLedger.merge(ledger);
            }

            ledger.setName(accountType.getName());
            ledgerForType.put(accountType, ledger);
        }

        return Collections.unmodifiableCollection(ledgerForType.values());
    }

    /**
     * Rolls up the given account ledgers by classification.
     *
     * @param mnyFile The Money file containing the accounts.
     * @param ledgers The collection of account ledgers to roll up.
     * @return A collection of rolled-up account ledgers.
     */
    private Collection<AccountLedger> rollupLedgersByClassification(Collection<AccountLedger> ledgers) {
        // Output will be in the order of the enum constants
        EnumMap<MnyAccountType.Classification, AccountLedger> ledgerForType =
                new EnumMap<>(MnyAccountType.Classification.class);

        for (AccountLedger ledger : ledgers) {
            MnyAccount acct = ledger.getAccount();
            MnyAccountType.Classification classification = acct.getClassification();
            AccountLedger existingLedger = ledgerForType.get(classification);

            if (existingLedger != null) {
                ledger = existingLedger.merge(ledger);
            }

            ledger.setName(classification.getName());
            ledgerForType.put(classification, ledger);
        }

        return Collections.unmodifiableCollection(ledgerForType.values());
    }

    /**
     * Rolls up the given account ledgers by net.
     *
     * @param mnyFile The Money file containing the accounts.
     * @param ledgers The collection of account ledgers to roll up.
     * @return A collection of rolled-up account ledgers.
     */
    private List<AccountLedger> rollupLedgersByNet(Collection<AccountLedger> ledgers) {
        AccountLedger netLedger = null;

        for (AccountLedger ledger : ledgers) {
            ledger = (netLedger != null) ? netLedger.merge(ledger) : ledger;
            ledger.setName("Net Total");
            netLedger = ledger;
        }

        return Collections.singletonList(netLedger);
    }

    /**
     * Returns the output fields based on the output format.
     *
     * @param pivotFields Any pivot fields to append to default output fields.
     * @return An unmodifiable map of output fields with their corresponding labels.
     */
    public Map<String, String> getOutputFields(Map<String, String> pivotFields) {
        Objects.requireNonNull(outputOptions);

        Map<String, String> defaultLabels =
                cmdOptions.outputFormat == OutputFormat.CSV ? FIELD_LABELS_CSV : FIELD_LABELS_JSON;

        Map<String, String> outputFields = outputOptions.getOutputFields(defaultLabels);

        if (!pivotFields.isEmpty()) {
            Map<String, String> combinedFields = new LinkedHashMap<>(outputFields);
            combinedFields.putAll(pivotFields);
            outputFields = Collections.unmodifiableMap(combinedFields);
        }

        return outputFields;
    }

    // ------------------------------------------------------------------------
    // Abstract methods

    @Override
    public void outputPartition(OutPath outPath, Collection<MnyAccount> accts, Map<String, String> pivotFields)
            throws IOException {

        if (accts.isEmpty()) {
            return; // Nothing to output
        }

        Map<String, String> outputFields = getOutputFields(pivotFields);

        if (outPath.isStdout()) {
            outputCollection(cmdOptions.outputFormat, stdOut(), accts, outputFields, mny.getIncludeBom());
        } else {
            Path path = outPath.toAbsolutePath();

            if (getVerbosityLevel().isAtLeast(Verbosity.INFO)) {
                logger.info("Exporting summary to '{}'.", path);
            }

            outputCollection(cmdOptions.outputFormat, path, accts, outputFields, mny.getIncludeBom());
        }
    }

    @Override
    public boolean includeGrandTotal() {
        return cmdOptions.includeGrandTotal;
    }

    @Override
    public MnyAccount createGrandTotalObject(BigDecimal amt) {
        Objects.requireNonNull(mnyFile);
        MnyAccount acct = new MnyAccount(Collections.emptyMap());
        acct.init(); // postLoad is unnecessary; we don't need to initalize any other properties
        acct.setName(OutputFields.FIELD_PIVOT_TOTAL_ROW_NAME);
        acct.setBalance(amt);
        return acct;
    }

    @Override
    public void setAmount(MnyAccount acct, BigDecimal amt) {
        acct.setBalance(amt);
    }

    @Override
    public void setAmount(MnyAccount acct, String field, BigDecimal amt) {
        acct.put(field, acct.formatAmount(amt));
    }
}
