package io.github.lovette.outtamny.mnyobject;

import static org.apache.commons.lang3.Validate.validState;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/**
 * Represents a loan account in the Money database.
 */
public class MnyLoanAccount extends MnyAccount {
    // ------------------------------------------------------------------------
    // Methods

    public MnyLoanAccount(MnyObject obj) {
        super(obj);
    }

    @Override
    protected void validateState(IMnyFile mnyFile) {
        // Sanity check our understanding of the schema
        super.validateState(mnyFile);

        validState(getAccountType() == MnyAccountType.LOAN, "ACCT(%d).AccountType != LOAN", getId());
    }

    // #region Comparable and Object overrides

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        MnyLoanAccount other = (MnyLoanAccount) obj;
        return compareTo(other) == 0;
    }

    @Override
    @SuppressFBWarnings("COM_PARENT_DELEGATED_CALL")
    public int hashCode() {
        return super.hashCode();
    }

    // #endregion

    @Override
    public void linkXferCredit(IMnyFile mnyFile, MnyTrn creditTrn, IMnyAccount debitAcct, MnyTrn debitTrn) {
        validState(creditTrn.getCategoryId() == null, "creditTrn is already assigned a category");
        validState(!(debitTrn instanceof MnyInvestmentTrn), "Unexpected investment transaction");
        validState(!(creditTrn instanceof MnyInvestmentTrn), "Unexpected  investment transaction");

        MnyCategory catCredit = mnyFile.createObject(new MnyCategory.CreateCategoryArgs(
                MnyCategory.CATEGORY_TRANSFER,
                MnyCategory.qualify(MnyCategory.CATEGORY_TRANSFER_FROM, debitAcct.getName())));

        // Credits to a loan are categorized as "Principal Transfer" instead of "Transfer To".
        MnyCategory catDebit = mnyFile.createObject(new MnyCategory.CreateCategoryArgs(
                MnyCategory.CATEGORY_TRANSFER,
                MnyCategory.qualify(MnyCategory.CATEGORY_PRINCIPAL_TRANSFER, getName())));
        debitTrn.setCategory(catDebit.getId());

        creditTrn.setXferFrom(debitTrn, catCredit.getId());
    }

    @Override
    public void linkXferDebit(IMnyFile mnyFile, MnyTrn debitTrn, IMnyAccount creditAcct, MnyTrn creditTrn) {
        validState(debitTrn.getCategoryId() == null, "debitTrn is already assigned a category");
        validState(!(debitTrn instanceof MnyInvestmentTrn), "Unexpected investment transaction");
        validState(!(creditTrn instanceof MnyInvestmentTrn), "Unexpected  investment transaction");

        MnyCategory cat = mnyFile.createObject(new MnyCategory.CreateCategoryArgs(
                MnyCategory.CATEGORY_TRANSFER,
                MnyCategory.qualify(MnyCategory.CATEGORY_TRANSFER_TO, creditAcct.getName())));

        debitTrn.setXferTo(creditTrn, cat.getId());
    }
}
