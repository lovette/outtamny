package io.github.lovette.outtamny.mnyobject;

import static io.github.lovette.outtamny.SharedUtils.orderedMapOf;
import static org.apache.commons.lang3.Validate.validState;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.github.spannm.jackcess.Column;
import io.github.spannm.jackcess.Database;
import io.github.spannm.jackcess.Row;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Represents a Money Account.
 */
public class MnyAccount extends MnyObject implements Comparable<MnyAccount>, IMnyAccount {

    // ------------------------------------------------------------------------
    // Static properties

    private static final long serialVersionUID = 2L;

    public static final String TABLE_NAME = "ACCT";

    public static final String STATUS_CLOSED = "closed";
    public static final String STATUS_OPEN = "open";

    // Fields from the Money database schema.
    public static final String FIELD_ACCT_TYPE = "at";
    public static final String FIELD_CLOSED = "fClosed";
    public static final String FIELD_FAVORITE = "fFavorite";
    public static final String FIELD_HACCT = "hacct";
    public static final String FIELD_HACCT_REL = "hacctRel";
    public static final String FIELD_IS_WATCH = "fWatch";
    public static final String FIELD_NAME_SZ = "szFull";
    public static final String FIELD_OPEN_AMT = "amtOpen";
    public static final String FIELD_OPEN_DATE = "dtOpen";
    public static final String FIELD_RETIREMENT = "fRetirement";
    public static final String FIELD_TAXREL = "fTaxRel"; // Indicates if the account is non-taxable.

    // Extra fields added to hold additional details.
    public static final String FIELD_ACCT_CLASS = "atClass";
    public static final String FIELD_ACCT_CLASS_SZ = "szClass";
    public static final String FIELD_ACCT_TYPE_SZ = "szAt";
    public static final String FIELD_BALANCE = "bal";
    public static final String FIELD_BALANCE_SZ = "szBal";
    public static final String FIELD_BALANCE_SZ_HIDE = "_" + FIELD_BALANCE_SZ;
    public static final String FIELD_EPHEMERAL = "_eph";
    public static final String FIELD_FAVORITE_SZ = "szFavorite";
    public static final String FIELD_HACCTREL_SZ = "szHacctRel";
    public static final String FIELD_HACCTREL_TYPE = "atHacctRel";
    public static final String FIELD_HACCTREL_TYPE_SZ = "szAtHacctRel";
    public static final String FIELD_OPEN_AMT_SZ = "szAmtOpen";
    public static final String FIELD_RETIREMENT_SZ = "szRetirement";
    public static final String FIELD_STATUS_SZ = "szStatus";
    public static final String FIELD_TAXREL_SZ = "szTaxRel";

    // Fields from the Money database schema.
    // Initialized by 'initSchemaFields'
    private static List<String> SCHEMA_FIELDS = Collections.emptyList();

    // Extra fields added to hold additional details.
    private static List<String> EXTRA_FIELDS = List.of(
            FIELD_ACCT_CLASS_SZ,
            FIELD_ACCT_CLASS,
            FIELD_ACCT_TYPE_SZ,
            FIELD_BALANCE_SZ_HIDE,
            FIELD_BALANCE_SZ,
            FIELD_BALANCE,
            FIELD_EPHEMERAL,
            FIELD_FAVORITE_SZ,
            FIELD_HACCTREL_SZ,
            FIELD_HACCTREL_TYPE_SZ,
            FIELD_HACCTREL_TYPE,
            FIELD_RETIREMENT_SZ,
            FIELD_STATUS_SZ,
            FIELD_TAXREL_SZ,
            FIELD_OPEN_AMT_SZ);

