package io.github.lovette.outtamny.commands;

import static org.apache.commons.lang3.Validate.validState;

import io.github.lovette.outtamny.UserFacingException;
import io.github.lovette.outtamny.mnyobject.IMnyAccount;
import io.github.lovette.outtamny.mnyobject.MnyObject;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Interface for commands that support pivotable output.
 *
 * @param <T> MnyObject derived class.
 */
public interface PivotableCommand<T extends MnyObject> {
    // ------------------------------------------------------------------------
    // Enums

    enum PivotablePartitionBy {
        NONE, // Single stream either to stdout or a file
        ACCOUNT, // One file for each account
        YEAR, // One file for each year
        MONTH, // One file for each month
    }

    enum PivotablePivotBy {
        NONE,
        ACCOUNT,
        YEAR,
        MONTH,
    }

    // ------------------------------------------------------------------------
    // Static properties

    public static final String PIVOT_FIELD_TOTAL = "pivotTotal";

    // ------------------------------------------------------------------------
    // Partition methods

    /**
     * Outputs the summary of entities for the given accounts based on the specified partitioning and output options.
     *
     * @param outPath The output directory or file path where the summary should be written.
     * @param partitionBy The partitioning strategy to use for the output.
     * @param pivotBy The pivoting strategy to use for the output.
     * @param rows The map of rows keyed by account ID.
     * @param totalsByAccount A map of account IDs to their corresponding entity totals.
     * @throws IOException If an I/O error occurs during output.
     */
    default void partitionAndPivot(
            OutPath outPath,
            PivotablePartitionBy partitionBy,
            PivotablePivotBy pivotBy,
            Map<Integer, T> rows,
            Map<Integer, AccountMonthlyRollup> totalsByAccount)
            throws IOException {

        Objects.requireNonNull(partitionBy);

        switch (partitionBy) {
            case NONE:
                outputPartitionByNone(pivotBy, rows, outPath, totalsByAccount);
                break;
            case ACCOUNT:
                outputPartitionByAccount(pivotBy, rows, outPath, totalsByAccount);
                break;
            case YEAR:
                outputPartitionByYear(pivotBy, rows, outPath, totalsByAccount);
                break;
            case MONTH:
                outputPartitionByMonth(pivotBy, rows, outPath, totalsByAccount);
                break;
        }
    }

    /**
     * Outputs the summarized entities without any partitioning.
     *
     * @param pivotBy The pivoting strategy to use for the output.
     * @param rows The map of rows keyed by account ID.
     * @param outPath The output file or directory path.
     * @param totalsByAccount The map of account totals used to generate the summary.
     * @throws IOException If an I/O error occurs during export.
     */
    default void outputPartitionByNone(
            PivotablePivotBy pivotBy,
            Map<Integer, T> rows,
            OutPath outPath,
            Map<Integer, AccountMonthlyRollup> totalsByAccount)
            throws IOException {

        List<T> objs;
        Map<String, String> pivotFields = LinkedHashMap.newLinkedHashMap(totalsByAccount.size());

        if (pivotBy != PivotablePivotBy.NONE) {
            outPath.setDefaultFileName("{command} by {pivot}");
        }

        switch (pivotBy) {
            case NONE:
                objs = entitiesFromAccountRollup(rows, AccountMonthlyRollup.mergeAll(totalsByAccount));
                break;
            case ACCOUNT:
                objs = pivotByAccount(rows, totalsByAccount, pivotFields);
                break;
            case YEAR:
                Map<Integer, EntityRollupTotals> years =
                        AccountMonthlyRollup.mergeByYear(totalsByAccount); // year -> totals by entity
                objs = pivotByYear(rows, years, pivotFields);
                break;
            case MONTH:
                Map<YearMonth, EntityRollupTotals> months =
                        AccountMonthlyRollup.mergeByMonth(totalsByAccount); // YearMonth -> totals by entity
                objs = pivotByMonth(rows, months, pivotFields);
                break;
            default:
                throw new IllegalStateException("Unexpected pivotBy value: " + pivotBy);
        }

        if (includeGrandTotal() && !pivotFields.isEmpty()) {
            // Last column is the entity total.
            pivotFields.put(PIVOT_FIELD_TOTAL, OutputFields.FIELD_PIVOT_TOTAL);
        }

        outputObjs(outPath, objs, pivotFields);
    }

