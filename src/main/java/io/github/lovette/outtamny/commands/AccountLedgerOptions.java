package io.github.lovette.outtamny.commands;

import io.github.lovette.outtamny.mnyobject.MnyTrn;
import java.util.Collection;
import java.util.Map;
import java.util.function.Predicate;

public class AccountLedgerOptions extends OutputFilterOptions {

    public enum RunningBalance {
        NONE, // No running balance
        ZERO, // Start with zero
        PRIOR // Use total of prior transactions
    }

    public enum IncludeSplitsOpts {
        NONE, // Parents only
        ONLY, // Splits only
        INLINE // Parents and splits together (sum(amount) will be inflated)
    }

    public enum IncludeSecurityPrices {
        NONE,
        ONLY,
        INLINE
    }

    private RunningBalance runningBalance = AccountLedgerOptions.RunningBalance.PRIOR;
    private IncludeSplitsOpts includeSplits = AccountLedgerOptions.IncludeSplitsOpts.INLINE;
    private IncludeSecurityPrices includePrices = AccountLedgerOptions.IncludeSecurityPrices.NONE;
    private boolean includeOpeningBalance;
    private boolean debugOut;

    /**
     * Constructs a new LedgerOutputOptions instance with the specified default fields, schema fields, and extra fields.
     *
     * @param defaultFields The collection of default fields.
     * @param schemaFields The collection of schema fields.
     * @param extraFields The collection of extra fields.
     * @param jsonFieldMap The map of JSON field mappings.
     */
    public AccountLedgerOptions(
            Collection<String> defaultFields,
            Collection<String> schemaFields,
            Collection<String> extraFields,
            Map<String, String> jsonFieldMap) {
        super(defaultFields, schemaFields, extraFields, jsonFieldMap);
    }

    public AccountLedgerOptions(AccountLedgerOptions other) {
        super(other);
        this.runningBalance = other.runningBalance;
        this.includeSplits = other.includeSplits;
        this.includePrices = other.includePrices;
        this.includeOpeningBalance = other.includeOpeningBalance;
        this.debugOut = other.debugOut;
    }

    /**
     * Sets the running balance option for the ledger.
     *
     * @param runningBalance The running balance option to set.
     */
    public void setRunningBalance(RunningBalance runningBalance) {
        this.runningBalance = runningBalance;
    }

    /**
     * Returns the running balance option for the ledger.
     *
     * @return The current running balance option.
     */
    public RunningBalance getRunningBalance() {
        return runningBalance;
    }

    /**
     * Sets the include splits option for the ledger.
     *
     * @param inclSplits The include splits option to set.
     */
    public void setIncludeSplits(IncludeSplitsOpts inclSplits) {
        this.includeSplits = inclSplits;
    }

    /**
     * Returns the include splits option for the ledger.
     *
     * @return The current include splits option.
     */
    public IncludeSplitsOpts getIncludeSplits() {
        return includeSplits;
    }
    /**
     * Sets the include security prices option for the ledger.
     *
     * @param include The include security prices option to set.
     */
    public void setIncludePrices(IncludeSecurityPrices include) {
        this.includePrices = include;
    }

    /**
     * Returns the include security prices option for the ledger.
     *
     * @return The current include security prices option.
     */
    public IncludeSecurityPrices getIncludePrices() {
        return includePrices;
    }

    /**
     * Sets whether to include the open balance in the ledger.
     *
     * @param includeOpeningBalance True to include the open balance, false otherwise.
     */
    public void setIncludeOpeningBalance(boolean includeOpeningBalance) {
        this.includeOpeningBalance = includeOpeningBalance;
    }

    /**
     * Returns whether the open balance is included in the ledger.
     *
     * @return True if the open balance is included, false otherwise.
     */
    public boolean includeOpeningBalance() {
        return includeOpeningBalance;
    }

    /**
     * Enables the debug mode for the ledger output.
     */
    public void enableDebugOut() {
        this.debugOut = true;
    }

    /**
     * Returns whether the debug mode is enabled for the ledger output.
     *
     * @return True if debug mode is enabled, false otherwise.
     */
    public boolean isDebugOut() {
        return debugOut;
    }

    @Override
    public Predicate<MnyTrn> getFilterPredicate() {
        Predicate<MnyTrn> filter = super.getFilterPredicate();

        if (includeSplits == AccountLedgerOptions.IncludeSplitsOpts.ONLY) {
            filter = filter.and(tx -> !tx.isSplitParent());
        } else if (includeSplits == AccountLedgerOptions.IncludeSplitsOpts.NONE) {
            filter = filter.and(tx -> !tx.isSplitChild());
        }

        if (includePrices == AccountLedgerOptions.IncludeSecurityPrices.ONLY) {
            filter = filter.and(MnyTrn::isPriceUpdate);
        } else if (includePrices == AccountLedgerOptions.IncludeSecurityPrices.NONE) {
            filter = filter.and(tx -> !tx.isPriceUpdate());
        }

        return filter;
    }
}