    private static DecimalFormat AMOUNT_FORMAT =
            new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));

    // Special account to collect transactions that are not assigned an account.
    public static final Integer ORPHANED_ACCOUNT_ID = -1;
    private static final Map<String, Object> ORPHANED_ACCOUNT_MAP = orderedMapOf(
            Map.entry(FIELD_HACCT, ORPHANED_ACCOUNT_ID),
            Map.entry(FIELD_NAME_SZ, "Orphaned (Debug)"),
            Map.entry(FIELD_ACCT_TYPE, MnyAccountType.BANK.ordinal()),
            Map.entry(FIELD_EPHEMERAL, Boolean.TRUE));

    // Special account to collect transactions that are flagged detached.
    public static final Integer DETACHED_ACCOUNT_ID = ORPHANED_ACCOUNT_ID - 1;
    private static final Map<String, Object> DETACHED_ACCOUNT_MAP = orderedMapOf(
            Map.entry(FIELD_HACCT, DETACHED_ACCOUNT_ID),
            Map.entry(FIELD_NAME_SZ, "Detached (Debug)"),
            Map.entry(FIELD_ACCT_TYPE, MnyAccountType.BANK.ordinal()),
            Map.entry(FIELD_EPHEMERAL, Boolean.TRUE));

    private static final Logger logger =
            LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());

    // ------------------------------------------------------------------------
    // Properties

    private final Map<Integer, MnyTrn> trns = new LinkedHashMap<>();

    // ------------------------------------------------------------------------
    // Methods

    public MnyAccount(Row row) {
        super(row);
    }

    public MnyAccount(Map<String, Object> map) {
        super(map);
    }

    public void init() {
        initExtraFields(EXTRA_FIELDS);
    }

    protected void postLoad(IMnyFile mnyFile) {
        MnyAccountType.Classification classification = getClassification();

        put(FIELD_ACCT_TYPE_SZ, getAccountType().getName());
        put(FIELD_ACCT_CLASS, classification.ordinal());
        put(FIELD_ACCT_CLASS_SZ, classification.getName());
        put(FIELD_OPEN_AMT_SZ, formatAmount(getOpenAmount()));
        put(FIELD_STATUS_SZ, isClosed() ? STATUS_CLOSED : STATUS_OPEN);
        put(FIELD_FAVORITE_SZ, isFavorite() ? "favorite" : null);
        put(FIELD_RETIREMENT_SZ, isRetirement() ? "retirement" : null);
        put(FIELD_TAXREL_SZ, isTaxable() ? "taxable" : "tax-deferred");

        Integer hrel = getRelatedAccountId();
        if (hrel != null) {
            MnyAccount rel = mnyFile.getObjectById(MnyAccount.class, hrel);
            MnyAccountType acctType = rel.getAccountType();

            put(FIELD_HACCTREL_SZ, rel.getName());
            put(FIELD_HACCTREL_TYPE, acctType.ordinal());
            put(FIELD_HACCTREL_TYPE_SZ, acctType.getName());
        }
    }

    protected void validateState(IMnyFile mnyFile) {
        // Sanity check our understanding of the schema
    }

    public int getId() {
        Integer hacct = getInt(FIELD_HACCT);
        Objects.requireNonNull(hacct, "'ACCT.hacct' is null");
        return hacct;
    }

    // #region Comparable and Object overrides

    @Override
    public int compareTo(MnyAccount other) {
        int ourId = getId();
        int otherId = other.getId();

        if (ourId == otherId) {
            return 0;
        }

        Integer ourHrel = getRelatedAccountId();
        Integer otherHrel = other.getRelatedAccountId();

        if (ourHrel != null && Objects.equals(ourHrel, otherId) && Objects.equals(otherHrel, ourId)) {
            MnyAccountType ourType = getAccountType();
            MnyAccountType otherType = other.getAccountType();

            if (ourType == MnyAccountType.INVESTMENT) {
                return -1; // Sort us before our cash account
            }
            if (otherType == MnyAccountType.INVESTMENT) {
                return 1; // Sort us after our investment account
            }
        }

        int cmp = getName().compareToIgnoreCase(other.getName());
        if (cmp != 0) {
            return cmp;
        }

        return Integer.compare(ourId, otherId);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        MnyAccount other = (MnyAccount) obj;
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
                .append(FIELD_HACCT, getId())
                .append(FIELD_NAME_SZ, getName())
                .toString();
    }

    // #endregion

    /**
     * Returns the name of the account.
     *
     * @return The account name.
     * @throws IllegalStateException if the account name is not set.
     */
    public String getName() {
        String name = getString(FIELD_NAME_SZ);
        Objects.requireNonNull(name, "ACCT(" + getId() + ") 'name' is null");
        return name;
    }

    /**
     * Sets the name of the account.
     *
     * @param name the new name for the account.
     */
    public void setName(String name) {
        put(FIELD_NAME_SZ, name);
    }

    /**
     * Returns the type of the account as a AccountType enum.
     *
     * @return The account type as an AccountType enum.
     * @throws IllegalStateException if the account type is not set.
     */
    public MnyAccountType getAccountType() {
        return MnyAccountType.of(getRealAccountType());
    }

    /**
     * Returns the classification of the account based on its type.
     *
     * @return The account classification as a MnyAccountType.Classification enum.
     * @throws IllegalStateException if the account type is not set.
     */
    public MnyAccountType.Classification getClassification() {
        MnyAccountType.Classification classification = getAccountType().getClassification();
        return isWatchAccount() ? MnyAccountType.Classification.WATCH : classification;
    }

    /**
     * Returns the real account type as an integer.
     * @throws IllegalStateException if the account type is not set.
     */
    public int getRealAccountType() {
        Integer at = getInt(FIELD_ACCT_TYPE);
        Objects.requireNonNull(at, "ACCT(" + getId() + ") '" + FIELD_ACCT_TYPE + "' is null");
        return at;
    }

    /**
     * Returns the opening date of the account.
     *
     * @return The opening date as a LocalDate, or null if not set.
     */
    @Nullable
    public LocalDate getOpenDate() {
        LocalDateTime openDate = getLocalDateTime(FIELD_OPEN_DATE);
        return openDate == null ? null : openDate.toLocalDate();
    }

    /**
     * Returns the opening amount of the account.
     *
     * @return The opening amount as a BigDecimal or BigDecimal.ZERO if not set.
     */
    public BigDecimal getOpenAmount() {
        return getDecimalOrZero(FIELD_OPEN_AMT);
    }

    /**
     * Returns the current balance of the account.
     *
     * @return The account balance as a BigDecimal.
     */
    public BigDecimal getBalance() {
        validState(get(FIELD_BALANCE) != null, "getBalance: FIELD_BALANCE is null; call setBalance first.");
        return getDecimalOrZero(FIELD_BALANCE);
    }

    /**
     * Sets the current balance of the account.
     *
     * @param balance The new balance to set.
     */
    public void setBalance(BigDecimal balance) {
        put(FIELD_BALANCE, balance);
        put(FIELD_BALANCE_SZ, formatAmount(balance));
        put(FIELD_BALANCE_SZ_HIDE, formatAmount(balance));
    }

    /**
     * Hides the formatted balance for this account.
     */
    public void hideBalance(boolean hide) {
        if (hide) {
            put(FIELD_BALANCE_SZ, null);
        } else {
            put(FIELD_BALANCE_SZ, get(FIELD_BALANCE_SZ_HIDE));
        }
    }

    /**
     * Creates a transaction for this account from the given row.
     * This method can be overridden by subclasses to create specialized transaction types.
     *
     * @param row The row containing transaction data.
     * @return A transaction instance created from the row.
     */
    MnyTrn createTrn(Row row) {
        return new MnyTrn(row);
    }

    /**
     * Adds a transaction to this account.
     *
     * @param trn The transaction to add.
     */
    public void addTrn(MnyTrn trn) {
        trns.put(trn.getId(), trn);
    }

    /**
     * Returns the transaction with the specified ID from this account.
     *
     * @param htrn The ID of the transaction to retrieve.
     * @return The transaction with the specified ID.
     * @throws IllegalStateException if the transaction is not found.
     */
    public MnyTrn getTrn(Integer htrn) {
        MnyTrn trn = trns.get(htrn);
        Objects.requireNonNull(trn, "ACCT(" + getId() + "): TRN(" + htrn + "): Transaction not found");
        return trn;
    }

    /**
     * Returns all transactions associated with this account.
     *
     * @return An unmodifiable collection of transactions.
     */
    public Collection<MnyTrn> getTrns() {
        Objects.requireNonNull(trns);
        return Collections.unmodifiableCollection(trns.values());
    }

    /**
     * Resorts the transactions in this account based on their natural ordering.
     */
    public void resortTrns() {
        MnyObject.resortObjects(trns);
    }

    /**
     * Initializes MnyAccount schema fields with all ACCT table columns.
     *
     * @param db The database containing the account table.
     * @throws IOException if an I/O error occurs.
     */
    public static final void initSchemaFields(Database db) throws IOException {
        SCHEMA_FIELDS = db.getTable(TABLE_NAME).getColumns().stream()
                .map(Column::getName)
                .toList();
    }

    /**
     * Creates an account to collect orphaned transactions.
     *
     * @return Account instance.
     */
    public static MnyAccount createOrphanAccount() {
        return new MnyAccount(ORPHANED_ACCOUNT_MAP);
    }

    /**
     * Creates an account to collect detached transactions.
     *
     * @return Account instance.
     */
    public static MnyAccount createDetachedAccount() {
        return new MnyAccount(DETACHED_ACCOUNT_MAP);
    }

    /**
     * Formats an amount as a string.
     *
     * @return The formatted amount as a string.
     * @see setAmountFormat
     */
    public String formatAmount(BigDecimal amt) {
        return AMOUNT_FORMAT.format(amt);
    }

    /**
     * Sets the global amount format for all accounts.
     *
     * @param df The DecimalFormat to use for formatting transaction amounts.
     * @see formatAmount
     */
    public static void setAmountFormat(DecimalFormat df) {
        AMOUNT_FORMAT = (DecimalFormat) df.clone();
    }

    /**
     * Returns the ID of the related account, if any.
     *
     * Most related accounts link to each other, i.e. "Investments" <-> "Investments (Cash)"
     * but an account can be related to another account that does not link back to it.
     *
     * @return The ID of the related account, or null if no related account exists.
     */
    @Nullable
    public Integer getRelatedAccountId() {
        return getInt(FIELD_HACCT_REL);
    }

    /**
     * Returns whether this account holds investment transactions.
     * Investment accounts are always linked to a cash/contribution bank account.
     *
     * @return True if the account type is INVESTMENT, false otherwise.
     */
    public boolean isInvestmentAccount() {
        return getAccountType() == MnyAccountType.INVESTMENT;
    }

    /**
     * Returns whether this account holds bank transactions.
     *
     * @return True if the account type is BANK, false otherwise.
     */
    public boolean isBank() {
        return getAccountType() == MnyAccountType.BANK;
    }

    /**
     * Returns whether this account holds credit card transactions.
     *
     * @return True if the account type is CREDIT_CARD, false otherwise.
     */
    public boolean isCreditCard() {
        return getAccountType() == MnyAccountType.CREDIT_CARD;
    }

    /**
     * Returns whether this account holds loan transactions.
     *
     * @return True if the account type is LOAN, false otherwise.
     */
    public boolean isLoan() {
        return getAccountType() == MnyAccountType.LOAN;
    }

    /**
     * Returns whether this account is closed.
     *
     * @return True if the account is closed, false otherwise.
     */
    public boolean isClosed() {
        return getBool(FIELD_CLOSED);
    }

    /**
     * Checks if this investment account is classified as a watch account.
     *
     * @return true if the account is a watch account, false otherwise
     */
    public boolean isWatchAccount() {
        return getBool(FIELD_IS_WATCH);
    }

    /**
     * Returns whether this account is classified as a sweep account related to an investment account.
     *
     * @return True if the account is a sweep account, false otherwise.
     */
    public boolean isSweepAccount() {
        return false;
    }

    /**
     * Returns whether this account is marked as a retirement account.
     *
     * @return True if the account is a retirement account, false otherwise.
     */
    public boolean isRetirement() {
        return getBool(FIELD_RETIREMENT);
    }

    /**
     * Returns whether this account is marked as a favorite.
     *
     * @return True if the account is a favorite, false otherwise.
     */
    public boolean isFavorite() {
        return getBool(FIELD_FAVORITE);
    }

    /**
     * Returns whether this account is not marked as tax-deferred.
     *
     * @return True if the account is taxable, false otherwise.
     */
    public boolean isTaxable() {
        return !getBool(FIELD_TAXREL);
    }

    /**
     * Marks this account as a favorite.
     *
     * @param favorite True to mark the account as a favorite, false otherwise.
     */
    public void setFavorite(boolean favorite) {
        put(FIELD_FAVORITE, favorite);
    }

    /**
     * Marks this account as a retirement account.
     *
     * @param retirement True to mark the account as a retirement account, false otherwise.
     */
    public void setRetirement(boolean retirement) {
        put(FIELD_RETIREMENT, retirement);
    }

    /**
     * Marks this account as taxable.
     *
     * @param taxable True to mark the account as taxable, false otherwise.
     */
    public void setTaxable(boolean taxable) {
        put(FIELD_TAXREL, !taxable);
    }

    /**
     * Creates a new transaction for this account with given field values.
     *
     * The returned transaction will not be fully initialized until after 'postLoad' is called.
     *
     * @param htrn The transaction ID.
     * @param dt The date and time of the transaction.
     * @param lHpay The payee ID.
     * @param hcat The category ID or null if category is not assigned.
     * @param memo The memo for the transaction.
     * @param amount The amount.
     * @return The newly created empty transaction.
     */
    public MnyTrn createTrn(
            int htrn, LocalDate dt, int lHpay, @Nullable Integer hcat, @Nullable String memo, BigDecimal amount) {

        MnyTrn trn = new MnyTrn(Collections.emptyMap());
        trn.setTrnBasics(getId(), htrn, dt.atStartOfDay(), lHpay, hcat, memo, amount);
        return trn;
    }

    /**
     * Returns the list of schema fields for all accounts.
     *
     * @return The list of schema fields.
     */
    public static Collection<String> getSchemaFields() {
        return Collections.unmodifiableCollection(SCHEMA_FIELDS);
    }

    /**
     * Returns the list of extra fields for all accounts.
     *
     * @return The list of extra fields.
     */
    public static Collection<String> getExtraFields() {
        return Collections.unmodifiableCollection(EXTRA_FIELDS);
    }

    /**
     * Logs a summary of unknown transaction flags across account transactions, if any.
     */
    public void logUnknownFlagsSummary() {
        MnyTrnGrfttFlags.UnknownFlagsCollector unknownGrfttFlags = new MnyTrnGrfttFlags.UnknownFlagsCollector();
        MnyTrnGrfstemFlags.UnknownFlagsCollector unknownGrfstemFlags = new MnyTrnGrfstemFlags.UnknownFlagsCollector();

        for (MnyTrn trn : trns.values()) {
            unknownGrfttFlags.add(trn.getFlags());
            unknownGrfstemFlags.add(trn.getGrfstemFlags());
        }

        if (unknownGrfttFlags.hasUnknowns()) {
            String s = unknownGrfttFlags.getSummary(getName());
            logger.info(s);
        }

        if (unknownGrfstemFlags.hasUnknowns()) {
            String s = unknownGrfstemFlags.getSummary(getName());
            logger.info(s);
        }
    }

    /**
     * Link a credit to this account with the corresponding debit transaction, creating a new category if necessary.
     *
     * @param mnyFile The Money file instance.
     * @param creditTrn The credit transaction in this account.
     * @param debitAcct The debit account involved in the transfer.
     * @param debitTrn The debit transaction in the debit account.
     */
    public void linkXferCredit(IMnyFile mnyFile, MnyTrn creditTrn, IMnyAccount debitAcct, MnyTrn debitTrn) {
        Integer hcat = creditTrn.getCategoryId();

        validState(hcat == null, "Expected hcat to be null for sweep credit");
        validState(!(creditTrn instanceof MnyInvestmentTrn), "Unexpected credit investment transactions");

        if (debitTrn instanceof MnyInvestmentTrn debitInvTrn) {
            String memo = debitInvTrn.describeActivity();
            creditTrn.setMemoIfNull(memo);

            hcat = debitInvTrn.getCategoryId();

            if (hcat == null || mnyFile.isAnUnassignedCategory(hcat)) {
                MnyCategory cat = mnyFile.createObject(new MnyCategory.CreateCategoryArgs(
                        MnyCategory.CATEGORY_TRANSFER,
                        MnyCategory.qualify(MnyCategory.CATEGORY_TRANSFER_FROM, debitAcct.getName())));
                hcat = cat.getId();
            } else {
                // Mirror category on both sides of the transaction.
            }
        }

        if (hcat == null) {
            MnyCategory cat = mnyFile.createObject(new MnyCategory.CreateCategoryArgs(
                    MnyCategory.CATEGORY_TRANSFER,
                    MnyCategory.qualify(MnyCategory.CATEGORY_TRANSFER_FROM, debitAcct.getName())));
            hcat = cat.getId();
        }

        creditTrn.setXferFrom(debitTrn, hcat);
    }

    /**
     * Link a debit to this account with the corresponding credit transaction, creating a new category if necessary.
     *
     * @param mnyFile The Money file instance.
     * @param debitTrn The debit transaction in this account.
     * @param creditAcct The credit account involved in the transfer.
     * @param creditTrn The credit transaction in the credit account.
     */
    public void linkXferDebit(IMnyFile mnyFile, MnyTrn debitTrn, IMnyAccount creditAcct, MnyTrn creditTrn) {
        Integer hcat = debitTrn.getCategoryId();

        validState(hcat == null, "Expected hcat to be null for xfer debit");
        validState(!(debitTrn instanceof MnyInvestmentTrn), "Unexpected debit investment transactions");

        if (creditTrn instanceof MnyInvestmentTrn creditInvTrn) {
            String memo = creditInvTrn.describeActivity();
            debitTrn.setMemoIfNull(memo);

            hcat = creditInvTrn.getCategoryId();

            if (hcat == null || mnyFile.isAnUnassignedCategory(hcat)) {
                validState(
                        creditInvTrn.getActivityType() == MnyInvestmentActivityType.BUY,
                        "Expected BUY activity for credit investment transaction");

                MnyCategory cat = mnyFile.createObject(new MnyCategory.CreateCategoryArgs(
                        MnyCategory.CATEGORY_TRANSFER,
                        MnyCategory.qualify(MnyCategory.CATEGORY_BUY_INVESTMENT, creditAcct.getName())));
                hcat = cat.getId();
            } else {
                // Mirror category on both sides of the transaction.
                // In my experience it's very rare for an investment account to have a credit with an
                // assigned category, but it can still happen.
            }
        }

        if (hcat == null) {
            MnyCategory cat = mnyFile.createObject(new MnyCategory.CreateCategoryArgs(
                    MnyCategory.CATEGORY_TRANSFER,
                    MnyCategory.qualify(MnyCategory.CATEGORY_TRANSFER_TO, creditAcct.getName())));
            hcat = cat.getId();
        }

        debitTrn.setXferTo(creditTrn, hcat);
    }
}
