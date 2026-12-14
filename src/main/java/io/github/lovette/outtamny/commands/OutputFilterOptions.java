package io.github.lovette.outtamny.commands;

import static org.apache.commons.lang3.Validate.validState;

import io.github.lovette.outtamny.UserFacingException;
import io.github.lovette.outtamny.mnyobject.MnyTrn;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

public class OutputFilterOptions extends OutputFieldsOptions {

    // ------------------------------------------------------------------------
    // Enums

    enum FilterFlow {
        NET,
        INFLOW, // Deposits, refunds
        OUTFLOW, // Debits, charges
        CREDITS, // Alias for INFLOW
        DEBITS, // Alias for OUTFLOW
    }

    // ------------------------------------------------------------------------
    // Static properties

    private static final Pattern RE_YYYYMMDD = Pattern.compile("(\\d{4})-(\\d{1,2})-(\\d{1,2})");
    private static final Pattern RE_YYYYMM = Pattern.compile("(\\d{4})-(\\d{1,2})");
    private static final Pattern RE_YY = Pattern.compile("\\d{4}");

    // ------------------------------------------------------------------------
    // Properties

    @Nullable
    private LocalDate filterFromDate;

    @Nullable
    private LocalDate filterToDate;

    @Nullable
    BigDecimal filterAmountMin;

    @Nullable
    BigDecimal filterAmountMax;

    private Set<Integer> filterCategories = Collections.emptySet();
    private Set<Integer> filterPayees = Collections.emptySet();
    private Set<Integer> filterSecurities = Collections.emptySet();
    private FilterFlow filterFlow = FilterFlow.NET;

    // ------------------------------------------------------------------------
    // Methods

    /**
     * Constructs a new MnyOutputFilterOptions instance with the specified default, schema, and extra fields.
     *
     * @param defaultFields The collection of default fields.
     * @param schemaFields The collection of schema fields.
     * @param extraFields The collection of extra fields.
     * @param jsonFieldMap The map of JSON field mappings.
     */
    public OutputFilterOptions(
            Collection<String> defaultFields,
            Collection<String> schemaFields,
            Collection<String> extraFields,
            Map<String, String> jsonFieldMap) {
        super(defaultFields, schemaFields, extraFields, jsonFieldMap);
    }

    /**
     * Constructs a new OutputFilterOptions instance by copying the values from another instance.
     *
     * @param other The instance to copy values from.
     */
    public OutputFilterOptions(OutputFilterOptions other) {
        super(other);
        this.filterFromDate = other.filterFromDate;
        this.filterToDate = other.filterToDate;
        this.filterAmountMin = other.filterAmountMin;
        this.filterAmountMax = other.filterAmountMax;
        this.filterCategories = Collections.unmodifiableSet(other.filterCategories);
        this.filterPayees = Collections.unmodifiableSet(other.filterPayees);
        this.filterSecurities = Collections.unmodifiableSet(other.filterSecurities);
        this.filterFlow = other.filterFlow;
    }

    /**
     * Sets the filter dates.
     *
     * @param fromDateSpec The start date specification for the filter.
     * @param toDateSpec The end date specification for the filter.
     */
    public void setFilterDates(@Nullable String fromDateSpec, @Nullable String toDateSpec) {
        filterFromDate = null;
        filterToDate = null;

        if (fromDateSpec != null) {
            filterFromDate = parseDateSpec(fromDateSpec, true);
        }
        if (toDateSpec != null) {
            filterToDate = parseDateSpec(toDateSpec, false);
        }

        // If both dates are set, make sure they are in order
        if (filterFromDate != null && filterToDate != null && filterFromDate.isAfter(filterToDate)) {
            LocalDate swap = filterToDate;
            filterToDate = filterFromDate;
            filterFromDate = swap;
        }
    }

    /**
     * Returns the start date of the filter range.
     *
     * @return The start date of the filter range, or null if not set.
     */
    @Nullable
    public LocalDate getFilterFromDate() {
        return filterFromDate;
    }

    /**
     * Returns the end date of the filter range.
     *
     * @return The end date of the filter range, or null if not set.
     */
    @Nullable
    public LocalDate getFilterToDate() {
        return filterToDate;
    }

    /**
     * Sets the filter categories.
     *
     * @param filterCategories The set of category IDs to filter by, or null to clear the filter.
     */
    public void setFilterCategories(@Nullable Set<Integer> filterCategories) {
        this.filterCategories =
                (filterCategories != null) ? Collections.unmodifiableSet(filterCategories) : Collections.emptySet();
    }

    /**
     * Returns the filter categories.
     *
     * @return The set of category IDs used for filtering, or an empty set if no filter is applied.
     */
    public Set<Integer> getFilterCategories() {
        return filterCategories;
    }

    /**
     * Sets the filter securities.
     *
     * @param filterSecurities The set of security IDs to filter by, or null to clear the filter.
     */
    public void setFilterSecurities(@Nullable Set<Integer> filterSecurities) {
        this.filterSecurities =
                (filterSecurities != null) ? Collections.unmodifiableSet(filterSecurities) : Collections.emptySet();
    }

    /**
     * Returns the filter securities.
     *
     * @return The set of security IDs used for filtering, or an empty set if no filter is applied.
     */
    public Set<Integer> getFilterSecurities() {
        return filterSecurities;
    }