    /**
     * Output entities summarized by account with one file per account.
     *
     * @param pivotBy The pivoting strategy to use for the output.
     * @param rows The map of rows keyed by account ID.
     * @param outPath The output directory.
     * @param accts The collection of accounts to summarize.
     * @param totalsByAccount The map of account totals used to generate the account summaries.
     * @throws IOException If an I/O error occurs during export.
     */
    default void outputPartitionByAccount(
            PivotablePivotBy pivotBy,
            Map<Integer, T> rows,
            OutPath outPath,
            Map<Integer, AccountMonthlyRollup> totalsByAccount)
            throws IOException {

        if (pivotBy == PivotablePivotBy.NONE) {
            outPath.setDefaultFileName("{command} {accountName}");
        } else {
            outPath.setDefaultFileName("{command} {accountName} by {pivot}");
        }

        validState(outPath.isDirectory(), "Output path must be a directory.");

        for (AccountMonthlyRollup accountRollup : totalsByAccount.values()) {
            List<T> objs;
            IMnyAccount acct = accountRollup.getAccount();
            Objects.requireNonNull(acct);
            Map<String, String> pivotFields = LinkedHashMap.newLinkedHashMap(totalsByAccount.size());

            outPath.setToken("accountId", acct.getId());
            outPath.setToken("accountName", acct.getName());

            switch (pivotBy) {
                case NONE:
                    objs = entitiesFromAccountRollup(rows, accountRollup);
                    break;
                case YEAR:
                    Map<Integer, EntityRollupTotals> years =
                            accountRollup.getEntityTotalsByYear(); // year -> totals by entity
                    objs = pivotByYear(rows, years, pivotFields);
                    break;
                case MONTH:
                    Map<YearMonth, EntityRollupTotals> months =
                            accountRollup.getEntityTotalsByMonth(); // YearMonth -> totals by entity
                    objs = pivotByMonth(rows, months, pivotFields);
                    break;
                case ACCOUNT:
                    throw new UserFacingException("Partitioning and pivot cannot both be 'account'.");
                default:
                    throw new IllegalStateException("Unexpected pivotBy value: " + pivotBy);
            }

            if (objs == null || objs.isEmpty()) {
                continue;
            }

            if (includeGrandTotal() && !pivotFields.isEmpty()) {
                // Last column is the entity total.
                pivotFields.put(PIVOT_FIELD_TOTAL, OutputFields.FIELD_PIVOT_TOTAL);
            }

            outputObjs(outPath, objs, pivotFields);
        }
    }

    /**
     * Output entities summarized by year with one file per year.
     *
     * @param pivotBy The pivoting strategy to use for the output.
     * @param rows The map of rows keyed by account ID.
     * @param outPath The output directory.
     * @param totalsByAccount The map of account totals used to generate the yearly summaries.
     * @throws IOException If an I/O error occurs during export.
     */
    default void outputPartitionByYear(
            PivotablePivotBy pivotBy,
            Map<Integer, T> rows,
            OutPath outPath,
            Map<Integer, AccountMonthlyRollup> totalsByAccount)
            throws IOException {

        validState(outPath.isDirectory(), "Output path must be a directory.");

        if (pivotBy == PivotablePivotBy.NONE) {
            outPath.setDefaultFileName("{command} {year}");
        } else {
            outPath.setDefaultFileName("{command} {partition.year} by {pivot}");
        }

        Map<Integer, EntityRollupTotals> years = AccountMonthlyRollup.mergeByYear(totalsByAccount);

        for (Map.Entry<Integer, EntityRollupTotals> entry : years.entrySet()) {
            Integer year = entry.getKey();
            EntityRollupTotals yearEntities = entry.getValue();
            List<T> objs;
            Map<String, String> pivotFields = LinkedHashMap.newLinkedHashMap(totalsByAccount.size());

            outPath.setToken("year", year);
            outPath.setToken("partition.year", year);

            switch (pivotBy) {
                case NONE:
                    objs = entitiesFromGroupTotals(rows, yearEntities);
                    break;
                case ACCOUNT:
                    objs = pivotByAccount(rows, totalsByAccount, pivotFields, year);
                    break;
                case MONTH:
                    Map<YearMonth, EntityRollupTotals> months =
                            AccountMonthlyRollup.mergeByMonth(totalsByAccount); // YearMonth -> totals by entity
                    // Only pivot months for current year
                    months = months.entrySet().stream()
                            .filter(e -> e.getKey().getYear() == year)
                            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
                    objs = pivotByMonth(rows, months, pivotFields);
                    break;
                case YEAR:
                    throw new UserFacingException("Partitioning and pivot cannot both be 'year'.");
                default:
                    throw new IllegalStateException("Unexpected pivotBy value: " + pivotBy);
            }

            if (includeGrandTotal() && !pivotFields.isEmpty()) {
                // Last column is the entity total.
                pivotFields.put(PIVOT_FIELD_TOTAL, OutputFields.FIELD_PIVOT_TOTAL);
            }

            if (objs == null || objs.isEmpty()) {
                continue;
            }

            outputObjs(outPath, objs, pivotFields);
        }
    }

