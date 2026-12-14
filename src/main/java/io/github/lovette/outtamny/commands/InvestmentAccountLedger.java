package io.github.lovette.outtamny.commands;

import static org.apache.commons.lang3.Validate.validState;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.github.lovette.outtamny.mnyobject.MnyFile;
import io.github.lovette.outtamny.mnyobject.MnyInvestmentAccount;
import io.github.lovette.outtamny.mnyobject.MnyInvestmentActivityType;
import io.github.lovette.outtamny.mnyobject.MnyInvestmentTrn;
import io.github.lovette.outtamny.mnyobject.MnyObject;
import io.github.lovette.outtamny.mnyobject.MnyPayee;
import io.github.lovette.outtamny.mnyobject.MnySecurity;
import io.github.lovette.outtamny.mnyobject.MnySecurityPrice;
import io.github.lovette.outtamny.mnyobject.MnySecurityPriceSource;
import io.github.lovette.outtamny.mnyobject.MnyTrnGrfttFlags;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public class InvestmentAccountLedger extends AccountLedger {
    // ------------------------------------------------------------------------
    // Properties

    private final MnyInvestmentAccount acct;
    private boolean priceUpdateTrnsAdded;

    @Nullable
    AccountLedgerHoldings holdings;

    // ------------------------------------------------------------------------
    // Methods

    /**
     * Constructs a new InvestmentAccountLedger instance.
     *
     * @param mnyFile the Money file instance.
     * @param acct the investment account associated with this ledger.
     * @param opts the ledger options to use for this ledger.
     */
    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public InvestmentAccountLedger(MnyFile mnyFile, MnyInvestmentAccount acct, AccountLedgerOptions opts) {
        super(mnyFile, opts);
        this.acct = acct;
    }

    /**
     * Constructs a new InvestmentAccountLedger instance by copying another instance.
     *
     * @param other the InvestmentAccountLedger instance to copy.
     */
    public InvestmentAccountLedger(InvestmentAccountLedger other) {
        super(other);
        this.acct = other.acct;
        this.priceUpdateTrnsAdded = other.priceUpdateTrnsAdded;
        this.holdings = other.holdings != null ? new AccountLedgerHoldings(other.holdings) : null;
    }

    @Override
    @SuppressFBWarnings("EI_EXPOSE_REP")
    public MnyInvestmentAccount getAccount() {
        return acct;
    }

    /**
     * Returns the holdings for this investment account ledger.
     *
     * @return the account ledger holdings.
     */
    public AccountLedgerHoldings getHoldings() {
        return Objects.requireNonNull(holdings);
    }

    @Override
    public void update() {
        BigDecimal afterBalance = BigDecimal.ZERO;
        holdings = new AccountLedgerHoldings(mnyFile, acct.getSecurities());

        createPriceUpdateTrns();

        for (MnyInvestmentTrn trn : acct.getTrns(null)) {
            MnyTrnGrfttFlags trnFlags = trn.getFlags();
            BigDecimal priorBalance = afterBalance;

            if (trn.affectsHoldings() && !trnFlags.isVoid()) {
                // Balance is a snapshot of the value at the time of the transaction,
                // it is not cumulative as in cash accounts.
                afterBalance = holdings.addTrn(trn);
            }

            trn.setBalance(priorBalance, afterBalance);

            if (!lpredicate.test(trn)) {
                continue;
            }

            if (trn.getPayeeId().equals(MnyPayee.UNASSIGNED_PAYEE_ID)) {
                // Money does not show "No Payee" in the ledger (as is done in payees report.)
                trn.hidePayee(true);
            }

            if (!trn.hasAmount()) {
                // Share changes and price updates don't have an amount associated with them.
                trn.hideAmount(true);
            }

            // Investment transactions do not affect balance in a mixed ledger.
            trn.hideBalance(true);
        }

        acct.setBalance(afterBalance);
    }

    /**
     * Add a transaction for each price update for securities in the account.
     *
     * Price updates are used to update the holdings as transaction balances are set.
     *
     * @param acct The account whose price update transactions are to be added.
     */
    private void createPriceUpdateTrns() {
        Objects.requireNonNull(mnyFile);

        Collection<Integer> securities = acct.getSecurities();
        AccountLedgerOptions.IncludeSecurityPrices pricesOpts = opts.getIncludePrices();

        if (priceUpdateTrnsAdded || securities.isEmpty()) {
            return;
        }

        for (Integer hsec : acct.getSecurities()) {
            MnySecurity sec = mnyFile.getSecurity(hsec);
            Collection<MnyInvestmentTrn> trns = acct.getTrns(sec);

            validState(
                    !trns.isEmpty(),
                    "Account(" + acct.getId() + ") has no transactions for security: " + sec.getName());

            Map<LocalDate, List<Integer>> prices;

            if (pricesOpts == AccountLedgerOptions.IncludeSecurityPrices.ONLY) {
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

                    if (pricesOpts == AccountLedgerOptions.IncludeSecurityPrices.INLINE
                            && (source == MnySecurityPriceSource.BUY || source == MnySecurityPriceSource.SELL)) {
                        // When price updates are shown alongside investment transactions,
                        // some are redundant with the transaction.
                        continue;
                    }

                    MnyInvestmentTrn trn = mnyFile.createInvestmentTrn(
                            acct, date, sec, MnyInvestmentActivityType.PRICE_UPDATE, source.getName(), true);

                    trn.setPriceUpdate(price);
                    acct.addTrn(trn);
                }
            }
        }

        // Put new transactions in the correct order.
        acct.resortTrns();

        priceUpdateTrnsAdded = true;
    }

    @Override
    public InvestmentAccountLedger merge(AccountLedger other) {
        InvestmentAccountLedger merged = new InvestmentAccountLedger(this);
        merged.setBalance(MnyObject.decimalAdd(merged.getBalance(), other.getBalance()));

        if (other instanceof InvestmentAccountLedger otherInv && otherInv.holdings != null) {
            if (merged.holdings == null) {
                merged.holdings = new AccountLedgerHoldings(otherInv.holdings);
            } else {
                merged.holdings = merged.holdings.merge(otherInv.holdings);
            }
        }

        return merged;
    }
}
