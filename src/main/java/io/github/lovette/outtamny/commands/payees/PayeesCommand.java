package io.github.lovette.outtamny.commands.payees;

import static io.github.lovette.outtamny.SharedUtils.orderedMapOf;

import io.github.lovette.outtamny.CommandUsageMixin;
import io.github.lovette.outtamny.SharedUtils.Verbosity;
import io.github.lovette.outtamny.UserFacingException;
import io.github.lovette.outtamny.commands.AccountMonthlyRollup;
import io.github.lovette.outtamny.commands.ExportableCommand;
import io.github.lovette.outtamny.commands.FilterOptionsMixin;
import io.github.lovette.outtamny.commands.MnyFileMixin;
import io.github.lovette.outtamny.commands.OutPath;
import io.github.lovette.outtamny.commands.OutputFields;
import io.github.lovette.outtamny.commands.OutputFilterOptions;
import io.github.lovette.outtamny.commands.PivotableCommand;
import io.github.lovette.outtamny.commands.SubcommandBase;
import io.github.lovette.outtamny.mnyobject.MnyAccount;
import io.github.lovette.outtamny.mnyobject.MnyFile;
import io.github.lovette.outtamny.mnyobject.MnyInvestmentTrn;
import io.github.lovette.outtamny.mnyobject.MnyObject;
import io.github.lovette.outtamny.mnyobject.MnyPayee;
import io.github.lovette.outtamny.mnyobject.MnyPaystubItemType;
import io.github.lovette.outtamny.mnyobject.MnyTrn;
import io.github.lovette.outtamny.mnyobject.MnyTrnGrfttFlags;
import io.github.spannm.jackcess.Database;
import io.github.spannm.jackcess.encrypt.InvalidCredentialsException;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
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

