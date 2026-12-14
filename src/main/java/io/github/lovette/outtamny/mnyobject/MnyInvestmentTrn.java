package io.github.lovette.outtamny.mnyobject;

import static org.apache.commons.lang3.Validate.validState;

import io.github.spannm.jackcess.Row;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import org.jspecify.annotations.Nullable;

/**
 * Represents a transaction involving a security in the Money database.
 */
public class MnyInvestmentTrn extends MnyTrn {

    // ------------------------------------------------------------------------
    // Static properties

    // Fields from the Money database schema 'TRN_INV'.
    private static final String FIELD_SEC_PRICE = "dPrice"; // Shared with "SP"
    private static final String FIELD_SEC_QTY = "qty";
    private static final String FIELD_COMMISSION = "amtCmn";
    private static final String FIELD_COMMISSION_USER = "amtCmnUser";

    // Fields from the Money database schema 'SEC_SPLIT'.
    private static final String FIELD_SEC_SPLIT_SHRPRE = "cshrPre";
    private static final String FIELD_SEC_SPLIT_SHRPOST = "cshrPost";

    // Extra fields are managed in MnyTrn.EXTRA_FIELDS.

    // In DecimalFormat, 0 forces a digit (padding with trailing zeros),
    // whereas # represents an optional digit that is omitted if it is a trailing zero.
    private static DecimalFormat QTY_FORMAT =
            new DecimalFormat("#,##0.####", DecimalFormatSymbols.getInstance(Locale.US));
    private static DecimalFormat PRICE_FORMAT =
            new DecimalFormat("#,##0.####", DecimalFormatSymbols.getInstance(Locale.US));

    // ------------------------------------------------------------------------
    // Methods

    public MnyInvestmentTrn(Row row) {
        super(row);
    }

    public MnyInvestmentTrn(MnyObject obj) {
        super(obj);
    }

    protected MnyInvestmentTrn(Map<String, Object> map) {
        super(map);
    }

    @Override
    protected void postLoad(IMnyFile mnyFile) {
        super.postLoad(mnyFile);

        BigDecimal qty = getDecimal(FIELD_SEC_QTY);
        BigDecimal price = getDecimal(FIELD_SEC_PRICE);

        // These are initialized while transaction are being loaded:
        // FIELD_SEC_NAME
        // FIELD_SEC_SYMBOL
        // FIELD_SEC_ACT_SZ

        // We duplicate FIELD_AMOUNT so investment account ledger
        // output fields can be labeled "total" instead of "amount".
        put(FIELD_SEC_AMOUNT, get(FIELD_AMOUNT));
        put(FIELD_SEC_AMOUNT_SZ, get(FIELD_AMOUNT_SZ));

        if (qty != null) {
            put(FIELD_SEC_QTY_SZ, formatQty(qty));
        }
        if (price != null) {
            put(FIELD_SEC_PRICE_SZ, formatPrice(price));
        }
    }

    @Override
    protected void validateState(IMnyFile mnyFile) {
        // Sanity check our understanding of the schema
        super.validateState(mnyFile);

        validState(getSecurityId() != null, "TRN(%d).hsec is null", getId());

        Integer act = getInt(FIELD_SEC_ACT);
        validState(act != null, "TRN(%d).act is null", getId());

        MnyInvestmentActivityType iact = getActivityType();
        boolean xfer =
                (iact == MnyInvestmentActivityType.TRANSFER_IN || iact == MnyInvestmentActivityType.TRANSFER_OUT);

        validState(iact != MnyInvestmentActivityType.NULL, "TRN(%d).act is null", getId());
        if (isSecurityXfer()) {
            validState(isZero(), "TRN(%d) security transfer should have zero amount", getId());
            validState(xfer, "TRN(%d) security transfer should have a security transfer activity", getId());
        }
        if (xfer) {
            validState(isSecurityXfer(), "TRN(%d) transfer in/out should be flagged as a security transfer", getId());
        }
    }

    @Override
    public String toString() {
        return new ToStringBuilder(this, ToStringStyle.SHORT_PREFIX_STYLE)
                .appendSuper(super.toString())
                .append(FIELD_HSEC, get(FIELD_HSEC))
                .append(FIELD_SEC_NAME, get(FIELD_SEC_NAME))
                .append(FIELD_SEC_ACT_SZ, get(FIELD_SEC_ACT_SZ))
                .append(FIELD_SEC_PRICE, get(FIELD_SEC_PRICE))
                .append(FIELD_SEC_QTY, get(FIELD_SEC_QTY))
                .append(FIELD_COMMISSION, get(FIELD_COMMISSION))
                .toString();
    }

