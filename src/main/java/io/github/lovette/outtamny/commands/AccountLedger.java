package io.github.lovette.outtamny.commands;

import io.github.lovette.outtamny.mnyobject.MnyAccount;
import io.github.lovette.outtamny.mnyobject.MnyFile;
import io.github.lovette.outtamny.mnyobject.MnyTrn;
import java.math.BigDecimal;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

public abstract class AccountLedger {

    // ------------------------------------------------------------------------
    // LedgerOutputResult

    public static class LedgerPredicate {

        private int nIndex;
        private int firstPredicateMatchIndex;
        private int numPredicateMatches;
        private final Predicate<MnyTrn> predicate;

        @Nullable
        private Integer firstPredicateMatchId;

        public LedgerPredicate(Predicate<MnyTrn> predicate) {
            this.predicate = predicate;
        }

        public LedgerPredicate(LedgerPredicate other) {
            this.nIndex = other.nIndex;
            this.firstPredicateMatchIndex = other.firstPredicateMatchIndex;
            this.numPredicateMatches = other.numPredicateMatches;
            this.predicate = other.predicate;
            this.firstPredicateMatchId = other.firstPredicateMatchId;
        }

        public boolean test(MnyTrn trn) {
            nIndex++;

            if (!predicate.test(trn)) {
                trn.removeIndex();
                return false;
            }

            trn.setIndex(nIndex); // Only transactions with an index are output

            numPredicateMatches++;

            if (firstPredicateMatchId == null) {
                firstPredicateMatchId = trn.getId();
                firstPredicateMatchIndex = nIndex;
            }

            return true;
        }

        @Nullable
        public Integer getFirstPredicateMatchId() {
            return firstPredicateMatchId;
        }

        public boolean openingBalanceIsFiltered() {
            return numPredicateMatches > 1 && firstPredicateMatchIndex != 1;
        }
    }

    // ------------------------------------------------------------------------
    // Properties

    protected final MnyFile mnyFile;
    protected final AccountLedgerOptions opts;
    protected final LedgerPredicate lpredicate;

    // ------------------------------------------------------------------------
    // Methods

    /**
     * Constructs a new AccountLedger instance.
     *
     * @param mnyFile the Money file containing the account.
     * @param acct the account associated with this ledger.
     * @param opts the ledger options to use.
     */
    protected AccountLedger(MnyFile mnyFile, AccountLedgerOptions opts) {
        this.mnyFile = mnyFile;
        this.opts = opts;
        this.lpredicate = new LedgerPredicate(opts.getFilterPredicate());
    }

    /**
     * Constructs a new AccountLedger instance by copying another instance.
     *
     * @param other the AccountLedger instance to copy.
     */
    protected AccountLedger(AccountLedger other) {
        this.mnyFile = other.mnyFile;
        this.opts = other.opts;
        this.lpredicate = new LedgerPredicate(other.lpredicate);
    }

    /**
     * Retrieves the ledger options used for this account ledger.
     *
     * @return the ledger options.
     */
    public AccountLedgerOptions getOpts() {
        return new AccountLedgerOptions(opts);
    }

    /**
     * Retrieves the ID of the first transaction that matches the ledger predicate.
     *
     * Must be called after update().
     *
     * @return the ID of the first matching transaction, or null if none match.
     */
    @Nullable
    public Integer getFirstPredicateMatchId() {
        return lpredicate.firstPredicateMatchId;
    }

    /**
     * Determines if the opening balance is filtered based on the ledger predicate.
     *
     * Must be called after update().
     *
     * @return true if the opening balance is filtered, false otherwise.
     */
    public boolean openingBalanceIsFiltered() {
        return lpredicate.numPredicateMatches > 1 && lpredicate.firstPredicateMatchIndex != 1;
    }

    /**
     * Sets the name of the account associated with this ledger.
     *
     * @param name the new name for the account.
     */
    public void setName(String name) {
        getAccount().setName(name);
    }

    /**
     * Retrieves the current balance of the account associated with this ledger.
     *
     * @return the account balance.
     */
    public BigDecimal getBalance() {
        return getAccount().getBalance();
    }

    /**
     * Sets the current balance of the account associated with this ledger.
     *
     * @param balance the new account balance.
     */
    public void setBalance(BigDecimal balance) {
        getAccount().setBalance(balance);
    }

    // ------------------------------------------------------------------------
    // Abstract methods

    /**
     * Retrieves the account associated with this ledger.
     *
     * @return the account.
     */
    public abstract MnyAccount getAccount();

    /**
     * Updates the account ledger based on the current ledger options and predicate.
     */
    public abstract void update();

    /**
     * Merges this account ledger with another account ledger.
     *
     * @param other the other account ledger to merge with.
     * @return a new account ledger representing the merged result.
     */
    public abstract AccountLedger merge(AccountLedger other);
}
