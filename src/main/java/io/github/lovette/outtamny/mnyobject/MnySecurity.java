package io.github.lovette.outtamny.mnyobject;

import static org.apache.commons.lang3.Validate.validState;

import edu.umd.cs.findbugs.annotations.Nullable;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.github.spannm.jackcess.Column;
import io.github.spannm.jackcess.Database;
import io.github.spannm.jackcess.Row;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;

/**
 * Represents a Money "security" (stocks, bonds, ETFs, mutual funds, options, etc.).
 */
public class MnySecurity extends MnyObject implements Comparable<MnySecurity> {

    // ------------------------------------------------------------------------
    // Static properties

    private static final Comparator<MnySecurity> NATURAL_ORDER = Comparator.comparing(
                    MnySecurity::getName, String::compareToIgnoreCase)
            .thenComparing(MnySecurity::getId, Integer::compareTo);

    public static final String TABLE_NAME = "SEC";

    // Fields from the Money database schema.
    public static final String FIELD_HSEC = "hsec";
    public static final String FIELD_NAME_SZ = "szFull";
    public static final String FIELD_SYMBOL_SZ = "szSymbol";

    // Extra fields added to hold additional details.
    public static final String FIELD_SEC_STOCK_SPLIT = "hss";

    // Fields from the Money database schema.
    // Initialized by 'initSchemaFields'
    private static List<String> SCHEMA_FIELDS = Collections.emptyList();

    // Extra fields added to hold additional details.
    private static List<String> EXTRA_FIELDS = Collections.emptyList();

    // ------------------------------------------------------------------------
    // Properties

    private final Set<Integer> accts = new HashSet<>(); // [MnyInvestmentAccount.hacct]

    private final TreeMap<LocalDate, List<Integer>> trns = new TreeMap<>(); // date -> [MnyInvestmentTrn.htrn]

    private final TreeMap<LocalDate, List<Integer>> prices = new TreeMap<>(); // date -> [MnySecurityPrice.hsp]

    // ------------------------------------------------------------------------
    // Methods

    public MnySecurity(Row row) {
        super(row);
    }

    public MnySecurity(Map<String, Object> map) {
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

    // #region Comparable and Object overrides

    @Override
    public int compareTo(MnySecurity other) {
        return NATURAL_ORDER.compare(this, other);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        MnySecurity other = (MnySecurity) obj;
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

    /**
     * Adds a transaction to the investment for the specified account and transaction ID.
     *
     * @param hacct The account ID associated with the transaction.
     * @param htrn The transaction ID to add to the investment.
     * @param dt The date of the transaction.
     */
    public void addTrn(Integer hacct, Integer htrn, LocalDate dt) {
        accts.add(hacct);
        trns.computeIfAbsent(dt, k -> new ArrayList<>()).add(htrn);
    }

    /**
     * Returns the set of investment account IDs associated with this security.
     *
     * @return An unmodifiable collection of account IDs.
     */
    public Set<Integer> getInvestmentAccounts() {
        return Collections.unmodifiableSet(accts);
    }

    /**
     * Returns an iterable of transaction IDs for this security up to and including the specified date.
     *
     * @param dt The date up to and including which transactions should be retrieved.
     * @return An iterable of transaction IDs for this security up to and including the specified date.
     */
    public Iterable<Integer> getTrnsAsOf(LocalDate dt) {
        return trns.headMap(dt, true).values().stream().flatMap(List::stream)::iterator;
    }

    /**
     * Adds a price to the investment.
     *
     * @param price The security price to add.
     */
    public void addPrice(MnySecurityPrice price) {
        LocalDate dt = price.getDate();
        prices.computeIfAbsent(dt, k -> new ArrayList<>()).add(price.getId());
    }

    /**
     * Returns the map of security prices keyed by date.
     *
     * @return An unmodifiable map where the keys are dates and the values are lists of security price IDs.
     */
    public Map<LocalDate, List<Integer>> getPrices() {
        return Collections.unmodifiableMap(prices);
    }

    /**
     * Returns the security price entry for the specified date, or the closest preceding date if an exact match is not found.
     *
     * @param dt The date for which to retrieve the security price entry.
     * @return A map entry containing the date and list of security price IDs, or null if no preceding date is found.
     */
    @Nullable
    public Map.Entry<LocalDate, List<Integer>> getPriceAsOf(LocalDate dt) {
        Map.Entry<LocalDate, List<Integer>> entry = prices.floorEntry(dt);
        return entry == null ? null : Map.entry(entry.getKey(), Collections.unmodifiableList(entry.getValue()));
    }

    /**
     * Returns all security prices through and including the specified date.
     *
     * @param dt The date through which to retrieve security prices.
     * @return An unmodifiable map of security prices with dates up to and including the specified date.
     */
    public Map<LocalDate, List<Integer>> getPricesAsOf(LocalDate dt) {
        return Collections.unmodifiableMap(prices.headMap(dt, true));
    }

    /**
     * Returns all security prices including and after the specified date.
     *
     * @param dt The date from which to retrieve security prices.
     * @return An unmodifiable map of security prices with dates including and after the specified date.
     */
    public Map<LocalDate, List<Integer>> getPricesAfter(LocalDate dt) {
        return Collections.unmodifiableMap(prices.tailMap(dt, true));
    }

    /**
     * Marks historical security prices as having been split as of the specified split date.
     *
     * @param mnyFile The MnyFile instance containing the security prices.
     * @param update The update representing the stock split.
     */
    public void markAsBeenSplit(IMnyFile mnyFile, MnySecurityPrice update) {
        validState(update.isStockSplit(), "Split update must have a valid stock split ID");

        Map<LocalDate, List<Integer>> history = prices.headMap(update.getDate(), true);

        // Mark historical prices as having been split.
        for (Map.Entry<LocalDate, List<Integer>> entry : history.entrySet()) {
            List<Integer> hsps = entry.getValue();
            for (Integer hsp : hsps) {
                if (hsp != update.getId()) {
                    MnySecurityPrice hspObj = mnyFile.getObjectById(MnySecurityPrice.class, hsp);
                    if (!hspObj.isStockSplit() && !hspObj.hasBeenSplit()) {
                        hspObj.markAsBeenSplit(update.getId());
                    }
                }
            }
        }
    }

    /**
     * Initializes MnySecurity schema fields with all SEC table columns.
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