    /**
     * Output entities summarized by month with one file per month.
     *
     * @param pivotBy The pivoting scheme to use.
     * @param rows The map of rows used for pivoting.
     * @param outPath The output directory.
     * @param totalsByAccount The map of account totals used to generate the yearly summaries.
     * @throws IOException If an I/O error occurs during export.
     */
    default void outputPartitionByMonth(
            PivotablePivotBy pivotBy,
            Map<Integer, T> rows,
            OutPath outPath,
            Map<Integer, AccountMonthlyRollup> totalsByAccount)
            throws IOException {

        validState(outPath.isDirectory(), "Output path must be a directory.");

        if (pivotBy == PivotablePivotBy.NONE) {
            outPath.setDefaultFileName("{command} {year}-{month}");
        } else {
            outPath.setDefaultFileName("{command} {partition.year}-{partition.month} by {pivot}");
        }

        Map<YearMonth, EntityRollupTotals> months = AccountMonthlyRollup.mergeByMonth(totalsByAccount);

        for (Map.Entry<YearMonth, EntityRollupTotals> entry : months.entrySet()) {
            YearMonth yearMonth = entry.getKey();
            EntityRollupTotals monthEntities = entry.getValue();
            List<T> objs;
            Map<String, String> pivotFields = LinkedHashMap.newLinkedHashMap(totalsByAccount.size());

            outPath.setToken(yearMonth);
            outPath.setToken(yearMonth, "partition");

            switch (pivotBy) {
                case NONE:
                    objs = entitiesFromGroupTotals(rows, monthEntities);
                    break;
                case ACCOUNT:
                    objs = pivotByAccount(rows, totalsByAccount, pivotFields, yearMonth);
                    break;
                case YEAR:
                    throw new UserFacingException("Cannot partition by 'month' and pivot by 'year'.");
                case MONTH:
                    throw new UserFacingException("Partitioning and pivot cannot both be 'month'.");
                default:
                    throw new IllegalStateException("Unexpected pivotBy value: " + pivotBy);
            }

            if (includeGrandTotal() && !pivotFields.isEmpty()) {
                // Last column is the entity total.
                pivotFields.put(PIVOT_FIELD_TOTAL, OutputFields.FIELD_PIVOT_TOTAL);
            }

            if (objs == null || objs.isEmpty()) {
                continue;
            }

            outputObjs(outPath, objs, pivotFields);
        }
    }

    /**
     * Creates a collection of entity objects from the given account totals and row mappings.
     *
     * @param rows The map of row IDs to their corresponding row objects.
     * @param accountRollup The summary of account totals.
     * @return A collection of entity objects representing the entities and their totals.
     */
    default List<T> entitiesFromAccountRollup(Map<Integer, T> rows, AccountMonthlyRollup accountRollup) {
        List<T> entities = new ArrayList<>();
        Map<Integer, BigDecimal> entityTotals = accountRollup.getTotalsByEntity();

        for (Map.Entry<Integer, T> entry : rows.entrySet()) {
            Integer entityId = entry.getKey();
            BigDecimal entityTotal = entityTotals.get(entityId);

            if (entityTotal != null) {
                T c = entry.getValue();
                setAmount(c, entityTotal);
                entities.add(c);
            }
        }

        if (includeGrandTotal()) {
            entities.add(createGrandTotalObject(accountRollup.getGrandTotal()));
        }

        return Collections.unmodifiableList(entities);
    }

