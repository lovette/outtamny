package io.github.lovette.outtamny.commands;

import static org.apache.commons.lang3.Validate.validState;

import io.github.lovette.outtamny.CommandBase.LowercaseEnumCandidates;
import io.github.lovette.outtamny.SharedUtils;
import io.github.lovette.outtamny.SharedUtils.Verbosity;
import io.github.lovette.outtamny.UserFacingException;
import io.github.lovette.outtamny.commands.OutputFilterOptions.FilterFlow;
import io.github.lovette.outtamny.mnyobject.MnyAccount;
import io.github.lovette.outtamny.mnyobject.MnyAccountType;
import io.github.lovette.outtamny.mnyobject.MnyCategory;
import io.github.lovette.outtamny.mnyobject.MnyFile;
import io.github.lovette.outtamny.mnyobject.MnyPayee;
import io.github.lovette.outtamny.mnyobject.MnySecurity;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SequencedSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import picocli.CommandLine.ArgGroup;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParseResult;
import picocli.CommandLine.Spec;

public class FilterOptionsMixin {
    @Spec(Spec.Target.MIXEE)
    @Nullable
    CommandSpec mixee;

    // ------------------------------------------------------------------------
    // Enums

    enum FilterAccountStatus {
        ALL,
        OPEN,
        CLOSED,
    }

    // Mirrors MnyAccountType
    public enum FilterAccountType {
        ASSET,
        BANK,
        CASH,
        CREDITCARD,
        INVESTMENT,
        LIABILITY,
        LOAN,
        SWEEP,
    }

    // Mirrors MnyAccountType.Classification
    public enum FilterAccountClass {
        ASSET,
        LIABILITY,
    }

    // ------------------------------------------------------------------------
    // Command line options and arguments

    @ArgGroup(heading = "%nFilter Options:%n", validate = false, order = 10)
    private FilterOptions filterOptions = new FilterOptions();

    static class FilterOptions {
        @Option(
                names = {"--field", "--fields"},
                paramLabel = "name",
                description =
                        "Show, add or remove output fields. Can be specified multiple times and use comma delimited values. Valid values are shown below.",
                split = ",",
                converter = SubcommandBase.TrimmingConverter.class, // Trim whitespace from split values
                order = 2)
        private SequencedSet<String> filterFields = new LinkedHashSet<>();

        @Option(
                names = {"--acct", "--account"},
                paramLabel = "name",
                description =
                        "Limit output to given account name or id. Can be specified multiple times. Prefix with '!' to exclude accounts.",
                split = ",",
                converter = SubcommandBase.TrimmingConverter.class, // Trim whitespace from split values
                order = 4)
        private Set<String> filterAccounts = new HashSet<>();

        @Option(
                names = {"--account-status"},
                paramLabel = "status",
                description =
                        "Filter accounts by status. Valid values: ${COMPLETION-CANDIDATES}. Default: ${DEFAULT-VALUE}",
                completionCandidates = FormatFilterAccountStatus.class,
                defaultValue = "open",
                order = 6)
        private FilterAccountStatus filterAccountStatus = FilterAccountStatus.OPEN;

        @Option(
                names = {"--account-type"},
                paramLabel = "type",
                description =
                        "Filter accounts by type. Valid values: ${COMPLETION-CANDIDATES}. Can be specified multiple times. Prefix with '!' to exclude accounts.",
                split = ",",
                converter = SubcommandBase.TrimmingConverter.class, // Trim whitespace from split values
                completionCandidates = FormatFilterAccountType.class,
                order = 8)
        private Set<String> filterAccountTypes = new HashSet<>(); // Will convert to FilterAccountType instances later

        @Option(
                names = {"--account-class", "--account-classification"},
                paramLabel = "class",
                description = "Filter accounts by account type classification. Valid values: ${COMPLETION-CANDIDATES}.",
                split = ",",
                converter = SubcommandBase.TrimmingConverter.class, // Trim whitespace from split values
                completionCandidates = FormatFilterAccountClass.class,
                order = 8)
        private Set<String> filterAccountClasses =
                new HashSet<>(); // Will convert to FilterAccountClass instances later

        @Option(
                names = {"--from", "--since"},
                paramLabel = "datespec",
                description = "Filter transactions from this date (inclusive). Format: YYYY-MM-DD, YYYY-MM, YYYY.",
                order = 10)
        @Nullable
        private String filterDateFromSpec;

        @Option(
                names = {"--to", "--until"},
                paramLabel = "datespec",
                description = "Filter transactions up to this date (inclusive). Format: YYYY-MM-DD, YYYY-MM, YYYY.",
                order = 12)
        @Nullable
        private String filterDateToSpec;

