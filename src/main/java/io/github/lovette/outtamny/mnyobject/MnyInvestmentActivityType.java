package io.github.lovette.outtamny.mnyobject;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public enum MnyInvestmentActivityType {
    NULL(-1, "NULL"), // column is declared NOT NULL
    BUY(1, "Buy"),
    SELL(2, "Sell"),
    DIVIDEND(3, "Dividend"),
    INTEREST(4, "Interest"),
    OTHER_INCOME(6, "Other Income"),
    RETURN_OF_CAPITAL(8, "Return of Capital"),
    REINVEST_DIVIDEND(9, "Reinvest Dividend"),
    REINVEST_INTEREST(10, "Reinvest Interest"),
    ADD_SHARES(12, "Add Shares"),
    REMOVE_SHARES(13, "Remove Shares"),
    GRANT(17, "Grant"),
    VEST(18, "Vest"),
    EXPIRE_ESO(20, "Expire (ESOs)"),
    ST_CG_DIST(24, "S-Term CG Dist"),
    LT_CG_DIST(26, "L-Term CG Dist"),
    REINVEST_ST_CG_DIST(27, "Reinvest S-Term CG Dist"),
    REINVEST_LT_CG_DIST(29, "Reinvest L-Term CG Dist"),
    TRANSFER_IN(32, "Transfer In"), // See also MnyTrnGrfttFlags.INVESTMENT_XFER
    TRANSFER_OUT(33, "Transfer Out"), // See also MnyTrnGrfttFlags.INVESTMENT_XFER
    UNIDENTIFIED(99, "Other activity"),
    // Internal use for price update transactions
    PRICE_UPDATE(998, "Price update"),
    PRICE_UPDATE_SPLIT(999, "Price update (split)");

    private final int act; // TRN.act
    private final String name;

    private static final Map<Integer, MnyInvestmentActivityType> INT_TO_TYPE = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(MnyInvestmentActivityType::getInt, Function.identity()));

    MnyInvestmentActivityType(int accountType, String name) {
        this.act = accountType;
        this.name = name;
    }

    /**
     * Returns the MnyInvestmentActivityType corresponding to the given integer activity type.
     * If the type is not recognized, it defaults to UNIDENTIFIED.
     *
     * @param level the integer activity type value
     * @return the corresponding MnyInvestmentActivityType enum value
     */
    public static MnyInvestmentActivityType of(int level) {
        return INT_TO_TYPE.getOrDefault(level, UNIDENTIFIED);
    }

    /**
     * Returns the integer activity type associated with this MnyInvestmentActivityType.
     *
     * @return the integer activity type
     */
    public int getInt() {
        return act;
    }

    /**
     * Returns the name of this MnyInvestmentActivityType.
     *
     * @return the name of the activity type
     */
    public String getName() {
        return name;
    }

    /**
     * Checks if this transaction affects the cash balance.
     *
     * Includes buys, sells and dividends.
     *
     * @return True if the transaction affects the cash balance, false otherwise.
     * @see affectsHoldings
     */
    public boolean affectsCash() {
        return switch (this) {
            case PRICE_UPDATE,
                    PRICE_UPDATE_SPLIT,
                    ADD_SHARES,
                    REMOVE_SHARES,
                    TRANSFER_IN,
                    TRANSFER_OUT,
                    REINVEST_DIVIDEND,
                    REINVEST_INTEREST,
                    REINVEST_ST_CG_DIST,
                    REINVEST_LT_CG_DIST,
                    GRANT,
                    VEST,
                    EXPIRE_ESO -> false;
            default -> true;
        };
    }

    /**
     * Checks if this transaction affects the holdings.
     *
     * Includes buys, sells and share transfers.
     *
     * @return True if the transaction affects the holdings, false otherwise.
     * @see affectsCash
     */
    public boolean affectsHoldings() {
        return switch (this) {
            case PRICE_UPDATE,
                    BUY,
                    SELL,
                    ADD_SHARES,
                    REMOVE_SHARES,
                    TRANSFER_IN,
                    TRANSFER_OUT,
                    REINVEST_DIVIDEND,
                    REINVEST_INTEREST,
                    REINVEST_ST_CG_DIST,
                    REINVEST_LT_CG_DIST,
                    GRANT,
                    VEST,
                    EXPIRE_ESO -> true;
            default -> false;
        };
    }

    /**
     * Checks if this transaction is a reinvestment.
     *
     * Includes reinvested dividends, interest, and capital gains distributions.
     *
     * @return True if the transaction is a reinvestment, false otherwise.
     */
    public boolean isReinvestment() {
        return switch (this) {
            case REINVEST_DIVIDEND, REINVEST_INTEREST, REINVEST_ST_CG_DIST, REINVEST_LT_CG_DIST -> true;
            default -> false;
        };
    }

    /**
     * Returns whether this transaction is an ephemeral price update.
     *
     * @return True if this transaction is an ephemeral price update, false otherwise.
     */
    public boolean isPriceUpdate() {
        return (this == PRICE_UPDATE || this == PRICE_UPDATE_SPLIT);
    }
}
