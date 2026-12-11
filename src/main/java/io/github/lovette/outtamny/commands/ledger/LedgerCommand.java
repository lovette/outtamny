package io.github.lovette.outtamny.commands.ledger;

import static io.github.lovette.outtamny.SharedUtils.orderedMapOf;
import static org.apache.commons.lang3.Validate.validState;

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
import io.github.lovette.outtamny.mnyobject.MnyAccountType;
import io.github.lovette.outtamny.mnyobject.MnyFile;
import io.github.lovette.outtamny.mnyobject.MnyInvestmentAccount;
import io.github.lovette.outtamny.mnyobject.MnyInvestmentTrn;
import io.github.lovette.outtamny.mnyobject.MnyObject;
import io.github.lovette.outtamny.mnyobject.MnyPayee;
import io.github.lovette.outtamny.mnyobject.MnySecurity;
import io.github.lovette.outtamny.mnyobject.MnySecurityPrice;
import io.github.lovette.outtamny.mnyobject.MnySecurityPriceSource;
import io.github.lovette.outtamny.mnyobject.MnyTrn;
import io.github.lovette.outtamny.mnyobject.MnyTrnGrfttFlags;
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
import java.util.function.Predicate;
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
        private LedgerOutputOptions.IncludeSplitsOpts showSplits = LedgerOutputOptions.IncludeSplitsOpts.INLINE;

        @Option(
                names = {"--running-balance"},
                paramLabel = "scheme",
                description = "Running balance calculation. Valid values: ${COMPLETION-CANDIDATES}.",
                completionCandidates = FormatRunningBalance.class,
                order = 6)
        private LedgerOutputOptions.RunningBalance runningBalance = LedgerOutputOptions.RunningBalance.NONE;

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
        private LedgerOutputOptions.IncludeSecurityPrices showPrices = LedgerOutputOptions.IncludeSecurityPrices.NONE;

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

    static class FormatRunningBalance extends LowercaseEnumCandidates<LedgerOutputOptions.RunningBalance> {
        FormatRunningBalance() {
            super(LedgerOutputOptions.RunningBalance.class);
        }
    }

    static class FormatIncludeSecurityPrices
            extends LowercaseEnumCandidates<LedgerOutputOptions.IncludeSecurityPrices> {
        FormatIncludeSecurityPrices() {
            super(LedgerOutputOptions.IncludeSecurityPrices.class);
        }
    }

    static class FormatShowSplits extends LowercaseEnumCandidates<LedgerOutputOptions.IncludeSplitsOpts> {
        FormatShowSplits() {
            super(LedgerOutputOptions.IncludeSplitsOpts.class);
        }
    }

    static class FormatPartitionBy extends LowercaseEnumCandidates<PartitionBy> {
        FormatPartitionBy() {
            super(PartitionBy.class);
        }
    }

    public record PrepareResult(
            @Nullable Integer idFirstPredicateMatch, int indexFirstPredicateMatch, int numPredicateMatches) {
        public boolean openingBalanceIsFiltered() {
            return numPredicateMatches > 1 && indexFirstPredicateMatch != 1;
        }
    }

    public static class LedgerOutputContext {
        public final MnyAccount acct;
        public final LedgerOutputOptions opts;
        public PrepareResult result;

        public LedgerOutputContext(MnyAccount acct, LedgerOutputOptions opts, PrepareResult result) {
            this.acct = acct;
            this.opts = opts;
            this.result = result;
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

            LedgerOutputOptions opts = null;
            Map<Integer, LedgerOutputContext> contexts = LinkedHashMap.newLinkedHashMap(accts.size());

            // Iterate through transactions for each account to calculate balances
            // and mark transactions that will be output.
            for (MnyAccount acct : accts) {
                if (opts == null || cmdOptions.partitionBy == PartitionBy.ACCOUNT) {
                    opts = createLedgerOptions(acct);
                }

                if (acct instanceof MnyInvestmentAccount investmentAcct) {
                    createSecurityPriceUpdateActivity(investmentAcct, opts.getIncludePrices());
                }

                PrepareResult result = applyLedgerOptions(acct, opts);
                contexts.put(acct.getId(), new LedgerOutputContext(acct, opts, result));
            }

            outputLedger(outDirOrFilePath, contexts);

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
                cmdOptions.runningBalance = LedgerOutputOptions.RunningBalance.PRIOR;
            }
        }

        if (cmdOptions.partitionBy == PartitionBy.NONE) {
            if (accts.size() > 1) {
                if (cmdOptions.runningBalance != LedgerOutputOptions.RunningBalance.NONE) {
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
    LedgerOutputOptions createLedgerOptions(@Nullable MnyAccount acct) {
        Objects.requireNonNull(mnyFile);

        boolean useInvestmentFields = (acct != null && acct.isInvestmentAccount() && !mixedLedger);
        List<String> outputFields = useInvestmentFields ? DEFAULT_FIELDS_INVESTMENT : DEFAULT_FIELDS;

        LedgerOutputOptions opts = new LedgerOutputOptions(
                outputFields, MnyTrn.getSchemaFields(), MnyTrn.getExtraFields(), FIELD_LABELS_JSON);

        filters.applyFilterOptions(mnyFile, opts);

        opts.setRunningBalance(cmdOptions.runningBalance);
        opts.setIncludeSplits(cmdOptions.showSplits);
        opts.setIncludePrices(cmdOptions.showPrices);
        opts.setIncludeOpeningBalance(cmdOptions.includeOpeningBalance);

        // Split parents don't have a category so when filtering by category
        // we need to make sure category is shown!
        if (!opts.getFilterCategories().isEmpty()) {
            opts.setIncludeSplits(LedgerOutputOptions.IncludeSplitsOpts.ONLY);
        }

        if (!combinedLedger) {
            // Account name field is not necessary (user can override.)
            opts.removeDefaultField(MnyTrn.FIELD_HACCT_SZ);
        }

        if (opts.getRunningBalance() == LedgerOutputOptions.RunningBalance.NONE) {
            // Balance field is not necessary (user can override.)
            opts.removeDefaultField(MnyTrn.FIELD_BALANCE_AFTER_SZ);
        }

        if (useInvestmentFields) {
            if (opts.getIncludePrices() == LedgerOutputOptions.IncludeSecurityPrices.ONLY) {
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
     * Add a transaction for each price update for securities in the account.
     *
     * @param acct The account whose price update transactions are to be added.
     */
    private void createSecurityPriceUpdateActivity(
            MnyInvestmentAccount acct, LedgerOutputOptions.IncludeSecurityPrices pricesOpts) {
        Objects.requireNonNull(mnyFile);

        Collection<Integer> securities = acct.getSecurities();

        if (pricesOpts == LedgerOutputOptions.IncludeSecurityPrices.NONE || securities.isEmpty()) {
            return;
        }

        for (Integer hsec : acct.getSecurities()) {
            MnySecurity sec = mnyFile.getSecurity(hsec);
            Collection<MnyInvestmentTrn> trns = acct.getTrns(sec);

            validState(
                    !trns.isEmpty(),
                    "Account(" + acct.getId() + ") has no transactions for security: " + sec.getName());

            Map<LocalDate, List<Integer>> prices;

            if (pricesOpts == LedgerOutputOptions.IncludeSecurityPrices.ONLY) {
                // Include all available prices for the security.
                prices = sec.getPrices();
            } else {
                // A security may have transactions and updates in different accounts so we only consider
                // prices updates after the first security related date in the account.
                MnyInvestmentTrn firstTrn = trns.iterator().next();
                prices = sec.getPricesAfter(firstTrn.getDate());
            }

            for (Map.Entry<LocalDate, List<Integer>> entry : prices.entrySet()) {
                LocalDate date = entry.getKey();

                for (Integer hsp : entry.getValue()) {
                    MnySecurityPrice price = mnyFile.getSecurityPrice(hsp);
                    MnySecurityPriceSource source = price.getSource();

                    if (pricesOpts == LedgerOutputOptions.IncludeSecurityPrices.INLINE
                            && (source == MnySecurityPriceSource.BUY || source == MnySecurityPriceSource.SELL)) {
                        // When price updates are shown alongside investment transactions,
                        // some are redundant with the transaction.
                        continue;
                    }

                    MnyInvestmentTrn trn = mnyFile.createInvestmentTrn(
                            acct,
                            date,
                            sec,
                            MnyInvestmentTrn.InvestmentActivityType.PRICE_UPDATE,
                            source.getName(),
                            true);

                    trn.setPriceUpdate(price);
                    acct.addTrn(trn);
                }
            }
        }

        // Put new transactions in the correct order.
        acct.resortTrns();
    }

    /**
     * Prepares transactions to be output as a ledger.
     *
     * @param acct The account whose transactions are to be prepared.
     * @param opts The ledger options to use for preparation.
     * @return The result of preparing the ledger output.
     */
    public PrepareResult applyLedgerOptions(MnyAccount acct, LedgerOutputOptions opts) {
        int nIndex = 0;
        int indexFirstPredicateMatch = 0;
        int numPredicateMatches = 0;
        BigDecimal afterBalance = BigDecimal.ZERO;
        MnyTrn trnFirstPredicateMatch = null;
        Predicate<MnyTrn> predicate = opts.getFilterPredicate();
        LedgerOutputOptions.IncludeSecurityPrices pricesOpt = opts.getIncludePrices();
        boolean includePrices = pricesOpt != LedgerOutputOptions.IncludeSecurityPrices.NONE;

        if (opts.getRunningBalance() != LedgerOutputOptions.RunningBalance.ZERO) {
            afterBalance = acct.getOpenAmount();
        }

        for (MnyTrn trn : acct.getTrns()) {
            BigDecimal priorBalance = afterBalance;
            MnyTrnGrfttFlags trnFlags = trn.getFlags();

            nIndex++;

            if (trnFlags.isVoid()) {
                trn.setBalance(priorBalance, afterBalance);
            } else if (acct.isInvestmentAccount() && includePrices && trn.isPriceUpdate()) {
                trn.hideAmount(true);
                trn.hideBalance(true);
            } else if (trn.isSplitParent()) {
                afterBalance = priorBalance.add(trn.getAmount());
                trn.setBalance(priorBalance, afterBalance);
                applyLedgerOptionsToSplits(acct, trn, priorBalance, opts);
            } else if (trn.isSplitChild()) {
                // Balance is set by parent
            } else {
                afterBalance = priorBalance.add(trn.getAmount());
                trn.setBalance(priorBalance, afterBalance);
            }

            if (!predicate.test(trn)) {
                trn.removeIndex();
                continue;
            }

            if (trn.getPayeeId().equals(MnyPayee.UNASSIGNED_PAYEE_ID)) {
                // Money does not show "No Payee" in the ledger (as is done in payees report.)
                trn.hidePayee(true);
            }

            if (acct.isInvestmentAccount()) {
                if (trn.isNonCash()) {
                    trn.hideAmount(true);
                }
                trn.hideBalance(true);
            }

            numPredicateMatches++;

            if (trnFirstPredicateMatch == null) {
                trnFirstPredicateMatch = trn;
                indexFirstPredicateMatch = nIndex;
            }

            trn.setIndex(nIndex); // Only transactions with an index are output
        }

        acct.setBalance(afterBalance);

        return new PrepareResult(
                (trnFirstPredicateMatch != null) ? trnFirstPredicateMatch.getId() : null,
                indexFirstPredicateMatch,
                numPredicateMatches);
    }

    /**
     * Prepares the split child transactions for a given parent transaction.
     * This includes calculating their running balances and adjusting their visibility
     * based on the specified inclusion option.
     *
     * @param trnParent The parent transaction whose split children are to be prepared.
     * @param priorBalance The balance before the parent transaction.
     * @param inclSplits The inclusion option for split transactions.
     */
    private void applyLedgerOptionsToSplits(
            MnyAccount acct, MnyTrn trnParent, BigDecimal priorBalance, LedgerOutputOptions opts) {

        BigDecimal afterBalance = priorBalance;

        for (int childId : trnParent.getSplitChildIds()) {
            MnyTrn trnChild = acct.getTrn(childId);
            Objects.requireNonNull(trnChild);

            priorBalance = afterBalance;
            afterBalance = priorBalance.add(trnChild.getAmount());

            trnChild.setBalance(priorBalance, afterBalance);

            boolean hideFields =
                    !opts.isDebugOut() && (opts.getIncludeSplits() == LedgerOutputOptions.IncludeSplitsOpts.INLINE);

            // Money shows both parent and children but children
            // have no date, payee or running balance.
            trnChild.hideDate(hideFields);
            trnChild.hidePayee(hideFields);
            trnChild.hideBalance(hideFields);
        }
    }

    /**
     * Outputs the ledger for the specified accounts to the given output path.
     *
     * @param outPath The output directory or file path.
     * @param contexts The mapping of account IDs to their respective ledger contexts.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    private void outputLedger(OutPath outPath, Map<Integer, LedgerOutputContext> contexts) throws IOException {
        Objects.requireNonNull(cmdOptions.partitionBy);

        switch (cmdOptions.partitionBy) {
            case NONE:
                { // When not partitioning, all accounts have the same ledger output options.
                    LedgerOutputOptions opts = contexts.values().iterator().next().opts;
                    List<MnyAccount> accts =
                            contexts.values().stream().map(ctx -> ctx.acct).toList();
                    outputLedgerPartitionByNone(outPath, accts, opts);
                }
                break;
            case ACCOUNT:
                outputLedgerPartitionByAccount(outPath, contexts);
                break;
        }
    }

    /**
     * Outputs the ledger for all account transactions to the given output path.
     * No opening balance transaction will be included at the beginning of the output.
     *
     * @param outPath The output directory or file path.
     * @param accts The collection of accounts whose transactions are to be output.
     * @param opts The ledger output options to apply.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    private void outputLedgerPartitionByNone(OutPath outPath, Collection<MnyAccount> accts, LedgerOutputOptions opts)
            throws IOException {

        Stream<MnyTrn> trns =
                accts.stream().flatMap(acct -> acct.getTrns().stream()).filter(opts.getStreamPredicate());

        outputToStream(outPath, outputFormat, trns, getOutputFields(opts));
    }

    /**
     * Outputs the ledger for the specified accounts to the given output path.
     *
     * @param outPath The output directory or file path.
     * @param contexts The mapping of account IDs to their respective ledger contexts.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    private void outputLedgerPartitionByAccount(OutPath outPath, Map<Integer, LedgerOutputContext> contexts)
            throws IOException {

        for (LedgerOutputContext ctx : contexts.values()) {
            outputAccount(outPath, ctx);
        }
    }

    /**
     * Exports the transactions of a specific account to the output.
     * An optional opening balance transaction may be included at the beginning of the output.
     *
     * @param outPath The output directory, file path or stdout.
     * @param ctx The context containing ledger options and prepare result.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    private void outputAccount(OutPath outPath, LedgerOutputContext ctx) throws IOException {
        MnyAccount acct = ctx.acct;
        LedgerOutputOptions opts = ctx.opts;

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
            MnyTrn trnOpeningBalance = createOpeningBalanceTrn(ctx);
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
     * @param opts The ledger output options to use.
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
     * @param ctx The context containing ledger options and prepare result.
     * @return The opening balance transaction, or null if it could not be created.
     */
    @Nullable
    private MnyTrn createOpeningBalanceTrn(LedgerOutputContext ctx) {
        Objects.requireNonNull(mnyFile);

        String payeeName = MnyPayee.PAYEE_OPENING_BALANCE;
        Integer firstTrnId = ctx.result.idFirstPredicateMatch();
        LocalDate dt = null;
        BigDecimal amt = null;

        if (!ctx.result.openingBalanceIsFiltered()) {
            dt = ctx.acct.getOpenDate();
            amt = ctx.acct.getOpenAmount();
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

        return mnyFile.createOpeningBalanceTrn(ctx.acct, dt, payeeName, amt);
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
        LedgerOutputOptions debugOpts = createLedgerOptions(null);
        debugOpts.enableDebugOut();
        debugOpts.setFilterFields(debugFilterFields);
        debugOpts.setFilterDates(filters.getFilterDateFromSpec(), filters.getFilterDateToSpec());

        for (MnyAccount acct : accts) {
            applyLedgerOptions(acct, debugOpts);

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
    public Map<String, String> getOutputFields(LedgerOutputOptions opts) {
        Map<String, String> defaultLabels = outputFormat == OutputFormat.CSV ? FIELD_LABELS_CSV : FIELD_LABELS_JSON;
        return opts.getOutputFields(defaultLabels);
    }
}
