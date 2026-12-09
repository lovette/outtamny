package io.github.lovette.outtamny.commands;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Represents a group of entities, tracking totals for each entity.
 */
public class EntityRollupTotals {
    private final Map<Integer, BigDecimal> totalsByEntity; // hcat/hpay/hsec > sum(amt)

    /**
     * Constructs a EntityRollupTotals instance.
     *
     * @param entityCount The number of entities to track.
     */
    public EntityRollupTotals(int entityCount) {
        this.totalsByEntity = HashMap.newHashMap(entityCount);
    }

    /**
     * Returns an unmodifiable view of the entity totals.
     *
     * @return A map of entity IDs to their corresponding totals.
     */
    public Map<Integer, BigDecimal> getTotalsByEntity() {
        return Collections.unmodifiableMap(totalsByEntity);
    }

    /**
     * Adds the amount from the given transaction to the corresponding entity total.
     *
     * @param entityId The ID of the entity to add the amount to.
     * @param amount The amount to add to the total.
     */
    public void add(int entityId, BigDecimal amount) {
        totalsByEntity.merge(entityId, amount, BigDecimal::add);
    }

    /**
     * Returns the grand total of all entity totals.
     *
     * @return The grand total as a BigDecimal.
     */
    public BigDecimal getGrandTotal() {
        return totalsByEntity.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Merges the entity totals from another EntityRollupTotals instance into this one.
     *
     * @param other The other EntityRollupTotals instance to merge.
     * @return This EntityRollupTotals instance after merging.
     */
    public EntityRollupTotals merge(EntityRollupTotals other) {
        for (Map.Entry<Integer, BigDecimal> entry : other.totalsByEntity.entrySet()) {
            totalsByEntity.merge(entry.getKey(), entry.getValue(), BigDecimal::add);
        }
        return this;
    }
}
