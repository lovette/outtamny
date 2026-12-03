package io.github.lovette.outtamny.commands.ledger;

import io.github.lovette.outtamny.commands.OutputFilterOptions;
import io.github.lovette.outtamny.mnyobject.MnyTrn;
import java.util.Collection;
import java.util.Map;
import java.util.function.Predicate;

public class LedgerOutputOptions extends OutputFilterOptions {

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

    public enum IncludeInvActOpts {
        NONE,
        ONLY,
        INLINE
    }

    private RunningBalance runningBalance = LedgerOutputOptions.RunningBalance.PRIOR;
    private IncludeSplitsOpts includeSplits = LedgerOutputOptions.IncludeSplitsOpts.INLINE;
    private IncludeInvActOpts includeInvAct = LedgerOutputOptions.IncludeInvActOpts.INLINE;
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
    public LedgerOutputOptions(
            Collection<String> defaultFields,
            Collection<String> schemaFields,
            Collection<String> extraFields,
            Map<String, String> jsonFieldMap) {
        super(defaultFields, schemaFields, extraFields, jsonFieldMap);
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
     * Sets the include investment account option for the ledger.
     *
     * @param inclInvAct The include investment account option to set.
     */
    public void setIncludeInvAct(IncludeInvActOpts inclInvAct) {
        this.includeInvAct = inclInvAct;
    }

    /**
     * Returns the include investment account option for the ledger.
     *
     * @return The current include investment account option.
     */
    public IncludeInvActOpts getIncludeInvAct() {
        return includeInvAct;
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

        if (includeSplits == LedgerOutputOptions.IncludeSplitsOpts.ONLY) {
            filter = filter.and(tx -> !tx.isSplitParent());
        } else if (includeSplits == LedgerOutputOptions.IncludeSplitsOpts.NONE) {
            filter = filter.and(tx -> !tx.isSplitChild());
        }

        if (includeInvAct == LedgerOutputOptions.IncludeInvActOpts.ONLY) {
            filter = filter.and(MnyTrn::isOnlyInv);
        } else if (includeInvAct == LedgerOutputOptions.IncludeInvActOpts.NONE) {
            filter = filter.and(tx -> !tx.isOnlyInv());
        }

        return filter;
    }
}
