package io.github.lovette.outtamny.mnyobject;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Represents different types of accounts in the Money application.
 */
public enum MnyAccountType {
    BANK(0, "Bank", Classification.ASSET), // checking, savings
    CREDIT_CARD(1, "Credit Card", Classification.LIABILITY),
    CASH(2, "Cash or Other", Classification.ASSET),
    ASSET(3, "Asset", Classification.ASSET),
    LIABILITY(4, "Liability", Classification.LIABILITY),
    INVESTMENT(5, "Investment", Classification.ASSET),
    LOAN(6, "Loan", Classification.LIABILITY),
    // Internal types
    SWEEP(98, "Cash Sweep", Classification.ASSET), // related to investment account
    UNIDENTIFIED(99, "Unidentified", Classification.ASSET);

    // ------------------------------------------------------------------------
    // Classification

    public enum Classification {
        ASSET("Asset"),
        LIABILITY("Liability"),
        WATCH("Watch"); // "Investments to Watch"

        private final String name;

        Classification(String name) {
            this.name = name;
        }

        public String getName() {
            return name;
        }
    }

    // ------------------------------------------------------------------------
    // Properties

    private final int at; // ACCT.at
    private final String name;
    private final Classification classification;

    private static final Map<Integer, MnyAccountType> INT_TO_TYPE =
            Arrays.stream(values()).collect(Collectors.toUnmodifiableMap(MnyAccountType::getInt, Function.identity()));

    // ------------------------------------------------------------------------
    // Methods

    MnyAccountType(int accountType, String name, Classification classification) {
        this.at = accountType;
        this.name = name;
        this.classification = classification;
    }

    /**
     * Returns the AccountType corresponding to the given integer account type.
     * If the type is not recognized, it defaults to OTHER.
     *
     * @param at the integer account type value
     * @return the corresponding AccountType enum value
     */
    public static MnyAccountType of(int at) {
        return INT_TO_TYPE.getOrDefault(at, UNIDENTIFIED);
    }

    /**
     * Returns the AccountType corresponding to the given string account type.
     * If the type is not recognized, it defaults to UNIDENTIFIED.
     *
     * @param at the string representation of the account type
     * @return the corresponding AccountType enum value
     */
    public static MnyAccountType of(String at) {
        for (MnyAccountType type : values()) {
            if (type.getName().equalsIgnoreCase(at)) {
                return type;
            }
        }
        return UNIDENTIFIED;
    }

    /**
     * Returns the integer account type associated with this AccountType.
     *
     * @return the integer account type
     */
    public int getInt() {
        return at;
    }

    /**
     * Returns the name of this AccountType.
     *
     * @return the name of the account type
     */
    public String getName() {
        return name;
    }

    /**
     * Returns the classification of this AccountType.
     *
     * @return the classification (ASSET or LIABILITY)
     */
    public Classification getClassification() {
        return classification;
    }
}
