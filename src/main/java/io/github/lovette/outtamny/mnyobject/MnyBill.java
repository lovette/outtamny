package io.github.lovette.outtamny.mnyobject;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.github.spannm.jackcess.Column;
import io.github.spannm.jackcess.Database;
import io.github.spannm.jackcess.Row;
import java.io.IOException;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;

/**
 * Represents a Money Bill.
 */
public class MnyBill extends MnyObject implements Comparable<MnyBill> {

    // ------------------------------------------------------------------------
    // Static properties

    private static final Comparator<MnyBill> NATURAL_ORDER = Comparator.comparing(
                    MnyBill::getPayeeName, String::compareToIgnoreCase)
            .thenComparing(MnyBill::getId, Integer::compareTo);

    public static final String TABLE_NAME = "BILL";

    // Fields from the Money database schema.
    public static final String FIELD_HBILL = "hbill";
    public static final String FIELD_PAYEE_NAME_SZ = "szFull";
    public static final String FIELD_HTRN = "lHtrn";

    // Fields from the Money database schema.
    // Initialized by 'initSchemaFields'
    private static List<String> SCHEMA_FIELDS = Collections.emptyList();

    // Extra fields added to hold additional details.
    private static List<String> EXTRA_FIELDS = Collections.emptyList();

    // ------------------------------------------------------------------------
    // Methods

    public MnyBill(Row row) {
        super(row);
    }

    @Override
    public void init() {
        initExtraFields(EXTRA_FIELDS);
    }

    @Override
    protected void postLoad(IMnyFile mnyFile) {
        MnyTrn trn = mnyFile.getObjectById(MnyTrn.class, getTrnId());
        trn.setBill(getId(), mnyFile);

        MnyPayee payee = mnyFile.getObjectById(MnyPayee.class, trn.getPayeeId());
        put(FIELD_PAYEE_NAME_SZ, payee.getName());
    }

    @Override
    protected void validateState(IMnyFile mnyFile) {
        // Sanity check our understanding of the schema
    }

    @Override
    public int getId() {
        Integer hbill = getInt(FIELD_HBILL);
        Objects.requireNonNull(hbill, "Bill '" + FIELD_HBILL + "' is null");
        return hbill;
    }

    // #region Comparable and Object overrides

    @Override
    public int compareTo(MnyBill other) {
        return NATURAL_ORDER.compare(this, other);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        MnyBill other = (MnyBill) obj;
        return compareTo(other) == 0;
    }

    @Override
    @SuppressFBWarnings("COM_PARENT_DELEGATED_CALL")
    public int hashCode() {
        return super.hashCode();
    }

    @Override
    public String toString() {
        return new ToStringBuilder(this, ToStringStyle.SHORT_PREFIX_STYLE)
                .append(FIELD_HBILL, getId())
                .append(FIELD_PAYEE_NAME_SZ, getPayeeName())
                .toString();
    }

    // #endregion

    /**
     * Initializes MnyBill schema fields with all TRN table columns.
     *
     * @param db The database containing the bill table.
     * @throws IOException if an I/O error occurs.
     */
    public static final void initSchemaFields(Database db) throws IOException {
        SCHEMA_FIELDS = db.getTable(TABLE_NAME).getColumns().stream()
                .map(Column::getName)
                .toList();
    }

    /**
     * Returns the ID of the transaction template associated with this bill.
     *
     * @return The transaction ID.
     */
    public int getTrnId() {
        Integer htrn = getInt(FIELD_HTRN);
        Objects.requireNonNull(htrn, "Bill '" + FIELD_HTRN + "' is null");
        return htrn;
    }

    /**
     * Returns the name of the payee associated with this bill, or null if not available.
     *
     * @return The payee name, or null if not set.
     */
    public String getPayeeName() {
        return Objects.requireNonNullElse(getString(FIELD_PAYEE_NAME_SZ), "");
    }

    /**
     * Returns the list of schema fields for all bills.
     *
     * @return The list of schema fields.
     */
    public static Collection<String> getSchemaFields() {
        return Collections.unmodifiableCollection(SCHEMA_FIELDS);
    }

    /**
     * Returns the list of extra fields for all bills.
     *
     * @return The list of extra fields.
     */
    public static Collection<String> getExtraFields() {
        return Collections.unmodifiableCollection(EXTRA_FIELDS);
    }
}
