package io.github.lovette.outtamny.mnyobject;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Represents the cleared status of a transaction.
 *
 * Cleared status is related to "grfEntryMethods" which when "2"
 * shows up as "E" in the "C" transaction column.
 */
public enum MnyTrnClearedStatus {
    UNRECONCILED(0, ""),
    CLEARED(1, "C"),
    RECONCILED(2, "R");

    private final int cs; // TRN.cs
    private final String text;

    private static final Map<Integer, MnyTrnClearedStatus> INT_TO_TYPE = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(MnyTrnClearedStatus::getInt, Function.identity()));

    MnyTrnClearedStatus(int cs, String code) {
        this.cs = cs;
        this.text = code;
    }

    /**
     * Returns the MnyTrnClearedStatus corresponding to the given integer value.
     * If the value is not recognized, it defaults to NONE.
     *
     * @param level the integer value
     * @return the corresponding MnyTrnClearedStatus enum value
     */
    public static MnyTrnClearedStatus of(int level) {
        return INT_TO_TYPE.getOrDefault(level, UNRECONCILED);
    }

    /**
     * Returns the integer value associated with this MnyTrnClearedStatus.
     *
     * @return the integer value
     */
    public int getInt() {
        return cs;
    }

    /**
     * Returns the text representation associated with this MnyTrnClearedStatus.
     *
     * @return the text representation
     */
    public String getText() {
        return text;
    }
}
