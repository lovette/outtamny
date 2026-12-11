package io.github.lovette.outtamny.mnyobject;

import static org.apache.commons.lang3.Validate.validState;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.github.spannm.jackcess.Column;
import io.github.spannm.jackcess.Database;
import io.github.spannm.jackcess.Row;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import org.jspecify.annotations.Nullable;

/**
 * Represents a Money Transaction.
 */
public class MnyTrn extends MnyObject implements Comparable<MnyTrn> {

    // ------------------------------------------------------------------------
    // Static properties

    public static final String TABLE_NAME = "TRN";
    public static final String TABLE_NAME_INV = "TRN_INV";

    // Values for the "ps" field.
    public static final Integer PS_TYPE_PAYSTUB = MnyPaystubItemType.PAYSTUB.getInt();
    public static final Integer PS_TYPE_LOAN_PAYMENT = 5;

    // Fields from the Money database schema.
    public static final String FIELD_AMOUNT = "amt";
    public static final String FIELD_CATEGORY = "hcat";
    public static final String FIELD_CFRQINST = "cFrqInst";
    public static final String FIELD_CLEARED = "cs";
    public static final String FIELD_DATETIME = "dt";
    public static final String FIELD_GRFSTEM = "grfstem";
    public static final String FIELD_GRFTT = "grftt";
    public static final String FIELD_HACCT = "hacct";
    public static final String FIELD_HACCT_LINK = "hacctLink";
    public static final String FIELD_HSEC = "hsec";
    public static final String FIELD_HTRN = "htrn";
    public static final String FIELD_SEC_ACT = "act";
    public static final String FIELD_MEMO = "mMemo";
    public static final String FIELD_PAYEE = "lHpay";
    public static final String FIELD_PS = "ps"; // payment schedule / paystub
    public static final String FIELD_SZID = "szId";

    // Extra fields added to hold additional details.
    public static final String FIELD_AMOUNT_SZ = "szAmt";
    public static final String FIELD_AMOUNT_SZ_HIDE = "_" + FIELD_AMOUNT_SZ;
    public static final String FIELD_BALANCE_AFTER = "balAfter";
    public static final String FIELD_BALANCE_AFTER_SZ = "szBalAfter";
    public static final String FIELD_BALANCE_AFTER_SZ_HIDE = "_" + FIELD_BALANCE_AFTER_SZ;
    public static final String FIELD_BALANCE_PRIOR = "balPrior";
    public static final String FIELD_BALANCE_PRIOR_SZ = "szBalPrior";
    public static final String FIELD_BEEN_SPLIT_HSS = "beenhss";
    public static final String FIELD_CATEGORYFULL_SZ = "szCategory";
    public static final String FIELD_CHECK_NUM = "num";
    public static final String FIELD_DATE = "date";
    public static final String FIELD_DATE_SZ = "szDate";
    public static final String FIELD_DATE_SZ_HIDE = "_" + FIELD_DATE_SZ;
    public static final String FIELD_EPHEMERAL = "_eph";
    public static final String FIELD_GRFSTEM_SZ = "szGrfstem";
    public static final String FIELD_GRFTT_SZ = "szGrftt";
    public static final String FIELD_HACCT_AT = "hacctAt";
    public static final String FIELD_HACCT_INT = "_" + FIELD_HACCT;
    public static final String FIELD_HACCT_LINK_SZ = "szHacctLink";
    public static final String FIELD_HACCT_SZ = "szHacct";
    public static final String FIELD_HBILL = "hbill";
    public static final String FIELD_INDEX = "n";
    public static final String FIELD_INFLOW = "inFlow";
    public static final String FIELD_IS_LOAN_PMT = "isLoanPmt";
    public static final String FIELD_IS_PAYSTUB_ITEM = "isPaychkItm";
    public static final String FIELD_IS_SPLIT_PARENT = "isSplitPrnt";
    public static final String FIELD_MEMO_OG = "_" + FIELD_MEMO;
    public static final String FIELD_PAYEE_SZ = "szHpay";
    public static final String FIELD_PAYEE_SZ_HIDE = "_" + FIELD_PAYEE_SZ;
    public static final String FIELD_SEC_ACT_SZ = "szAct";
    public static final String FIELD_SEC_AMOUNT = "invTotal";
    public static final String FIELD_SEC_AMOUNT_SZ = "szTotal";
    public static final String FIELD_SEC_NAME = "szSecFull"; // MnySecurity
    public static final String FIELD_SEC_PRICE_SZ = "szPrice";
    public static final String FIELD_SEC_QTY_SZ = "szQty";
    public static final String FIELD_SEC_SYMBOL = "szSecSymbol"; // MnySecurity
    public static final String FIELD_SPLIT_CHILDREN = "htrnChilds";
    public static final String FIELD_SPLIT_PARENT = "htrnParent";
    public static final String FIELD_XFER_HACCT = "xferHacct";
    public static final String FIELD_XFER_HACCT_AT = "xferHacctAt";
    public static final String FIELD_XFER_HACCT_SZ = "szXferHacct";
    public static final String FIELD_XFER_TRN_FROM = "xferHtrnFrom";
    public static final String FIELD_XFER_TRN_TO = "xferHtrnTo";

    // Fields from the Money database schema.
    // Initialized by 'initSchemaFields'
    private static List<String> SCHEMA_FIELDS = Collections.emptyList();