        @Option(
                names = {"--date", "--in"},
                paramLabel = "datespec",
                description = "Filter transactions on this date or period. Format: YYYY-MM-DD, YYYY-MM, YYYY.",
                order = 14)
        @Nullable
        private String filterDateSpec;

        @Option(
                names = {"--category", "--cat"},
                paramLabel = "name",
                description =
                        "Limit transactions to given category and its descendents, formatted as '[[TYPE:]CATEGORY:]SUBCATEGORY'. Each level is optional if name is unique. TYPE is 'income' or 'expense'. Can be specified multiple times. Prefix with '!' to exclude categories.",
                split = ",",
                converter = SubcommandBase.TrimmingConverter.class, // Trim whitespace from split values
                order = 16)
        private Set<String> filterCategories = new HashSet<>();

        @Option(
                names = {"--payee", "--pay"},
                paramLabel = "name",
                description =
                        "Limit transactions to given payee. Can be specified multiple times. Prefix with '!' to exclude payees.",
                split = ",",
                converter = SubcommandBase.TrimmingConverter.class, // Trim whitespace from split values
                order = 18)
        private Set<String> filterPayees = new HashSet<>();

        @Option(
                names = {"--security", "--sec"},
                paramLabel = "name",
                description =
                        "Limit transactions to given security. Can be specified multiple times. Prefix with '!' to exclude securities.",
                split = ",",
                converter = SubcommandBase.TrimmingConverter.class, // Trim whitespace from split values
                order = 20)
        private Set<String> filterSecurities = new HashSet<>();

        @Option(
                names = {"--flow"},
                paramLabel = "flow",
                description =
                        "Limit transactions to inflow/credits or outflow/debits. Valid values: ${COMPLETION-CANDIDATES}.",
                completionCandidates = FormatFilterFlow.class,
                order = 22)
        private OutputFilterOptions.FilterFlow filterFlow = OutputFilterOptions.FilterFlow.NET;

        @Option(
                names = {"--min-amount", "--amount-min"},
                paramLabel = "amount",
                description =
                        "Minimum absolute transaction amount (inclusive). Combine with '--flow' to limit transaction flow direction.",
                order = 24)
        @Nullable
        private BigDecimal filterAmountMin;

        @Option(
                names = {"--max-amount", "--amount-max"},
                paramLabel = "amount",
                description =
                        "Maximum absolute transaction amount (inclusive). Combine with '--flow' to limit transaction flow direction.",
                order = 26)
        @Nullable
        private BigDecimal filterAmountMax;

        @Option(
                names = "--include-watched",
                negatable = true,
                defaultValue = "false",
                description = "Include 'Investments to Watch' account in the output. Default: ${DEFAULT-VALUE}",
                order = 28)
        private boolean includeWatchedInvestments;

        @Option(
                names = {"--favorite"},
                description = "Include or exclude favorite accounts in the output.",
                negatable = true,
                defaultValue = Option.NULL_VALUE,
                order = 30)
        @Nullable
        private Boolean includeFavorite;

        @Option(
                names = {"--retirement"},
                description = "Include or exclude retirement accounts in the output.",
                negatable = true,
                defaultValue = Option.NULL_VALUE,
                order = 32)
        @Nullable
        private Boolean includeRetirement;

        @Option(
                names = {"--taxable"},
                description = "Include or exclude taxable accounts in the output.",
                negatable = true,
                defaultValue = Option.NULL_VALUE,
                order = 34)
        @Nullable
        private Boolean includeTaxable;
    }

    // ------------------------------------------------------------------------
    // Static classes

    static class FormatFilterAccountStatus extends LowercaseEnumCandidates<FilterAccountStatus> {
        FormatFilterAccountStatus() {
            super(FilterAccountStatus.class);
        }
    }

    static class FormatFilterFlow extends LowercaseEnumCandidates<OutputFilterOptions.FilterFlow> {
        FormatFilterFlow() {
            super(OutputFilterOptions.FilterFlow.class);
        }
    }

    static class FormatFilterAccountType extends LowercaseEnumCandidates<FilterAccountType> {
        FormatFilterAccountType() {
            super(FilterAccountType.class);
        }
    }

    static class FormatFilterAccountClass extends LowercaseEnumCandidates<FilterAccountClass> {
        FormatFilterAccountClass() {
            super(FilterAccountClass.class);
        }
    }

    // ------------------------------------------------------------------------
    // Properties

    Verbosity verbosityLevel = Verbosity.fromLevel(0);

    // ------------------------------------------------------------------------
    // Methods

