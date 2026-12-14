package io.github.lovette.outtamny.commands;

import io.github.lovette.outtamny.mnyobject.IMnyAccount;
import io.github.lovette.outtamny.mnyobject.MnyObject;
import io.github.lovette.outtamny.mnyobject.MnyTrn;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * Represents a summary of entity totals for an account, organized by year and month.
 */
public class AccountMonthlyRollup {
    @Nullable
    private final IMnyAccount acct;

    private final int entityCount;
    private final Map<YearMonth, EntityRollupTotals> rollupByYearMonth;

    /**
     * Constructs an AccountRollup instance.
     *
     * @param acct The account associated with this summary.
     * @param entityCount The number of entities for this account, used to size the entity group totals Map.
     */
    public AccountMonthlyRollup(@Nullable IMnyAccount acct, Integer entityCount) {
        this.acct = acct;
        this.entityCount = entityCount;
        this.rollupByYearMonth = new TreeMap<>(); // TreeMap keeps entries sorted by YearMonth.
    }

    /**
     * Returns the account associated with this summary, or null if no account is set.
     *
     * @return The account, or null if no account is set.
     */
    @Nullable
    public IMnyAccount getAccount() {
        return acct;
    }

    /**
     * Adds a transaction to the account totals, updating the entity totals for the corresponding year and month.
     *
     * @param trn The transaction to add.
     * @param entityId The ID of the entity to which the transaction belongs.
     */
    public void add(MnyTrn trn, int entityId) {
        YearMonth ym = YearMonth.from(trn.getDate());
        rollupByYearMonth
                .computeIfAbsent(ym, k -> new EntityRollupTotals(entityCount))
                .add(entityId, trn.getAmount());
    }

    /**
     * Adds the balance of the given account to the entity totals for the current year and month.
     *
     * @param acct The account whose balance is to be added.
     */
    public void add(IMnyAccount acct) {
        YearMonth ym = YearMonth.now(Clock.systemUTC());
        rollupByYearMonth
                .computeIfAbsent(ym, k -> new EntityRollupTotals(entityCount))
                .add(acct.getId(), acct.getBalance());
    }

    /**
     * Merges the entity totals from another AccountRollup instance into this one.
     *
     * @param s The other AccountRollup instance to merge.
     * @return This AccountRollup instance after merging.
     */
    public AccountMonthlyRollup merge(AccountMonthlyRollup s) {
        for (Map.Entry<YearMonth, EntityRollupTotals> entry : s.rollupByYearMonth.entrySet()) {
            rollupByYearMonth
                    .computeIfAbsent(entry.getKey(), k -> new EntityRollupTotals(rollupByYearMonth.size()))
                    .merge(entry.getValue());
        }
        return this;
    }

    /**
     * Returns the grand total amount across all entities and months for this account.
     *
     * @return The grand total as a BigDecimal.
     */
    public BigDecimal getGrandTotal() {
        BigDecimal total = BigDecimal.ZERO;
        for (EntityRollupTotals s : rollupByYearMonth.values()) {
            total = MnyObject.decimalAdd(total, s.getGrandTotal());
        }
        return total;
    }

    /**
     * Returns the total amounts for each entity across all months for this account.
     *
     * @return A map of entity IDs to their corresponding total amounts.
     */
    public Map<Integer, BigDecimal> getTotalsByEntity() {
        EntityRollupTotals accountRollup = new EntityRollupTotals(rollupByYearMonth.size());
        for (EntityRollupTotals s : rollupByYearMonth.values()) {
            accountRollup.merge(s);
        }
        return accountRollup.getTotalsByEntity();
    }

    /**
     * Returns the total amounts for each year across all entities for this account.
     *
     * @return A map of years to their corresponding entity group totals.
     */
    public Map<Integer, EntityRollupTotals> getEntityTotalsByYear() {
        Map<Integer, EntityRollupTotals> totalsByYear = LinkedHashMap.newLinkedHashMap(rollupByYearMonth.size());

        for (Map.Entry<YearMonth, EntityRollupTotals> entry : rollupByYearMonth.entrySet()) {
            int year = entry.getKey().getYear();
            totalsByYear
                    .computeIfAbsent(year, k -> new EntityRollupTotals(rollupByYearMonth.size()))
                    .merge(entry.getValue());
        }

        return totalsByYear;
    }