    // Extra fields added to hold additional details.
    private static List<String> EXTRA_FIELDS = List.of(
            FIELD_AMOUNT_SZ_HIDE,
            FIELD_AMOUNT_SZ,
            FIELD_BALANCE_AFTER_SZ_HIDE,
            FIELD_BALANCE_AFTER_SZ,
            FIELD_BALANCE_AFTER,
            FIELD_BALANCE_PRIOR_SZ,
            FIELD_BALANCE_PRIOR,
            FIELD_BEEN_SPLIT_HSS,
            FIELD_CATEGORYFULL_SZ,
            FIELD_CHECK_NUM,
            FIELD_DATE_SZ_HIDE,
            FIELD_DATE_SZ,
            FIELD_DATE,
            FIELD_EPHEMERAL,
            FIELD_GRFSTEM_SZ,
            FIELD_GRFTT_SZ,
            FIELD_HACCT_AT,
            FIELD_HACCT_INT,
            FIELD_HACCT_LINK_SZ,
            FIELD_HACCT_SZ,
            FIELD_HBILL,
            FIELD_INDEX,
            FIELD_INFLOW,
            FIELD_IS_LOAN_PMT,
            FIELD_IS_PAYSTUB_ITEM,
            FIELD_IS_SPLIT_PARENT,
            FIELD_MEMO_OG,
            FIELD_PAYEE_SZ_HIDE,
            FIELD_PAYEE_SZ,
            FIELD_SEC_ACT_SZ,
            FIELD_SEC_AMOUNT_SZ,
            FIELD_SEC_AMOUNT,
            FIELD_SEC_NAME,
            FIELD_SEC_PRICE_SZ,
            FIELD_SEC_QTY_SZ,
            FIELD_SEC_SYMBOL,
            FIELD_SPLIT_CHILDREN,
            FIELD_SPLIT_PARENT,
            FIELD_XFER_HACCT_AT,
            FIELD_XFER_HACCT_SZ,
            FIELD_XFER_HACCT,
            FIELD_XFER_TRN_FROM,
            FIELD_XFER_TRN_TO);

    private static Map<String, @Nullable String> SCHEMA_FIELDS_INIT = Collections.emptyMap();

    private static final Map<String, @Nullable String> EXTRA_FIELDS_INIT = Collections.unmodifiableMap(
            EXTRA_FIELDS.stream().collect(HashMap::new, (map, key) -> map.put(key, null), Map::putAll));

