package io.github.lovette.outtamny.commands;

import static org.apache.commons.lang3.Validate.validState;

import io.github.lovette.outtamny.mnyobject.IMnyFile;
import io.github.lovette.outtamny.mnyobject.MnyAccount;
import io.github.lovette.outtamny.mnyobject.MnyInvestmentTrn;
import io.github.lovette.outtamny.mnyobject.MnyObject;
import io.github.lovette.outtamny.mnyobject.MnySecurity;
import java.lang.invoke.MethodHandles;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Represents the holdings of securities in an investment account at a moment in time.
 */
public class AccountLedgerHoldings {
    // ------------------------------------------------------------------------
    // Static properties

    private static final Logger logger =
            LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());

    // ------------------------------------------------------------------------
    // Properties

    private final IMnyFile mnyFile;
    private final Map<Integer, BigDecimal> qtyBySecurity;
    private final Map<Integer, BigDecimal> priceBySecurity;
    private boolean debugAddTrn;

    // ------------------------------------------------------------------------
    // Methods

    /**
     * Constructs a new AccountLedgerHoldings instance.
     *
     * @param mnyFile The MnyFile instance.
     * @param securities The collection of account security IDs.
     */
    public AccountLedgerHoldings(IMnyFile mnyFile, Collection<Integer> securities) {
        this.mnyFile = mnyFile;
        qtyBySecurity = HashMap.newHashMap(securities.size());
        priceBySecurity = HashMap.newHashMap(securities.size());
    }

    /**
     * Constructs a new AccountLedgerHoldings instance by copying another instance.
     *
     * @param other The AccountLedgerHoldings instance to copy.
     */
    public AccountLedgerHoldings(AccountLedgerHoldings other) {
        this.mnyFile = other.mnyFile;
        this.qtyBySecurity = new HashMap<>(other.qtyBySecurity);
        this.priceBySecurity = new HashMap<>(other.priceBySecurity);
        this.debugAddTrn = other.debugAddTrn;
    }

    /**
     * Adds a transaction to the account ledger and updates the holdings accordingly.
     *
     * @param trn The investment transaction to add.
     * @return The total value of the holdings after adding the transaction.
     */
    public BigDecimal addTrn(MnyInvestmentTrn trn) {
        Integer hsec = trn.getSecurityId();
        BigDecimal qty = trn.getQty();
        BigDecimal price = trn.getPrice();
        BigDecimal currentQty = qtyBySecurity.getOrDefault(hsec, BigDecimal.ZERO);
        BigDecimal currentPrice = priceBySecurity.get(hsec);

        if (debugAddTrn) {
            logger.info("addTrn: {}", trn);
        }

        switch (trn.getActivityType()) {
            case BUY, REINVEST_DIVIDEND, REINVEST_INTEREST, REINVEST_ST_CG_DIST, REINVEST_LT_CG_DIST:
                Objects.requireNonNull(qty);
                validState(price != null);
                currentQty = MnyObject.decimalAdd(currentQty, qty);
                currentPrice = price;
                break;
            case SELL:
                Objects.requireNonNull(qty);
                validState(price != null);
                currentQty = MnyObject.decimalSub(currentQty, qty);
                currentPrice = price;
                break;
            case ADD_SHARES, TRANSFER_IN:
                Objects.requireNonNull(qty);
                currentQty = MnyObject.decimalAdd(currentQty, qty);
                if (price != null) {
                    // Price is optional
                    currentPrice = price;
                } else if (currentPrice == null) {
                    // First activity for this security, set initial price to zero
                    currentPrice = BigDecimal.ZERO;
                }
                break;
            case REMOVE_SHARES, TRANSFER_OUT, EXPIRE_ESO:
                Objects.requireNonNull(qty);
                validState(price == null || price.compareTo(BigDecimal.ZERO) == 0);
                currentQty = MnyObject.decimalSub(currentQty, qty);
                break;
            case GRANT:
                // Shares aren't "added" until VEST (otherwise they will be double counted.)
                Objects.requireNonNull(qty);
                validState(price != null);
                if (currentQty == null) {
                    currentQty = BigDecimal.ZERO;
                }
                currentPrice = price;
                break;
            case VEST:
                Objects.requireNonNull(qty);
                validState(price == null);
                currentQty = MnyObject.decimalAdd(currentQty, qty);
                break;
            case PRICE_UPDATE:
                validState(qty == null);
                validState(price != null);
                currentPrice = price;
                break;
            default:
                throw new IllegalArgumentException("Unsupported activity type: " + trn);
        }

        Objects.requireNonNull(currentQty);
        Objects.requireNonNull(currentPrice);

        if (currentQty.compareTo(BigDecimal.ZERO) < 0) {
            MnyAccount acct = mnyFile.getObjectById(MnyAccount.class, trn.getAccountId());
            throw new IllegalStateException(String.format(
                    "%s: Quantity %s is negative; %s; %s", trn, currentQty, acct.getName(), getValueStrings()));
        }

        validState(currentPrice.compareTo(BigDecimal.ZERO) >= 0, "%s: Price is negative", trn);

        qtyBySecurity.put(hsec, currentQty);
        priceBySecurity.put(hsec, currentPrice);

        return getValue();
    }

    /**
     * Returns the set of security IDs present in the account ledger.
     *
     * @return The set of security IDs.
     */
    public Set<Integer> getSecurities() {
        return Collections.unmodifiableSet(qtyBySecurity.keySet());
    }

    /**
     * Returns the quantity of the specified security in the account ledger.
     *
     * @param securityId The ID of the security.
     * @return The quantity of the security.
     */
    public BigDecimal getQty(int securityId) {
        BigDecimal qty = qtyBySecurity.get(securityId);
        Objects.requireNonNull(qty);
        return qty;
    }

    /**
     * Returns the price of the specified security in the account ledger.
     *
     * @param securityId The ID of the security.
     * @return The price of the security.
     */
    public BigDecimal getPrice(int securityId) {
        BigDecimal price = priceBySecurity.get(securityId);
        Objects.requireNonNull(price);
        return price;
    }

    /**
     * Returns the total value of all securities in the account ledger.
     *
     * @return The total value of all securities, calculated as the sum of individual security values.
     */
    public BigDecimal getValue() {
        BigDecimal totalValue = BigDecimal.ZERO;
        validState(qtyBySecurity.size() == priceBySecurity.size());
        for (Integer securityId : getSecurities()) {
            totalValue = MnyObject.decimalAdd(totalValue, getValue(securityId));
        }
        return totalValue;
    }

    /**
     * Returns the value of the specified security in the account ledger.
     *
     * @param securityId The ID of the security.
     * @return The value of the security, calculated as quantity multiplied by price.
     */
    public BigDecimal getValue(int securityId) {
        return MnyObject.decimalMul(getQty(securityId), getPrice(securityId));
    }

    /**
     * Returns the log values of all securities in the account ledger.
     *
     * @return A list of formatted strings representing each security's quantity, price, and value.
     */
    public List<String> getValueStrings() {
        Collection<Integer> securities = getSecurities();
        List<String> values = new ArrayList<>(securities.size());

        for (Integer securityId : securities) {
            MnySecurity sec = mnyFile.getObjectById(MnySecurity.class, securityId);
            String valueString = String.format(
                    "%s: %s @ %s = %s", sec.getName(), getQty(securityId), getPrice(securityId), getValue(securityId));
            values.add(valueString);
        }

        return Collections.unmodifiableList(values);
    }

    /**
     * Merges the current account ledger holdings with another set of holdings.
     * The quantities and prices of securities are combined.
     *
     * @param other The other set of account ledger holdings to merge with.
     * @return A new AccountLedgerHoldings instance representing the merged holdings.
     */
    public AccountLedgerHoldings merge(AccountLedgerHoldings other) {
        AccountLedgerHoldings merged = new AccountLedgerHoldings(this);

        for (Integer securityId : other.getSecurities()) {
            BigDecimal otherQty = other.getQty(securityId);
            BigDecimal otherPrice = other.getPrice(securityId);

            merged.qtyBySecurity.merge(securityId, otherQty, MnyObject::decimalAdd);
            merged.priceBySecurity.put(securityId, otherPrice);
        }

        return merged;
    }
}
