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
import java.util.Map;
import java.util.Objects;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;

/**
 * Represents a Money Investment.
 */
public class MnyInvestment extends MnyObject implements Comparable<MnyInvestment> {

    // ------------------------------------------------------------------------
    // Static properties

    private static final Comparator<MnyInvestment> NATURAL_ORDER = Comparator.comparing(
                    MnyInvestment::getName, String::compareToIgnoreCase)
            .thenComparing(MnyInvestment::getId, Integer::compareTo);

    public static final String TABLE_NAME = "SEC";

    // Fields from the Money database schema.
    public static final String FIELD_HSEC = "hsec";
    public static final String FIELD_NAME_SZ = "szFull";
    public static final String FIELD_SYMBOL_SZ = "szSymbol";

    // Fields from the Money database schema.
    // Initialized by 'initSchemaFields'
    private static List<String> SCHEMA_FIELDS = Collections.emptyList();

    // Extra fields added to hold additional details.
    private static List<String> EXTRA_FIELDS = Collections.emptyList();

    private final Map<Integer, List<Integer>> trnsByAccount = new java.util.HashMap<>();

    // ------------------------------------------------------------------------
    // Methods

    public MnyInvestment(Row row) {
        super(row);
    }

    public MnyInvestment(Map<String, Object> map) {
        super(map);
    }

    @Override
    public void init() {
        initExtraFields(EXTRA_FIELDS);
    }

    @Override
    protected void postLoad(IMnyFile mnyFile) {
        // Nothing to do yet
    }

    @Override
    protected void validateState(IMnyFile mnyFile) {
        // Sanity check our understanding of the schema
    }

    @Override
    public int getId() {
        Integer hsec = getInt(FIELD_HSEC);
        Objects.requireNonNull(hsec, "Investment '" + FIELD_HSEC + "' is null");
        return hsec;
    }

    /**
     * Returns the name of the investment.
     *
     * @return The investment name as a string.
     */
    public String getName() {
        String name = getString(FIELD_NAME_SZ);
        Objects.requireNonNull(name, "Investment '" + FIELD_NAME_SZ + "' is null");
        return name;
    }

    /**
     * Returns the symbol of the investment.
     *
     * @return The investment symbol as a string or empty string if not available.
     */
    public String getSymbol() {
        String symbol = getString(FIELD_SYMBOL_SZ);
        return symbol != null ? symbol : "";
    }

    // #region Comparable and Object overrides

    @Override
    public int compareTo(MnyInvestment other) {
        return NATURAL_ORDER.compare(this, other);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        MnyInvestment other = (MnyInvestment) obj;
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
                .append(FIELD_HSEC, getId())
                .append(FIELD_NAME_SZ, getName())
                .toString();
    }

    // #endregion

    public void addTrn(Integer hacct, Integer htrn) {
        trnsByAccount.computeIfAbsent(hacct, k -> new java.util.ArrayList<>()).add(htrn);
    }

    /**
     * Initializes MnyInvestment schema fields with all SEC table columns.
     *
     * @param db The database containing the investment table.
     * @throws IOException if an I/O error occurs.
     */
    public static final void initSchemaFields(Database db) throws IOException {
        SCHEMA_FIELDS = db.getTable(TABLE_NAME).getColumns().stream()
                .map(Column::getName)
                .toList();
    }

    /**
     * Returns the list of schema fields for all investments.
     *
     * @return The list of schema fields.
     */
    public static Collection<String> getSchemaFields() {
        return Collections.unmodifiableCollection(SCHEMA_FIELDS);
    }

    /**
     * Returns the list of extra fields for all investments.
     *
     * @return The list of extra fields.
     */
    public static Collection<String> getExtraFields() {
        return Collections.unmodifiableCollection(EXTRA_FIELDS);
    }
}