    private static DecimalFormat AMOUNT_FORMAT =
            new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));
    private static DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    // A number followed by any non-whitespace sequence.
    private static final Pattern RE_SZID = Pattern.compile("(\\d++)\s*+(\\S.*)");

    private static final List<Integer> brokenTrnDates = new ArrayList<>();

    private static final int SECURITY_NA = -1;

    // ------------------------------------------------------------------------
    // Properties

    private final List<Integer> splitChildIds = new ArrayList<>();

    // ------------------------------------------------------------------------
    // Methods

    public MnyTrn(Row row) {
        super(row);
    }

    public MnyTrn(MnyObject obj) {
        super(obj);
    }

    protected MnyTrn(Map<String, Object> map) {
        super(map);
    }

    @Override
    public void init() {
        initExtraFields(EXTRA_FIELDS_INIT);
    }

    @Override
    protected void postLoad(IMnyFile mnyFile) {
        MnyTrnGrfttFlags flags = getFlags();
        MnyTrnGrfstemFlags grfstemFlags = getGrfstemFlags();
        Integer htrnXfer = getXferTrnId();
        MnyPayee payee = mnyFile.getObjectById(MnyPayee.class, getPayeeId());
        IMnyAccount acct = mnyFile.getObjectById(IMnyAccount.class, getAccountId());
        Integer hcat = getCategoryId();
        String dateSz = formatDate(getDate());
        BigDecimal amt = getAmount();
        String amtSz = formatAmount(amt);
        String paySz = payee.getName();
        MnyCategory cat = null;

        validState(containsKey(FIELD_HACCT_SZ), "init has not been called");
        validState(get(FIELD_HACCT_SZ) == null, "postLoad has already been called");

        // Check here instead of every time getAmount is called...
        Objects.requireNonNull(get(FIELD_AMOUNT), "'TRN." + FIELD_AMOUNT + "' is null");

        put(FIELD_HACCT_SZ, acct.getName());
        put(FIELD_HACCT_AT, acct.getRealAccountType());

        put(FIELD_DATE_SZ, dateSz);
        put(FIELD_DATE_SZ_HIDE, dateSz);

        put(FIELD_AMOUNT_SZ, amtSz);
        put(FIELD_AMOUNT_SZ_HIDE, amtSz);

        put(FIELD_PAYEE_SZ, paySz);
        put(FIELD_PAYEE_SZ_HIDE, paySz);

        put(FIELD_GRFTT_SZ, flags.labelsToString());
        put(FIELD_GRFSTEM_SZ, grfstemFlags.labelsToString());
        put(FIELD_CHECK_NUM, parseCheckNum());

        // Time will tell if "inflow" always equals "is credit"
        // but for now we'll track them separately.
        setIsInflow(isCredit());

        if (hcat != null) {
            cat = mnyFile.getObjectById(MnyCategory.class, hcat);
            put(FIELD_CATEGORYFULL_SZ, cat.getFullName());
        }

        if (htrnXfer != null) {
            Integer htrn = getId();
            MnyTrn trnXfer = mnyFile.getObjectById(MnyTrn.class, htrnXfer);
            IMnyAccount xferAcct = mnyFile.getObjectById(IMnyAccount.class, trnXfer.getAccountId());
            Integer hacctLink = getInt(FIELD_HACCT_LINK);

            // Validate now before we overwrite FIELD_HACCT_LINK.
            validState(
                    Objects.equals(hacctLink, trnXfer.getRealAccountId()),
                    "TRN(%d): 'hacctLink' account does not match transfer transaction account",
                    htrn);
            validState(
                    amt.compareTo(trnXfer.getAmount().negate()) == 0,
                    "TRN(%d): Transaction amount does not match transfer transaction amount",
                    htrn);

            put(FIELD_XFER_HACCT, xferAcct.getId()); // Replace "null" with "ORPHANED_ACCOUNT_ID"
            put(FIELD_XFER_HACCT_SZ, xferAcct.getName());
            put(FIELD_XFER_HACCT_AT, xferAcct.getRealAccountType());

            if (hacctLink != null) {
                // Can be null but if set matches xferTrn's account
                put(FIELD_HACCT_LINK, xferAcct.getId()); // Replace "null" with "ORPHANED_ACCOUNT_ID"
                put(FIELD_HACCT_LINK_SZ, xferAcct.getName());
            }
        }
    }

    @Override
    protected void validateState(IMnyFile mnyFile) {
        // Sanity check our understanding of the schema

        Integer htrn = getId();
        MnyTrnGrfttFlags flags = getFlags();
        Integer htrnSplitParent = getSplitParentId();
        List<Integer> splitChildren = getSplitChildIds();
        Integer htrnXferFrom = getXferFromTrnId();
        Integer htrnXferTo = getXferToTrnId();
        Integer hsec = getInt(FIELD_HSEC);
        Integer hcat = getCategoryId();
        boolean isSplitParent = flags.isSplitParent();

        if (hcat == null) {
            validState(isSplitParent, "TRN(%d): Transaction has no category and is not a split parent", htrn);
        }

        if (isSplitParent) {
            validState(
                    !splitChildren.isEmpty(),
                    "TRN(%d): Transaction is marked as split parent but has no split children",
                    htrn);
            validState(
                    getSplitAmountUnassigned(mnyFile).compareTo(BigDecimal.ZERO) == 0,
                    "TRN(%d): Transaction amount does not match sum of split children amounts",
                    htrn);
            validState(hcat == null, "TRN(%d): Split parent is assigned a category", htrn);
        }

        if (flags.isSplitChild()) {
            Objects.requireNonNull(
                    htrnSplitParent, "TRN(" + htrn + "): Transaction is marked as split child but has no split parent");

            MnyTrn trnParent = mnyFile.getObjectById(MnyTrn.class, htrnSplitParent);

            if (trnParent.isPaystub()) {
                MnyPaystubItemType split = getPaystubType();
                validState(
                        split != MnyPaystubItemType.UNIDENTIFIED,
                        "TRN(" + getId() + "): has an invalid paystub split: " + split);
            }
        }

        if (flags.isXferTo()) {
            // For some reason the 'transfer to' flag is almost always combined with 'transfer from' flag.
            validState(
                    flags.isXferFrom() || flags.isSecurityActivity(),
                    "TRN(%d): Transaction is marked as 'transfer to' but not marked 'transfer from' or 'investment'",
                    htrn);
            validState(
                    htrnXferFrom != null || htrnXferTo != null,
                    "TRN(%d): Transaction is marked as 'transfer from' but has no source or destination transaction",
                    htrn);
        } else if (flags.isXferFrom()) {
            validState(
                    !flags.isXferTo(),
                    "TRN(%d): Transaction is marked as 'transfer from' but also marked 'transfer to'",
                    htrn);
            validState(
                    htrnXferFrom != null || htrnXferTo != null,
                    "TRN(%d): Transaction is marked as 'transfer from' but has no source or destination transaction",
                    htrn);
        }

        validState(
                !(htrnXferFrom != null && htrnXferTo != null),
                "TRN(%d): Transaction has both a source and destination transaction",
                htrn);

        if (recurringFrequency().compareTo(0.0) != 0) {
            validState(flags.isDetached(), "TRN(%d): Recurring transaction is not detached", htrn);
        }

        if (flags.isSecurityActivity()) {
            validState(
                    hsec != null,
                    "TRN(%d): Transaction is marked as a security transaction but has no investment",
                    htrn);
        } else {
            validState(
                    hsec == null,
                    "TRN(%d): Transaction is not marked as an investment transaction but has an investment",
                    htrn);
        }

        if (flags.isSecurityXfer()) {
            validState(
                    flags.isSecurityActivity(),
                    "TRN(%d): Transaction is marked as a security transfer but not as an investment activity",
                    htrn);
        }

        if (isPaystub()) {
            validState(isSplitParent(), "TRN(%d): Paystub transaction is not a split parent", htrn);
        }

        if (isLoanPaymentParent()) {
            validState(isSplitParent(), "TRN(%d): Loan payment transaction is not a split parent", htrn);
        }
    }

    @Override
    public int getId() {
        Integer htrn = getInt(FIELD_HTRN);
        Objects.requireNonNull(htrn, "'TRN.htrn' is null");
        return htrn;
    }

    // #region Comparable and Object overrides

    @Override
    public int compareTo(MnyTrn other) {
        int ourId = getId();
        int otherId = other.getId();

        if (ourId == otherId) {
            return 0;
        }

        int cmp = getDate().compareTo(other.getDate());
        if (cmp != 0) {
            return cmp;
        }

        Integer ourParentId = getSplitParentId();
        Integer otherParentId = other.getSplitParentId();

        if (isSplitParent() && otherParentId != null && otherParentId == ourId) {
            // This is one of our child splits, so we sort before
            return -1;
        }

        if (ourParentId != null) {
            // We are a split child

            if (otherId == ourParentId) {
                // This is our parent, so we sort after
                return 1;
            }
            if (otherParentId != null && otherParentId.equals(ourParentId)) {
                // This is a split child peer, so we sort based on ID
                return Integer.compare(ourId, otherId);
            }

            // Sort after our parent but before unrelated transactions
            return Integer.compare(ourParentId, otherId);
        }

        return Integer.compare(ourId, otherId);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        MnyTrn other = (MnyTrn) obj;
        return compareTo(other) == 0;
    }

    @Override
    @SuppressFBWarnings("COM_PARENT_DELEGATED_CALL")
    public int hashCode() {
        return super.hashCode();
    }

    @Override
    public String toString() {
        return new ToStringBuilder(this, ToStringStyle.SHORT_PREFIX_STYLE)
                .append(FIELD_HACCT, getAccountId())
                .append(FIELD_HTRN, getId())
                .append(FIELD_DATE_SZ, getDate())
                .append(FIELD_PAYEE_SZ, get(FIELD_PAYEE_SZ))
                .append(FIELD_CATEGORY, get(FIELD_CATEGORY))
                .append(FIELD_AMOUNT, get(FIELD_AMOUNT))
                .append(FIELD_HSEC, get(FIELD_HSEC))
                .toString();
    }

    // #endregion

    /**
     * Returns the real (nullable) account ID associated with this transaction, if any.
     *
     * @return The account ID, or null if no account is associated.
     * @see getAccountId()
     */
    public @Nullable Integer getRealAccountId() {
        return getInt(FIELD_HACCT);
    }

    /**
     * Returns the account ID associated with this transaction.
     *
     * Orphaned and detached transactions are assigned to an internal account.
     * Use getRealAccountId() to obtain the ID assigned in the database.
     *
     * @return The account ID.
     * @see getRealAccountId()
     */
    public int getAccountId() {
        Integer hacct = getInt(FIELD_HACCT_INT);
        Objects.requireNonNull(hacct, "TRN." + FIELD_HACCT_INT + ": is null; setAccountId not called");
        return hacct;
    }

    /**
     * Sets the account ID for this transaction.
     *
     * Does not change the real account ID returned by getRealAccountId().
     *
     * @param hacct The account ID to set.
     */
    public void setAccountId(Integer hacct) {
        put(FIELD_HACCT_INT, hacct);
    }

    /**
     * Sets the index of this transaction.
     * Indexes are local to the account and useful for ordering transactions within the account.
     * Only indexed transactions are included in the ledger output.
     *
     * @param n The index to set, 1-based, or null to exclude from reporting.
     */
    public void setIndex(@Nullable int n) {
        put(FIELD_INDEX, n);
    }

    /**
     * Removes the index of this transaction, effectively excluding it from the ledger output.
     */
    public void removeIndex() {
        put(FIELD_INDEX, null);
    }

    /**
     * Returns the check number associated with this transaction, if any.
     *
     * @return The check number, or null if no check number is set.
     */
    @Nullable
    public String getCheckNum() {
        return getString(FIELD_CHECK_NUM);
    }

    /**
     * Returns whether this transaction is a security transaction.
     *
     * @return True if this transaction is associated with an investment, false otherwise.
     */
    public boolean isSecurityActivity() {
        return getBool(FIELD_HSEC);
    }

    /**
     * Returns whether this transaction is marked as only a security transaction.
     * (As opposed to other investment transactions that are also flagged as transfers.)
     *
     * @return True if this transaction is only a security transaction, false otherwise.
     */
    public boolean isPriceUpdate() {
        return false;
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
     * Returns whether this split transaction parent is marked as a paystub.
     *
     * @return True if this transaction is a paystub, false otherwise.
     */
    public boolean isPaystub() {
        Integer ps = getInt(FIELD_PS);
        Objects.requireNonNull(ps, "TRN(" + getId() + "): 'TRN." + FIELD_PS + "' is not set.");
        return ps.equals(PS_TYPE_PAYSTUB);
    }

    /**
     * Returns whether this split transaction parent is marked as a loan payment.
     *
     * @return True if this transaction is a loan payment, false otherwise.
     */
    public boolean isLoanPaymentParent() {
        Integer ps = getInt(FIELD_PS);
        Objects.requireNonNull(ps, "TRN(" + getId() + "): 'TRN." + FIELD_PS + "' is not set.");
        return ps.equals(PS_TYPE_LOAN_PAYMENT);
    }

    /**
     * Returns the paystub split of this transaction.
     *
     * @return The corresponding MnyPaystubItemType value.
     */
    public MnyPaystubItemType getPaystubType() {
        Integer ps = getInt(FIELD_PS);
        Objects.requireNonNull(ps, "TRN(" + getId() + "): 'TRN." + FIELD_PS + "' is not set.");
        return MnyPaystubItemType.of(ps);
    }

    /**
     * Marks this transaction as a member of a paystub split transaction.
     */
    public void markAsPaystubItem() {
        put(FIELD_IS_PAYSTUB_ITEM, Boolean.TRUE);
    }

    /**
     * Returns whether this transaction is marked as a paystub parent or child.
     *
     * @return True if this transaction is marked as a paystub, false otherwise.
     */
    public boolean isPaystubItem() {
        return getBool(FIELD_IS_PAYSTUB_ITEM);
    }

    /**
     * Marks this transaction as a member of a loan payment split transaction.
     */
    public void markAsLoanPayment() {
        put(FIELD_IS_LOAN_PMT, Boolean.TRUE);
    }

    /**
     * Returns whether this transaction is marked as a loan payment parent or child.
     *
     * @return True if this transaction is marked as a loan payment, false otherwise.
     */
    public boolean isLoanPaymentMember() {
        return getBool(FIELD_IS_LOAN_PMT);
    }

    /**
     * Parses the check number from the SZID field.
     *
     * @return The parsed check number, or null if the field is not set.
     */
    @Nullable
    private String parseCheckNum() {
        String szid = getString(FIELD_SZID);
        if (szid == null) {
            return null;
        }

        Matcher match = RE_SZID.matcher(szid);
        validState(match.matches(), "TRN(%d): 'TRN.%s': Unexpected format: '%s'", getId(), FIELD_SZID, szid);

        Integer prefix = Integer.valueOf(match.group(1));
        validState(prefix == 0 || prefix == 1, "TRN(%d): 'TRN.%s': Unexpected format: '%s'", getId(), FIELD_SZID, szid);

        return match.group(2);
    }

    /**
     * Returns the amount of this transaction.
     *
     * @return The transaction amount.
     * @throws IllegalStateException if the amount is not set.
     */
    public BigDecimal getAmount() {
        return getDecimalOrZero(FIELD_AMOUNT);
    }

    /**
     * Formats the transaction amount as a string.
     *
     * @return The formatted transaction amount as a string.
     * @see setAmountFormat
     */
    public String formatAmount(BigDecimal amt) {
        return AMOUNT_FORMAT.format(amt);
    }

    /**
     * Hides or shows the formatted amount for this transaction.
     *
     * @param hide True to hide the amount, false to show it.
     */
    public void hideAmount(boolean hide) {
        if (hide) {
            put(FIELD_AMOUNT_SZ, null);
            put(FIELD_SEC_AMOUNT_SZ, null);
        } else {
            put(FIELD_AMOUNT_SZ, get(FIELD_AMOUNT_SZ_HIDE));
            put(FIELD_SEC_AMOUNT_SZ, get(FIELD_AMOUNT_SZ_HIDE));
        }
    }

    /**
     * Sets the global amount format for all transactions.
     *
     * @param df The DecimalFormat to use for formatting transaction amounts.
     * @see formatAmount
     */
    public static void setAmountFormat(DecimalFormat df) {
        AMOUNT_FORMAT = (DecimalFormat) df.clone();
    }

    /**
     * Returns true if this transaction amount is zero, false otherwise.
     *
     * @return True if the transaction amount is zero, false otherwise.
     */
    public boolean isZero() {
        return getAmount().compareTo(BigDecimal.ZERO) == 0;
    }

    /**
     * Returns true if this transaction is a credit (amount is positive), false otherwise.
     *
     * @return True if the transaction is a credit, false if it is a debit.
     * @see isZero
     */
    public boolean isCredit() {
        return getAmount().compareTo(BigDecimal.ZERO) > 0;
    }

    /**
     * Returns true if this transaction is a debit (amount is negative), false otherwise.
     *
     * @return True if the transaction is a debit, false if it is a credit.
     * @see isZero
     */
    public boolean isDebit() {
        return !isCredit();
    }

    /**
     * Sets whether this transaction is an inflow.
     *
     * @param is True if the transaction is an inflow, false otherwise.
     */
    public void setIsInflow(boolean is) {
        put(FIELD_INFLOW, is);
    }

    /**
     * Checks if the flow of this transaction matches the specified value.
     *
     * @return True if the transaction is an inflow, false otherwise.
     */
    public boolean isInflow() {
        return getBool(FIELD_INFLOW);
    }

    /**
     * Checks if this transaction is a non-cash transaction.
     *
     * Non-cash transactions include Add Shares, Remove Shares, Stock Splits, and Transfer Shares,
     * which adjust share quantity without affecting the cash balance.
     *
     * @return True if the transaction is non-cash, false otherwise.
     * @see affectsCashBalance
     */
    public boolean isNonCash() {
        return false;
    }

    /**
     * Checks if this transaction affects the cash balance.
     *
     * @return True if the transaction affects the cash balance, false otherwise.
     * @see isNonCash
     */
    public boolean affectsCashBalance() {
        return !isNonCash();
    }

    /**
     * Returns the amount of this transaction.
     *
     * @return The transaction amount.
     * @throws IllegalStateException if the amount is not set.
     */
    public BigDecimal getBalancePrior() {
        return getDecimalOrZero(FIELD_BALANCE_PRIOR);
    }

    /**
     * Returns the date of this transaction.
     *
     * @return The date of the transaction.
     */
    public LocalDate getDate() {
        LocalDate ldt = getLocalDate(FIELD_DATE);

        if (ldt == null) {
            // The raw Money data contains LocalDateTime but we use LocalDate internally.
            Objects.requireNonNull(get(FIELD_DATETIME), "TRN(" + getId() + ")." + FIELD_DATETIME + "' is null");
            LocalDateTime dt = getLocalDateTime(FIELD_DATETIME);

            if (dt == null) {
                // My personal Money data file has some very old transactions that are assigned the "null date".
                // We assign a default date to these transactions and try to fix them later.
                ldt = LocalDate.of(1900, 1, 1);
                if (brokenTrnDates.size() < 1000) {
                    brokenTrnDates.add(getId());
                }
            } else {
                ldt = dt.toLocalDate();
            }

            put(FIELD_DATE, ldt);
        }

        return ldt;
    }

    /**
     * Formats the transaction date as a string.
     *
     * @return The formatted transaction date as a string.
     * @see setDateFormat
     */
    public String formatDate(LocalDate dt) {
        return DATE_FORMATTER.format(dt);
    }

    /**
     * Sets the global date format for all transactions.
     *
     * @param df The DateTimeFormatter to use for formatting transaction dates.
     * @see formatDate
     */
    public static void setDateFormat(DateTimeFormatter df) {
        DATE_FORMATTER = df;
    }

    /**
     * Hides or shows the formatted date for this transaction.
     *
     * @param hide True to hide the date, false to show it.
     */
    public void hideDate(boolean hide) {
        if (hide) {
            put(FIELD_DATE_SZ, null);
        } else {
            put(FIELD_DATE_SZ, get(FIELD_DATE_SZ_HIDE));
        }
    }

    /**
     * Returns a list of transaction IDs that have broken or missing dates.
     *
     * The list is cleared after being returned to prevent memory bloat.
     *
     * @return A list of transaction IDs with broken dates.
     */
    public static List<Integer> getBrokenTrnDates() {
        List<Integer> snapshot = List.copyOf(brokenTrnDates);
        brokenTrnDates.clear(); // Satisfies PMB_POSSIBLE_MEMORY_BLOAT and resets state
        return snapshot;
    }

    /**
     * Adds a split child transaction to this transaction.
     *
     * @param trn The split child transaction to add.
     */
    public void addSplit(MnyTrn trn) {
        splitChildIds.add(trn.getId());
        put(FIELD_IS_SPLIT_PARENT, Boolean.TRUE);
        put(FIELD_SPLIT_CHILDREN, splitChildIds.toString());
        trn.setSplitParent(this);
    }

    /**
     * Returns the IDs of the split child transactions associated with this transaction.
     *
     * @return A list of split child transaction IDs.
     */
    public List<Integer> getSplitChildIds() {
        return Collections.unmodifiableList(splitChildIds);
    }

    /**
     * Sets the parent transaction for this split child transaction.
     *
     * @param trn The parent transaction.
     */
    private void setSplitParent(MnyTrn trn) {
        put(FIELD_SPLIT_PARENT, trn.getId());

        // If trn is created by 'createTrn' it needs to have the SPLIT_CHILD flag set.
        if (!getBool(FIELD_GRFTT)) {
            put(FIELD_GRFTT, MnyTrnGrfttFlags.toMask(MnyTrnGrfttFlags.Flag.SPLIT_CHILD));
        }
    }

    /**
     * Returns the ID of the parent transaction for this split child transaction, if any.
     *
     * @return The parent transaction ID, or null if this transaction is not a split child.
     */
    public @Nullable Integer getSplitParentId() {
        return getInt(FIELD_SPLIT_PARENT);
    }

    /**
     * Checks if this transaction is a split transaction (has split child transactions).
     *
     * @return True if this transaction has split child transactions, false otherwise.
     */
    public boolean isSplitParent() {
        return getBool(FIELD_IS_SPLIT_PARENT);
    }

    /**
     * Checks if this transaction is a split child transaction.
     *
     * @return True if this transaction has a split parent, false otherwise.
     */
    public boolean isSplitChild() {
        return get(FIELD_SPLIT_PARENT) != null;
    }

    /**
     * Sums the amounts of all split child transactions associated with this transaction.
     *
     * @param mnyFile The MnyFile instance used to retrieve split child transactions.
     * @return The sum of the amounts of all split child transactions.
     */
    public BigDecimal sumSplitChildren(IMnyFile mnyFile) {
        BigDecimal sum = BigDecimal.ZERO;

        for (Integer htrn : getSplitChildIds()) {
            MnyTrn trn = mnyFile.getObjectById(MnyTrn.class, htrn);
            sum = sum.add(trn.getAmount());
        }

        return sum;
    }

    /**
     * Returns the "unassigned" amount for this split parent transaction.
     *
     * @param mnyFile The MnyFile instance used to retrieve split child transactions.
     * @return The unassigned amount for this split parent transaction.
     */
    public BigDecimal getSplitAmountUnassigned(IMnyFile mnyFile) {
        return getAmount().subtract(sumSplitChildren(mnyFile));
    }

    /**
     * Initializes basic properties of a new transaction instance.
     *
     * The returned instance will not be fully initialized until after 'postLoad' is called.
     *
     * @param hacct The account ID.
     * @param htrn The transaction ID.
     * @param dt The date and time of the transaction.
     * @param lHpay The payee ID.
     * @param hcat The category ID or null if category is not assigned.
     * @param memo The memo for the transaction.
     * @param amount The amount.
     * @return The newly created transaction.
     * @see setCategory
     */
    public MnyTrn setTrnBasics(
            int hacct,
            int htrn,
            LocalDateTime dt,
            int lHpay,
            @Nullable Integer hcat,
            @Nullable String memo,
            BigDecimal amount) {

        putAll(SCHEMA_FIELDS_INIT);

        init();

        put(FIELD_HACCT, hacct);
        put(FIELD_HTRN, htrn);
        put(FIELD_DATETIME, dt);
        put(FIELD_PAYEE, lHpay);
        put(FIELD_CATEGORY, hcat);
        put(FIELD_MEMO, memo);
        put(FIELD_AMOUNT, amount);
        put(FIELD_GRFTT, 0);
        put(FIELD_GRFSTEM, 0);
        put(FIELD_PS, 0);
        put(FIELD_EPHEMERAL, Boolean.TRUE);

        setAccountId(hacct);

        return this;
    }

    /**
     * Sets the transfer destination transaction for this transaction.
     *
     * @param trn The transaction to transfer to.
     */
    public void setXferTo(MnyTrn trn, int hcat) {
        put(FIELD_XFER_TRN_TO, trn.getId());
        setCategory(hcat);
    }

    /**
     * Sets the transfer source transaction for this transaction.
     *
     * @param trn The transaction to transfer from.
     */
    public void setXferFrom(MnyTrn trn, int hcat) {
        put(FIELD_XFER_TRN_FROM, trn.getId());
        setCategory(hcat);
    }

    /**
     * Returns the ID of the transfer-from transaction for this transaction, if any.
     *
     * @return The transfer-from transaction ID, or null if not set.
     */
    public @Nullable Integer getXferFromTrnId() {
        return getInt(FIELD_XFER_TRN_FROM);
    }

    /**
     * Returns the ID of the transfer-to transaction for this transaction, if any.
     *
     * @return The transfer-to transaction ID, or null if not set.
     */
    public @Nullable Integer getXferToTrnId() {
        return getInt(FIELD_XFER_TRN_TO);
    }

    /**
     * Returns the ID of the transfer transaction for this transaction, if any.
     *
     * @return The transfer transaction ID, or null if not set.
     */
    public @Nullable Integer getXferTrnId() {
        Integer htrn = getXferToTrnId();
        return htrn != null ? htrn : getXferFromTrnId();
    }

    /**
     * Returns the MnySecurity ID associated with this transaction, if any.
     *
     * @return The security ID, or null if no security is associated.
     */
    public Integer getSecurityId() {
        return SECURITY_NA;
    }

    /**
     * Sets the payee for this transaction.
     *
     * @param hpay The ID of the payee.
     * @param name The name of the payee.
     */
    public void setPayee(Integer hpay, String name) {
        put(FIELD_PAYEE, hpay);
        put(FIELD_PAYEE_SZ, name);
        put(FIELD_PAYEE_SZ_HIDE, name);
    }

    /**
     * Returns the ID of the payee for this transaction.
     *
     * @return The payee ID.
     * @throws IllegalStateException if the payee ID is not set.
     */
    public Integer getPayeeId() {
        Integer hpay = getInt(FIELD_PAYEE);
        Objects.requireNonNull(hpay, "'TRN." + FIELD_PAYEE + "' is null");
        return hpay;
    }

    /**
     * Sets the payee for this transaction.
     *
     * @param hide True to hide the payee, false to show it.
     */
    public void hidePayee(boolean hide) {
        if (hide) {
            put(FIELD_PAYEE_SZ, null);
        } else {
            put(FIELD_PAYEE_SZ, get(FIELD_PAYEE_SZ_HIDE));
        }
    }

    /**
     * Returns the ID of the category for this transaction, if any.
     *
     * @return The category ID, or null if not set.
     */
    public @Nullable Integer getCategoryId() {
        return getInt(FIELD_CATEGORY);
    }

    /**
     * Sets the account balances prior and after this transaction.
     *
     * @param priorBalance The prior balance before the transaction.
     * @param balanceAfter The balance after the transaction.
     */
    public void setBalance(BigDecimal priorBalance, BigDecimal balanceAfter) {
        put(FIELD_BALANCE_PRIOR, priorBalance);
        put(FIELD_BALANCE_PRIOR_SZ, formatAmount(priorBalance));

        put(FIELD_BALANCE_AFTER, balanceAfter);
        put(FIELD_BALANCE_AFTER_SZ, formatAmount(balanceAfter));
        put(FIELD_BALANCE_AFTER_SZ_HIDE, formatAmount(balanceAfter));
    }

    /**
     * Hides the formatted balance for this transaction.
     */
    public void hideBalance(boolean hide) {
        if (hide) {
            put(FIELD_BALANCE_AFTER_SZ, null);
        } else {
            put(FIELD_BALANCE_AFTER_SZ, get(FIELD_BALANCE_AFTER_SZ_HIDE));
        }
    }

    /**
     * Sets the category for this transaction.
     * This cannot be called after the postLoad method has been invoked.
     *
     * @param hcat The ID of the category to set for this transaction.
     */
    public void setCategory(int hcat) {
        validState(get(FIELD_CATEGORYFULL_SZ) == null, "postLoad has already been called.");
        put(FIELD_CATEGORY, hcat);
    }

    /**
     * Sets the category and qualified name for this transaction.
     *
     * @param hcat The ID of the category to set for this transaction.
     * @param qualified The qualified name of the category.
     */
    public void setCategory(int hcat, String qualified) {
        put(FIELD_CATEGORY, hcat);
        put(FIELD_CATEGORYFULL_SZ, qualified);
    }

    /**
     * Sets or clears the memo for this transaction.
     *
     * @param memo The memo to set for this transaction or null to clear the memo.
     */
    public void setMemo(@Nullable String memo) {
        if (get(FIELD_MEMO_OG) == null) {
            put(FIELD_MEMO_OG, get(FIELD_MEMO));
        }
        put(FIELD_MEMO, memo);
    }

    /**
     * Sets the memo for this transaction only if it is currently null.
     *
     * @param memo The memo to set if the current memo is null.
     */
    public void setMemoIfNull(String memo) {
        if (get(FIELD_MEMO) == null) {
            setMemo(memo);
        }
    }

    /**
     * Returns the "Group of Flags for Transaction Type" for this transaction.
     *
     * @return The flags as an GrfttFlags object.
     * @throws IllegalStateException if the flags are not set.
     */
    public MnyTrnGrfttFlags getFlags() {
        Integer grftt = getInt(FIELD_GRFTT);
        Objects.requireNonNull(grftt, "'TRN." + FIELD_GRFTT + "' is null");
        return MnyTrnGrfttFlags.of(grftt);
    }

    /**
     * Returns the "Group of Flags for Transaction Stem" for this transaction.
     *
     * @return The flags as an GrfstemFlags object.
     * @throws IllegalStateException if the flags are not set.
     */
    public MnyTrnGrfstemFlags getGrfstemFlags() {
        Integer grfstem = getInt(FIELD_GRFSTEM);
        Objects.requireNonNull(grfstem, "'TRN." + FIELD_GRFSTEM + "' is null");
        return MnyTrnGrfstemFlags.of(grfstem);
    }

    /**
     * Returns the recurring frequency for this transaction.
     *
     * 1.0 = monthly
     * 2.0 = twice a month
     *
     * @return The recurring frequency, or 0.0 if not set.
     */
    public Double recurringFrequency() {
        // Field is actually null if not set but 0.0 is returned instead.
        return getDoubleOrZero(FIELD_CFRQINST);
    }

    /**
     * Returns whether this transaction should be included in reports.
     *
     * @return True if the transaction is reportable, false otherwise.
     */
    public boolean includeInStream() {
        return get(FIELD_INDEX) != null;
    }

    /**
     * Returns the ID of the bill associated with this transaction, if any.
     *
     * @return The bill ID, or null if not set.
     */
    @Nullable
    public Integer getBillId() {
        return getInt(FIELD_HBILL);
    }

    /**
     * Returns the reconciled state of this transaction.
     *
     * @return The reconciled state as a MnyTrnClearedStatus object.
     */
    public MnyTrnClearedStatus getReconciled() {
        Integer cs = getInt(FIELD_CLEARED);
        Objects.requireNonNull(cs, "'TRN." + FIELD_CLEARED + "' is null");
        return MnyTrnClearedStatus.of(cs);
    }

    /**
     * Sets the ID of the bill associated with this transaction.
     *
     * Bills reference split transaction parents but we mark the
     * children as being associated with the bill to keep track.
     *
     * @param hbill The bill ID to set.
     * @param mnyFile The MnyFile instance used to update split child transactions.
     */
    public void setBill(int hbill, IMnyFile mnyFile) {
        put(FIELD_HBILL, hbill);

        getSplitChildIds().forEach(splitChildId -> {
            MnyTrn splitChild = mnyFile.getObjectById(MnyTrn.class, splitChildId);
            splitChild.setBill(hbill, mnyFile);
        });
    }

    /**
     * Returns whether the category is ephemeral (internal).
     *
     * @return True if the category is ephemeral (internal), false otherwise.
     */
    public boolean isEphemeral() {
        return getBool(FIELD_EPHEMERAL);
    }

    /**
     * Initializes MnyTrn schema fields with all TRN related table columns.
     *
     * @param db The database containing the transaction table.
     * @throws IOException if an I/O error occurs.
     */
    public static final void initSchemaFields(Database db) throws IOException {
        SCHEMA_FIELDS = Stream.concat(
                        db.getTable(TABLE_NAME).getColumns().stream(),
                        db.getTable(TABLE_NAME_INV).getColumns().stream().filter(c -> !FIELD_HTRN.equals(c.getName())))
                .map(Column::getName)
                .toList();

        SCHEMA_FIELDS_INIT = Collections.unmodifiableMap(
                SCHEMA_FIELDS.stream().collect(HashMap::new, (map, key) -> map.put(key, null), Map::putAll));
    }

    /**
     * Returns the list of schema fields for the category.
     *
     * @return The list of schema fields.
     */
    public static Collection<String> getSchemaFields() {
        return Collections.unmodifiableCollection(SCHEMA_FIELDS);
    }

    /**
     * Returns the list of extra fields for the category.
     *
     * @return The list of extra fields.
     */
    public static Collection<String> getExtraFields() {
        return Collections.unmodifiableCollection(EXTRA_FIELDS);
    }
}