    /**
     * Initializes the filter options mixin by validating and setting up necessary state.
     */
    public void init() {
        Objects.requireNonNull(mixee);

        // Same logic as CommandBase.getVerbosityLevel()
        boolean[] verboseOpt = mixee.findOption("verbose").getValue();
        this.verbosityLevel = Verbosity.fromLevel(verboseOpt.length);

        if (filterOptions.filterDateSpec != null) {
            if (filterOptions.filterDateFromSpec != null || filterOptions.filterDateToSpec != null) {
                throw new UserFacingException("Cannot specify '--date' with '--from' or '--to'");
            }

            filterOptions.filterDateFromSpec = filterOptions.filterDateSpec;
            filterOptions.filterDateToSpec = filterOptions.filterDateSpec;
        }

        if (filterOptions.filterFields.size() > 1) {
            // When the user specifies multiple fields, they may forget to indicate that subsequent fields should be
            // included. Technically, "--fields a,b" will result in only field "b" being output.
            // Build a new collection with "+" prepended to fields 1..n that don't already start with + or -.
            int i = 0;
            SequencedSet<String> newFields = LinkedHashSet.newLinkedHashSet(filterOptions.filterFields.size());
            for (String field : filterOptions.filterFields) {
                if (i > 0 && !field.startsWith("+") && !field.startsWith("-")) {
                    field = "+" + field;
                }
                newFields.add(field);
                i++;
            }

            filterOptions.filterFields = Collections.unmodifiableSequencedSet(new LinkedHashSet<>(newFields));
        }
    }