    /**
     * Returns the total amounts for each entity for the specified year for this account.
     *
     * @param year The year for which to calculate entity totals.
     * @return A map of entity IDs to their corresponding total amounts for the specified year.
     */
    public Map<Integer, BigDecimal> getTotalsByEntityForYear(Integer year) {
        EntityRollupTotals totalsForYear = new EntityRollupTotals(rollupByYearMonth.size());
        for (Map.Entry<YearMonth, EntityRollupTotals> entry : rollupByYearMonth.entrySet()) {
            if (entry.getKey().getYear() == year) {
                totalsForYear.merge(entry.getValue());
            }
        }
        return totalsForYear.getTotalsByEntity();
    }

    /**
     * Returns the total amounts for each entity for the specified month for this account.
     *
     * @param month The month for which to calculate entity totals.
     * @return A map of entity IDs to their corresponding total amounts for the specified month.
     */
    public Map<Integer, BigDecimal> getTotalsByEntityForMonth(YearMonth month) {
        EntityRollupTotals totalsForMonth = new EntityRollupTotals(rollupByYearMonth.size());
        for (Map.Entry<YearMonth, EntityRollupTotals> entry : rollupByYearMonth.entrySet()) {
            if (entry.getKey().equals(month)) {
                totalsForMonth.merge(entry.getValue());
            }
        }
        return totalsForMonth.getTotalsByEntity();
    }

    /**
     * Returns the total amounts for each month across all entities for this account.
     *
     * @return A map of months to their corresponding entity group totals.
     */
    public Map<YearMonth, EntityRollupTotals> getEntityTotalsByMonth() {
        Map<YearMonth, EntityRollupTotals> totalsByMonth = LinkedHashMap.newLinkedHashMap(rollupByYearMonth.size());

        for (Map.Entry<YearMonth, EntityRollupTotals> entry : rollupByYearMonth.entrySet()) {
            YearMonth yearMonth = entry.getKey();
            totalsByMonth
                    .computeIfAbsent(yearMonth, k -> new EntityRollupTotals(rollupByYearMonth.size()))
                    .merge(entry.getValue());
        }

        return totalsByMonth;
    }

    /**
     * Returns the total amounts for each year across all entities for this account.
     *
     * @return A map of years to their corresponding total amounts.
     */
    public Map<Integer, BigDecimal> getYearTotals() {
        Map<Integer, BigDecimal> yearTotals = LinkedHashMap.newLinkedHashMap(rollupByYearMonth.size());

        for (Map.Entry<YearMonth, EntityRollupTotals> entry : rollupByYearMonth.entrySet()) {
            int year = entry.getKey().getYear();
            yearTotals.put(
                    year,
                    yearTotals
                            .getOrDefault(year, BigDecimal.ZERO)
                            .add(entry.getValue().getGrandTotal()));
        }

        return yearTotals;
    }

    /**
     * Merges the totals for all accounts into a single AccountRollup instance.
     *
     * @param totalsByAccount The map of account IDs to their corresponding totals.
     * @return An AccountRollup instance representing the merged totals of all accounts.
     */
    public static AccountMonthlyRollup mergeAll(Map<Integer, AccountMonthlyRollup> totalsByAccount) {
        AccountMonthlyRollup merged = new AccountMonthlyRollup(null, 1);
        for (AccountMonthlyRollup s : totalsByAccount.values()) {
            merged.merge(s);
        }
        return merged;
    }

    /**
     * Merges the entity totals by year for a collection of accounts.
     *
     * @param totalsByAccount The map of account IDs to their corresponding totals.
     * @return A map of years to their corresponding entity group totals.
     */
    public static Map<Integer, EntityRollupTotals> mergeByYear(Map<Integer, AccountMonthlyRollup> totalsByAccount) {
        AccountMonthlyRollup merged = new AccountMonthlyRollup(null, 1);
        for (AccountMonthlyRollup s : totalsByAccount.values()) {
            merged.merge(s);
        }
        return merged.getEntityTotalsByYear();
    }

    /**
     * Merges the entity totals by year-month for a collection of accounts.
     *
     * @param totalsByAccount The map of account IDs to their corresponding totals.
     * @return A map of year-months to their corresponding entity group totals.
     */
    public static Map<YearMonth, EntityRollupTotals> mergeByMonth(Map<Integer, AccountMonthlyRollup> totalsByAccount) {
        AccountMonthlyRollup merged = new AccountMonthlyRollup(null, 1);
        for (AccountMonthlyRollup s : totalsByAccount.values()) {
            merged.merge(s);
        }
        return merged.getEntityTotalsByMonth();
    }
}
