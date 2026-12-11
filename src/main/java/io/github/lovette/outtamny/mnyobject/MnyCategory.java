package io.github.lovette.outtamny.mnyobject;

import static org.apache.commons.lang3.Validate.validState;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.github.spannm.jackcess.Column;
import io.github.spannm.jackcess.Database;
import io.github.spannm.jackcess.Row;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.builder.ToStringBuilder;
import org.apache.commons.lang3.builder.ToStringStyle;
import org.jspecify.annotations.Nullable;

public class MnyCategory extends MnyObject implements Comparable<MnyCategory> {

    // ------------------------------------------------------------------------
    // CreateCategoryArgs

    public record CreateCategoryArgs(String rootName, String category)
            implements IMnyFile.CreateObjectArgs<MnyCategory> {
        @Override
        public Class<MnyCategory> getTargetType() {
            return MnyCategory.class;
        }
    }

    // ------------------------------------------------------------------------
    // Static properties

    public static final String TABLE_NAME = "CAT";

    // Default topmost categories
    public static final String CATEGORY_EXPENSE = "Expense";
    public static final String CATEGORY_INCOME = "Income";

    // Ephemeral topmost categories to collect transfers
    public static final String CATEGORY_TRANSFER = "Transfer";
    public static final String CATEGORY_INVESTMENT = "Investment";

    public static final String CATEGORY_BUY_INVESTMENT = "Buy Investment/CD";
    public static final String CATEGORY_PRINCIPAL_TRANSFER = "Principal Transfer";
    public static final String CATEGORY_TRANSFER_FROM = "Transfer From";
    public static final String CATEGORY_TRANSFER_TO = "Transfer To";
    public static final String CATEGORY_UNASSIGNED = "Unassigned";
    public static final String CATEGORY_UNASSIGNED_SPLIT = "Unassigned Split Balance";

    // Fields from the Money database schema.
    public static final String FIELD_HCAT = "hcat";
    public static final String FIELD_LEVEL = "nLevel";
    public static final String FIELD_NAME_SZ = "szFull";
    public static final String FIELD_PARENT = "hcatParent";

    // Extra fields added to hold additional details.
    public static final String FIELD_AMOUNT = "amt";
    public static final String FIELD_AMOUNT_SZ = "szAmt";
    public static final String FIELD_CHILD_COUNT = "childCount";
    public static final String FIELD_EPHEMERAL = "_eph";
    public static final String FIELD_PARENT_SZ = "hcatParent_szFull";
    public static final String FIELD_QUALIFIED = "hcat_szQualified";

    // Fields from the Money database schema.
    // Initialized by 'initSchemaFields'
    private static List<String> SCHEMA_FIELDS = Collections.emptyList();

    // Extra fields added to hold additional details.
    private static List<String> EXTRA_FIELDS = List.of(
            FIELD_AMOUNT, // total
            FIELD_AMOUNT_SZ,
            FIELD_PARENT_SZ,
            FIELD_EPHEMERAL,
            FIELD_QUALIFIED);

    private static final Map<String, @Nullable String> EXTRA_FIELDS_INIT = Collections.unmodifiableMap(
            EXTRA_FIELDS.stream().collect(HashMap::new, (map, key) -> map.put(key, null), Map::putAll));

    // ------------------------------------------------------------------------
    // Methods

    public MnyCategory(Row row) {
        super(row);
    }

    public MnyCategory(Map<String, Object> map) {
        super(map);
    }

    @Override
    public void init() {
        initExtraFields(EXTRA_FIELDS_INIT);
    }

    @Override
    protected void postLoad(IMnyFile mnyFile) {
        qualifyName(mnyFile);
    }

    @Override
    protected void validateState(IMnyFile mnyFile) {
        // Sanity check our understanding of the schema
    }

    @Override
    public int getId() {
        Integer hcat = getInt(FIELD_HCAT);
        Objects.requireNonNull(hcat, "Category 'hcat' is null");
        return hcat;
    }

    // #region Comparable and Object overrides

    @Override
    public int compareTo(MnyCategory other) {
        if (getId() == other.getId()) {
            return 0;
        }

        if (getParentId() == null) {
            if (other.getParentId() == null) {
                return getName().compareTo(other.getName()); // both are root
            }
            return -1; // Roots come before all others
        }

        if (other.getParentId() == null) {
            return 1; // All others come after roots
        }

        int cmp;

        // After postLoad we can sort each category followed by its subcategory alphabetically.
        // Otherwise sort by level so names can be qualified correctly!
        if (getString(FIELD_QUALIFIED) != null && other.getString(FIELD_QUALIFIED) != null) {
            cmp = getFullName().compareTo(other.getFullName());
        } else {
            cmp = getLevel().compareTo(other.getLevel());
        }

        if (cmp != 0) {
            return cmp;
        }

        return Integer.compare(getId(), other.getId());
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        MnyCategory other = (MnyCategory) obj;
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
                .append(FIELD_HCAT, getId())
                .append(FIELD_NAME_SZ, getName())
                .toString();
    }

    // #endregion

    /**
     * Sets the qualified name of the category based on its parent category.
     *
     * @param mnyFile Money file instance interface.
     */
    protected void qualifyName(IMnyFile mnyFile) {
        String qualified = getName();

        Integer hcatParent = getParentId();
        if (hcatParent != null) {
            MnyCategory parent = mnyFile.getObjectById(MnyCategory.class, hcatParent);
            put(FIELD_PARENT_SZ, parent.getName());
            qualified = qualify(parent.getFullName(), qualified);
        }

        put(FIELD_QUALIFIED, qualified);
    }

