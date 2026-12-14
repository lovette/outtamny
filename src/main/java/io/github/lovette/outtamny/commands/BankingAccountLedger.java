package io.github.lovette.outtamny.commands;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.github.lovette.outtamny.mnyobject.MnyAccount;
import io.github.lovette.outtamny.mnyobject.MnyFile;
import io.github.lovette.outtamny.mnyobject.MnyObject;
import io.github.lovette.outtamny.mnyobject.MnyPayee;
import io.github.lovette.outtamny.mnyobject.MnyTrn;
import io.github.lovette.outtamny.mnyobject.MnyTrnGrfttFlags;
import java.math.BigDecimal;
import java.util.Objects;

public class BankingAccountLedger extends AccountLedger {
    // ------------------------------------------------------------------------
    // Properties

    private final MnyAccount acct;

    // ------------------------------------------------------------------------
    // Methods

    /**
     * Constructs a new BankingAccountLedger instance.
     *
     * @param mnyFile the Money file instance.
     * @param acct the account associated with this ledger.
     * @param opts the ledger options to use for this ledger.
     */
    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public BankingAccountLedger(MnyFile mnyFile, MnyAccount acct, AccountLedgerOptions opts) {
        super(mnyFile, opts);
        this.acct = acct;
    }

    /**
     * Constructs a new BankingAccountLedger instance by copying another instance.
     *
     * @param other the BankingAccountLedger instance to copy.
     */
    public BankingAccountLedger(BankingAccountLedger other) {
        super(other);
        this.acct = other.acct;
    }

    @Override
    @SuppressFBWarnings("EI_EXPOSE_REP")
    public MnyAccount getAccount() {
        return acct;
    }

    @Override
    public void update() {
        BigDecimal afterBalance = BigDecimal.ZERO;

        if (opts.getRunningBalance() != AccountLedgerOptions.RunningBalance.ZERO) {
            afterBalance = acct.getOpenAmount();
        }

        for (MnyTrn trn : acct.getTrns()) {
            BigDecimal priorBalance = afterBalance;
            MnyTrnGrfttFlags trnFlags = trn.getFlags();

            if (trnFlags.isVoid()) {
                trn.setBalance(priorBalance, afterBalance);
            } else if (trn.isSplitParent()) {
                afterBalance = MnyObject.decimalAdd(priorBalance, trn.getAmount());
                trn.setBalance(priorBalance, afterBalance);
                updateSplits(trn, priorBalance);
            } else if (trn.isSplitChild()) {
                // Balance is set by parent
            } else {
                afterBalance = MnyObject.decimalAdd(priorBalance, trn.getAmount());
                trn.setBalance(priorBalance, afterBalance);
            }

            if (!lpredicate.test(trn)) {
                continue;
            }

            if (trn.getPayeeId().equals(MnyPayee.UNASSIGNED_PAYEE_ID)) {
                // Money does not show "No Payee" in the ledger (as is done in payees report.)
                trn.hidePayee(true);
            }
        }

        acct.setBalance(afterBalance);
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
    private void updateSplits(MnyTrn trnParent, BigDecimal priorBalance) {
        BigDecimal afterBalance = priorBalance;

        for (int childId : trnParent.getSplitChildIds()) {
            MnyTrn trnChild = acct.getTrn(childId);
            Objects.requireNonNull(trnChild);

            priorBalance = afterBalance;
            afterBalance = MnyObject.decimalAdd(priorBalance, trnChild.getAmount());

            trnChild.setBalance(priorBalance, afterBalance);

            boolean hideFields =
                    !opts.isDebugOut() && (opts.getIncludeSplits() == AccountLedgerOptions.IncludeSplitsOpts.INLINE);

            // Money shows both parent and children but children
            // have no date, payee or running balance.
            trnChild.hideDate(hideFields);
            trnChild.hidePayee(hideFields);
            trnChild.hideBalance(hideFields);
        }
    }

    @Override
    public BankingAccountLedger merge(AccountLedger other) {
        BankingAccountLedger merged = new BankingAccountLedger(this);
        merged.setBalance(MnyObject.decimalAdd(merged.getBalance(), other.getBalance()));
        return merged;
    }
}