    /**
     * Returns the price of the investment transaction.
     *
     * @return The price as a BigDecimal or null if the price is not set.
     */
    @Nullable
    public BigDecimal getPrice() {
        return getDecimal(FIELD_SEC_PRICE);
    }

    /**
     * Returns the quantity of the investment transaction.
     *
     * @return The quantity as a BigDecimal or null if the quantity is not set.
     */
    @Nullable
    public BigDecimal getQty() {
        return getDecimal(FIELD_SEC_QTY);
    }

    /**
     * Returns the commission of the investment transaction.
     *
     * @return The commission as a BigDecimal. Returns BigDecimal.ZERO if the commission is not set.
     */
    public BigDecimal getCommissionOrZero() {
        return getDecimalOrZero(FIELD_COMMISSION).add(getDecimalOrZero(FIELD_COMMISSION_USER));
    }

    /**
     * Returns the name of the investment associated with this transaction.
     *
     * @return The investment name as a string.
     */
    public String getSecurityName() {
        String name = getString(FIELD_SEC_NAME);
        Objects.requireNonNull(name);
        return name;
    }

    /**
     * Returns the symbol of the investment associated with this transaction.
     *
     * @return The investment symbol as a string.
     */
    public String getSecuritySymbol() {
        String symbol = getString(FIELD_SEC_SYMBOL);
        Objects.requireNonNull(symbol);
        return symbol;
    }

    /**
     * Returns the investment activity for this transaction.
     *
     * @return The investment activity as an MnyInvestmentActivityType enum value.
     * @throws IllegalStateException if the investment activity is not set.
     */
    public MnyInvestmentActivityType getActivityType() {
        Integer act = getInt(FIELD_SEC_ACT);
        Objects.requireNonNull(act, String.format("TRN(%d).act is null", getId()));
        return MnyInvestmentActivityType.of(act);
    }

    @Override
    public Integer getSecurityId() {
        Integer hsec = getInt(FIELD_HSEC);
        Objects.requireNonNull(hsec, String.format("TRN(%d).hsec is null", getId()));
        return hsec;
    }

    /**
     * Sets the investment associated with this transaction.
     *
     * @param sec The MnySecurity object to associate with this transaction.
     */
    public void setSecurity(MnySecurity sec) {
        validState(sec.getId() == getSecurityId(), "TRN(%d): Security ID mismatch", getId());

        // These are initialized here instead of postLoad because these properties
        // are referenced while transactions are being loaded, prior to postLoad being invoked.
        put(FIELD_SEC_NAME, sec.getName());
        put(FIELD_SEC_SYMBOL, sec.getSymbol());
        put(FIELD_SEC_ACT_SZ, getActivityType().getName());
    }