    /**
     * Creates a collection of entity objects from the given group totals and row mappings.
     *
     * @param rows The map of row IDs to their corresponding row objects.
     * @param groupTotals Totals for a group of entities.
     * @return A collection of entity objects.
     */
    default List<T> entitiesFromGroupTotals(Map<Integer, T> rows, EntityRollupTotals groupTotals) {
        List<T> entities = new ArrayList<>();
        Map<Integer, BigDecimal> entityTotals = groupTotals.getTotalsByEntity();

        for (Map.Entry<Integer, T> entry : rows.entrySet()) {
            Integer entityId = entry.getKey();
            BigDecimal entityTotal = entityTotals.get(entityId);

            if (entityTotal != null) {
                T c = entry.getValue();
                setAmount(c, entityTotal);
                entities.add(c);
            }
        }

        if (includeGrandTotal()) {
            entities.add(createGrandTotalObject(groupTotals.getGrandTotal()));
        }

        return Collections.unmodifiableList(entities);
    }

    /**
     * Prepares output of the given collection of objects for the specified output partition.
     *
     * @param outPath The output path to which the objects should be written.
     * @param objs The collection of objects to output.
     * @param pivotFields The map of pivot fields to use for exporting the objects.
     * @throws IOException If an I/O error occurs while writing to the output path.
     */
    default void outputObjs(OutPath outPath, @Nullable Collection<T> objs, Map<String, String> pivotFields)
            throws IOException {

        if (objs == null) {
            // Not an error, just output nothing.
            objs = Collections.emptyList();
        } else if (objs.size() == 1) {
            T obj = objs.iterator().next();
            if (obj.containsValue(OutputFields.FIELD_PIVOT_TOTAL_ROW_NAME)) {
                objs = Collections.emptyList(); // Skip output if the only pivot row is the grand total row
            }
        }

        outputPartition(outPath, objs, pivotFields);
    }

    // ------------------------------------------------------------------------
    // Pivot methods

    /**
     * Creates a pivot table with entities for rows and accounts for columns.
     *
     * @param rows The map of entity IDs to their corresponding row objects.
     * @param totalsByAccount The map of account IDs to their corresponding totals.
     * @param returnPivotFields The map of pivot output field keys to their corresponding labels (modified in-place.).
     * @param forYear The year for which to summarize the totals, or null for all years.
     * @param forMonth The month for which to summarize the totals, or null for all months.
     * @return A list of MnyObject derived objects or null if the pivot table has no columns.
     */
    @Nullable
    default List<T> pivotByAccount(
            Map<Integer, T> rows,
            Map<Integer, AccountMonthlyRollup> totalsByAccount,
            Map<String, String> returnPivotFields,
            @Nullable Integer forYear,
            @Nullable YearMonth forMonth) {

        validState(returnPivotFields.isEmpty(), "Output fields must be empty before populating them.");

        T lastRow = createGrandTotalObject(BigDecimal.ZERO);

        // hacct -> (hcat/hpay/hsec -> total)
        Map<String, Map<Integer, BigDecimal>> columns = LinkedHashMap.newLinkedHashMap(totalsByAccount.size());

        for (AccountMonthlyRollup acctTotal : totalsByAccount.values()) {
            Map<Integer, BigDecimal> entityTotals;

            if (forYear != null) {
                entityTotals = acctTotal.getTotalsByEntityForYear(forYear);
            } else if (forMonth != null) {
                entityTotals = acctTotal.getTotalsByEntityForMonth(forMonth);
            } else {
                entityTotals = acctTotal.getTotalsByEntity();
            }

            if (entityTotals.isEmpty()) {
                continue;
            }

            IMnyAccount acct = acctTotal.getAccount();
            Objects.requireNonNull(acct);
            String colKey = "_pivot_col_" + acct.getId();
            BigDecimal grandTotal = entityTotals.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            returnPivotFields.put(colKey, acct.getName());
            columns.put(colKey, entityTotals);
            setAmount(lastRow, colKey, grandTotal);
        }

        return createPivot(rows, columns, lastRow);
    }