    /**
     * Returns the collection of accounts to output based on command line options.
     *
     * @param mnyFile the Money file instance.
     * @return an unmodifiable collection of accounts.
     */
    public Collection<MnyAccount> getAccountsToOutput(MnyFile mnyFile) {
        Objects.requireNonNull(mixee);

        // Add a sentinal value to distinguish between "no accounts match the filter" and "no filter specified".
        // For example, if there are no closed accounts, filtering by closed status would result in an empty set.
        final Integer sentinal = -1;

        ParseResult parse = mixee.commandLine().getParseResult();
        boolean explicitAccountStatus = parse.hasMatchedOption("--account-status");
        List<MnyAccount> accts = new ArrayList<>(mnyFile.getAccounts().stream().toList());

        if (!verbosityLevel.isAtLeast(Verbosity.DEBUG)) {
            accts.removeIf(acct -> acct.getId() == MnyAccount.DETACHED_ACCOUNT_ID);
            accts.removeIf(acct -> acct.getId() == MnyAccount.ORPHANED_ACCOUNT_ID);
        }

        if (!filterOptions.includeWatchedInvestments) {
            accts.removeIf(MnyAccount::isWatchAccount);
        }

        Set<Integer> includeAccountIds = HashSet.newHashSet(accts.size());
        Set<Integer> excludeAccountIds = HashSet.newHashSet(accts.size());
        Set<Integer> forceIncludeAccountIds = HashSet.newHashSet(accts.size());

        if (!filterOptions.filterAccounts.isEmpty()) {
            Set<String> includeNameOrIds = HashSet.newHashSet(accts.size());
            Set<String> excludeNameOrIds = HashSet.newHashSet(accts.size());

            // Separate include/exclude options
            for (String nameOrId : filterOptions.filterAccounts) {
                if (nameOrId.startsWith("!")) {
                    excludeNameOrIds.add(nameOrId.substring(1));
                } else {
                    includeNameOrIds.add(nameOrId);
                }
            }

            if (!includeNameOrIds.isEmpty()) {
                Collection<Integer> ids = getAccountsWithNameOrId(accts, includeNameOrIds);
                includeAccountIds.addAll(ids);
                forceIncludeAccountIds.addAll(ids);
            }
            if (!excludeNameOrIds.isEmpty()) {
                excludeAccountIds.addAll(getAccountsWithNameOrId(accts, excludeNameOrIds));
            }
        }

        if (!filterOptions.filterAccountClasses.isEmpty()) {
            Set<FilterAccountClass> includeClasses = EnumSet.noneOf(FilterAccountClass.class);
            Set<FilterAccountClass> excludeClasses = EnumSet.noneOf(FilterAccountClass.class);

            // Separate include/exclude options
            for (String at : filterOptions.filterAccountClasses) {
                try {
                    if (at.startsWith("!")) {
                        at = at.substring(1);
                        excludeClasses.add(FilterAccountClass.valueOf(at.toUpperCase()));
                    } else {
                        includeClasses.add(FilterAccountClass.valueOf(at.toUpperCase()));
                    }
                } catch (IllegalArgumentException e) {
                    String expected = Arrays.stream(FilterAccountClass.values())
                            .sorted()
                            .map(Enum::name)
                            .collect(Collectors.joining(", "));
                    String err =
                            "Invalid value for option '--account-classification': expected one of [%s] (case-insensitive) but was '%s'. "
                                    .formatted(expected, at);
                    throw new UserFacingException(err, e);
                }
            }

            if (!includeClasses.isEmpty()) {
                includeAccountIds.add(sentinal);
                includeAccountIds.addAll(getAccountsWithClass(accts, includeClasses));
            }
            if (!excludeClasses.isEmpty()) {
                excludeAccountIds.addAll(getAccountsWithClass(accts, excludeClasses));
            }
        }

        if (!filterOptions.filterAccountTypes.isEmpty()) {
            Set<FilterAccountType> includeTypes = EnumSet.noneOf(FilterAccountType.class);
            Set<FilterAccountType> excludeTypes = EnumSet.noneOf(FilterAccountType.class);

            // Separate include/exclude options
            for (String at : filterOptions.filterAccountTypes) {
                try {
                    if (at.startsWith("!")) {
                        at = at.substring(1);
                        excludeTypes.add(FilterAccountType.valueOf(at.toUpperCase()));
                    } else {
                        includeTypes.add(FilterAccountType.valueOf(at.toUpperCase()));
                    }
                } catch (IllegalArgumentException e) {
                    String expected = Arrays.stream(FilterAccountType.values())
                            .sorted()
                            .map(Enum::name)
                            .collect(Collectors.joining(", "));
                    String err =
                            "Invalid value for option '--account-type': expected one of [%s] (case-insensitive) but was '%s'. "
                                    .formatted(expected, at);
                    throw new UserFacingException(err, e);
                }
            }

            if (!includeTypes.isEmpty()) {
                includeAccountIds.add(sentinal);
                includeAccountIds.addAll(getAccountsWithType(accts, includeTypes));
            }
            if (!excludeTypes.isEmpty()) {
                excludeAccountIds.addAll(getAccountsWithType(accts, excludeTypes));
            }
        }

        switch (filterOptions.filterAccountStatus) {
            case OPEN:
                if (explicitAccountStatus) {
                    // User explicitly asked to include open accounts.
                    includeAccountIds.add(sentinal);
                    includeAccountIds.addAll(getAccountsWithStatus(accts, FilterAccountStatus.OPEN));
                } else {
                    // The default is to only consider open accounts.
                    excludeAccountIds.addAll(getAccountsWithStatus(accts, FilterAccountStatus.CLOSED));
                }
                break;
            case CLOSED:
                includeAccountIds.add(sentinal);
                includeAccountIds.addAll(getAccountsWithStatus(accts, FilterAccountStatus.CLOSED));
                break;
            case ALL:
                break;
        }

        if (filterOptions.includeFavorite != null) {
            List<Integer> favorites = accts.stream()
                    .filter(MnyAccount::isFavorite)
                    .map(MnyAccount::getId)
                    .toList();

            if (Boolean.TRUE.equals(filterOptions.includeFavorite)) {
                includeAccountIds.add(sentinal);
                includeAccountIds.addAll(favorites);
            } else {
                excludeAccountIds.addAll(favorites);
            }
        }

        if (filterOptions.includeRetirement != null) {
            List<Integer> retirement = accts.stream()
                    .filter(MnyAccount::isRetirement)
                    .map(MnyAccount::getId)
                    .toList();

            if (Boolean.TRUE.equals(filterOptions.includeRetirement)) {
                includeAccountIds.add(sentinal);
                includeAccountIds.addAll(retirement);
            } else {
                excludeAccountIds.addAll(retirement);
            }
        }

        if (filterOptions.includeTaxable != null) {
            List<Integer> taxable = accts.stream()
                    .filter(MnyAccount::isTaxable)
                    .map(MnyAccount::getId)
                    .toList();

            if (Boolean.TRUE.equals(filterOptions.includeTaxable)) {
                includeAccountIds.add(sentinal);
                includeAccountIds.addAll(taxable);
            } else {
                excludeAccountIds.addAll(taxable);
            }
        }

        if (includeAccountIds.isEmpty()) {
            // No filter criteria means all accounts are included
            includeAccountIds.addAll(accts.stream().map(MnyAccount::getId).toList());
        }

        includeAccountIds.remove(sentinal);
        includeAccountIds.removeAll(excludeAccountIds);

        // Explicitly referenced accounts are always included even if they are excluded by other filters.
        includeAccountIds.addAll(forceIncludeAccountIds);

        if (includeAccountIds.isEmpty()) {
            throw new UserFacingException("No accounts match all filter criteria.");
        }

        accts = new ArrayList<>(includeAccountIds.size());
        for (Integer hacct : includeAccountIds) {
            accts.add(mnyFile.getAccount(hacct));
        }

        accts.sort(null);

        return Collections.unmodifiableCollection(accts);
    }