    /**
     * Marks the transaction as having been affected by the specified stock split update.
     *
     * @param update The stock split update to apply to this transaction.
     */
    public void markAsBeenSplit(MnySecurityPrice update) {
        validState(affectsCash(), "Investment transaction is noncash and cannot be split");
        validState(!hasBeenSplit(), "Investment transaction already marked as been split");

        // Append "s" to the security price to indicate it has been split.
        String price = getString(FIELD_SEC_PRICE_SZ);
        if (price != null) {
            put(FIELD_BEEN_SPLIT_HSS, update.getId());
            put(FIELD_SEC_PRICE_SZ, price + "s");
        }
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
     * Returns a descriptive string for the investment activity formatted as: "Buy : Investment QTY @ PRICE".
     * Quantity and price will not be included if unavailable.
     *
     * @return A descriptive string for the investment activity.
     */
    public String describeActivity() {
        MnyInvestmentActivityType act = getActivityType();
        BigDecimal price = getDecimal(FIELD_SEC_PRICE);
        BigDecimal qty = getDecimal(FIELD_SEC_QTY);

        String desc = "%s : %s".formatted(act.getName(), getSecurityName());

        if (qty != null && qty.compareTo(BigDecimal.ZERO) != 0) {
            desc = "%s %s".formatted(desc, formatQty(qty));
        }
        if (price != null && price.compareTo(BigDecimal.ZERO) != 0) {
            desc = "%s @ %s".formatted(desc, formatPrice(price));
        }

        return desc;
    }

    /**
     * Formats the transaction price as a string.
     *
     * @return The formatted transaction price as a string.
     * @see setPriceFormat
     */
    public String formatPrice(BigDecimal price) {
        return PRICE_FORMAT.format(price);
    }

    /**
     * Formats the transaction quantity as a string.
     *
     * @return The formatted transaction quantity as a string.
     * @see setQtyFormat
     */
    public String formatQty(BigDecimal qty) {
        return QTY_FORMAT.format(qty);
    }

    @Override
    public boolean isPriceUpdate() {
        return getActivityType().isPriceUpdate();
    }

    /**
     * Returns whether this transaction is marked as a security transfer.
     *
     * @return True if this transaction is a security transfer, false otherwise.
     */
    public boolean isSecurityXfer() {
        return getFlags().isSecurityXfer();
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
        return getActivityType().affectsCash();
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
        return getActivityType().affectsHoldings();
    }

    /**
     * Determines if this transaction is a trade, meaning it exchanges cash for shares or vice versa.
     *
     * Includes buys and sells.
     *
     * @return True if the transaction is a trade, false otherwise.
     */
    public boolean isTrade() {
        return affectsCash() && affectsHoldings();
    }

    /**
     * Determines if this transaction only affects cash without changing share count.
     *
     * Includes dividends and interest.
     *
     * @return True if the transaction is cash-only, false otherwise.
     */
    public boolean isCashOnly() {
        return affectsCash() && !affectsHoldings();
    }

    /**
     * Determines if this transaction only affects share holdings without changing cash balance.
     *
     * Includes add/remove shares, share transfers, and splits.
     *
     * @return True if the transaction is share-only, false otherwise.
     */
    public boolean isShareOnly() {
        return !affectsCash() && affectsHoldings();
    }

    /**
     * Determines if this transaction has an associated amount.
     *
     * @return True if the transaction has an amount, false otherwise.
     */
    public boolean hasAmount() {
        if (getActivityType() == MnyInvestmentActivityType.ADD_SHARES) {
            // Price is optional for Add Shares
            return getDecimal(FIELD_SEC_PRICE) != null;
        }

        return !isShareOnly();
    }

    /**
     * Marks this transaction as a price update for a security.
     *
     * This is used to indicate that the transaction represents a security price update
     * shown in an investment account ledger.
     */
    public void setPriceUpdate(MnySecurityPrice sp) {
        validState(isEphemeral(), "Price update transaction must be ephemeral");
        validState(isPriceUpdate(), "Transaction must be a price update");

        BigDecimal price = sp.getPrice();
        String szPrice;

        if (price != null) {
            szPrice = sp.formatPrice(PRICE_FORMAT, price);
        } else {
            String post = sp.getString(FIELD_SEC_SPLIT_SHRPOST);
            String pre = sp.getString(FIELD_SEC_SPLIT_SHRPRE);
            Objects.requireNonNull(post);
            Objects.requireNonNull(pre);

            szPrice = "%s for %s".formatted(post, pre);

            // This denotes a stock split and has no price so we don't regard as a price update.
            put(FIELD_SEC_ACT, MnyInvestmentActivityType.PRICE_UPDATE_SPLIT.getInt());
            put(FIELD_SEC_ACT_SZ, getActivityType().getName());
        }

        put(FIELD_SEC_PRICE, price);
        put(FIELD_SEC_PRICE_SZ, szPrice);
    }

    /**
     * Sets the basic details for an investment transaction.
     *
     * @param hacct The account ID for the transaction.
     * @param htrn The transaction ID.
     * @param dt The date and time of the transaction.
     * @param sec The security associated with the transaction.
     * @param act The activity type of the transaction.
     * @param memo The memo or description for the transaction.
     */
    public void setTrnBasics(
            int hacct,
            int htrn,
            LocalDateTime dt,
            MnySecurity sec,
            MnyInvestmentActivityType act,
            @Nullable String memo) {

        super.setTrnBasics(hacct, htrn, dt, MnyPayee.UNASSIGNED_PAYEE_ID, null, memo, getAmount());

        put(FIELD_HSEC, sec.getId());
        put(FIELD_SEC_ACT, act.getInt());
    }
}
