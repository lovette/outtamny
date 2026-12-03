package io.github.lovette.outtamny.mnyobject;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/**
 * Represents an "other" account in the Money database.
 */
public class MnyOtherAccount extends MnyAccount {
    // ------------------------------------------------------------------------
    // Methods

    public MnyOtherAccount(MnyObject obj) {
        super(obj);
    }

    // #region Comparable and Object overrides

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        MnyOtherAccount other = (MnyOtherAccount) obj;
        return compareTo(other) == 0;
    }

    @Override
    @SuppressFBWarnings("COM_PARENT_DELEGATED_CALL")
    public int hashCode() {
        return super.hashCode();
    }

    // #endregion
}