    /**
     * Sets the name and qualified name for the category.
     * This is only used for reports.
     *
     * @param mnyFile Money file instance interface.
     * @param name the name to set for the category
     */
    public void setName(IMnyFile mnyFile, String name) {
        put(FIELD_NAME_SZ, name);
        qualifyName(mnyFile);
    }

    /**
     * Returns the full name of the category.
     *
     * @return the category name
     * @throws IllegalStateException if the category name is null
     */
    public String getName() {
        String name = getString(FIELD_NAME_SZ);
        Objects.requireNonNull(name, "Category '" + FIELD_NAME_SZ + "' is null");
        return name;
    }

    /**
     * Returns the qualified name of the category.
     *
     * Name is not fully qualified until after 'postLoad'.
     *
     * @return the qualified name, or null if not set
     */
    public String getFullName() {
        String name = getString(FIELD_QUALIFIED);
        Objects.requireNonNull(name, "Category '" + FIELD_QUALIFIED + "' is null");
        return name;
    }

    /**
     * Returns the qualified name of the category without the topmost part.
     *
     * For example, if the qualified name is "EXPENSE : Bills : Electricity", this method will return "Bills : Electricity".
     *
     * @return the qualified name without the topmost part
     */
    public String getQualifiedNameWithoutTopmost() {
        String name = getString(FIELD_QUALIFIED);
        Objects.requireNonNull(name, "Category '" + FIELD_QUALIFIED + "' is null");
        String catsubcat = StringUtils.substringAfter(name, ":");
        validState(!catsubcat.isEmpty(), "Category '%s' has no topmost part", name);
        return catsubcat;
    }

    /**
     * Returns the level of the category.
     *
     * 0=root (EXPENSE, INCOME)
     * 1=first-level subcategory (EXPENSE : Bills)
     * 2=second-level subcategory (EXPENSE : Bills : Electricity)
     *
     * @return the category level
     */
    public Integer getLevel() {
        Integer level = getInt(FIELD_LEVEL);
        Objects.requireNonNull(level, "Category '" + FIELD_LEVEL + "' is null");
        return level;
    }

    /**
     * Returns the ID of the parent category, if any.
     *
     * @return the parent category ID, or null if there is no parent
     */
    @Nullable
    public Integer getParentId() {
        return getInt(FIELD_PARENT);
    }

    /**
     * Increments the child count for this category.
     */
    public void addChild() {
        put(FIELD_CHILD_COUNT, getChildCount() + 1);
    }

    /**
     * Returns the number of child categories for this category.
     *
     * @return The number of child categories.
     */
    public int getChildCount() {
        return (Integer) getOrDefault(FIELD_CHILD_COUNT, 0);
    }

    /**
     * Initializes MnyCategory schema fields with all CAT table columns.
     *
     * @param db The database containing the category table.
     * @throws IOException if an I/O error occurs.
     */
    public static final void initSchemaFields(Database db) throws IOException {
        SCHEMA_FIELDS = db.getTable(TABLE_NAME).getColumns().stream()
                .map(Column::getName)
                .toList();
    }

    /**
     * Returns the list of schema fields for all categories.
     *
     * @return The list of schema fields.
     */
    public static Collection<String> getSchemaFields() {
        return Collections.unmodifiableCollection(SCHEMA_FIELDS);
    }

    /**
     * Returns the list of extra fields for all categories.
     *
     * @return The list of extra fields.
     */
    public static Collection<String> getExtraFields() {
        return Collections.unmodifiableCollection(EXTRA_FIELDS);
    }

    /**
     * Creates a new category instance.
     *
     * The returned instance will not be fully initialized until after 'postLoad' is called.
     *
     * @param hcat The ID of the category.
     * @param name The name of the category.
     * @param hcatParent The ID of the parent category, null to create a topmost root category.
     * @param level The level of the category.
     * @return The newly created category.
     */
    public static MnyCategory createCategory(int hcat, String name, @Nullable Integer hcatParent, int level) {
        if (name.contains(":")) {
            throw new IllegalArgumentException("Qualified names are not allowed.");
        }

        Map<String, Object> nullMap = HashMap.newHashMap(SCHEMA_FIELDS.size());
        SCHEMA_FIELDS.forEach(field -> {
            nullMap.put(field, null);
        });

        MnyCategory p = new MnyCategory(nullMap);
        p.init();

        p.put(FIELD_HCAT, hcat);
        p.put(FIELD_NAME_SZ, name);
        p.put(FIELD_PARENT, hcatParent);
        p.put(FIELD_LEVEL, level);
        p.put(FIELD_EPHEMERAL, Boolean.TRUE);

        return p;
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
     * Creates a qualified category name.
     *
     * @param category The category name.
     * @param subcategory The subcategory name.
     * @return The qualified category name.
     */
    public static String qualify(String category, @Nullable String subcategory) {
        return (subcategory == null || subcategory.isEmpty()) ? category : category + " : " + subcategory;
    }

    /**
     * Sets the amount for the category used in reports.
     *
     * @param amt The amount to set.
     * @param sz The string representation of the amount.
     */
    public void setAmount(BigDecimal amt, String sz) {
        put(FIELD_AMOUNT, amt);
        put(FIELD_AMOUNT_SZ, sz);
    }
}