    /**
     * Returns the IDs of the accounts that match the specified names or IDs.
     *
     * @param accts The collection of accounts to search.
     * @param filterNamesAndIds The collection of names or IDs to match.
     * @return The IDs of the accounts that match the specified names or IDs.
     * @throws UserFacingException if any include referenced name or ID is not a known account.
     */
    private static Collection<Integer> getAccountsWithNameOrId(
            Collection<MnyAccount> accts, Collection<String> filterNamesAndIds) {

        validState(!filterNamesAndIds.isEmpty(), "Name or ID filter must not be empty.");

        Set<Integer> matchingIds = HashSet.newHashSet(filterNamesAndIds.size());

        List<String> accountNames = accts.stream().map(MnyAccount::getName).toList();
        List<String> accountIds =
                accts.stream().map(MnyAccount::getId).map(String::valueOf).toList();

        List<String> namesAndIds = Stream.concat(accountIds.stream(), accountNames.stream())
                .collect(Collectors.toCollection(ArrayList::new));

        SharedUtils.validateAndFilterList(namesAndIds, filterNamesAndIds, "No such account.");

        for (String nameOrId : namesAndIds) {
            matchingIds.add(getAccountByNameOrId(accts, nameOrId).getId());
        }

        return Collections.unmodifiableCollection(matchingIds);
    }

    /**
     * Returns the account with the specified name.
     *
     * @param name The name of the account to retrieve. May be a numeric string representing the account ID.
     * @return The account with the specified name.
     * @throws IllegalStateException if the account is not found.
     */
    private static MnyAccount getAccountByNameOrId(Collection<MnyAccount> accounts, String name) {
        Integer hacct = (!name.isEmpty() && name.chars().allMatch(Character::isDigit)) ? Integer.valueOf(name) : null;

        if (hacct != null) {
            for (MnyAccount acct : accounts) {
                if (acct.getId() == hacct) {
                    return acct;
                }
            }
        }

        for (MnyAccount acct : accounts) {
            if (acct.getName().equals(name)) {
                return acct;
            }
        }

        throw new IllegalStateException("No such account: '" + name + "'");
    }

    /**
     * Get the IDs of the accounts that match the specified account types.
     *
     * @param accts the collection of accounts to filter.
     * @param filterTypes the account types to filter by.
     * @return an unmodifiable collection of account IDs that match the specified types.
     */
    private static Collection<Integer> getAccountsWithType(
            Collection<MnyAccount> accts, Collection<FilterAccountType> filterTypes) {

        validState(!filterTypes.isEmpty(), "Filter types must not be empty.");

        Set<MnyAccountType> filterAccountTypesSet = EnumSet.noneOf(MnyAccountType.class);

        for (FilterAccountType filterAccountType : filterTypes) {
            filterAccountTypesSet.add(
                    switch (filterAccountType) {
                        case ASSET -> MnyAccountType.ASSET;
                        case BANK -> MnyAccountType.BANK;
                        case CASH -> MnyAccountType.CASH;
                        case CREDITCARD -> MnyAccountType.CREDIT_CARD;
                        case INVESTMENT -> MnyAccountType.INVESTMENT;
                        case LIABILITY -> MnyAccountType.LIABILITY;
                        case LOAN -> MnyAccountType.LOAN;
                        case SWEEP -> MnyAccountType.SWEEP;
                    });
        }

        Set<Integer> matchingIds = HashSet.newHashSet(accts.size());
        for (MnyAccount acct : accts) {
            if (filterAccountTypesSet.contains(acct.getAccountType())) {
                matchingIds.add(acct.getId());
            }
        }

        return Collections.unmodifiableCollection(matchingIds);
    }

    /**
     * Get the IDs of the accounts that match the specified account types.
     *
     * @param accts the collection of accounts to filter.
     * @param filterClasses the account types to filter by.
     * @return an unmodifiable collection of account IDs that match the specified types.
     */
    private static Collection<Integer> getAccountsWithClass(
            Collection<MnyAccount> accts, Collection<FilterAccountClass> filterClasses) {

        validState(!filterClasses.isEmpty(), "Filter classes must not be empty.");

        Set<MnyAccountType.Classification> mnyClassificationsSet = EnumSet.noneOf(MnyAccountType.Classification.class);

        for (FilterAccountClass cls : filterClasses) {
            mnyClassificationsSet.add(
                    switch (cls) {
                        case ASSET -> MnyAccountType.Classification.ASSET;
                        case LIABILITY -> MnyAccountType.Classification.LIABILITY;
                    });
        }

        Set<Integer> matchingIds = HashSet.newHashSet(accts.size());
        for (MnyAccount acct : accts) {
            if (mnyClassificationsSet.contains(acct.getAccountType().getClassification())) {
                matchingIds.add(acct.getId());
            }
        }

        return Collections.unmodifiableCollection(matchingIds);
    }

