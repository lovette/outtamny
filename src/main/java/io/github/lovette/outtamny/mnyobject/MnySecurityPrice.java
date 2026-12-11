package io.github.lovette.outtamny.mnyobject;

import static org.apache.commons.lang3.Validate.validState;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.github.spannm.jackcess.Column;
import io.github.spannm.jackcess.Database;
import io.github.spannm.jackcess.Row;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import org.jspecify.annotations.Nullable;

/**
 * Represents a price update for "securities" in the Money database.
 */
public class MnySecurityPrice extends MnyObject implements Comparable<MnySecurityPrice> {

    // ------------------------------------------------------------------------
    // Static properties

    private static final Comparator<MnySecurityPrice> NATURAL_ORDER = Comparator.comparing(
                    MnySecurityPrice::getDate, LocalDate::compareTo)
            .thenComparing(MnySecurityPrice::getSecurityId, Integer::compareTo)
            .thenComparing(MnySecurityPrice::getId, Integer::compareTo);

    public static final String TABLE_NAME = "SP";

    // Fields from the Money database schema.
    public static final String FIELD_HSP = "hsp";
    public static final String FIELD_DATE = "dt";
    public static final String FIELD_HSEC = "hsec";
    public static final String FIELD_SRC = "src";
    public static final String FIELD_PRICE = "dPrice";
    public static final String FIELD_HSS = "hss";

    // Extra fields added to hold additional details.
    public static final String FIELD_BEEN_SPLIT_HSS = "beenhss";

    // Fields from the Money database schema.
    // Initialized by 'initSchemaFields'
    private static List<String> SCHEMA_FIELDS = Collections.emptyList();

    // Extra fields added to hold additional details.
    private static List<String> EXTRA_FIELDS = List.of(FIELD_BEEN_SPLIT_HSS);

    // ------------------------------------------------------------------------
    // Methods

    public MnySecurityPrice(Row row) {
        super(row);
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
        MnySecurityPriceSource src = getSource();
        BigDecimal price = getDecimal(FIELD_PRICE);

        if (src == MnySecurityPriceSource.STOCK_SPLIT) {
            // Most fields are NULL
            validState(getStockSplitId() != null, "SP(%d) expected to have a split ID", getId());
            validState(price == null, "SP(%d) expected to not have a price", getId());
        } else {
            validState(getStockSplitId() == null, "SP(%d) expected to not have a split ID", getId());
            validState(price != null, "SP(%d) expected to have a price", getId());
        }
    }

    @Override
    public int getId() {
        Integer hsp = getInt(FIELD_HSP);
        Objects.requireNonNull(hsp, "Investment '" + FIELD_HSP + "' is null");
        return hsp;
    }

    // #region Comparable and Object overrides

    @Override
    public int compareTo(MnySecurityPrice other) {
        return NATURAL_ORDER.compare(this, other);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        MnySecurityPrice other = (MnySecurityPrice) obj;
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
                .append(FIELD_HSP, getId())
                .append(FIELD_HSEC, getSecurityId())
                .toString();
    }

    // #endregion

    /**
     * Initializes MnySecurityPrice schema fields with all SP table columns.
     *
     * @param db The database containing the security price table.
     * @throws IOException if an I/O error occurs.
     */
    public static final void initSchemaFields(Database db) throws IOException {
        SCHEMA_FIELDS = db.getTable(TABLE_NAME).getColumns().stream()
                .map(Column::getName)
                .toList();
    }

    /**
     * Returns the list of schema fields for all security prices.
     *
     * @return The list of schema fields.
     */
    public static Collection<String> getSchemaFields() {
        return Collections.unmodifiableCollection(SCHEMA_FIELDS);
    }

    /**
     * Returns the list of extra fields for all security prices.
     *
     * @return The list of extra fields.
     */
    public static Collection<String> getExtraFields() {
        return Collections.unmodifiableCollection(EXTRA_FIELDS);
    }

    /**
     * Returns the stock split ID associated with the security.
     *
     * @return The split ID as an Integer, or null if not a split.
     */
    @Nullable
    public Integer getStockSplitId() {
        return getInt(FIELD_HSS);
    }

    /**
     * Returns whether the security price represents a stock split.
     *
     * @return True if the security price is a stock split, false otherwise.
     */
    public boolean isStockSplit() {
        return getBool(FIELD_HSS);
    }

    /**
     * Returns whether the security price has been affected by a stock split.
     *
     * @return True if the security price has been split, false otherwise.
     */
    public boolean hasBeenSplit() {
        return getBool(FIELD_BEEN_SPLIT_HSS);
    }

    /**
     * Marks the security price as a stock split with the given split ID.
     *
     * @param hss The ID of the stock split to associate with this security price.
     */
    public void markAsBeenSplit(Integer hss) {
        validState(get(FIELD_HSS) == null, "Cannot mark a stock split as having been split");
        validState(get(FIELD_BEEN_SPLIT_HSS) == null, "Security price already marked as been split");

        put(FIELD_BEEN_SPLIT_HSS, hss);
    }

    /**
     * Returns the price of the security.
     *
     * @return The security price as a BigDecimal or null if update is a split.
     */
    @Nullable
    public BigDecimal getPrice() {
        return getDecimal(FIELD_PRICE);
    }

    /**
     * Returns the date of the security price.
     *
     * @return The date of the security price.
     */
    public LocalDate getDate() {
        LocalDate dt = getLocalDate(FIELD_DATE);
        Objects.requireNonNull(dt, "Security '" + FIELD_DATE + "' is null");
        return dt;
    }

    /**
     * Returns the ID of the security associated with this price.
     *
     * @return The security ID.
     */
    public int getSecurityId() {
        Integer hsec = getInt(FIELD_HSEC);
        Objects.requireNonNull(hsec, "Security '" + FIELD_HSEC + "' is null");
        return hsec;
    }

    /**
     * Returns the source of the security price.
     *
     * @return The security price source.
     */
    public MnySecurityPriceSource getSource() {
        Integer src = getInt(FIELD_SRC);
        Objects.requireNonNull(src, "Security '" + FIELD_SRC + "' is null");
        return MnySecurityPriceSource.of(src);
    }

    /**
     * Formats the given security price using the specified DecimalFormat.
     *
     * @param fmt The DecimalFormat to use for formatting the price.
     * @param price The security price to format.
     * @return The formatted price as a String.
     */
    public String formatPrice(DecimalFormat fmt, BigDecimal price) {
        String s = fmt.format(price);
        if (hasBeenSplit()) {
            s += "s";
        }
        return s;
    }
}