    /**
     * Creates a pivot table with entities for rows and accounts for columns.
     *
     * @param rows The map of entity IDs to their corresponding row objects.
     * @param totalsByAccount The map of account IDs to their corresponding totals.
     * @param returnPivotFields The map of pivot output field keys to their corresponding labels (modified in-place.).
     * @return A list of MnyObject derived objects or null if the pivot table has no columns.
     */
    @Nullable
    default List<T> pivotByAccount(
            Map<Integer, T> rows,
            Map<Integer, AccountMonthlyRollup> totalsByAccount,
            Map<String, String> returnPivotFields) {
        return pivotByAccount(rows, totalsByAccount, returnPivotFields, null, null);
    }

    /**
     * Creates a pivot table with entities for rows and accounts for columns.
     *
     * @param rows The map of entity IDs to their corresponding row objects.
     * @param totalsByAccount The map of account IDs to their corresponding totals.
     * @param returnPivotFields The map of pivot output field keys to their corresponding labels (modified in-place.).
     * @param forYear The year for which to summarize the totals, or null for all years.
     * @return A list of MnyObject derived objects or null if the pivot table has no columns.
     */
    @Nullable
    default List<T> pivotByAccount(
            Map<Integer, T> rows,
            Map<Integer, AccountMonthlyRollup> totalsByAccount,
            Map<String, String> returnPivotFields,
            @Nullable Integer forYear) {
        return pivotByAccount(rows, totalsByAccount, returnPivotFields, forYear, null);
    }

    /**
     * Creates a pivot table with entities for rows and accounts for columns.
     *
     * @param rows The map of entity IDs to their corresponding row objects.
     * @param totalsByAccount The map of account IDs to their corresponding totals.
     * @param returnPivotFields The map of pivot output field keys to their corresponding labels (modified in-place.).
     * @param forMonth The month for which to summarize the totals, or null for all months.
     * @return A list of MnyObject derived objects or null if the pivot table has no columns.
     */
    @Nullable
    default List<T> pivotByAccount(
            Map<Integer, T> rows,
            Map<Integer, AccountMonthlyRollup> totalsByAccount,
            Map<String, String> returnPivotFields,
            @Nullable YearMonth forMonth) {
        return pivotByAccount(rows, totalsByAccount, returnPivotFields, null, forMonth);
    }

    /**
     * Creates a pivot table with entities for rows and years for columns.
     *
     * @param rows The map of entity IDs to their corresponding row objects.
     * @param years The map of years to their corresponding entity group totals.
     * @param returnPivotFields The map of pivot output field keys to their corresponding labels (modified in-place.).
     * @return A list of MnyObject derived objects or null if the pivot table has no columns.
     */
    @Nullable
    default List<T> pivotByYear(
            Map<Integer, T> rows, Map<Integer, EntityRollupTotals> years, Map<String, String> returnPivotFields) {

        validState(returnPivotFields.isEmpty(), "Output fields must be empty before populating them.");

        T lastRow = createGrandTotalObject(BigDecimal.ZERO);

        // year -> (hcat/hpay/hsec -> total)
        Map<String, Map<Integer, BigDecimal>> columns = LinkedHashMap.newLinkedHashMap(years.size());

        for (Map.Entry<Integer, EntityRollupTotals> entry : years.entrySet()) {
            Integer year = entry.getKey();
            EntityRollupTotals yearentities = entry.getValue();
            String colKey = "_pivot_col_" + year;
            Map<Integer, BigDecimal> entityTotals = yearentities.getTotalsByEntity();
            returnPivotFields.put(colKey, year.toString());
            columns.put(colKey, entityTotals);
            setAmount(lastRow, colKey, yearentities.getGrandTotal());
        }

        return createPivot(rows, columns, lastRow);
    }