    /**
     * Get the IDs of the accounts that match the specified account status.
     *
     * @param accts the collection of accounts to filter.
     * @param accountStatus the account status to filter by.
     * @return an unmodifiable collection of account IDs that match the specified status.
     */
    private static Collection<Integer> getAccountsWithStatus(
            Collection<MnyAccount> accts, FilterAccountStatus accountStatus) {

        Set<Integer> matchingIds = HashSet.newHashSet(accts.size());

        for (MnyAccount acct : accts) {
            int hacct = acct.getId();
            switch (accountStatus) {
                case OPEN:
                    if (!acct.isClosed()) {
                        matchingIds.add(hacct);
                    }
                    break;
                case CLOSED:
                    if (acct.isClosed()) {
                        matchingIds.add(hacct);
                    }
                    break;
                case ALL:
                    throw new IllegalArgumentException("Cannot filter by account status 'ALL'");
            }
        }

        return Collections.unmodifiableCollection(matchingIds);
    }

    /**
     * Get the IDs of the categories that match the filter criteria.
     *
     * @param mnyFile the Money file instance.
     * @param descendants if true, include all descendant categories of the matched categories.
     * @return an unmodifiable collection of category IDs, or null if no filter is applied
     */
    @Nullable
    public Set<Integer> getFilterCategories(MnyFile mnyFile, boolean descendants) {
        if (filterOptions.filterCategories.isEmpty()) {
            return null;
        }

        Collection<MnyCategory> categories = mnyFile.getCategories();
        Set<Integer> categoryIds = HashSet.newHashSet(categories.size());
        Set<Integer> includeIds = HashSet.newHashSet(filterOptions.filterCategories.size());
        Set<Integer> excludeIds = HashSet.newHashSet(filterOptions.filterCategories.size());

        for (MnyCategory category : categories) {
            int hcat = category.getId();
            categoryIds.add(hcat);
        }

        for (String categoryName : filterOptions.filterCategories) {
            if (categoryName.isBlank()) {
                String err =
                        "There is a problem with '--category': '%s': %s".formatted(categoryName, "cannot be blank");
                throw new UserFacingException(err);
            }

            boolean isNegated = false;

            if (categoryName.startsWith("!")) {
                categoryName = categoryName.substring(1);
                isNegated = true;
            }

            List<Integer> searchIds = mnyFile.findCategories(categoryName);

            if (searchIds == null) {
                String err =
                        "There is a problem with '--category': '%s': %s".formatted(categoryName, "No such category.");
                throw new UserFacingException(err);
            }

            if (searchIds.size() > 1) {
                List<String> choiceNames = new ArrayList<>(searchIds.size());
                for (Integer id : searchIds) {
                    MnyCategory c = mnyFile.getCategory(id);
                    Objects.requireNonNull(c);
                    choiceNames.add(c.getFullName());
                }

                String choices = String.join("' or '", choiceNames);
                String err = "There is a problem with '--category': '%s' is ambiguous. Did you mean: '%s'?"
                        .formatted(categoryName, choices);
                throw new UserFacingException(err);
            }

            MnyCategory foundCategory = mnyFile.getCategory(searchIds.get(0));

            Set<Integer> addToCategoryIds = (isNegated) ? excludeIds : includeIds;
            addToCategoryIds.add(foundCategory.getId());
            if (descendants) {
                addToCategoryIds.addAll(mnyFile.enumDescendants(foundCategory, true));
            }
        }

        if (!excludeIds.isEmpty()) {
            if (includeIds.isEmpty()) {
                includeIds.addAll(categoryIds);
            }
            includeIds.removeAll(excludeIds);
        }

        if (includeIds.isEmpty()) {
            throw new UserFacingException("No categories are selected.");
        }

        return Collections.unmodifiableSet(includeIds);
    }

