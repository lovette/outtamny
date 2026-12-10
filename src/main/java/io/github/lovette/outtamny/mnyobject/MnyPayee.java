package io.github.lovette.outtamny.mnyobject;

import static io.github.lovette.outtamny.SharedUtils.orderedMapOf;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.github.spannm.jackcess.Column;
import io.github.spannm.jackcess.Database;
import io.github.spannm.jackcess.Row;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;

/**
 * Represents a Money Payee.
 */
public class MnyPayee extends MnyObject implements Comparable<MnyPayee> {

    // ------------------------------------------------------------------------
    // Static properties

    private static final Comparator<MnyPayee> NATURAL_ORDER = Comparator.comparing(
                    MnyPayee::getName, String::compareToIgnoreCase)
            .thenComparing(MnyPayee::getId, Integer::compareTo);

    public static final String TABLE_NAME = "PAY";

    // Fields from the Money database schema.
    public static final String FIELD_HPAY = "hpay";
    public static final String FIELD_NAME_SZ = "szFull";

    // Extra fields added to hold additional details.
    public static final String FIELD_EPHEMERAL = "_eph";
    public static final String FIELD_AMOUNT = "amt";
    public static final String FIELD_AMOUNT_SZ = "szAmt";

    // Fields from the Money database schema.
    // Initialized by 'initSchemaFields'
    private static List<String> SCHEMA_FIELDS = Collections.emptyList();

    // Extra fields added to hold additional details.
    private static List<String> EXTRA_FIELDS = List.of(FIELD_EPHEMERAL, FIELD_AMOUNT, FIELD_AMOUNT_SZ);

    // Special payee to collect transactions that do not have a specific payee assigned.
    public static final Integer UNASSIGNED_PAYEE_ID = -1;
    public static final String UNASSIGNED_PAYEE_NAME = "No Payee";
    private static final Map<String, Object> UNASSIGNED_PAYEE_FIELDS =
            orderedMapOf(Map.entry(FIELD_HPAY, UNASSIGNED_PAYEE_ID), Map.entry(FIELD_NAME_SZ, UNASSIGNED_PAYEE_NAME));

    public static final String PAYEE_OPENING_BALANCE = "Opening Balance";

    // ------------------------------------------------------------------------
    // Methods

    public MnyPayee(Row row) {
        super(row);
    }

    public MnyPayee(Map<String, Object> map) {
        super(map);
    }

    @Override
    public void init() {
        initExtraFields(EXTRA_FIELDS);
    }

    @Override
    protected void postLoad(IMnyFile mnyFile) {
        // For now, this method does not perform any actions.
    }

    @Override
    protected void validateState(IMnyFile mnyFile) {
        // Sanity check our understanding of the schema
    }

    @Override
    public int getId() {
        Integer hpay = getInt(FIELD_HPAY);
        Objects.requireNonNull(hpay, "Payee '" + FIELD_HPAY + "' is null");
        return hpay;
    }

    // #region Comparable and Object overrides

    @Override
    public int compareTo(MnyPayee other) {
        return NATURAL_ORDER.compare(this, other);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        MnyPayee other = (MnyPayee) obj;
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
                .append(FIELD_HPAY, getId())
                .append(FIELD_NAME_SZ, getName())
                .toString();
    }

    // #endregion

    /**
     * Returns the name of the payee.
     *
     * @return The name of the payee.
     */
    public String getName() {
        String name = getString(FIELD_NAME_SZ);
        Objects.requireNonNull(name, "Payee '" + FIELD_NAME_SZ + "' is null");
        return name;
    }

    /**
     * Sets the name of the payee.
     *
     * @param name The name to set for the payee.
     */
    public void setName(String name) {
        put(FIELD_NAME_SZ, name);
    }

    /**
     * Sets the amount for the category used in reports.
     *
     * @param amt The amount to set.
     * @param sz The string representation of the amount.
     */
    public void setAmount(BigDecimal amt, String sz) {
        put(FIELD_AMOUNT, amt);
        put(FIELD_AMOUNT_SZ, sz);
    }

    /**
     * Creates a null payee instance.
     *
     * @return The null payee instance.
     */
    public static MnyPayee createUnassignedPayee() {
        return new MnyPayee(UNASSIGNED_PAYEE_FIELDS);
    }

    /**
     * Initializes MnyPayee schema fields with all PAY table columns.
     *
     * @param db The database containing the payee table.
     * @throws IOException if an I/O error occurs.
     */
    public static final void initSchemaFields(Database db) throws IOException {
        SCHEMA_FIELDS = db.getTable(TABLE_NAME).getColumns().stream()
                .map(Column::getName)
                .toList();
    }

    /**
     * Returns the list of schema fields for the category.
     *
     * @return The list of schema fields.
     */
    public static Collection<String> getSchemaFields() {
        return Collections.unmodifiableCollection(SCHEMA_FIELDS);
    }

    /**
     * Returns the list of extra fields for the category.
     *
     * @return The list of extra fields.
     */
    public static Collection<String> getExtraFields() {
        return Collections.unmodifiableCollection(EXTRA_FIELDS);
    }

    /**
     * Creates a new payee instance.
     *
     * The returned instance will not be fully initialized until after 'postLoad' is called.
     *
     * @param hpay The ID of the payee.
     * @param name The name of the payee.
     * @return The newly created payee.
     */
    public static MnyPayee createPayee(int hpay, String name) {
        Map<String, Object> nullMap = HashMap.newHashMap(SCHEMA_FIELDS.size());
        SCHEMA_FIELDS.forEach(field -> {
            nullMap.put(field, null);
        });

        MnyPayee p = new MnyPayee(nullMap);
        p.init();

        p.put(FIELD_HPAY, hpay);
        p.put(FIELD_NAME_SZ, name);
        p.put(FIELD_EPHEMERAL, Boolean.TRUE);

        return p;
    }

    /**
     * Checks if the payee is ephemeral.
     *
     * @return True if the payee is ephemeral, false otherwise.
     */
    public boolean isEphemeral() {
        return getBool(FIELD_EPHEMERAL);
    }
}
