package io.github.lovette.outtamny.mnyobject;

import static org.apache.commons.lang3.Validate.validState;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Objects;

/**
 * Represents a cash account related to an investment account in the Money database.
 */
public class MnySweepAccount extends MnyAccount {

    // ------------------------------------------------------------------------
    // Methods

    public MnySweepAccount(MnyObject obj) {
        super(obj);
    }

    @Override
    protected void validateState(IMnyFile mnyFile) {
        // Sanity check our understanding of the schema
        super.validateState(mnyFile);

        Integer realAt = Objects.requireNonNull(getInt(FIELD_ACCT_TYPE)); // database value

        validState(realAt.equals(MnyAccountType.BANK.getInt()), "ACCT(%d).AccountType != BANK", getId());
        validState(getAccountType() == MnyAccountType.SWEEP, "ACCT(%d).AccountType != SWEEP", getId());
    }

    // #region Comparable and Object overrides

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        MnySweepAccount other = (MnySweepAccount) obj;
        return compareTo(other) == 0;
    }

    @Override
    @SuppressFBWarnings("COM_PARENT_DELEGATED_CALL")
    public int hashCode() {
        return super.hashCode();
    }

    // #endregion

    @Override
    public int getRealAccountType() {
        return MnyAccountType.SWEEP.getInt();
    }

    @Override
    public boolean isSweepAccount() {
        return true;
    }
}