    /**
     * Returns the set of load options required based on the current filter options.
     *
     * @return A set of load options to be used when loading the Money file.
     */
    public Set<MnyFile.LoadOption> getLoadOptions() {
        Set<MnyFile.LoadOption> toLoad = EnumSet.noneOf(MnyFile.LoadOption.class);

        // Always load accounts.
        toLoad.add(MnyFile.LoadOption.ACCOUNTS);

        if (!filterOptions.filterCategories.isEmpty()) {
            toLoad.add(MnyFile.LoadOption.CATEGORIES);
        }

        if (!filterOptions.filterPayees.isEmpty()) {
            toLoad.add(MnyFile.LoadOption.PAYEES);
        }

        if (!filterOptions.filterSecurities.isEmpty()
                || filterOptions.filterDateFromSpec != null
                || filterOptions.filterDateToSpec != null) {
            toLoad.add(MnyFile.LoadOption.TRNS);
        }

        return toLoad;
    }

    /**
     * Checks if there are any filter fields specified.
     *
     * @return true if there are filter fields, false otherwise.
     */
    public boolean hasFilterFields() {
        return !filterOptions.filterFields.isEmpty();
    }

    /**
     * Returns the collection of filter fields.
     *
     * @return An unmodifiable collection of filter fields.
     */
    public Collection<String> getFilterFields() {
        return Collections.unmodifiableCollection(filterOptions.filterFields);
    }

    /**
     * Returns the filter "from" date specification.
     *
     * @return The filter "from" date specification, or null if not set.
     */
    @Nullable
    public String getFilterDateFromSpec() {
        return filterOptions.filterDateFromSpec;
    }

    /**
     * Returns the filter "to" date specification.
     *
     * @return The filter "to" date specification, or null if not set.
     */
    @Nullable
    public String getFilterDateToSpec() {
        return filterOptions.filterDateToSpec;
    }

    /**
     * Returns the filter flow option.
     *
     * @return The filter flow option.
     */
    public FilterFlow getFilterFlow() {
        if (filterOptions.filterFlow == FilterFlow.CREDITS) {
            filterOptions.filterFlow = FilterFlow.INFLOW;
        }
        if (filterOptions.filterFlow == FilterFlow.DEBITS) {
            filterOptions.filterFlow = FilterFlow.OUTFLOW;
        }

        return filterOptions.filterFlow;
    }

    /**
     * Applies the filter options to the given output filter options instance.
     *
     * @param mnyFile The Money file instance.
     * @param opts The output filter options instance.
     */
    public void applyFilterOptions(MnyFile mnyFile, OutputFilterOptions opts) {
        opts.setFilterDates(filterOptions.filterDateFromSpec, filterOptions.filterDateToSpec);
        opts.setFilterFields(getFilterFields());
        opts.setFilterCategories(getFilterCategories(mnyFile, true));
        opts.setFilterPayees(getFilterPayees(mnyFile));
        opts.setFilterSecurities(getFilterSecurities(mnyFile));
        opts.setFilterFlow(getFilterFlow());
        opts.setFilterAmounts(filterOptions.filterAmountMin, filterOptions.filterAmountMax);
    }

    /**
     * Returns the set of filter security IDs based on the filter options.
     *
     * @param mnyFile The Money file instance.
     * @return The set of filter security IDs, or null if no filter is applied.
     */
    @Nullable
    public Set<Integer> getFilterSecurities(MnyFile mnyFile) {
        if (filterOptions.filterSecurities.isEmpty()) {
            return null;
        }

        Collection<MnySecurity> securities = mnyFile.getSecurities();
        Set<Integer> securityIds = HashSet.newHashSet(securities.size());
        Map<String, List<Integer>> securityNameToIds = HashMap.newHashMap(securities.size());
        Set<Integer> includeIds = HashSet.newHashSet(filterOptions.filterSecurities.size());
        Set<Integer> excludeIds = HashSet.newHashSet(filterOptions.filterSecurities.size());

        for (MnySecurity security : securities) {
            int hpay = security.getId();
            securityIds.add(hpay);
            securityNameToIds
                    .computeIfAbsent(security.getName().toLowerCase(), k -> new ArrayList<>())
                    .add(hpay);
        }

        for (String securityName : filterOptions.filterSecurities) {
            if (securityName.isBlank()) {
                String err =
                        "There is a problem with '--security': '%s': %s".formatted(securityName, "cannot be blank");
                throw new UserFacingException(err);
            }

            boolean isNegated = false;

            if (securityName.startsWith("!")) {
                securityName = securityName.substring(1);
                isNegated = true;
            }

            String securityNameLC = securityName.toLowerCase();
            List<Integer> searchIds = securityNameToIds.get(securityNameLC);

            if (searchIds == null || searchIds.isEmpty()) {
                // Prefix match if no exact match is found
                searchIds = new ArrayList<>();
                for (Map.Entry<String, List<Integer>> entry : securityNameToIds.entrySet()) {
                    if (entry.getKey().startsWith(securityNameLC)) {
                        searchIds.addAll(entry.getValue());
                    }
                }
            }

            if (searchIds.isEmpty()) {
                String err =
                        "There is a problem with '--security': '%s': %s".formatted(securityName, "No such security.");
                throw new UserFacingException(err);
            }

            if (searchIds.size() > 1) {
                List<String> choiceNames = new ArrayList<>(searchIds.size());
                for (Integer id : searchIds) {
                    MnySecurity p = mnyFile.getSecurity(id);
                    Objects.requireNonNull(p);
                    choiceNames.add(p.getName());
                }

                String choices = String.join("' or '", choiceNames);
                String err = "There is a problem with '--security': '%s' is ambiguous. Did you mean: '%s'?"
                        .formatted(securityName, choices);
                throw new UserFacingException(err);
            }

            MnySecurity foundSecurity = mnyFile.getSecurity(searchIds.get(0));

            Set<Integer> addToSecurityIds = (isNegated) ? excludeIds : includeIds;
            addToSecurityIds.add(foundSecurity.getId());
        }

        if (!excludeIds.isEmpty()) {
            if (includeIds.isEmpty()) {
                includeIds.addAll(securityIds);
            }
            includeIds.removeAll(excludeIds);
        }

        if (includeIds.isEmpty()) {
            throw new UserFacingException("No securities are selected.");
        }

        return Collections.unmodifiableSet(includeIds);
    }