    /**
     * Sets the filter payees.
     *
     * @param filterPayees The set of payee IDs to filter by, or null to clear the filter.
     */
    public void setFilterPayees(@Nullable Set<Integer> filterPayees) {
        this.filterPayees = (filterPayees != null) ? Collections.unmodifiableSet(filterPayees) : Collections.emptySet();
    }

    /**
     * Returns the filter payees.
     *
     * @return The set of payee IDs used for filtering, or an empty set if no filter is applied.
     */
    public Set<Integer> getFilterPayees() {
        return filterPayees;
    }

    /**
     * Sets the filter flow for transactions.
     *
     * @param filterFlow The filter flow to set.
     */
    public void setFilterFlow(FilterFlow filterFlow) {
        this.filterFlow = filterFlow;
    }

    /**
     * Returns the filter flow.
     *
     * @return The filter flow.
     */
    public FilterFlow getFilterFlow() {
        return filterFlow;
    }

    /**
     * Sets the filter minimum and maximum amounts.
     *
     * @param minAmt The minimum amount to filter by, or null to clear the filter.
     * @param maxAmt The maximum amount to filter by, or null to clear the filter.
     */
    public void setFilterAmounts(@Nullable BigDecimal minAmt, @Nullable BigDecimal maxAmt) {
        this.filterAmountMin = minAmt;
        this.filterAmountMax = maxAmt;
    }

    /**
     * Returns the filter minimum amount.
     *
     * @return The filter minimum amount, or null if no minimum is set.
     */
    @Nullable
    public BigDecimal getFilterAmountMin() {
        return filterAmountMin;
    }

    /**
     * Returns the filter maximum amount.
     *
     * @return The filter maximum amount, or null if no maximum is set.
     */
    @Nullable
    public BigDecimal getFilterAmountMax() {
        return filterAmountMax;
    }

    /**
     * Returns the predicate used to filter transaction stream when producing the output.
     *
     * @return The predicate used to stream transactions.
     */
    public Predicate<MnyTrn> getStreamPredicate() {
        return MnyTrn::includeInStream;
    }

    /**
     * Returns the predicate used to filter transactions.
     *
     * @return The predicate used to filter transactions.
     */
    public Predicate<MnyTrn> getFilterPredicate() {
        Predicate<MnyTrn> filter = tx -> true; // start with true

        validState(filterFlow != FilterFlow.CREDITS, "Set FilterFlow to INFLOW instead of CREDITS");
        validState(filterFlow != FilterFlow.DEBITS, "Set FilterFlow to OUTFLOW instead of DEBITS");

        if (filterFromDate != null) {
            filter = filter.and(tx -> tx.getDate().compareTo(filterFromDate) >= 0);
        }
        if (filterToDate != null) {
            filter = filter.and(tx -> tx.getDate().compareTo(filterToDate) <= 0);
        }
        if (!filterCategories.isEmpty()) {
            filter = filter.and(tx -> filterCategories.contains(tx.getCategoryId()));
        }
        if (!filterPayees.isEmpty()) {
            filter = filter.and(tx -> filterPayees.contains(tx.getPayeeId()));
        }
        if (!filterSecurities.isEmpty()) {
            filter = filter.and(tx -> filterSecurities.contains(tx.getSecurityId()));
        }
        if (filterFlow != FilterFlow.NET) {
            filter = filter.and(tx -> (filterFlow == FilterFlow.INFLOW) ? tx.isInflow() : !tx.isInflow());
        }
        if (filterAmountMin != null) {
            filter = filter.and(tx -> tx.getAmount().abs().compareTo(filterAmountMin) >= 0);
        }
        if (filterAmountMax != null) {
            filter = filter.and(tx -> tx.getAmount().abs().compareTo(filterAmountMax) <= 0);
        }

        return filter;
    }

    /**
     * Parses a date specification string into a LocalDate.
     *
     * @param dateSpec The date specification string.
     * @param firstDay True to return the first day of the period, false for the last day.
     * @return The parsed LocalDate.
     */
    @Nullable
    private LocalDate parseDateSpec(String dateSpec, boolean firstDay) {
        try {
            Matcher match = RE_YYYYMMDD.matcher(dateSpec);
            if (match.matches()) {
                return LocalDate.of(
                        Integer.parseInt(match.group(1)),
                        Integer.parseInt(match.group(2)),
                        Integer.parseInt(match.group(3)));
            }

            match = RE_YYYYMM.matcher(dateSpec);
            if (match.matches()) {
                YearMonth month = YearMonth.of(Integer.parseInt(match.group(1)), Integer.parseInt(match.group(2)));
                return firstDay ? month.atDay(1) : month.atEndOfMonth();
            }

            if (RE_YY.matcher(dateSpec).matches()) {
                int year = Integer.parseInt(dateSpec);
                return firstDay ? LocalDate.of(year, Month.JANUARY, 1) : LocalDate.of(year, Month.DECEMBER, 31);
            }
        } catch (DateTimeException _) {
            // Fall through and throw exception.
        }

        throw new UserFacingException("Error: Invalid date specification: '" + dateSpec + "'");
    }
}
