package io.github.lovette.outtamny.commands.ledger;

import static io.github.lovette.outtamny.SharedUtils.orderedMapOf;

import io.github.lovette.outtamny.CommandUsageMixin;
import io.github.lovette.outtamny.SharedUtils.Verbosity;
import io.github.lovette.outtamny.UserFacingException;
import io.github.lovette.outtamny.commands.AccountLedger;
import io.github.lovette.outtamny.commands.AccountLedgerHoldings;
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
import io.github.lovette.outtamny.mnyobject.MnyAccountType;
import io.github.lovette.outtamny.mnyobject.MnyFile;
import io.github.lovette.outtamny.mnyobject.MnyInvestmentAccount;
import io.github.lovette.outtamny.mnyobject.MnyObject;
import io.github.lovette.outtamny.mnyobject.MnyPayee;
import io.github.lovette.outtamny.mnyobject.MnyTrn;
import io.github.spannm.jackcess.Database;
import io.github.spannm.jackcess.encrypt.InvalidCredentialsException;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import picocli.CommandLine.ArgGroup;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParseResult;
import picocli.CommandLine.Spec;

@Command(name = "ledger", description = "Export account transactions as CSV, JSON and JSONL.")
public class LedgerCommand extends SubcommandBase implements Callable<Integer>, ExportableCommand {

    // ------------------------------------------------------------------------
    // Enums

    private enum PartitionBy {
        NONE,
        ACCOUNT,
    }

    // Ledger does not support PLAIN output
    enum LedgerOutputFormat {
        CSV,
        JSON,
        JSONL
    }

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

    @ArgGroup(heading = "%nLedger Options:%n", validate = false, order = 5)
    public LedgerOptions cmdOptions = new LedgerOptions();

    public static class LedgerOptions {
        @Option(
                names = {"-f", "--format"},
                paramLabel = "format",
                description = "Output format. Valid values: ${COMPLETION-CANDIDATES}.",
                completionCandidates = FormatLedgerOutputFormat.class,
                order = 2)
        private LedgerOutputFormat ledgerOutputFormat = LedgerOutputFormat.CSV;

        @Option(
                names = {"--splits"},
                paramLabel = "scheme",
                description = "Control how transaction splits are displayed. Valid values: ${COMPLETION-CANDIDATES}.",
                completionCandidates = FormatShowSplits.class,
                order = 4)
        private AccountLedgerOptions.IncludeSplitsOpts showSplits = AccountLedgerOptions.IncludeSplitsOpts.INLINE;

        @Option(
                names = {"--running-balance"},
                paramLabel = "scheme",
                description = "Running balance calculation. Valid values: ${COMPLETION-CANDIDATES}.",
                completionCandidates = FormatRunningBalance.class,
                order = 6)
        private AccountLedgerOptions.RunningBalance runningBalance = AccountLedgerOptions.RunningBalance.NONE;

        @Option(
                names = {"--opening-balance"},
                description = "Include account open balance as the first transaction.",
                negatable = true,
                order = 8)
        private boolean includeOpeningBalance;

        @Option(
                names = {"--prices", "--security-prices"},
                paramLabel = "scheme",
                description =
                        "Control how security price activity is displayed. Valid values: ${COMPLETION-CANDIDATES}. Default: ${DEFAULT-VALUE}",
                completionCandidates = FormatIncludeSecurityPrices.class,
                defaultValue = "none",
                order = 10)
        private AccountLedgerOptions.IncludeSecurityPrices showPrices = AccountLedgerOptions.IncludeSecurityPrices.NONE;

        @Option(
                names = {"--by", "--partition-by"},
                paramLabel = "scheme",
                description = "Output file partition scheme. Valid values: ${COMPLETION-CANDIDATES}.",
                completionCandidates = FormatPartitionBy.class,
                order = 12)
        @Nullable
        private PartitionBy partitionBy;
    }

    // ------------------------------------------------------------------------
    // Static classes

    static class FormatLedgerOutputFormat extends LowercaseEnumCandidates<LedgerOutputFormat> {
        FormatLedgerOutputFormat() {
            super(LedgerOutputFormat.class);
        }
    }

    static class FormatRunningBalance extends LowercaseEnumCandidates<AccountLedgerOptions.RunningBalance> {
        FormatRunningBalance() {
            super(AccountLedgerOptions.RunningBalance.class);
        }
    }

