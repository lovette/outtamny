package io.github.lovette.outtamny.mnyobject;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Represents the "paystub" split of a transaction noted in the "TRN.ps" field.
 *
 * The interpretation of each type for child splits depends on the type of the parent split.
 * PAYSTUB identifies the parent split and the other values are children.
 * The "ps" table also has loan payment entries, which is represented as the MnyTrn.PS_TYPE_LOAN_PAYMENT
 * constant. It has a sub-type "2" but I can't discern what this means yet.
 */
public enum MnyPaystubItemType {
    UNIDENTIFIED(-1, "Unidentified"),
    WAGES(0, "Wages"), // split child
    PAYSTUB(1, "Paycheck"), // split parent
    POSTTAX(2, "Deductions After Taxes"), // split child
    PRETAX(3, "Deductions Before Taxes"), // split child
    TAXES(4, "Taxes"); // split child

    private final int ps; // TRN.ps
    private final String name;

    private static final Map<Integer, MnyPaystubItemType> INT_TO_TYPE = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(MnyPaystubItemType::getInt, Function.identity()));

    MnyPaystubItemType(int ps, String name) {
        this.ps = ps;
        this.name = name;
    }

    /**
     * Returns the MnyPaystubItemType corresponding to the given integer value.
     * If the value is not recognized, it defaults to INVALID.
     *
     * @param level the integer value
     * @return the corresponding MnyPaystubItemType enum value
     */
    public static MnyPaystubItemType of(int level) {
        return INT_TO_TYPE.getOrDefault(level, UNIDENTIFIED);
    }

    /**
     * Returns the integer value associated with this MnyPaystubItemType.
     *
     * @return the integer value
     */
    public int getInt() {
        return ps;
    }

    /**
     * Returns the text representation associated with this MnyPaystubItemType.
     *
     * @return the text representation
     */
    public String getName() {
        return name;
    }
}
