package io.github.lovette.outtamny.mnyobject;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Represents the source of an security price in the Money database.
 */
public enum MnySecurityPriceSource {
    UNIDENTIFIED(-1, "Unidentified"),
    STOCK_SPLIT(0, "Stock Split"), // Details in "SEC_SPLIT"
    BUY(1, "Buy"),
    SELL(2, "Sell"),
    UPDATE(5, "Update"),
    ONLINE(6, "Online");

    private final int src; // SP.src
    private final String name;

    private static final Map<Integer, MnySecurityPriceSource> INT_TO_TYPE = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(MnySecurityPriceSource::getInt, Function.identity()));

    MnySecurityPriceSource(int src, String name) {
        this.src = src;
        this.name = name;
    }

    /**
     * Returns the MnySecurityPriceSource corresponding to the given integer value.
     * If the value is not recognized, it defaults to INVALID.
     *
     * @param level the integer value
     * @return the corresponding MnySecurityPriceSource enum value
     */
    public static MnySecurityPriceSource of(int level) {
        return INT_TO_TYPE.getOrDefault(level, UNIDENTIFIED);
    }

    /**
     * Returns the integer value associated with this MnySecurityPriceSource.
     *
     * @return the integer value
     */
    public int getInt() {
        return src;
    }

    /**
     * Returns the text representation associated with this MnySecurityPriceSource.
     *
     * @return the text representation
     */
    public String getName() {
        return name;
    }
}
