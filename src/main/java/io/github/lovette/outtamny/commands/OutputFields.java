package io.github.lovette.outtamny.commands;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;

/**
 * Contains constants for JSON field names used in the output.
 * Provides utility methods to convert JSON field names to CSV column names.
 */
public final class OutputFields {
    // ------------------------------------------------------------------------
    // Account

    public static final class Account {
        public static final String ID = "accountId";
        public static final String NAME = "accountName";
        public static final String ACCOUNT_TYPE = "accountType";
        public static final String OPENING_AMOUNT = "openingBalance";
        public static final String BALANCE = "currentBalance";
        public static final String RELATED_ACCOUNT_TYPE = "relatedType";
        public static final String RELATED_ACCOUNT = "relatedAccount";
        public static final String STATUS = "status";
        public static final String CLASSIFICATION = "classification";

        private Account() {}
    }

    // ------------------------------------------------------------------------
    // Category

    public static final class Category {
        public static final String ID = "categoryId";
        public static final String NAME_SZ = "categoryName";
        public static final String LEVEL = "level";
        public static final String PARENT_SZ = "parentName";
        public static final String FULLNAME = "category";
        public static final String AMOUNT_SZ = "amount";

        private Category() {}
    }

    // ------------------------------------------------------------------------
    // Transaction

    public static final class Trn {
        public static final String ACCT_ID = "accountId";
        public static final String ACCT_NAME = "account";
        public static final String AMOUNT = "amount";
        public static final String BALANCE = "balance";
        public static final String PAYEE = "payee";
        public static final String CHECK_NUM = "num";
        public static final String DATE_SZ = "date";
        public static final String MEMO = "memo";
        public static final String CATEGORY_FULLNAME = "category";
        public static final String INV_NAME = "investment";
        public static final String INV_ACT_SZ = "activity";
        public static final String INV_QTY_SZ = "quantity";
        public static final String INV_PRICE_SZ = "price";
        public static final String INV_AMOUNT_SZ = "total"; // AMOUNT with different label

        private Trn() {}
    }

    // ------------------------------------------------------------------------
    // Payee

    public static final class Payee {
        public static final String ID = "payeeId";
        public static final String NAME = "payee";
        public static final String AMOUNT_SZ = "total";

        private Payee() {}
    }

    // ------------------------------------------------------------------------
    // Pivot

    public static final String FIELD_PIVOT_TOTAL = "total";
    public static final String FIELD_PIVOT_TOTAL_ROW_NAME = "Grand Total";

    // ------------------------------------------------------------------------

    private OutputFields() {
        // Nothing to do
    }

    /**
     * Converts a JSON field name to a CSV column name.
     *
     * Reverse the conversation with:
     * CaseUtils.toCamelCase("csv_column_name", false, '_');
     * But beware only call CaseUtils.toCamelCase when the string actually contains '_',
     * because calling it on an already-camelCase string like "openingBalance"
     * without a delimiter will lowercase the middle 'B' to "openingbalance".
     *
     * @param jsonField The JSON field name to convert.
     * @return The corresponding CSV column name.
     */
    public static String csv(String jsonField) {
        return String.join("_", StringUtils.splitByCharacterTypeCamelCase(jsonField))
                .toLowerCase(Locale.ROOT);
    }

    /**
     * Converts a map of JSON field names to CSV column names.
     *
     * @param jsonFields The map of JSON field names to convert.
     * @return An unmodifable map of CSV column names corresponding to the JSON field names.
     */
    public static Map<String, String> csv(Map<String, String> jsonFields) {
        Map<String, String> csvFields = HashMap.newHashMap(jsonFields.size());
        for (Map.Entry<String, String> entry : jsonFields.entrySet()) {
            csvFields.put(entry.getKey(), csv(entry.getValue()));
        }
        return Collections.unmodifiableMap(csvFields);
    }
}
