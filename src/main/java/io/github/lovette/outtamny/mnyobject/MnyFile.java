package io.github.lovette.outtamny.mnyobject;

import static org.apache.commons.lang3.Validate.validState;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.github.lovette.outtamny.UserFacingException;
import io.github.spannm.jackcess.Database;
import io.github.spannm.jackcess.Row;
import io.github.spannm.jackcess.Table;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Represents a Money File, which contains accounts, payees, categories, and transactions.
 */
public class MnyFile implements IMnyFile {
    // ------------------------------------------------------------------------
    // Enums

    public enum InvalidStateAction {
        IGNORE,
        WARN,
        FATAL,
    }

    public enum LoadOption {
        ACCOUNTS,
        CATEGORIES,
        PAYEES,
        TRNS
    }

    // ------------------------------------------------------------------------
    // Static properties

    private static final boolean AMT_INCLUDE_SYMBOL = false;
    private static final boolean DATE_USES_SLASH_FORMAT = true;

    private static final Logger logger =
            LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());

    // ------------------------------------------------------------------------
    // Properties

    private final Database db;
    private InvalidStateAction invalidStateAction = InvalidStateAction.FATAL;

    private Map<Integer, MnyAccount> accounts = Collections.emptyMap(); // All accounts
    private Map<Integer, MnyPayee> payees = Collections.emptyMap(); // All payees
    private Map<Integer, MnyCategory> categories = Collections.emptyMap(); // All categories
    private Map<Integer, MnyTrn> trns = Collections.emptyMap(); // All transactions
    private Map<Integer, MnyBill> bills = Collections.emptyMap(); // Recurring bills
    private Map<Integer, MnySecurity> securities = Collections.emptyMap(); // Investments
    private Map<Integer, MnySecurityPrice> prices = Collections.emptyMap(); // Security prices

    private int nextHtrn;
    private int nextHpay;
    private int nextHcat;

    private DecimalFormat decimalFormat = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.US));

    @Nullable
    private MnyCategory rootExpenseCategory;

    @Nullable
    private MnyCategory rootIncomeCategory;

    @Nullable
    private MnyCategory unassignedIncomeCategory;

    @Nullable
    private MnyCategory unassignedExpenseCategory;

    Set<LoadOption> loadOptions = EnumSet.noneOf(LoadOption.class);

    // ------------------------------------------------------------------------
    // Methods

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public MnyFile(Database db) {
        this.db = db;
    }

    /**
     * Sets the action to take when an invalid state is encountered.
     *
     * @param act The action to take when an invalid state is encountered.
     */
    public void setInvalidStateAction(InvalidStateAction act) {
        this.invalidStateAction = act;
    }

    /**
     * Initializes the Money File by loading accounts, payees, categories, and transactions from the database.
     *
     * @param toLoad The set of load options.
     * @throws IOException
     */
    public void load(Set<LoadOption> toLoad) throws IOException {
        if (toLoad.isEmpty()) {
            throw new IllegalArgumentException("Error: No load options specified.");
        }
        if (toLoad.contains(LoadOption.TRNS)) {
            // Load everything!
            loadOptions = EnumSet.allOf(LoadOption.class);
        } else {
            loadOptions = Set.copyOf(toLoad);
        }

        MnyAccount.initSchemaFields(db);
        MnyPayee.initSchemaFields(db);
        MnyCategory.initSchemaFields(db);
        MnyBill.initSchemaFields(db);
        MnySecurity.initSchemaFields(db);
        MnySecurityPrice.initSchemaFields(db);
        MnyTrn.initSchemaFields(db);

        String pattern = AMT_INCLUDE_SYMBOL ? "$#,##0.00" : "#,##0.00";
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.US);
        decimalFormat = new DecimalFormat(pattern, symbols);
        decimalFormat.setRoundingMode(RoundingMode.HALF_UP);

        DateTimeFormatter dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE;
        if (DATE_USES_SLASH_FORMAT) {
            dateFormatter = DateTimeFormatter.ofPattern("MM/dd/uuuu");
        }

        // Must set formats *before* initializing Mny objects.
        MnyAccount.setAmountFormat(decimalFormat);
        MnyTrn.setAmountFormat(decimalFormat);
        MnyTrn.setDateFormat(dateFormatter);

        initAccounts();

        if (loadOptions.contains(LoadOption.PAYEES)) {
            initPayees();
        }

        if (loadOptions.contains(LoadOption.CATEGORIES)) {
            initCategories();
        }

        if (loadOptions.contains(LoadOption.TRNS)) {
            initBills();
            initSecurities();
            initTrns();
            initSecurityPrices();
        }

        // Sort categories again now that we have fully qualified names and transfers.
        MnyObject.resortObjects(categories);
    }

    /**
     * Initializes all accounts.
     * Creates a special account to collect transactions without an assigned account.
     *
     * @throws IOException
     */
    private void initAccounts() throws IOException {
        List<MnyAccount> acctList = loadTableObjects(db, MnyAccount.TABLE_NAME, MnyAccount::new, true);

        accounts = LinkedHashMap.newLinkedHashMap(acctList.size());

        // Create a special account to collect transactions
        // not assigned to any account.
        MnyAccount orphanAccount = MnyAccount.createOrphanAccount();
        accounts.put(orphanAccount.getId(), orphanAccount);

        // Create a special account to collect detached transactions.
        MnyAccount detachedAccount = MnyAccount.createDetachedAccount();
        accounts.put(detachedAccount.getId(), detachedAccount);

        for (MnyAccount acct : acctList) {
            switch (acct.getAccountType()) {
                case BANK:
                    acct = new MnyBankAccount(acct);
                    break;
                case CREDIT_CARD:
                    acct = new MnyCreditCardAccount(acct);
                    break;
                case INVESTMENT:
                    acct = new MnyInvestmentAccount(acct);
                    break;
                case LOAN:
                    acct = new MnyLoanAccount(acct);
                    break;
                default:
                    acct = new MnyOtherAccount(acct);
                    break;
            }

            accounts.put(acct.getId(), acct);
        }

        // Instantiate a "sweep" account related to each investment account.
        for (MnyAccount acct :
                acctList.stream().filter(a -> a.getRelatedAccountId() != null).toList()) {

            Integer hrel = acct.getRelatedAccountId();
            Objects.requireNonNull(hrel);
            MnyAccount rel = getAccount(hrel);

            if (rel.getAccountType() == MnyAccountType.INVESTMENT) {
                acct = new MnySweepAccount(acct);

                // sweep inherits these flags from its investment
                acct.setFavorite(rel.isFavorite());
                acct.setRetirement(rel.isRetirement());
                acct.setTaxable(rel.isTaxable());

                accounts.put(acct.getId(), acct);
            }
        }

        postLoadAndValidate(accounts);
    }

    /**
     * Initialize payees.
     * Creates a special payee to collect transactions without an assigned payee.
     *
     * @throws IOException
     */
    private void initPayees() throws IOException {
        List<MnyPayee> payeesList = loadTableObjects(db, MnyPayee.TABLE_NAME, MnyPayee::new, false);

        payees = LinkedHashMap.newLinkedHashMap(payeesList.size());

        // We create a special payee to collect transactions that
        // are not assigned a payee.
        MnyPayee nullPayee = MnyPayee.createUnassignedPayee();
        payees.put(nullPayee.getId(), nullPayee);

        for (MnyPayee payee : payeesList) {
            int id = payee.getId();
            payees.put(id, payee);
            nextHpay = Math.max(nextHpay, id);
        }

        MnyObject.resortObjects(payees);

        postLoadAndValidate(payees);

        nextHpay++;
    }

    /**
     * Initializes all categories, including setting up qualified names.
     *
     * @throws IOException
     */
    private void initCategories() throws IOException {
        List<MnyCategory> catsList = loadTableObjects(db, MnyCategory.TABLE_NAME, MnyCategory::new, true);

        categories = LinkedHashMap.newLinkedHashMap(catsList.size());

        // List is initially sorted by level and id.
        // We'll sort it again it after everything is loaded.
        for (MnyCategory cat : catsList) {
            int hcat = cat.getId();
            categories.put(hcat, cat);
            nextHcat = Math.max(nextHcat, hcat);

            Integer hcatParent = cat.getParentId();
            if (hcatParent != null) {
                MnyCategory parent = categories.get(hcatParent);
                Objects.requireNonNull(parent);
                parent.addChild();
            }
        }

        nextHcat++;

        // These two categories are the root of all others and always exist in the database.
        rootExpenseCategory = findCategory(null, MnyCategory.CATEGORY_EXPENSE);
        rootIncomeCategory = findCategory(null, MnyCategory.CATEGORY_INCOME);

        if (rootExpenseCategory == null) {
            String err = "The root category '%s' does not exist.".formatted(MnyCategory.CATEGORY_EXPENSE);
            throw new UserFacingException(err);
        }
        if (rootIncomeCategory == null) {
            String err = "The root category '%s' does not exist.".formatted(MnyCategory.CATEGORY_INCOME);
            throw new UserFacingException(err);
        }

        // Set the name to Title case for consistency.
        rootExpenseCategory.setName(this, MnyCategory.CATEGORY_EXPENSE);
        rootIncomeCategory.setName(this, MnyCategory.CATEGORY_INCOME);

        // Qualify category names before we load transactions.
        postLoadAndValidate(categories);

        // We place transfers under our own ephemeral categories.
        createRootCategory(MnyCategory.CATEGORY_TRANSFER);
        createRootCategory(MnyCategory.CATEGORY_INVESTMENT);

        // Naked income and expenses are placed under an "Unassigned" subcategory
        // which is how Money categorizes them in reports.
        unassignedIncomeCategory = createCategory(MnyCategory.CATEGORY_INCOME, MnyCategory.CATEGORY_UNASSIGNED);
        unassignedExpenseCategory = createCategory(MnyCategory.CATEGORY_EXPENSE, MnyCategory.CATEGORY_UNASSIGNED);
    }

    /**
     * Initializes recurring bills.
     * @throws IOException
     */
    private void initBills() throws IOException {
        List<MnyBill> billsList = loadTableObjects(db, MnyBill.TABLE_NAME, MnyBill::new, false);

        bills = LinkedHashMap.newLinkedHashMap(billsList.size());

        for (MnyBill bill : billsList) {
            bills.put(bill.getId(), bill);
        }
    }

    /**
     * Initializes investments.
     *
     * @throws IOException
     */
    private void initSecurities() throws IOException {
        List<MnySecurity> secList = loadTableObjects(db, MnySecurity.TABLE_NAME, MnySecurity::new, true);

        securities = LinkedHashMap.newLinkedHashMap(secList.size());

        for (MnySecurity sec : secList) {
            securities.put(sec.getId(), sec);
        }

        postLoadAndValidate(securities);
    }

    /**
     * Initializes price updates and splits for each security and associated transactions.
     *
     * This *must* be done *after* transactions are loaded.
     *
     * @throws IOException
     */
    private void initSecurityPrices() throws IOException {
        Map<Integer, Row> splits = getSecuritySplits();

        List<MnySecurityPrice> priceList =
                loadTableObjects(db, MnySecurityPrice.TABLE_NAME, MnySecurityPrice::new, true);

        prices = LinkedHashMap.newLinkedHashMap(priceList.size());

        for (MnySecurityPrice price : priceList) {
            MnySecurity sec = securities.get(price.getSecurityId());
            Objects.requireNonNull(sec);
            sec.addPrice(price);
            prices.put(price.getId(), price);

            Integer hss = price.getStockSplitId();
            if (hss == null) {
                continue;
            }

            // Join SP with its corresponding SEC_SPLIT
            Row splitRow = splits.get(hss);
            Objects.requireNonNull(splitRow);
            price.putAll(splitRow);

            // Mark historical security prices as having been split.
            sec.markAsBeenSplit(this, price);

            // Mark historical transactions as having been split.
            for (Integer htrn : sec.getTrnsAsOf(price.getDate())) {
                MnyInvestmentTrn trn = getInvestmentTrn(htrn);
                if (trn.isTrade() && !trn.hasBeenSplit()) {
                    trn.markAsBeenSplit(price);
                }
            }
        }

        postLoadAndValidate(prices);
    }

    /**
     * Retrieves the security splits from the database and maps them by their ID.
     *
     * @return A map of security split rows keyed by their ID.
     * @throws IOException
     */
    private Map<Integer, Row> getSecuritySplits() throws IOException {
        Table table = db.getTable("SEC_SPLIT");

        Map<Integer, Row> rowsById = HashMap.newHashMap(table.getRowCount());

        for (Row row : table) {
            rowsById.put(row.getInt("hss"), row);
        }

        return rowsById;
    }

    /**
     * Initializes all transactions, including linking splits and transfers.
     *
     * @throws IOException
     */
    private void initTrns() throws IOException {
        Objects.requireNonNull(rootExpenseCategory);
        Objects.requireNonNull(rootIncomeCategory);
        Objects.requireNonNull(unassignedExpenseCategory);
        Objects.requireNonNull(unassignedIncomeCategory);

        Table tTrns = db.getTable(MnyTrn.TABLE_NAME);
        Integer hcatRootExpenseCategory = rootExpenseCategory.getId();
        Integer hcatIncomeCategory = rootIncomeCategory.getId();
        Integer hcatUnassignedExpense = unassignedExpenseCategory.getId();
        Integer hcatUnassignedIncome = unassignedIncomeCategory.getId();

        trns = LinkedHashMap.newLinkedHashMap(tTrns.getRowCount());

        for (Row row : tTrns) {
            Integer hacct = row.getInt(MnyTrn.FIELD_HACCT);
            if (hacct == null) {
                hacct = MnyAccount.ORPHANED_ACCOUNT_ID;
            }

            MnyAccount acct = getAccount(hacct);
            MnyTrn trn = acct.createTrn(row);
            trn.init();

            int htrn = trn.getId();
            Integer hcat = trn.getCategoryId();
            MnyTrnGrfttFlags flags = trn.getFlags();

            if (flags.isOrphaned()) {
                // Accounts whose hacct is NULL or transactions linked to them are not included in reports
                // so we collect them all into an internal account to keep them out of the way.
                hacct = MnyAccount.ORPHANED_ACCOUNT_ID;
            } else if (flags.isDetached()) {
                // Detached transactions are not included in reports  so we collect them all into an internal
                // account to keep them out of the way.
                hacct = MnyAccount.DETACHED_ACCOUNT_ID;
            }

            trn.setAccountId(hacct);

            if (hcat != null) {
                // Naked income and expenses are placed under an "Unassigned" subcategory
                // which is how Money categorizes them in reports.
                if (Objects.equals(hcat, hcatRootExpenseCategory)) {
                    trn.setCategory(hcatUnassignedExpense);
                } else if (Objects.equals(hcat, hcatIncomeCategory)) {
                    trn.setCategory(hcatUnassignedIncome);
                }
            }

            if (acct instanceof MnyInvestmentAccount acctInv) {
                if (!(trn instanceof MnyInvestmentTrn trnInv)) {
                    throw new IllegalStateException(
                            String.format("TRN(%d): Transaction is not an instance of MnyInvestmentTrn", trn.getId()));
                }

                Integer hsec = row.getInt(MnyTrn.FIELD_HSEC);
                Objects.requireNonNull(hsec);
                MnySecurity sec = getSecurity(hsec);

                trnInv.setSecurity(sec);
                acctInv.addSecurity(sec);
                sec.addTrn(hacct, htrn, trnInv.getDate());
            }

            trns.put(htrn, trn);
            nextHtrn = Math.max(nextHtrn, htrn);
        }

        nextHtrn++;

        updateInvestmentTrns();
        linkSplits();
        linkXfers();

        //  Bills and transactions are linked in their respective postLoad methods.
        postLoadAndValidate(bills);
        postLoadAndValidate(trns);

        // Bills now have a payee name to be sorted by.
        MnyObject.resortObjects(bills);

        // Transactions can now be sorted so split children follow their parents.
        MnyObject.resortObjects(trns);

        // Transactions can now be added to each account now that they are loaded and sorted.
        postInitTrns();
    }

    /**
     * Performs post-initialization for transactions such as linking them to accounts and investments.
     */
    private void postInitTrns() {
        for (MnyTrn trn : trns.values()) {
            MnyAccount acct = getAccount(trn.getAccountId());

            if (trn.isSecurityActivity()) {
                validState(
                        acct.isInvestmentAccount(),
                        "TRN(%d): Transaction security is for a non-investment account",
                        trn.getId());
            }

            // Add to account *after* 'trns' is sorted properly.
            acct.addTrn(trn);
        }
    }

    /**
     * Links split transactions.
     *
     * @throws IOException
     */
    private void linkSplits() throws IOException {
        Table table = db.getTable("TRN_SPLIT");

        List<Row> rows = new ArrayList<>(table.getRowCount());

        for (Row row : table) {
            rows.add(row);
        }

        // Sort by htrnParent and iSplit to maintain the order of splits within each parent.
        rows.sort(Comparator.comparing((Row r) -> r.getInt("htrnParent"), Integer::compareTo)
                .thenComparing(r -> r.getInt("iSplit"), Integer::compareTo));

        for (Row row : rows) {
            Integer htrn = row.getInt("htrn");
            Integer htrnParent = row.getInt("htrnParent");

            Objects.requireNonNull(htrn, "TRN_SPLIT.htrn is null");
            Objects.requireNonNull(htrnParent, "TRN_SPLIT.htrnParent is null");

            getTrn(htrnParent).addSplit(getTrn(htrn));
        }

        fixSplitUnassignedAmounts();

        // Do this after creating "remaining balance" split children so they are marked too.
        markPaymentTypes();
    }

    /**
     * Links transfer transactions.
     *
     * @throws IOException
     */
    private void linkXfers() throws IOException {
        Table table = db.getTable("TRN_XFER");

        for (Row row : table) {
            Integer htrnFrom = row.getInt("htrnFrom");
            Integer htrnLink = row.getInt("htrnLink");

            Objects.requireNonNull(htrnFrom, "TRN_XFER.htrnFrom is null");
            Objects.requireNonNull(htrnLink, "TRN_XFER.htrnLink is null");

            MnyTrn debitTrn = getTrn(htrnLink);
            MnyTrn creditTrn = getTrn(htrnFrom);

            // The htrnFrom <-> htrnLink relationship reflects creation ownership.
            // We want cash-flow direction to determine which account is being credited.
            boolean swap = creditTrn.isDebit();

            if ((debitTrn instanceof MnyInvestmentTrn debitInvTrn) && debitInvTrn.isSecurityXfer()) {
                if (!(creditTrn instanceof MnyInvestmentTrn creditInvTrn)) {
                    throw new IllegalStateException("TRN_XFER credit transaction should be an investment transaction");
                }

                MnyInvestmentActivityType debitAct = debitInvTrn.getActivityType();
                MnyInvestmentActivityType creditAct = creditInvTrn.getActivityType();

                validState(debitAct != creditAct, "TRN_XFER security transfer activities should not be the same");

                // Share transfers have a $0 amount so flow is based on the activity type.
                swap = (creditAct == MnyInvestmentActivityType.TRANSFER_OUT);
            }

            if (swap) {
                MnyTrn trnSwap = creditTrn;
                creditTrn = debitTrn;
                debitTrn = trnSwap;
            }

            MnyAccount debitAcct = getAccount(debitTrn.getAccountId());
            MnyAccount creditAcct = getAccount(creditTrn.getAccountId());

            debitAcct.linkXferDebit(this, debitTrn, creditAcct, creditTrn);

            // Link xfer credit after debit so transactions such as Loan credits
            // can overwrite the debit category to categorize them as principal transfers.
            creditAcct.linkXferCredit(this, creditTrn, debitAcct, debitTrn);
        }
    }

    /**
     * Update investment transactions with trade details from the database.
     *
     * @throws IOException
     */
    private void updateInvestmentTrns() throws IOException {
        Table table = db.getTable(MnyTrn.TABLE_NAME_INV);
        Objects.requireNonNull(table, "Table not found: " + MnyTrn.TABLE_NAME_INV);

        for (Row row : table) {
            Integer htrn = row.getInt("htrn");
            Objects.requireNonNull(htrn, "'TRN_INV.htrn' is null");

            MnyInvestmentTrn trn = getInvestmentTrn(htrn);
            trn.putAll(row); // Apply investment activity properties
        }
    }

    /**
     * Add phantom split children for any splits with an unassigned amounts.
     *
     * Money shows leftover amounts as "Unassigned" in the UI doesn't account for this in its reports.
     * We want our transactions to total up to the expected balance so we add a phantom split child
     * to account for the difference.
     */
    private void fixSplitUnassignedAmounts() {
        Objects.requireNonNull(rootExpenseCategory);
        Objects.requireNonNull(rootIncomeCategory);

        MnyCategory hcatUnassignedExpense =
                createCategory(MnyCategory.CATEGORY_EXPENSE, MnyCategory.CATEGORY_UNASSIGNED_SPLIT);
        Integer hcatUnassignedExpenseId = hcatUnassignedExpense.getId();

        MnyCategory hcatUnassignedIncome =
                createCategory(MnyCategory.CATEGORY_INCOME, MnyCategory.CATEGORY_UNASSIGNED_SPLIT);
        Integer hcatUnassignedIncomeId = hcatUnassignedIncome.getId();

        List<MnyTrn> trnsToAdd = new ArrayList<>();

        for (MnyTrn trn : trns.values()) {
            if (trn.isSplitParent()) {
                BigDecimal amtUnassigned = trn.getSplitAmountUnassigned(this);
                if (amtUnassigned.compareTo(BigDecimal.ZERO) != 0) {
                    MnyAccount acct = getAccount(trn.getAccountId());
                    int hcat = 0;

                    // Note to self: Category should probably depend on the account type too...
                    if (amtUnassigned.compareTo(BigDecimal.ZERO) <= 0) {
                        hcat = hcatUnassignedExpenseId;
                    } else {
                        hcat = hcatUnassignedIncomeId;
                    }

                    MnyTrn trnChild = createTrn(
                            acct,
                            trn.getDate(),
                            trn.getPayeeId(),
                            hcat,
                            "Remaining split balance",
                            amtUnassigned,
                            false);

                    trn.addSplit(trnChild);
                    trnsToAdd.add(trnChild);
                }
            }
        }

        for (MnyTrn trn : trnsToAdd) {
            trns.put(trn.getId(), trn);
        }
    }

    /**
     * Marks paystub and loan payment split transaction members.
     */
    private void markPaymentTypes() {
        for (MnyTrn trn : trns.values()) {
            if (trn.isPaystub()) {
                trn.markAsPaystubItem();
                for (Integer htrn : trn.getSplitChildIds()) {
                    MnyTrn trnChild = getObjectById(MnyTrn.class, htrn);
                    trnChild.markAsPaystubItem();
                }
            } else if (trn.isLoanPaymentParent()) {
                trn.markAsLoanPayment();
                for (Integer htrn : trn.getSplitChildIds()) {
                    MnyTrn trnChild = getObjectById(MnyTrn.class, htrn);
                    trnChild.markAsLoanPayment();
                }
            }
        }
    }

    /**
     * Invokes 'postLoad' then 'validateState' on all objects in the specified collection.
     *
     * @param objs The map of objects to validate.
     */
    void postLoadAndValidate(Map<Integer, ? extends MnyObject> objs) {
        objs.values().forEach(a -> a.postLoad(this));

        if (invalidStateAction != InvalidStateAction.IGNORE) {
            for (MnyObject o : objs.values()) {
                try {
                    o.validateState(this);
                } catch (IllegalStateException e) {
                    String errmsg = "Unexpected entity state detected: %s".formatted(e.getMessage());

                    if (invalidStateAction == InvalidStateAction.WARN) {
                        logger.warn(errmsg);
                    } else {
                        throw new UserFacingException(errmsg, e);
                    }
                }
            }
        }
    }

    @Override
    public <T> T getObjectById(Class<T> type, int id) {
        Object found = null;

        if (type == MnyTrn.class) {
            found = trns.get(id);
        } else if (type == MnyInvestmentTrn.class) {
            found = trns.get(id);
            validState(found instanceof MnyInvestmentTrn);
        } else if (type == MnyAccount.class || type == IMnyAccount.class) {
            found = accounts.get(id);
        } else if (type == MnyPayee.class) {
            found = payees.get(id);
        } else if (type == MnyCategory.class) {
            found = categories.get(id);
        } else if (type == MnyBill.class) {
            found = bills.get(id);
        } else if (type == MnySecurity.class) {
            found = securities.get(id);
        } else if (type == MnyInvestmentAccount.class) {
            found = accounts.get(id);
            validState(found instanceof MnyInvestmentAccount);
        } else if (type == MnySecurityPrice.class) {
            found = prices.get(id);
        } else {
            throw new IllegalArgumentException("getObjectById: Unsupported type: " + type.getName());
        }

        Objects.requireNonNull(
                found, "getObjectById: No such object of type " + type.getSimpleName() + " with ID " + id);

        return type.cast(found);
    }

    @Override
    @SuppressFBWarnings(
            value = "EXS_EXCEPTION_SOFTENING_NO_CHECKED",
            justification = "Record pattern generates a MatchException handler")
    public <T extends MnyObject> T createObject(CreateObjectArgs<T> createArgs) {
        Class<T> type = createArgs.getTargetType();

        if (createArgs instanceof MnyCategory.CreateCategoryArgs(String rootName, String category)) {
            return type.cast(createCategory(rootName, category));
        }

        throw new IllegalArgumentException("createObject: Unsupported type or arguments: " + type.getName());
    }

    @Override
    @SuppressWarnings("unchecked") // Suppress unchecked cast warnings
    public <T extends MnyObject> Collection<T> getAllObjects(Class<T> type) {
        if (type == MnyAccount.class) {
            return (Collection<T>) Collections.unmodifiableCollection(accounts.values());
        } else if (type == MnyPayee.class) {
            return (Collection<T>) Collections.unmodifiableCollection(payees.values());
        } else if (type == MnyCategory.class) {
            return (Collection<T>) Collections.unmodifiableCollection(categories.values());
        } else if (type == MnyBill.class) {
            return (Collection<T>) Collections.unmodifiableCollection(bills.values());
        } else if (type == MnySecurity.class) {
            return (Collection<T>) Collections.unmodifiableCollection(securities.values());
        } else if (type == MnyTrn.class) {
            return (Collection<T>) Collections.unmodifiableCollection(trns.values());
        } else {
            throw new IllegalArgumentException("getAllObjects: Unsupported type: " + type.getName());
        }
    }

    @Override
    public boolean isAnUnassignedCategory(int hcat) {
        Objects.requireNonNull(unassignedExpenseCategory);
        Objects.requireNonNull(unassignedIncomeCategory);

        return hcat == unassignedIncomeCategory.getId() || hcat == unassignedExpenseCategory.getId();
    }

    /**
     * Returns the account with the specified ID.
     *
     * @param hacct The ID of the account to retrieve.
     * @return The account with the specified ID.
     * @throws IllegalStateException if the account is not found.
     */
    public MnyAccount getAccount(int hacct) {
        return getObjectById(MnyAccount.class, hacct);
    }

    /**
     * Returns the payee with the specified ID.
     *
     * @param lHpay The ID of the payee to retrieve.
     * @return The payee with the specified ID.
     * @throws IllegalStateException if the payee is not found.
     */
    public MnyPayee getPayee(int lHpay) {
        return getObjectById(MnyPayee.class, lHpay);
    }

    /**
     * Returns the bill with the specified ID.
     *
     * @param hbill The ID of the bill to retrieve.
     * @return The bill with the specified ID.
     * @throws IllegalStateException if the bill is not found.
     */
    public MnyBill getBill(int hbill) {
        return getObjectById(MnyBill.class, hbill);
    }

    /**
     * Returns the investment with the specified ID.
     *
     * @param hsec The ID of the investment to retrieve.
     * @return The investment with the specified ID.
     * @throws IllegalStateException if the security is not found.
     */
    public MnySecurity getSecurity(int hsec) {
        return getObjectById(MnySecurity.class, hsec);
    }

    /**
     * Returns the security price with the specified ID.
     *
     * @param hsp The ID of the security price to retrieve.
     * @return The security price with the specified ID.
     * @throws IllegalStateException if the security price is not found.
     */
    public MnySecurityPrice getSecurityPrice(int hsp) {
        return getObjectById(MnySecurityPrice.class, hsp);
    }

    /**
     * Returns the category with the specified ID.
     *
     * @param hcat The ID of the category to retrieve.
     * @return The category with the specified ID.
     * @throws IllegalStateException if the category is not found.
     */
    public MnyCategory getCategory(int hcat) {
        return getObjectById(MnyCategory.class, hcat);
    }

    /**
     * Finds a descendant category by its qualified name: "Category:Subcategory", case-insensitive.
     *
     * @param parentCategory The parent category, or null if looking for a top-most category (EXPENSE, INCOME, etc).
     * @param category The qualified name of the category to find.
     * @return The matching category, or null if no match is found.
     */
    @Nullable
    public MnyCategory findCategory(@Nullable MnyCategory parentCategory, String category) {
        Integer parentId = parentCategory != null ? parentCategory.getId() : null;
        String subcategory = null;
        MnyCategory found = null;

        if (category.contains(":")) {
            validState(parentId != null, "Must specify a parent category when using a qualified category name.");

            subcategory = StringUtils.substringAfter(category, ":").stripLeading();
            category = StringUtils.substringBefore(category, ":").stripTrailing();
        }

        for (MnyCategory cat : getCategories().stream()
                .filter(c -> Objects.equals(c.getParentId(), parentId))
                .toList()) {
            if (cat.getName().equalsIgnoreCase(category)) {
                found = cat;
                break;
            }
        }

        if (found != null && subcategory != null) {
            found = findCategory(found, subcategory);
        }

        return found;
    }

    /**
     * Finds one or more categories by its fully or partially qualified name, case-insensitive.
     *
     * Valid names are:
     * "Type:Category:Subcategory"
     * "Type:Category"
     * "Category:Subcategory"
     * "Type"
     * "Category"
     * "Subcategory"
     *
     * @param name name of the category to find.
     * @return collection of matching category IDs, or null if no match is found.
     */
    @Nullable
    public List<Integer> findCategories(String name) {
        if (name.isBlank()) {
            return null;
        }

        // Inefficient to build with every call but quick solution for now.
        Map<String, List<Integer>> categoryNameToIds = HashMap.newHashMap(categories.size());
        for (MnyCategory c : getCategories()) {
            categoryNameToIds
                    .computeIfAbsent(c.getName().toLowerCase(), k -> new ArrayList<>())
                    .add(c.getId());
        }

        ArrayDeque<String> searchParts = new ArrayDeque<>();
        Arrays.asList(StringUtils.split(name.toLowerCase(), ":")).forEach(s -> searchParts.add(s.trim()));

        if (searchParts.size() > 3) {
            return null;
        }

        String searchPart = searchParts.removeFirst();
        List<Integer> searchIds = categoryNameToIds.get(searchPart);

        if (searchIds == null) {
            return null;
        }
        if (searchIds.size() > 1) {
            return Collections.unmodifiableList(searchIds);
        }

        MnyCategory foundCategory = getCategory(searchIds.get(0));

        if (!searchParts.isEmpty()) {
            searchPart = String.join(":", searchParts);
            foundCategory = findCategory(foundCategory, searchPart);
        }

        if (foundCategory == null) {
            return null;
        }

        return List.of(foundCategory.getId());
    }

    /**
     * Enumerates the descendant categories of the specified category.
     *
     * @param category The category whose descendants are to be enumerated.
     * @param deep If true, recursively include all descendants; if false, include only direct children.
     * @return An unmodifiable set of descendant category IDs.
     */
    public Set<Integer> enumDescendants(MnyCategory category, boolean deep) {
        Set<Integer> descendants = HashSet.newHashSet(categories.size());

        for (MnyCategory c : getCategories()) {
            if (Objects.equals(c.getParentId(), category.getId())) {
                descendants.add(c.getId());
                if (deep) {
                    descendants.addAll(enumDescendants(c, true));
                }
            }
        }

        return Collections.unmodifiableSet(descendants);
    }

    /**
     * Finds a payee by its name.
     *
     * @param payeeName The name of the payee to find.
     * @return The matching payee, or null if no match is found.
     */
    @Nullable
    public MnyPayee findPayee(String payeeName) {
        for (MnyPayee pay : getPayees()) {
            if (pay.getName().equals(payeeName)) {
                return pay;
            }
        }

        return null;
    }

    /**
     * Returns the transaction with the specified ID.
     *
     * @param htrn The ID of the transaction to retrieve.
     * @return The transaction with the specified ID.
     * @throws IllegalStateException if the transaction is not found.
     */
    public MnyTrn getTrn(int htrn) {
        return getObjectById(MnyTrn.class, htrn);
    }

    /**
     * Returns the investment transaction with the specified ID.
     *
     * @param htrn The ID of the transaction to retrieve.
     * @return The transaction with the specified ID.
     * @throws IllegalStateException if the transaction is not found or is not an investment transaction.
     */
    public MnyInvestmentTrn getInvestmentTrn(int htrn) {
        return getObjectById(MnyInvestmentTrn.class, htrn);
    }

    /**
     * Returns the investment account with the specified ID.
     *
     * @param hacct The ID of the account to retrieve.
     * @return The account with the specified ID.
     * @throws IllegalStateException if the account is not found.
     */
    public MnyInvestmentAccount getInvestmentAccount(int hacct) {
        return getObjectById(MnyInvestmentAccount.class, hacct);
    }

    /**
     * Returns all accounts.
     *
     * @return An unmodifiable collection of all accounts.
     */
    public Collection<MnyAccount> getAccounts() {
        return getAllObjects(MnyAccount.class);
    }

    /**
     * Returns all payees.
     *
     * @return An unmodifiable collection of all payees.
     */
    public Collection<MnyPayee> getPayees() {
        return getAllObjects(MnyPayee.class);
    }

    /**
     * Returns all categories.
     *
     * @return An unmodifiable collection of all categories.
     */
    public Collection<MnyCategory> getCategories() {
        return getAllObjects(MnyCategory.class);
    }

    /**
     * Returns all bills.
     *
     * @return An unmodifiable collection of all bills.
     */
    public Collection<MnyBill> getBills() {
        return getAllObjects(MnyBill.class);
    }

    /**
     * Returns all investments.
     *
     * @return An unmodifiable collection of all investments.
     */
    public Collection<MnySecurity> getSecurities() {
        return getAllObjects(MnySecurity.class);
    }

    /**
     * Returns all transactions.
     *
     * @return An unmodifiable collection of all transactions.
     */
    public Collection<MnyTrn> getTrns() {
        return getAllObjects(MnyTrn.class);
    }

    /**
     * Loads an entire table into a sorted List<T>.
     *
     * @param <T> MnyObject type.
     * @param db The database instance.
     * @param tableName The name of the table to load.
     * @param factory A function to create instances of T from rows.
     * @param sort Whether to sort the resulting list.
     * @return A list of loaded and optionally sorted objects.
     * @throws IOException If an I/O error occurs while accessing the table.
     */
    public <T extends MnyObject & Comparable<? super T>> List<T> loadTableObjects(
            Database db, String tableName, Function<Row, T> factory, boolean sort) throws IOException {

        Table table = db.getTable(tableName);
        Objects.requireNonNull(table, "Table not found: " + tableName);

        List<T> results = new ArrayList<>(table.getRowCount());

        for (Row row : table) {
            T entity = factory.apply(row);
            entity.init();
            results.add(entity);
        }

        if (sort) {
            results.sort(null);
        }

        return results;
    }

    /**
     * Returns the underlying database instance.
     *
     * @return The database instance.
     */
    @SuppressFBWarnings("EI_EXPOSE_REP")
    public Database getDatabase() {
        return db;
    }

    /**
     * Returns the table with the specified name from the underlying database.
     *
     * @param name The name of the table to retrieve.
     * @return The table instance.
     * @throws IOException If an I/O error occurs while accessing the table.
     */
    public Table getTable(String name) throws IOException {
        return db.getTable(name);
    }

    /**
     * Creates a new transaction for an account with given field values.
     *
     * If postLoad is true, the returned transaction will be fully initialized after creation.
     * Otherwise, it will not be fully initialized until after 'postLoad' is called.
     * Transaction is not added to map of transactions.
     *
     * @param acct The account.
     * @param dt The date and time of the transaction.
     * @param lHpay The payee ID.
     * @param hcat The category ID or null if category is not assigned.
     * @param memo The memo for the transaction.
     * @param amount The amount.
     * @param postLoad Whether to call postLoad on the transaction after creation.
     * @return The newly created empty transaction.
     */
    public MnyTrn createTrn(
            MnyAccount acct,
            LocalDate dt,
            int lHpay,
            @Nullable Integer hcat,
            @Nullable String memo,
            BigDecimal amount,
            boolean postLoad) {

        MnyTrn trn = acct.createTrn(nextHtrn, dt, lHpay, hcat, memo, amount);
        if (postLoad) {
            trn.postLoad(this);
        }

        nextHtrn++;

        return trn;
    }

    /**
     * Creates a new investment transaction for an account with given field values.
     *
     * If postLoad is true, the returned transaction will be fully initialized after creation.
     * Otherwise, it will not be fully initialized until after 'postLoad' is called.
     * Transaction is not added to map of transactions.
     *
     * @param acct The investment account.
     * @param dt The date and time of the transaction.
     * @param sec The security associated with the transaction.
     * @param act The type of investment activity.
     * @param memo The memo for the transaction.
     * @param postLoad Whether to call postLoad on the transaction after creation.
     * @return The newly created empty transaction.
     */
    public MnyInvestmentTrn createInvestmentTrn(
            MnyInvestmentAccount acct,
            LocalDate dt,
            MnySecurity sec,
            MnyInvestmentActivityType act,
            @Nullable String memo,
            boolean postLoad) {

        MnyInvestmentTrn trn = acct.createTrn(nextHtrn, dt, sec, act, memo);
        trn.setSecurity(sec);
        if (postLoad) {
            trn.postLoad(this);
        }

        nextHtrn++;

        return trn;
    }

    /**
     * Creates a new opening balance transaction for the specified account.
     * Sets the balance of the transaction to reflect an opening balance.
     *
     * @param acct The account for which the opening balance transaction is created.
     * @param dt The date of the opening balance transaction.
     * @param payeeName The name of the payee associated with the opening balance transaction.
     * @param amount The opening balance amount.
     * @return The newly created opening balance transaction.
     */
    public MnyTrn createOpeningBalanceTrn(MnyAccount acct, LocalDate dt, String payeeName, BigDecimal amount) {
        MnyPayee payee = createPayee(payeeName);
        MnyTrn trn = createTrn(acct, dt, payee.getId(), null, null, amount, true);
        trn.setBalance(BigDecimal.ZERO, amount);
        trn.hideAmount(true);
        return trn;
    }

    /**
     * Find an existing or create a new payee with the specified name and adds it to map of payees.
     *
     * @param name The name of the payee.
     * @return The existing or newly created payee.
     */
    public MnyPayee createPayee(String name) {
        MnyPayee payee = findPayee(name);
        if (payee != null) {
            return payee;
        }

        payee = MnyPayee.createPayee(nextHpay, name);
        payee.postLoad(this);

        payees.put(payee.getId(), payee);
        nextHpay++;

        return payee;
    }

    /**
     * Finds or creates a category with the specified name.
     *
     * @return The existing or newly created category.
     * @param rootName The name of the root category (MnyCategory.INCOME, EXPENSE, TRANSFER).
     * @param category The qualified name of the category.
     */
    public MnyCategory createCategory(String rootName, String category) {
        MnyCategory rootCategory = findCategory(null, rootName);
        Objects.requireNonNull(rootCategory);

        MnyCategory cat = findCategory(rootCategory, category);
        if (cat != null) {
            return cat;
        }

        String subcategory = StringUtils.substringAfter(category, ":").stripLeading();
        category = StringUtils.substringBefore(category, ":").stripTrailing();

        cat = findCategory(rootCategory, category);
        if (cat == null) {
            cat = createCategory(rootCategory, category);
        }

        Objects.requireNonNull(cat);

        if (!subcategory.isEmpty()) {
            cat = createCategory(cat, subcategory);
        }

        return cat;
    }

    /**
     * Finds or creates a subcategory under the specified parent category.
     *
     * @param parentCategory The parent category under which the new category will be created.
     * @param category The name of the new category.
     * @param level The hierarchical level of the new category.
     * @return The newly created category.
     */
    public MnyCategory createCategory(MnyCategory parentCategory, String category, int level) {
        MnyCategory existing = findCategory(parentCategory, category);
        if (existing != null) {
            return existing;
        }

        MnyCategory cat = MnyCategory.createCategory(nextHcat, category, parentCategory.getId(), level);
        cat.postLoad(this);

        categories.put(cat.getId(), cat);
        nextHcat++;

        return cat;
    }

    /**
     * Creates a subcategory under the specified parent category.
     *
     * @param parentCategory The parent category under which the new category will be created.
     * @param category The name of the new category.
     * @return The newly created category.
     */
    public MnyCategory createCategory(MnyCategory parentCategory, String category) {
        return createCategory(parentCategory, category, parentCategory.getLevel() + 1);
    }

    /**
     * Creates a root category with the specified name.
     *
     * @param rootName The name of the root category.
     * @return The newly created root category.
     */
    public MnyCategory createRootCategory(String rootName) {
        MnyCategory cat = MnyCategory.createCategory(nextHcat, rootName, null, 0);
        cat.postLoad(this);

        categories.put(cat.getId(), cat);
        nextHcat++;

        return cat;
    }

    /**
     * Returns the DecimalFormat used for formatting amounts.
     *
     * @return The DecimalFormat instance.
     */
    public DecimalFormat getDecimalFormat() {
        return (DecimalFormat) decimalFormat.clone();
    }

    /**
     * Formats an amount as a string.
     *
     * @return The formatted amount as a string.
     * @see setAmountFormat
     */
    public String formatAmount(BigDecimal amt) {
        return decimalFormat.format(amt);
    }

    /**
     * Returns the set of options used to load this file.
     *
     * @return A copy of the set of load options.
     */
    public Set<LoadOption> getLoadOptions() {
        return Set.copyOf(loadOptions);
    }
}
