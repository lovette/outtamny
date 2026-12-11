package io.github.lovette.outtamny.mnyobject;

import static org.apache.commons.lang3.Validate.validState;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.github.spannm.jackcess.Row;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Represents an investment account in the Money database.
 */
public class MnyInvestmentAccount extends MnyAccount {
    // ------------------------------------------------------------------------
    // Properties

    private final Set<Integer> securities = new HashSet<>();

    // ------------------------------------------------------------------------
    // Methods

    public MnyInvestmentAccount(MnyObject obj) {
        super(obj);
    }

    @Override
    protected void validateState(IMnyFile mnyFile) {
        // Sanity check our understanding of the schema
        super.validateState(mnyFile);

        validState(getAccountType() == MnyAccountType.INVESTMENT, "ACCT(%d).AccountType != INVESTMENT", getId());
    }

    // #region Comparable and Object overrides

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        MnyInvestmentAccount other = (MnyInvestmentAccount) obj;
        return compareTo(other) == 0;
    }

    @Override
    @SuppressFBWarnings("COM_PARENT_DELEGATED_CALL")
    public int hashCode() {
        return super.hashCode();
    }

    // #endregion

    @Override
    MnyTrn createTrn(Row row) {
        return new MnyInvestmentTrn(row);
    }

    /**
     * Creates a new transaction for this account with given field values.
     *
     * The returned transaction will not be fully initialized until after 'postLoad' is called.
     *
     * @param htrn The transaction ID.
     * @param dt The date and time of the transaction.
     * @param sec The security associated with the transaction.
     * @param act The investment activity type for the transaction.
     * @param memo The memo for the transaction.
     * @return The newly created empty transaction.
     */
    public MnyInvestmentTrn createTrn(
            int htrn,
            LocalDate dt,
            MnySecurity sec,
            MnyInvestmentTrn.InvestmentActivityType act,
            @Nullable String memo) {

        MnyInvestmentTrn trn = new MnyInvestmentTrn(Collections.emptyMap());
        trn.setTrnBasics(getId(), htrn, dt.atStartOfDay(), sec, act, memo);
        return trn;
    }

    /**
     * Returns all investment transactions associated with this account.
     *
     * @param sec The security to filter transactions by, or null to include all securities.
     * @return An unmodifiable collection of investment transactions.
     */
    public Collection<MnyInvestmentTrn> getTrns(@Nullable MnySecurity sec) {
        return Collections.unmodifiableCollection(getTrns().stream()
                .map(MnyInvestmentTrn.class::cast)
                .filter(trn -> sec == null || trn.getSecurityId() == sec.getId())
                .toList());
    }

    /**
     * Adds a security to this investment account.
     *
     * @param sec the MnySecurity to add
     */
    public void addSecurity(MnySecurity sec) {
        securities.add(sec.getId());
    }

    /**
     * Returns the set of security IDs associated with this investment account.
     *
     * @return An unmodifiable set of security IDs.
     */
    public Set<Integer> getSecurities() {
        return Collections.unmodifiableSet(securities);
    }

    @Override
    public void linkXferCredit(IMnyFile mnyFile, MnyTrn creditTrn, IMnyAccount debitAcct, MnyTrn debitTrn) {
        if (!(creditTrn instanceof MnyInvestmentTrn creditInvTrn)) {
            throw new IllegalArgumentException("creditTrn is not a MnyInvestmentTrn, got: "
                    + creditTrn.getClass().getSimpleName());
        }

        Integer hcat = creditInvTrn.getCategoryId();

        String memo = creditInvTrn.describeActivity();
        creditInvTrn.setMemoIfNull(memo);

        if (debitTrn instanceof MnyInvestmentTrn debitInvTrn) {
            validState(
                    debitInvTrn.getActivityType() == MnyInvestmentTrn.InvestmentActivityType.TRANSFER_OUT,
                    "Expected TRANSFER_OUT activity for debit investment transaction");

            MnyCategory catCredit = mnyFile.createObject(new MnyCategory.CreateCategoryArgs(
                    MnyCategory.CATEGORY_INVESTMENT,
                    MnyCategory.qualify(MnyCategory.CATEGORY_TRANSFER_FROM, debitAcct.getName())));
            hcat = catCredit.getId();
        }

        if (hcat == null || mnyFile.isAnUnassignedCategory(hcat)) {
            MnyInvestmentTrn.InvestmentActivityType act = creditInvTrn.getActivityType();
            validState(
                    act == MnyInvestmentTrn.InvestmentActivityType.BUY
                            || act == MnyInvestmentTrn.InvestmentActivityType.TRANSFER_IN,
                    "Expected BUY or TRANSFER_IN activity for credit investment transaction");

            MnyCategory cat = mnyFile.createObject(new MnyCategory.CreateCategoryArgs(
                    MnyCategory.CATEGORY_TRANSFER,
                    MnyCategory.qualify(MnyCategory.CATEGORY_TRANSFER_FROM, debitAcct.getName())));
            hcat = cat.getId();
        }

        creditInvTrn.setXferFrom(debitTrn, hcat);
    }

    @Override
    public void linkXferDebit(IMnyFile mnyFile, MnyTrn debitTrn, IMnyAccount creditAcct, MnyTrn creditTrn) {
        if (!(debitTrn instanceof MnyInvestmentTrn debitInvTrn)) {
            throw new IllegalArgumentException("debitTrn is not a MnyInvestmentTrn, got: "
                    + debitTrn.getClass().getSimpleName());
        }

        Integer hcat = debitInvTrn.getCategoryId();
        String memo = debitInvTrn.describeActivity();

        debitInvTrn.setMemoIfNull(memo);

        if (creditTrn instanceof MnyInvestmentTrn creditInvTrn) {
            hcat = creditInvTrn.getCategoryId();
            MnyInvestmentTrn.InvestmentActivityType act = creditInvTrn.getActivityType();

            validState(
                    hcat == null || mnyFile.isAnUnassignedCategory(hcat),
                    "Expected category to be unassigned when credit is an investment transaction");
            validState(
                    act == MnyInvestmentTrn.InvestmentActivityType.BUY
                            || act == MnyInvestmentTrn.InvestmentActivityType.TRANSFER_IN,
                    "Expected BUY or TRANSFER_IN activity for credit investment transaction");

            MnyCategory cat = mnyFile.createObject(new MnyCategory.CreateCategoryArgs(
                    MnyCategory.CATEGORY_INVESTMENT,
                    MnyCategory.qualify(MnyCategory.CATEGORY_TRANSFER_TO, creditAcct.getName())));
            hcat = cat.getId();
        }

        if (hcat == null || mnyFile.isAnUnassignedCategory(hcat)) {
            MnyCategory cat = mnyFile.createObject(new MnyCategory.CreateCategoryArgs(
                    MnyCategory.CATEGORY_TRANSFER,
                    MnyCategory.qualify(MnyCategory.CATEGORY_TRANSFER_TO, creditAcct.getName())));
            hcat = cat.getId();
        }

        debitInvTrn.setXferTo(creditTrn, hcat);
    }
}