@Command(name = "payees", description = "Export payees summary as CSV, JSON and JSONL.")
public class PayeesCommand extends SubcommandBase
        implements Callable<Integer>, ExportableCommand, PivotableCommand<MnyPayee> {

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

    private enum PayeesPartitionBy {
        NONE, // Single stream either to stdout or a file
        ACCOUNT, // One file for each account
        YEAR, // One file for each year
        MONTH, // One file for each month
    }

    private enum PayeesPivotBy {
        NONE,
        ACCOUNT,
        YEAR,
        MONTH,
    }

    // ------------------------------------------------------------------------
    // Command line options and arguments

    @ArgGroup(heading = "%nPayees Options:%n", validate = false, order = 5)
    public PayeesOptions cmdOptions = new PayeesOptions();

    public static class PayeesOptions {
        @Option(
                names = {"-f", "--format"},
                paramLabel = "format",
                description = "Output format. Valid values: ${COMPLETION-CANDIDATES}.",
                completionCandidates = FormatOutputFormat.class,
                order = 2)
        private OutputFormat outputFormat = OutputFormat.CSV;

        @Option(
                names = {"--by", "--partition-by"},
                paramLabel = "scheme",
                description = "Output file partition scheme. Valid values: ${COMPLETION-CANDIDATES}.",
                completionCandidates = FormatPartitionBy.class,
                order = 4)
        private PayeesPartitionBy partitionBy = PayeesPartitionBy.NONE;

        @Option(
                names = {"--pivot"},
                paramLabel = "scheme",
                description = "Output pivot scheme. Valid values: ${COMPLETION-CANDIDATES}.",
                completionCandidates = FormatPivotBy.class,
                order = 6)
        private PayeesPivotBy pivotBy = PayeesPivotBy.NONE;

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

    static class FormatPartitionBy extends LowercaseEnumCandidates<PayeesPartitionBy> {
        FormatPartitionBy() {
            super(PayeesPartitionBy.class);
        }
    }

    static class FormatPivotBy extends LowercaseEnumCandidates<PayeesPivotBy> {
        FormatPivotBy() {
            super(PayeesPivotBy.class);
        }
    }

    // ------------------------------------------------------------------------
    // Static properties

    // Field labels for JSON output.
    // Labels can also be used with --field option.
    // Map <field, label>
    private static final Map<String, String> FIELD_LABELS_JSON = Map.ofEntries(
            Map.entry(MnyPayee.FIELD_HPAY, OutputFields.Payee.ID),
            Map.entry(MnyPayee.FIELD_NAME_SZ, OutputFields.Payee.NAME),
            Map.entry(MnyPayee.FIELD_AMOUNT_SZ, OutputFields.Payee.AMOUNT_SZ));

    // Column header labels for CSV output.
    // Map <field, header>
    private static final Map<String, String> FIELD_LABELS_CSV = OutputFields.csv(FIELD_LABELS_JSON);

    // Default output columns
    private static final List<String> DEFAULT_FIELDS = List.of(
            MnyPayee.FIELD_NAME_SZ, //
            MnyPayee.FIELD_AMOUNT_SZ);

    private static final List<String> DEFAULT_FIELDS_PIVOT = List.of(
            MnyPayee.FIELD_NAME_SZ // sz
            ); // Columns for pivot dimension will be added dynamically

    private static final Logger logger =
            LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());

    // ------------------------------------------------------------------------
    // Properties

    private Map<Integer, MnyPayee> payeesById = Collections.emptyMap();

    private DecimalFormat decimalFormat = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));

    private boolean plainOutput;

    @Nullable
    private MnyFile mnyFile;

    @Nullable
    private OutPath outDirOrFilePath;

    @Nullable
    private OutputFilterOptions outputOptions;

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

        outDirOrFilePath = mny.getOutPath();
        plainOutput = cmdOptions.outputFormat == OutputFormat.PLAIN;

        if (cmdOptions.partitionBy == null) {
            cmdOptions.partitionBy = PayeesPartitionBy.NONE;
        }

        EnumSet<MnyFile.LoadOption> toLoad = EnumSet.of(MnyFile.LoadOption.PAYEES);
        toLoad.addAll(filters.getLoadOptions());

        if (!plainOutput) {
            // We can definitely be more targeted about what is loaded, but for now, load balances if
            // the output format is not a single plain text property.
            toLoad.add(MnyFile.LoadOption.TRNS);
        }

        initOutPathTokens();

        try (Database db = openMnyFile(mny.getMnyPath())) {
            mnyFile = mny.load(db, toLoad, invalidStateAction);

            decimalFormat = mnyFile.getDecimalFormat();

            // Create output options *after* loading MnyFile, setting filterFields, etc.
            outputOptions = createOutputOptions(mnyFile);

            validateOutputOptions();

            Collection<MnyAccount> accts = filters.getAccountsToOutput(mnyFile);
            Collection<MnyPayee> payees = mnyFile.getPayees();

            payeesById = LinkedHashMap.newLinkedHashMap(payees.size());
            payees.forEach(c -> {
                payeesById.put(c.getId(), c);
            });

            // Investments to Watch don't have payees
            accts = accts.stream().filter(acct -> !acct.isWatchAccount()).toList();

            // Order in the map dictates order in pivot table output.
            Map<Integer, AccountMonthlyRollup> totalsByAccount = LinkedHashMap.newLinkedHashMap(accts.size());
            for (MnyAccount acct : accts) {
                AccountMonthlyRollup summary = rollupAccount(acct);
                totalsByAccount.put(acct.getId(), summary);
            }

            // Sort payees to accomodate payees were added during rollup.
            MnyObject.resortObjects(payeesById);

            PivotablePartitionBy partitionBy = switch (cmdOptions.partitionBy) {
                case NONE -> PivotablePartitionBy.NONE;
                case ACCOUNT -> PivotablePartitionBy.ACCOUNT;
                case YEAR -> PivotablePartitionBy.YEAR;
                case MONTH -> PivotablePartitionBy.MONTH;
            };

            PivotablePivotBy pivotBy = switch (cmdOptions.pivotBy) {
                case NONE -> PivotablePivotBy.NONE;
                case ACCOUNT -> PivotablePivotBy.ACCOUNT;
                case YEAR -> PivotablePivotBy.YEAR;
                case MONTH -> PivotablePivotBy.MONTH;
            };

            if (plainOutput) {
                // We can simplify the output if only a plain text payee field is output
                doPlainOutput();
            } else {
                partitionAndPivot(outDirOrFilePath, partitionBy, pivotBy, payeesById, totalsByAccount);
            }

        } catch (InvalidCredentialsException _) {
            logger.error("Invalid password for the Money data file.");
            return 1;
        }

        return 0;
    }

    /**
     * Initializes the output path tokens that can be used in the output file name template.
     */
    private void initOutPathTokens() {
        Objects.requireNonNull(outDirOrFilePath);

        outDirOrFilePath.addTokens(orderedMapOf(
                Map.entry("ext", EXTENSION_FOR_FORMAT.get(cmdOptions.outputFormat)),
                Map.entry("pivot", cmdOptions.pivotBy.name().toLowerCase()),
                Map.entry("partition", cmdOptions.partitionBy.name().toLowerCase())));

        // These may by set depending on context.
        outDirOrFilePath.addToken("accountId", null);
        outDirOrFilePath.addToken("accountName", null);
        outDirOrFilePath.addToken("year", null);
        outDirOrFilePath.addToken("month", null);

        // Aliases
        outDirOrFilePath.addToken("account", "{accountName}");
        outDirOrFilePath.addToken("partition.account", "{accountName}");
        outDirOrFilePath.addToken("partition.year", "{year}");
        outDirOrFilePath.addToken("partition.month", "{month}");
        outDirOrFilePath.addToken("partition.accountId", "{accountId}");
        outDirOrFilePath.addToken("partition.accountName", "{accountName}");
        outDirOrFilePath.addToken("by", "{partition}");
        outDirOrFilePath.addToken("by.year", "{year}");
        outDirOrFilePath.addToken("by.month", "{month}");
        outDirOrFilePath.addToken("by.account", "{accountName}");
        outDirOrFilePath.addToken("by.accountId", "{accountId}");
        outDirOrFilePath.addToken("by.accountName", "{accountName}");
    }

    /**
     * Validate chosen output options.
     *
     * @throws UserFacingException If the output options are invalid.
     */
    private void validateOutputOptions() {
        Objects.requireNonNull(outputOptions);
        Objects.requireNonNull(outDirOrFilePath);

        if (plainOutput) {
            if (cmdOptions.pivotBy != PayeesPivotBy.NONE) {
                throw new UserFacingException("Plain output format does not support pivoting.");
            }
            if (outputOptions.getOutputFields().size() != 1) {
                throw new UserFacingException("Plain output format requires exactly one filter field.");
            }
        }

        if (cmdOptions.partitionBy != PayeesPartitionBy.NONE) {
            if (outDirOrFilePath.isStdout()) {
                throw new UserFacingException("Partitioning must be 'none' when output is to stdout.");
            }
            if (!outDirOrFilePath.isDirectory()) {
                throw new UserFacingException("The selected partition scheme requires an output directory.");
            }
        }
    }

    /**
     * Creates and configures a OutputFilterOptions instance.
     *
     * @param mnyFile The Money file.
     * @return A configured OutputFilterOptions instance.
     */
    OutputFilterOptions createOutputOptions(MnyFile mnyFile) {
        List<String> defaultFields = (cmdOptions.pivotBy == PayeesPivotBy.NONE) ? DEFAULT_FIELDS : DEFAULT_FIELDS_PIVOT;
        OutputFilterOptions o = new OutputFilterOptions(
                defaultFields, MnyPayee.getSchemaFields(), MnyPayee.getExtraFields(), FIELD_LABELS_JSON);

        filters.applyFilterOptions(mnyFile, o);

        // Plain text output defaults to a simple list of payees.
        if (!filters.hasFilterFields() && plainOutput) {
            o.setFilterFields(List.of(MnyPayee.FIELD_NAME_SZ));
        }

        return o;
    }

    /**
     * Outputs payees using default columns without any transaction rollup, pivoting or partitioning.
     */
    private void doPlainOutput() throws IOException {
        Objects.requireNonNull(outDirOrFilePath);

        Collection<MnyPayee> payees =
                payeesById.values().stream().filter(c -> !c.isEphemeral()).toList();

        outputPartition(outDirOrFilePath, payees, Collections.emptyMap());
    }

    /**
     * Calculates the payee totals for an account.
     *
     * @param acct The account whose transactions are to be prepared.
     * @return The result of preparing the output.
     */
    private AccountMonthlyRollup rollupAccount(MnyAccount acct) {
        Objects.requireNonNull(mnyFile);
        Objects.requireNonNull(outputOptions);

        int nIndex = 0;
        Predicate<MnyTrn> predicate = outputOptions.getFilterPredicate();
        AccountMonthlyRollup accountRollup = new AccountMonthlyRollup(acct, payeesById.size());

        for (MnyTrn trn : acct.getTrns()) {
            MnyTrnGrfttFlags trnFlags = trn.getFlags();

            if (trnFlags.isVoid() || trn.isSplitParent()) {
                continue;
            }
            if (trn instanceof MnyInvestmentTrn trnInv && !trnInv.affectsCash()) {
                continue;
            }

            nIndex++;

            if (!predicate.test(trn)) {
                trn.removeIndex();
                continue;
            }

            if (trn.isPaystubItem() && trn.isDebit()) {
                // I personally find it helpful to break out paystub items that are deductions so they are reported
                // separatly from the income. This way paycheck-related payees aren't reported as having a massive
                // debit due to taxes and payroll deductions.

                MnyPayee payee = mnyFile.getPayee(trn.getPayeeId());
                MnyPaystubItemType paystubType = trn.getPaystubType();
                MnyPayee newPayee =
                        mnyFile.createPayee("%s - Paycheck %s".formatted(payee.getName(), paystubType.getName()));

                trn.setPayee(newPayee.getId(), newPayee.getName());
                payeesById.put(newPayee.getId(), newPayee);
            }

            accountRollup.add(trn, trn.getPayeeId());

            trn.setIndex(nIndex);
        }

        return accountRollup;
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

    /**
     * Formats the given amount as a string.
     *
     * @param amt The amount to format.
     * @return The formatted amount as a string.
     */
    public String formatAmount(BigDecimal amt) {
        return decimalFormat.format(amt);
    }

    // ------------------------------------------------------------------------
    // Abstract methods

    @Override
    public void outputPartition(OutPath outPath, Collection<MnyPayee> payees, Map<String, String> pivotFields)
            throws IOException {

        Objects.requireNonNull(outputOptions);

        if (payees.isEmpty()) {
            return; // Nothing to output
        }

        Map<String, String> outputFields = getOutputFields(pivotFields);

        if (outPath.isStdout()) {
            outputCollection(cmdOptions.outputFormat, stdOut(), payees, outputFields, mny.getIncludeBom());
        } else {
            Path path = outPath.toAbsolutePath();

            if (getVerbosityLevel().isAtLeast(Verbosity.INFO)) {
                logger.info("Exporting payees to '{}'.", path);
            }

            outputCollection(cmdOptions.outputFormat, path, payees, outputFields, mny.getIncludeBom());
        }
    }

    @Override
    public boolean includeGrandTotal() {
        return cmdOptions.includeGrandTotal;
    }

    @Override
    public MnyPayee createGrandTotalObject(BigDecimal amt) {
        Objects.requireNonNull(mnyFile);
        MnyPayee p = new MnyPayee(Collections.emptyMap());
        p.init(); // postLoad is unnecessary; we don't need to initalize any other properties
        p.setName(OutputFields.FIELD_PIVOT_TOTAL_ROW_NAME);
        p.setAmount(amt, formatAmount(amt));
        return p;
    }

    @Override
    public void setAmount(MnyPayee p, BigDecimal amt) {
        p.setAmount(amt, formatAmount(amt));
    }

    @Override
    public void setAmount(MnyPayee p, String field, BigDecimal amt) {
        p.put(field, formatAmount(amt));
    }
}