    /**
     * Creates a pivot table with entities for rows and months for columns.
     *
     * @param rows The map of entity IDs to their corresponding row objects.
     * @param months The map of YearMonth to their corresponding entity group totals.
     * @param returnPivotFields The map of pivot output field keys to their corresponding labels (modified in-place.).
     * @return A list of MnyObject derived objects or null if the pivot table has no columns.
     */
    @Nullable
    default List<T> pivotByMonth(
            Map<Integer, T> rows, Map<YearMonth, EntityRollupTotals> months, Map<String, String> returnPivotFields) {

        validState(returnPivotFields.isEmpty(), "Output fields must be empty before populating them.");

        T lastRow = createGrandTotalObject(BigDecimal.ZERO);

        // yyyy-mm -> (hcat/hpay/hsec -> total)
        Map<String, Map<Integer, BigDecimal>> columns = LinkedHashMap.newLinkedHashMap(months.size());

        for (Map.Entry<YearMonth, EntityRollupTotals> entry : months.entrySet()) {
            YearMonth month = entry.getKey();
            EntityRollupTotals yearentities = entry.getValue();
            String colKey = "_pivot_col_" + month;
            Map<Integer, BigDecimal> entityTotals = yearentities.getTotalsByEntity();
            returnPivotFields.put(colKey, month.toString());
            columns.put(colKey, entityTotals);
            setAmount(lastRow, colKey, yearentities.getGrandTotal());
        }

        return createPivot(rows, columns, lastRow);
    }

    /**
     * Creates a pivot table for the given columns.
     *
     * @param rows The map of entity IDs to their corresponding row objects.
     * @param columns The map of column keys to their corresponding entity totals.
     * @param lastRow The last row representing the grand total (modified in-place.).
     * @return A list of MnyObject derived objects or null if the pivot table has no columns.
     */
    @Nullable
    default List<T> createPivot(Map<Integer, T> rows, Map<String, Map<Integer, BigDecimal>> columns, T lastRow) {
        if (columns.isEmpty()) {
            return null;
        }

        List<T> objs = new ArrayList<>();
        BigDecimal pivotGrandTotal = BigDecimal.ZERO;

        // Rows are entities.
        for (Map.Entry<Integer, T> row : rows.entrySet()) {
            Integer entityId = row.getKey();
            T c = row.getValue();
            BigDecimal rowGrandTotal = null;

            // Columns are accounts, years or months.
            for (Map.Entry<String, Map<Integer, BigDecimal>> column : columns.entrySet()) {
                String colKey = column.getKey();
                Map<Integer, BigDecimal> entityTotals = column.getValue(); // hcat/hpay/hsec > total
                BigDecimal entityTotal = entityTotals.get(entityId);

                if (entityTotal != null) {
                    setAmount(c, colKey, entityTotal);
                    if (rowGrandTotal == null) {
                        rowGrandTotal = BigDecimal.ZERO;
                    }
                    rowGrandTotal = MnyObject.decimalAdd(rowGrandTotal, entityTotal);
                }
            }

            if (rowGrandTotal != null) {
                pivotGrandTotal = MnyObject.decimalAdd(pivotGrandTotal, rowGrandTotal);
                setAmount(c, PIVOT_FIELD_TOTAL, rowGrandTotal);
                objs.add(c);
            }
        }

        setAmount(lastRow, PIVOT_FIELD_TOTAL, pivotGrandTotal);

        if (includeGrandTotal()) {
            objs.add(lastRow);
        }

        return Collections.unmodifiableList(objs);
    }

    // ------------------------------------------------------------------------
    // Abstract methods

    /**
     * Outputs the given collection of objects for the specified output partition using the provided output fields.
     *
     * @param outPath The output path to which the objects should be written.
     * @param objs The collection of objects to output.
     * @param pivotFields The map of pivot fields to use for exporting the objects.
     * @throws IOException If an I/O error occurs while writing to the output path.
     */
    abstract void outputPartition(OutPath outPath, Collection<T> objs, Map<String, String> pivotFields)
            throws IOException;

    /**
     * Determines whether the grand total should be included in the pivot table output.
     *
     * @return true if the grand total should be included, false otherwise.
     */
    abstract boolean includeGrandTotal();

    /**
     * Creates a grand total entity with the specified amount.
     *
     * @param amt The amount for the grand total entity.
     * @return An entity object representing the grand total entity.
     */
    abstract T createGrandTotalObject(BigDecimal amt);

    /**
     * Sets the amount for the specified entity.
     *
     * @param c The entity for which the amount is to be set.
     * @param amt The amount to set for the entity.
     */
    abstract void setAmount(T obj, BigDecimal amt);

    /**
     * Sets the amount for the specified field of the entity.
     *
     * @param obj The entity for which the amount is to be set.
     * @param field The field of the entity to set the amount for.
     * @param amt The amount to set for the specified field.
     */
    abstract void setAmount(T obj, String field, BigDecimal amt);
}