    static class FormatIncludeSecurityPrices
            extends LowercaseEnumCandidates<AccountLedgerOptions.IncludeSecurityPrices> {
        FormatIncludeSecurityPrices() {
            super(AccountLedgerOptions.IncludeSecurityPrices.class);
        }
    }

    static class FormatShowSplits extends LowercaseEnumCandidates<AccountLedgerOptions.IncludeSplitsOpts> {
        FormatShowSplits() {
            super(AccountLedgerOptions.IncludeSplitsOpts.class);
        }
    }

    static class FormatPartitionBy extends LowercaseEnumCandidates<PartitionBy> {
        FormatPartitionBy() {
            super(PartitionBy.class);
        }
    }

    // ------------------------------------------------------------------------
    // Static properties

    private static final Logger logger =
            LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());

    // Field labels for JSON output.
    // Labels can also be used with --field option.
    // Map <field, label>
    public static final Map<String, String> FIELD_LABELS_JSON = Map.ofEntries(
            Map.entry(MnyTrn.FIELD_HACCT, OutputFields.Trn.ACCT_ID),
            Map.entry(MnyTrn.FIELD_HACCT_SZ, OutputFields.Trn.ACCT_NAME),
            Map.entry(MnyTrn.FIELD_CHECK_NUM, OutputFields.Trn.CHECK_NUM),
            Map.entry(MnyTrn.FIELD_DATE_SZ, OutputFields.Trn.DATE_SZ),
            Map.entry(MnyTrn.FIELD_PAYEE_SZ, OutputFields.Trn.PAYEE),
            Map.entry(MnyTrn.FIELD_MEMO, OutputFields.Trn.MEMO),
            Map.entry(MnyTrn.FIELD_CATEGORYFULL_SZ, OutputFields.Trn.CATEGORY_FULLNAME),
            Map.entry(MnyTrn.FIELD_AMOUNT_SZ, OutputFields.Trn.AMOUNT),
            Map.entry(MnyTrn.FIELD_BALANCE_AFTER_SZ, OutputFields.Trn.BALANCE),
            Map.entry(MnyTrn.FIELD_SEC_NAME, OutputFields.Trn.INV_NAME),
            Map.entry(MnyTrn.FIELD_SEC_ACT_SZ, OutputFields.Trn.INV_ACT_SZ),
            Map.entry(MnyTrn.FIELD_SEC_QTY_SZ, OutputFields.Trn.INV_QTY_SZ),
            Map.entry(MnyTrn.FIELD_SEC_PRICE_SZ, OutputFields.Trn.INV_PRICE_SZ),
            Map.entry(MnyTrn.FIELD_SEC_AMOUNT_SZ, OutputFields.Trn.INV_AMOUNT_SZ));

    // Column header labels for CSV output.
    // Map <field, header>
    private static final Map<String, String> FIELD_LABELS_CSV = OutputFields.csv(FIELD_LABELS_JSON);

    // Default output columns
    public static final List<String> DEFAULT_FIELDS = List.of(
            MnyTrn.FIELD_HACCT_SZ,
            MnyTrn.FIELD_CHECK_NUM,
            MnyTrn.FIELD_DATE_SZ,
            MnyTrn.FIELD_PAYEE_SZ,
            MnyTrn.FIELD_MEMO,
            MnyTrn.FIELD_CATEGORYFULL_SZ,
            MnyTrn.FIELD_AMOUNT_SZ,
            MnyTrn.FIELD_BALANCE_AFTER_SZ);

    // Default output columns for investments
    public static final List<String> DEFAULT_FIELDS_INVESTMENT = List.of(
            MnyTrn.FIELD_HACCT_SZ,
            MnyTrn.FIELD_DATE_SZ,
            MnyTrn.FIELD_SEC_NAME,
            MnyTrn.FIELD_SEC_ACT_SZ,
            MnyTrn.FIELD_SEC_QTY_SZ,
            MnyTrn.FIELD_SEC_PRICE_SZ,
            MnyTrn.FIELD_SEC_AMOUNT_SZ, // Same value as FIELD_AMOUNT_SZ
            MnyTrn.FIELD_MEMO);

    // ------------------------------------------------------------------------
    // Properties

    OutputFormat outputFormat = OutputFormat.CSV;

    @Nullable
    MnyFile mnyFile;

    boolean combinedLedger; // single output stream with multiple accounts
    boolean mixedLedger; // output stream contains multiple account types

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

        this.outputFormat = switch (cmdOptions.ledgerOutputFormat) {
            case CSV -> OutputFormat.CSV;
            case JSON -> OutputFormat.JSON;
            case JSONL -> OutputFormat.JSONL;
        };

        EnumSet<MnyFile.LoadOption> toLoad = EnumSet.of(MnyFile.LoadOption.TRNS);

        try (Database db = openMnyFile(mny.getMnyPath())) {
            mnyFile = mny.load(db, toLoad, invalidStateAction);

            Collection<MnyAccount> accts = filters.getAccountsToOutput(mnyFile);

            setAndValidateOutputOptions(outDirOrFilePath, accts);

            Objects.requireNonNull(cmdOptions.partitionBy);

            // Set tokens *after* default output options.
            initOutPathTokens(outDirOrFilePath);

            AccountLedgerOptions opts = null;
            Map<Integer, AccountLedger> ledgers = LinkedHashMap.newLinkedHashMap(accts.size());
            boolean debugHoldings = false;

            for (MnyAccount acct : accts) {
                if (opts == null || cmdOptions.partitionBy == PartitionBy.ACCOUNT) {
                    opts = createLedgerOptions(acct);
                }

                AccountLedger ledger = createLedger(mnyFile, acct, opts);
                ledgers.put(acct.getId(), ledger);

                // Iterate through transactions for the account to calculate balances
                // and mark transactions that will be output.
                ledger.update();

                if (debugHoldings && ledger instanceof InvestmentAccountLedger invLedger) {
                    Objects.requireNonNull(mnyFile);
                    AccountLedgerHoldings holdings = invLedger.getHoldings();
                    logger.info("---------");
                    logger.info("{} holdings:", acct.getName());
                    for (String val : holdings.getValueStrings()) {
                        logger.info("- {}", val);
                    }
                    logger.info("Total value: {}", holdings.getValue());
                }
            }

            outputLedgers(outDirOrFilePath, ledgers);

            if (accts.size() > 1 && getVerbosityLevel().isAtLeast(Verbosity.DEBUG)) {
                writeDebugFiles(outDirOrFilePath, accts);
            }

        } catch (InvalidCredentialsException _) {
            logger.error("Invalid password for the Money data file.");
            return 1;
        }

        return 0;
    }

    /**
     * Initializes the output path tokens that can be used in the output file name template.
     *
     * @param outPath The output directory or file path (modified in-place.)
     */
    private void initOutPathTokens(OutPath outPath) {
        Objects.requireNonNull(cmdOptions.partitionBy);

        outPath.addTokens(orderedMapOf(
                Map.entry("ext", EXTENSION_FOR_FORMAT.get(outputFormat)),
                Map.entry("partition", cmdOptions.partitionBy.name().toLowerCase())));

        // These may by set depending on context.
        outPath.addToken("accountId", null);
        outPath.addToken("accountName", null);

        // Aliases
        outPath.addToken("account", "{accountName}");
        outPath.addToken("partition.account", "{accountName}");
        outPath.addToken("partition.accountId", "{accountId}");
        outPath.addToken("partition.accountName", "{accountName}");
        outPath.addToken("by", "{partition}");
        outPath.addToken("by.year", "{partition.year}");
        outPath.addToken("by.month", "{partition.month}");
        outPath.addToken("by.account", "{accountName}");
        outPath.addToken("by.accountId", "{accountId}");
        outPath.addToken("by.accountName", "{accountName}");
    }

    /**
     * Sets default output options based on the context if they are not explicitly specified.
     *
     * @param accts The collection of accounts to be output.
     */
    private void setAndValidateOutputOptions(OutPath outPath, Collection<MnyAccount> accts) {
        Objects.requireNonNull(spec);

        ParseResult parse = spec.commandLine().getParseResult();
        Set<MnyAccountType> outputAccountTypes =
                accts.stream().map(MnyAccount::getAccountType).collect(Collectors.toSet());

        if (cmdOptions.partitionBy == null) {
            // Set default parition scheme based on the output path and context.
            if (outPath.isStdout()) {
                cmdOptions.partitionBy = PartitionBy.NONE;
            } else if (outPath.isDirectory()) {
                cmdOptions.partitionBy = PartitionBy.ACCOUNT;
            } else {
                cmdOptions.partitionBy = PartitionBy.NONE; // output to a single file
            }
        }

        if (accts.size() == 1 && cmdOptions.partitionBy == PartitionBy.NONE) {
            // With a single account we can switch the partition scheme to
            // allow options like opening balance and running balance
            // which are disallowed when output combines multiple accounts.
            cmdOptions.partitionBy = PartitionBy.ACCOUNT;
        }

        if (accts.size() == 1 || cmdOptions.partitionBy == PartitionBy.ACCOUNT) {
            // Each account has its own ledger output.
            combinedLedger = false;
            mixedLedger = false;
        } else {
            combinedLedger = true;
            mixedLedger = outputAccountTypes.size() > 1;
        }

        if (!combinedLedger) {
            boolean explicitOpeningBalance = parse.hasMatchedOption("--opening-balance");
            boolean explicitRunningBalance = parse.hasMatchedOption("--running-balance");

            if (!explicitOpeningBalance) {
                cmdOptions.includeOpeningBalance = true;
            }
            if (!explicitRunningBalance) {
                cmdOptions.runningBalance = AccountLedgerOptions.RunningBalance.PRIOR;
            }
        }

        if (cmdOptions.partitionBy == PartitionBy.NONE) {
            if (accts.size() > 1) {
                if (cmdOptions.runningBalance != AccountLedgerOptions.RunningBalance.NONE) {
                    throw new UserFacingException(
                            "Running balance requires a single account or partition by 'account'.");
                }
                if (cmdOptions.includeOpeningBalance) {
                    throw new UserFacingException(
                            "Opening balance requires a single account or partition by 'account'.");
                }
            }
        } else {
            if (accts.size() > 1 && !outPath.isDirectory()) {
                throw new UserFacingException(
                        "The selected partition scheme requires a single account or an output directory.");
            }
        }
    }

    /**
     * Creates and configures a MnyLedgerOptions instance for transactions.
     *
     * @param mnyFile The Money file.
     * @param acct The account for which ledger options are being created.
     * @return A configured MnyLedgerOptions instance for transactions.
     */
    AccountLedgerOptions createLedgerOptions(@Nullable MnyAccount acct) {
        Objects.requireNonNull(mnyFile);

        boolean useInvestmentFields = (acct != null && acct.isInvestmentAccount() && !mixedLedger);
        List<String> outputFields = useInvestmentFields ? DEFAULT_FIELDS_INVESTMENT : DEFAULT_FIELDS;

        AccountLedgerOptions opts = new AccountLedgerOptions(
                outputFields, MnyTrn.getSchemaFields(), MnyTrn.getExtraFields(), FIELD_LABELS_JSON);

        filters.applyFilterOptions(mnyFile, opts);

        opts.setRunningBalance(cmdOptions.runningBalance);
        opts.setIncludeSplits(cmdOptions.showSplits);
        opts.setIncludePrices(cmdOptions.showPrices);
        opts.setIncludeOpeningBalance(cmdOptions.includeOpeningBalance);

        // Split parents don't have a category so when filtering by category
        // we need to make sure category is shown!
        if (!opts.getFilterCategories().isEmpty()) {
            opts.setIncludeSplits(AccountLedgerOptions.IncludeSplitsOpts.ONLY);
        }

        if (!combinedLedger) {
            // Account name field is not necessary (user can override.)
            opts.removeDefaultField(MnyTrn.FIELD_HACCT_SZ);
        }

        if (opts.getRunningBalance() == AccountLedgerOptions.RunningBalance.NONE) {
            // Balance field is not necessary (user can override.)
            opts.removeDefaultField(MnyTrn.FIELD_BALANCE_AFTER_SZ);
        }

        if (useInvestmentFields) {
            if (opts.getIncludePrices() == AccountLedgerOptions.IncludeSecurityPrices.ONLY) {
                opts.removeDefaultField(MnyTrn.FIELD_SEC_QTY_SZ);
                opts.removeDefaultField(MnyTrn.FIELD_SEC_AMOUNT_SZ);
            } else {
                // Memo is most helpful when only price updates are shown (user can override.)
                opts.removeDefaultField(MnyTrn.FIELD_MEMO);
            }
        }

        return opts;
    }

    /**
     * Outputs the ledger for the specified accounts to the given output path.
     *
     * @param outPath The output directory or file path.
     * @param ledgers The mapping of account IDs to their respective ledger contexts.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    private void outputLedgers(OutPath outPath, Map<Integer, AccountLedger> ledgers) throws IOException {
        Objects.requireNonNull(cmdOptions.partitionBy);

        switch (cmdOptions.partitionBy) {
            case NONE:
                { // When not partitioning, all accounts have the same ledger options.
                    AccountLedgerOptions opts =
                            ledgers.values().iterator().next().getOpts();
                    List<MnyAccount> accts = ledgers.values().stream()
                            .map(AccountLedger::getAccount)
                            .toList();
                    outputLedgerPartitionByNone(outPath, accts, opts);
                }
                break;
            case ACCOUNT:
                outputLedgerPartitionByAccount(outPath, ledgers);
                break;
        }
    }

    /**
     * Outputs the ledger for all account transactions to the given output path.
     * No opening balance transaction will be included at the beginning of the output.
     *
     * @param outPath The output directory or file path.
     * @param accts The collection of accounts whose transactions are to be output.
     * @param opts The ledger options to apply.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    private void outputLedgerPartitionByNone(OutPath outPath, Collection<MnyAccount> accts, AccountLedgerOptions opts)
            throws IOException {

        Stream<MnyTrn> trns =
                accts.stream().flatMap(acct -> acct.getTrns().stream()).filter(opts.getStreamPredicate());

        outputToStream(outPath, outputFormat, trns, getOutputFields(opts));
    }

    /**
     * Outputs the ledger for the specified accounts to the given output path.
     *
     * @param outPath The output directory or file path.
     * @param ledgers The mapping of account IDs to their respective ledger contexts.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    private void outputLedgerPartitionByAccount(OutPath outPath, Map<Integer, AccountLedger> ledgers)
            throws IOException {

        for (AccountLedger ledger : ledgers.values()) {
            outputAccount(outPath, ledger);
        }
    }

    /**
     * Exports the transactions of a specific account to the output.
     * An optional opening balance transaction may be included at the beginning of the output.
     *
     * @param outPath The output directory, file path or stdout.
     * @param ledger The context containing ledger options and prepare result.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    private void outputAccount(OutPath outPath, AccountLedger ledger) throws IOException {
        MnyAccount acct = ledger.getAccount();
        AccountLedgerOptions opts = ledger.getOpts();

        boolean includeOpeningBalance = opts.includeOpeningBalance();
        if (acct.isInvestmentAccount()) {
            // Investment accounts do not have an opening balance - their cash account does.
            includeOpeningBalance = false;
        }

        outPath.setToken("accountId", acct.getId());
        outPath.setToken("accountName", acct.getName());

        outPath.setDefaultFileName("{command} {accountName}");

        Stream<MnyTrn> trns = acct.getTrns().stream().filter(opts.getStreamPredicate());

        if (includeOpeningBalance) {
            MnyTrn trnOpeningBalance = createOpeningBalanceTrn(ledger);
            if (trnOpeningBalance != null) {
                trns = Stream.concat(Stream.of(trnOpeningBalance), trns);
            }
        }

        outputToStream(outPath, outputFormat, trns, getOutputFields(opts));
    }

    /**
     * Outputs a collection of MnyObject objects to stdout or the specified file name.
     *
     * @param outputFormat The format in which to output the data.
     * @param outPath The output directory or file path.
     * @param objs The collection of MnyObject objects to output.
     * @param outputFields The mapping of output fields to use.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    private void outputToStream(
            OutPath outPath,
            OutputFormat outputFormat,
            Stream<? extends MnyObject> objs,
            Map<String, String> outputFields)
            throws IOException {

        if (outPath.isStdout()) {
            outputCollection(outputFormat, stdOut(), objs, outputFields, mny.getIncludeBom());
        } else {
            outputToPath(outPath, outputFormat, objs, outputFields);
        }
    }

    /**
     * Outputs a collection of MnyObject objects to the specified file name using the provided columns mapping.
     *
     * @param outputFormat The format in which to output the data.
     * @param outPath The output directory or file path.
     * @param objs The collection of MnyObject objects to output.
     * @param opts The ledger options to use.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    private void outputToPath(
            OutPath outPath,
            OutputFormat outputFormat,
            Stream<? extends MnyObject> objs,
            Map<String, String> outputFields)
            throws IOException {

        Path absOutPath = outPath.toAbsolutePath();

        if (getVerbosityLevel().isAtLeast(Verbosity.INFO)) {
            logger.info("Exporting ledger to '{}'.", absOutPath);
        }

        outputCollection(outputFormat, absOutPath, objs, outputFields, mny.getIncludeBom());
    }

    /**
     * Create payee and transaction to include ledger opening balance.
     *
     * We can use the account opening balance if it's available and transactions are not being filtered.
     * Both date and opening amount are optional ACCT properties. Use transaction date and amount
     * for missing account properties.
     *
     * @param ledger The context containing ledger options and prepare result.
     * @return The opening balance transaction, or null if it could not be created.
     */
    @Nullable
    private MnyTrn createOpeningBalanceTrn(AccountLedger ledger) {
        Objects.requireNonNull(mnyFile);

        String payeeName = MnyPayee.PAYEE_OPENING_BALANCE;
        Integer firstTrnId = ledger.getFirstPredicateMatchId();
        LocalDate dt = null;
        BigDecimal amt = null;
        MnyAccount acct = ledger.getAccount();

        if (!ledger.openingBalanceIsFiltered()) {
            dt = acct.getOpenDate();
            amt = acct.getOpenAmount();
        }

        if ((dt == null || amt == null) && firstTrnId != null) {
            MnyTrn firstTrn = mnyFile.getTrn(firstTrnId);

            if (dt == null) {
                dt = firstTrn.getDate();
            }
            if (amt == null) {
                amt = firstTrn.getBalancePrior();
            }

            payeeName = String.format("%s as of %s", payeeName, firstTrn.formatDate(dt));
        }

        // Last resort
        if (dt == null) {
            dt = LocalDate.now(Clock.systemUTC());
        }
        if (amt == null) {
            amt = BigDecimal.ZERO;
        }

        return mnyFile.createOpeningBalanceTrn(acct, dt, payeeName, amt);
    }

    /**
     * Writes files useful for debugging.
     *
     * @param accts The collection of accounts to process.
     * @throws IOException If an I/O error occurs while writing the debug files.
     */
    private void writeDebugFiles(OutPath outPath, Collection<MnyAccount> accts) throws IOException {
        Objects.requireNonNull(mnyFile);

        // Since we're outputting multiple accounts, add a column with account id
        List<String> debugFilterFields = new ArrayList<>();
        debugFilterFields.add(MnyTrn.FIELD_INDEX);
        debugFilterFields.add("+" + MnyTrn.FIELD_HACCT_INT);
        debugFilterFields.add("+" + MnyTrn.FIELD_HACCT_SZ);
        debugFilterFields.add("+" + MnyTrn.FIELD_HTRN);
        debugFilterFields.add("+" + "debug");

        // Note: Other filters such as categories that 'applyFilterOptions' sets are not being set.
        AccountLedgerOptions debugOpts = createLedgerOptions(null);
        debugOpts.enableDebugOut();
        debugOpts.setFilterFields(debugFilterFields);
        debugOpts.setFilterDates(filters.getFilterDateFromSpec(), filters.getFilterDateToSpec());

        for (MnyAccount acct : accts) {
            AccountLedger ledger = createLedger(mnyFile, acct, debugOpts);
            ledger.update();
            acct.logUnknownFlagsSummary();
        }

        boolean filtered = true;
        Stream<MnyTrn> trnsStream;

        if (filtered) {
            trnsStream = mnyFile.getTrns().stream().filter(debugOpts.getStreamPredicate());
        } else {
            trnsStream = mnyFile.getTrns().stream();
        }

        outPath.setFileName("debugtrns.csv");

        outputToPath(outPath, OutputFormat.CSV, trnsStream, getOutputFields(debugOpts));
    }

    /**
     * Returns the output fields based on the output format.
     *
     * @param opts The output options to use.
     * @return A map of output fields with their corresponding labels.
     */
    public Map<String, String> getOutputFields(AccountLedgerOptions opts) {
        Map<String, String> defaultLabels = outputFormat == OutputFormat.CSV ? FIELD_LABELS_CSV : FIELD_LABELS_JSON;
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