    /**
     * Returns the set of filter payee IDs based on the filter options.
     *
     * @param mnyFile The Money file instance.
     * @return The set of filter payee IDs, or null if no filter is applied.
     */
    @Nullable
    public Set<Integer> getFilterPayees(MnyFile mnyFile) {
        if (filterOptions.filterPayees.isEmpty()) {
            return null;
        }

        Collection<MnyPayee> payees = mnyFile.getPayees();
        Set<Integer> payeeIds = HashSet.newHashSet(payees.size());
        Map<String, List<Integer>> payeeNameToIds = HashMap.newHashMap(payees.size());
        Set<Integer> includeIds = HashSet.newHashSet(filterOptions.filterPayees.size());
        Set<Integer> excludeIds = HashSet.newHashSet(filterOptions.filterPayees.size());

        for (MnyPayee payee : payees) {
            int hpay = payee.getId();
            payeeIds.add(hpay);
            payeeNameToIds
                    .computeIfAbsent(payee.getName().toLowerCase(), k -> new ArrayList<>())
                    .add(hpay);
        }

        for (String payeeName : filterOptions.filterPayees) {
            if (payeeName.isBlank()) {
                String err = "There is a problem with '--payee': '%s': %s".formatted(payeeName, "cannot be blank");
                throw new UserFacingException(err);
            }

            boolean isNegated = false;

            if (payeeName.startsWith("!")) {
                payeeName = payeeName.substring(1);
                isNegated = true;
            }

            String payeeNameLC = payeeName.toLowerCase();
            List<Integer> searchIds = payeeNameToIds.get(payeeNameLC);

            if (searchIds == null || searchIds.isEmpty()) {
                // Prefix match if no exact match is found
                searchIds = new ArrayList<>();
                for (Map.Entry<String, List<Integer>> entry : payeeNameToIds.entrySet()) {
                    if (entry.getKey().startsWith(payeeNameLC)) {
                        searchIds.addAll(entry.getValue());
                    }
                }
            }

            if (searchIds.isEmpty()) {
                String err = "There is a problem with '--payee': '%s': %s".formatted(payeeName, "No such payee.");
                throw new UserFacingException(err);
            }

            if (searchIds.size() > 1) {
                List<String> choiceNames = new ArrayList<>(searchIds.size());
                for (Integer id : searchIds) {
                    MnyPayee p = mnyFile.getPayee(id);
                    Objects.requireNonNull(p);
                    choiceNames.add(p.getName());
                }

                String choices = String.join("' or '", choiceNames);
                String err = "There is a problem with '--payee': '%s' is ambiguous. Did you mean: '%s'?"
                        .formatted(payeeName, choices);
                throw new UserFacingException(err);
            }

            MnyPayee foundPayee = mnyFile.getPayee(searchIds.get(0));

            Set<Integer> addToPayeeIds = (isNegated) ? excludeIds : includeIds;
            addToPayeeIds.add(foundPayee.getId());
        }

        if (!excludeIds.isEmpty()) {
            if (includeIds.isEmpty()) {
                includeIds.addAll(payeeIds);
            }
            includeIds.removeAll(excludeIds);
        }

        if (includeIds.isEmpty()) {
            throw new UserFacingException("No payees are selected.");
        }

        return Collections.unmodifiableSet(includeIds);
    }
}
