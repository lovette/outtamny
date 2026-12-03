package io.github.lovette.outtamny.mnyobject;

import static org.apache.commons.lang3.Validate.validState;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/**
 * Represents a credit card account in the Money database.
 */
public class MnyCreditCardAccount extends MnyAccount {
    // ------------------------------------------------------------------------
    // Methods

    public MnyCreditCardAccount(MnyObject obj) {
        super(obj);
    }

    @Override
    protected void validateState(IMnyFile mnyFile) {
        // Sanity check our understanding of the schema
        super.validateState(mnyFile);

        validState(getAccountType() == MnyAccountType.CREDIT_CARD, "ACCT(%d).AccountType != CREDIT_CARD", getId());
    }

    // #region Comparable and Object overrides

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        MnyCreditCardAccount other = (MnyCreditCardAccount) obj;
        return compareTo(other) == 0;
    }

    @Override
    @SuppressFBWarnings("COM_PARENT_DELEGATED_CALL")
    public int hashCode() {
        return super.hashCode();
    }

    // #endregion
}
