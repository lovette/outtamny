package io.github.lovette.outtamny.commands.ledger;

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
import io.github.lovette.outtamny.mnyobject.MnyObject;
import io.github.lovette.outtamny.mnyobject.MnyPayee;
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
import java.util.concurrent.Callable;
import java.util.function.Predicate;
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
                names = {"--invact"},
                paramLabel = "scheme",
                description = "Control how investment activity is displayed. Valid values: ${COMPLETION-CANDIDATES}.",
                completionCandidates = FormatInclInvAct.class,
                order = 10)
        private LedgerOutputOptions.IncludeInvActOpts showInvAct = LedgerOutputOptions.IncludeInvActOpts.INLINE;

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

    static class FormatInclInvAct extends LowercaseEnumCandidates<LedgerOutputOptions.IncludeInvActOpts> {
        FormatInclInvAct() {
            super(LedgerOutputOptions.IncludeInvActOpts.class);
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
        public PrepareResult result;

        public LedgerOutputContext(MnyAccount acct, PrepareResult result) {
            this.acct = acct;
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
            Map.entry(MnyTrn.FIELD_BALANCE_AFTER_SZ, OutputFields.Trn.BALANCE));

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

    // ------------------------------------------------------------------------
    // Properties

    OutputFormat outputFormat = OutputFormat.CSV;

    @Nullable
    MnyFile mnyFile;

    @Nullable
    LedgerOutputOptions ledgerOptions;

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

        if (cmdOptions.partitionBy == null) {
            if (outDirOrFilePath.isStdout()) {
                cmdOptions.partitionBy = PartitionBy.NONE;
            } else if (outDirOrFilePath.isDirectory()) {
                cmdOptions.partitionBy = PartitionBy.ACCOUNT;
            } else {
                cmdOptions.partitionBy = PartitionBy.NONE; // output to a single file
            }
        }

        this.outputFormat = switch (cmdOptions.ledgerOutputFormat) {
            case CSV -> OutputFormat.CSV;
            case JSON -> OutputFormat.JSON;
            case JSONL -> OutputFormat.JSONL;
        };

        EnumSet<MnyFile.LoadOption> toLoad = EnumSet.of(MnyFile.LoadOption.TRNS);

        initOutPathTokens(outDirOrFilePath);

        try (Database db = openMnyFile(mny.getMnyPath())) {
            mnyFile = mny.load(db, toLoad, invalidStateAction);

            Collection<MnyAccount> accts = filters.getAccountsToOutput(mnyFile);

            setDefaultOutputOptions(accts);

            validateOutputOption(outDirOrFilePath, accts);

            this.ledgerOptions = createLedgerOptions(accts);

            // Split parents don't have a category so when filtering by category
            // we need to make sure category is shown!
            if (!ledgerOptions.getFilterCategories().isEmpty()) {
                this.ledgerOptions.setIncludeSplits(LedgerOutputOptions.IncludeSplitsOpts.ONLY);
            }

            // Iterate through transactions for each account to calculate balances
            // and mark transactions that will be output.
            Map<Integer, LedgerOutputContext> contexts = LinkedHashMap.newLinkedHashMap(accts.size());
            for (MnyAccount acct : accts) {
                PrepareResult result = applyLedgerOptions(acct, ledgerOptions);
                contexts.put(acct.getId(), new LedgerOutputContext(acct, result));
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
     * @param outDirOrFilePath The output directory or file path.
     */
    private void initOutPathTokens(OutPath outDirOrFilePath) {
        Objects.requireNonNull(cmdOptions.partitionBy);

        outDirOrFilePath.addTokens(orderedMapOf(
                Map.entry("ext", EXTENSION_FOR_FORMAT.get(outputFormat)),
                Map.entry("partition", cmdOptions.partitionBy.name().toLowerCase())));

        // These may by set depending on context.
        outDirOrFilePath.addToken("accountId", null);
        outDirOrFilePath.addToken("accountName", null);

        // Aliases
        outDirOrFilePath.addToken("account", "{accountName}");
        outDirOrFilePath.addToken("partition.account", "{accountName}");
        outDirOrFilePath.addToken("partition.accountId", "{accountId}");
        outDirOrFilePath.addToken("partition.accountName", "{accountName}");
        outDirOrFilePath.addToken("by", "{partition}");
        outDirOrFilePath.addToken("by.year", "{partition.year}");
        outDirOrFilePath.addToken("by.month", "{partition.month}");
        outDirOrFilePath.addToken("by.account", "{accountName}");
        outDirOrFilePath.addToken("by.accountId", "{accountId}");
        outDirOrFilePath.addToken("by.accountName", "{accountName}");
    }

    /**
     * Sets default output options based on the context if they are not explicitly specified.
     *
     * @param accts The collection of accounts to be output.
     */
    private void setDefaultOutputOptions(Collection<MnyAccount> accts) {
        Objects.requireNonNull(spec);
        ParseResult parse = spec.commandLine().getParseResult();

        if (accts.size() == 1 || cmdOptions.partitionBy == PartitionBy.ACCOUNT) {
            boolean openingBalanceOptionSet = parse.hasMatchedOption("--opening-balance");
            boolean runningBalanceOptionSet = parse.hasMatchedOption("--running-balance");

            if (!openingBalanceOptionSet) {
                cmdOptions.includeOpeningBalance = true;
            }
            if (!runningBalanceOptionSet) {
                cmdOptions.runningBalance = LedgerOutputOptions.RunningBalance.PRIOR;
            }
        }
    }

    /**
     * Validate chosen output options.
     *
     * @param outDirOrFilePath The output directory or file path.
     * @param accts The collection of accounts to be output.
     * @throws UserFacingException If the output options are invalid.
     */
    private void validateOutputOption(OutPath outDirOrFilePath, Collection<MnyAccount> accts) {
        Objects.requireNonNull(cmdOptions.partitionBy);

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
            if (accts.size() > 1 && !outDirOrFilePath.isDirectory()) {
                throw new UserFacingException(
                        "The selected partition scheme requires a single account or an output directory.");
            }
        }
    }

    /**
     * Creates and configures a MnyLedgerOptions instance for transactions.
     *
     * @param mnyFile The Money file.
     * @param accts The collection of accounts to be output.
     * @return A configured MnyLedgerOptions instance for transactions.
     */
    LedgerOutputOptions createLedgerOptions(Collection<MnyAccount> accts) {
        Objects.requireNonNull(mnyFile);

        LedgerOutputOptions opts = new LedgerOutputOptions(
                DEFAULT_FIELDS, MnyTrn.getSchemaFields(), MnyTrn.getExtraFields(), FIELD_LABELS_JSON);

        filters.applyFilterOptions(mnyFile, opts);

        opts.setRunningBalance(cmdOptions.runningBalance);
        opts.setIncludeSplits(cmdOptions.showSplits);
        opts.setIncludeInvAct(cmdOptions.showInvAct);
        opts.setIncludeOpeningBalance(cmdOptions.includeOpeningBalance);

        if (accts.size() == 1 || cmdOptions.partitionBy == PartitionBy.ACCOUNT) {
            // Account name field is not necessary (user can override.)
            opts.removeDefaultField(MnyTrn.FIELD_HACCT_SZ);
        }
        if (cmdOptions.runningBalance == LedgerOutputOptions.RunningBalance.NONE) {
            // Balance field is not necessary (user can override.)
            opts.removeDefaultField(MnyTrn.FIELD_BALANCE_AFTER_SZ);
        }

        return opts;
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
        LedgerOutputOptions.IncludeInvActOpts inclInvAct = opts.getIncludeInvAct();

        if (opts.getRunningBalance() != LedgerOutputOptions.RunningBalance.ZERO) {
            afterBalance = acct.getOpenAmount();
        }

        for (MnyTrn trn : acct.getTrns()) {
            BigDecimal priorBalance = afterBalance;
            MnyTrnGrfttFlags trnFlags = trn.getFlags();

            nIndex++;

            if (trnFlags.isVoid()) {
                trn.setBalance(priorBalance, afterBalance);
            } else if (acct.isInvestmentAccount() && trnFlags.isOnlyInv()) {
                trn.setBalance(priorBalance, afterBalance);
                trn.hideBalance(inclInvAct != LedgerOutputOptions.IncludeInvActOpts.NONE);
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
            if (trn.isInvestmentXfer()) {
                // Share transfers have a $0 amount so hide the amount in the ledger.
                trn.hideAmount(true);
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
     * @param outDirOrFilePath The output directory or file path.
     * @param contexts The mapping of account IDs to their respective ledger contexts.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    private void outputLedger(OutPath outDirOrFilePath, Map<Integer, LedgerOutputContext> contexts) throws IOException {
        Objects.requireNonNull(cmdOptions.partitionBy);

        PartitionBy partition = cmdOptions.partitionBy;

        if (partition == PartitionBy.NONE && contexts.size() == 1) {
            // With a single account we can allow the inclusion of options like
            // opening balance and running balance.
            partition = PartitionBy.ACCOUNT;
        }

        switch (partition) {
            case NONE:
                outputLedgerPartitionByNone(outDirOrFilePath, contexts);
                break;
            case ACCOUNT:
                outputLedgerPartitionByAccount(outDirOrFilePath, contexts);
                break;
        }
    }

    /**
     * Outputs the ledger for all account transactions to the given output path.
     * No opening balance transaction will be included at the beginning of the output.
     *
     * @param outDirOrFilePath The output directory or file path.
     * @param contexts The mapping of account IDs to their respective ledger contexts.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    private void outputLedgerPartitionByNone(OutPath outDirOrFilePath, Map<Integer, LedgerOutputContext> contexts)
            throws IOException {

        Objects.requireNonNull(ledgerOptions);

        Stream<MnyTrn> trns = contexts.values().stream()
                .flatMap(ctx -> ctx.acct.getTrns().stream())
                .filter(ledgerOptions.getStreamPredicate());

        outputToStream(outDirOrFilePath, outputFormat, trns);
    }

    /**
     * Outputs the ledger for the specified accounts to the given output path.
     *
     * @param outDirOrFilePath The output directory or file path.
     * @param contexts The mapping of account IDs to their respective ledger contexts.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    private void outputLedgerPartitionByAccount(OutPath outDirOrFilePath, Map<Integer, LedgerOutputContext> contexts)
            throws IOException {

        for (LedgerOutputContext ctx : contexts.values()) {
            outputAccount(outDirOrFilePath, ctx);
        }
    }

    /**
     * Exports the transactions of a specific account to the output.
     * An optional opening balance transaction may be included at the beginning of the output.
     *
     * @param outDirOrFilePath The output directory, file path or stdout.
     * @param ctx The context containing ledger options and prepare result.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    private void outputAccount(OutPath outDirOrFilePath, LedgerOutputContext ctx) throws IOException {
        Objects.requireNonNull(ledgerOptions);

        MnyAccount acct = ctx.acct;

        outDirOrFilePath.setToken("accountId", acct.getId());
        outDirOrFilePath.setToken("accountName", acct.getName());

        outDirOrFilePath.setDefaultFileName("{command} {accountName}");

        Stream<MnyTrn> trns = acct.getTrns().stream().filter(ledgerOptions.getStreamPredicate());

        if (ledgerOptions.includeOpeningBalance()) {
            MnyTrn trnOpeningBalance = createOpeningBalanceTrn(ctx);
            if (trnOpeningBalance != null) {
                trns = Stream.concat(Stream.of(trnOpeningBalance), trns);
            }
        }

        outputToStream(outDirOrFilePath, outputFormat, trns);
    }

    /**
     * Outputs a collection of MnyObject objects to stdout or the specified file name.
     *
     * @param outputFormat The format in which to output the data.
     * @param outPath The output directory or file path.
     * @param objs The collection of MnyObject objects to output.
     * @throws IOException If an I/O error occurs while writing the output.
     */
    private void outputToStream(OutPath outDirOrFilePath, OutputFormat outputFormat, Stream<? extends MnyObject> objs)
            throws IOException {

        Objects.requireNonNull(ledgerOptions);

        Map<String, String> outputFields = getOutputFields(ledgerOptions);

        if (outDirOrFilePath.isStdout()) {
            outputCollection(outputFormat, stdOut(), objs, outputFields, mny.getIncludeBom());
        } else {
            outputToPath(outDirOrFilePath, outputFormat, objs, outputFields);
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
            OutPath outDirOrFilePath,
            OutputFormat outputFormat,
            Stream<? extends MnyObject> objs,
            Map<String, String> outputFields)
            throws IOException {

        Path outPath = outDirOrFilePath.toAbsolutePath();

        if (getVerbosityLevel().isAtLeast(Verbosity.INFO)) {
            logger.info("Exporting ledger to '{}'.", outPath);
        }

        outputCollection(outputFormat, outPath, objs, outputFields, mny.getIncludeBom());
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
    private void writeDebugFiles(OutPath outDirOrFilePath, Collection<MnyAccount> accts) throws IOException {
        Objects.requireNonNull(mnyFile);

        // Since we're outputting multiple accounts, add a column with account id
        List<String> debugFilterFields = new ArrayList<>();
        debugFilterFields.add(MnyTrn.FIELD_INDEX);
        debugFilterFields.add("+" + MnyTrn.FIELD_HACCT_INT);
        debugFilterFields.add("+" + MnyTrn.FIELD_HACCT_SZ);
        debugFilterFields.add("+" + MnyTrn.FIELD_HTRN);
        debugFilterFields.add("+" + "debug");

        // Note: Other filters such as categories that 'applyFilterOptions' are not being set.
        LedgerOutputOptions debugOpts = createLedgerOptions(accts);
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

        outDirOrFilePath.setFileName("debugtrns.csv");

        outputToPath(outDirOrFilePath, OutputFormat.CSV, trnsStream, getOutputFields(debugOpts));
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
