package io.github.lovette.outtamny.commands;

import static org.apache.commons.lang3.Validate.validState;

import io.github.lovette.outtamny.UserFacingException;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.SequencedSet;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * Handles the management of output fields, including default, schema, and extra fields.
 * Provides methods to set and retrieve filter fields and output fields.
 */
public class OutputFieldsOptions {
    // ------------------------------------------------------------------------
    // Properties

    private final SequencedSet<String> filterFields = new LinkedHashSet<>();

    private Collection<String> defaultFields = Collections.emptyList();
    private Collection<String> schemaFields = Collections.emptyList();
    private Collection<String> extraFields = Collections.emptyList();
    private Map<String, String> validFieldsKeysLC = Collections.emptyMap(); // MnyObject.key -> output field label
    private Map<String, String> jsonFieldLabels = Collections.emptyMap(); // MnyObject.key -> JSON field label

    @Nullable
    private Map<String, String> outputFields;

    // ------------------------------------------------------------------------
    // Methods

    /**
     * Constructs a new MnyOutputOptions instance with the specified default, schema, and extra fields.
     *
     * @param defaultFields The collection of default fields.
     * @param schemaFields The collection of schema fields.
     * @param extraFields The collection of extra fields.
     * @param jsonFieldMap The map of JSON field mappings.
     */
    public OutputFieldsOptions(
            Collection<String> defaultFields,
            Collection<String> schemaFields,
            Collection<String> extraFields,
            Map<String, String> jsonFieldMap) {

        this.defaultFields = Collections.unmodifiableCollection(defaultFields);
        this.schemaFields = Collections.unmodifiableCollection(schemaFields);
        this.extraFields = Collections.unmodifiableCollection(extraFields);
        this.jsonFieldLabels = Collections.unmodifiableMap(jsonFieldMap);
    }

    /**
     * Constructs a new OutputFieldsOptions instance by copying the fields from another instance.
     *
     * @param other The OutputFieldsOptions instance to copy from.
     */
    public OutputFieldsOptions(OutputFieldsOptions other) {
        this(other.getDefaultFields(), other.getSchemaFields(), other.getExtraFields(), other.getJsonFieldMap());
        this.outputFields = other.outputFields != null ? Collections.unmodifiableMap(other.outputFields) : null;
        this.filterFields.clear();
        if (other.filterFields != null) {
            this.filterFields.addAll(other.filterFields);
        }
    }

    /**
     * Returns the default fields.
     *
     * @return The collection of default fields.
     */
    public Collection<String> getDefaultFields() {
        return Collections.unmodifiableCollection(defaultFields);
    }

    /**
     * Returns the schema fields.
     *
     * @return The collection of schema fields.
     */
    public Collection<String> getSchemaFields() {
        return Collections.unmodifiableCollection(schemaFields);
    }

    /**
     * Returns the extra fields.
     *
     * @return The collection of extra fields.
     */
    public Collection<String> getExtraFields() {
        return Collections.unmodifiableCollection(extraFields);
    }

    /**
     * Returns the JSON field map.
     *
     * @return The map of JSON field mappings.
     */
    public Map<String, String> getJsonFieldMap() {
        return Collections.unmodifiableMap(jsonFieldLabels);
    }

    /**
     * Sets the filter fields.
     *
     * @param filterFields The collection of filter fields to set, null to clear fields.
     */
    public void setFilterFields(@Nullable Collection<String> filterFields) {
        this.filterFields.clear();
        if (filterFields != null) {
            this.filterFields.addAll(filterFields);
        }
    }

    /**
     * Removes a default field from the filter fields.
     *
     * @param field The field name to remove.
     */
    public void removeDefaultField(String field) {
        // Prepended to the set so user can explicitly add the column.
        filterFields.addFirst("-" + field);
    }

    /**
     * Returns the filter fields.
     *
     * @return An unmodifiable list of filter fields.
     */
    public Collection<String> getFilterFields() {
        return Collections.unmodifiableCollection(filterFields);
    }

    /**
     * Returns the output fields for the current options.
     *
     * @return An unmodifiable map of output fields.
     */
    public Map<String, String> getOutputFields() {
        buildOutputFields(null);
        return Collections.unmodifiableMap(outputFields);
    }

    /**
     * Returns the output fields for the current options, using the provided default labels.
     *
     * @param defaultLabels The map of default labels to use for output fields.
     * @return An unmodifiable map of output fields.
     */
    public Map<String, String> getOutputFields(Map<String, String> defaultLabels) {
        buildOutputFields(defaultLabels);
        return Collections.unmodifiableMap(outputFields);
    }

    /**
     * Adds a single filter field to the list of filter fields.
     *
     * @param field The filter field to add. Must not be blank.
     */
    public void addFilterField(String field) {
        if (StringUtils.isNotBlank(field)) {
            filterFields.add(field);
        }
    }

    /**
     * Build field maps used to validate and organize output fields.
     */
    private void buildFieldMaps() {
        validState(!defaultFields.isEmpty(), "Default fields must not be empty.");
        validState(!schemaFields.isEmpty(), "Schema fields must not be empty.");
        validState(!extraFields.isEmpty(), "Extra fields must not be empty.");

        int numMappings = schemaFields.size() + extraFields.size();
        validFieldsKeysLC = LinkedHashMap.newLinkedHashMap(numMappings);

        schemaFields.forEach(k -> {
            validFieldsKeysLC.put(k.toLowerCase(), k);
        });
        extraFields.forEach(k -> {
            validFieldsKeysLC.put(k.toLowerCase(), k);
        });
        defaultFields.forEach(k -> {
            validFieldsKeysLC.put(k.toLowerCase(), k);
        });

        if (validFieldsKeysLC.size() != numMappings) {
            Set<String> schemaFieldsLC =
                    new HashSet<>(schemaFields.stream().map(String::toLowerCase).toList());
            Set<String> extraFieldsLC =
                    new HashSet<>(extraFields.stream().map(String::toLowerCase).toList());
            Set<String> defaultFieldsLC = new HashSet<>(
                    defaultFields.stream().map(String::toLowerCase).toList());

            Set<String> extraOverlap = new HashSet<>(schemaFieldsLC);
            extraOverlap.retainAll(extraFieldsLC);

            Set<String> defaultMissing = new HashSet<>(defaultFieldsLC);
            defaultMissing.removeAll(schemaFieldsLC);
            defaultMissing.removeAll(extraFieldsLC);

            validState(
                    schemaFields.size() == schemaFieldsLC.size(),
                    "Schema fields contain duplicates (case-insensitive).");
            validState(
                    extraFields.size() == extraFieldsLC.size(), "Extra fields contain duplicates (case-insensitive).");
            validState(
                    defaultFields.size() == defaultFieldsLC.size(),
                    "Default fields contain duplicates (case-insensitive).");
            validState(extraOverlap.isEmpty(), "Schema and extra fields overlap: " + extraOverlap);
            validState(
                    defaultMissing.isEmpty(),
                    "Default fields contains fields not in schema or extra: " + defaultMissing);
        }

        // User can referenced fields by their JSON label, e.g. 'accountId' becomes 'hacct'.
        jsonFieldLabels.forEach((k, v) -> {
            validState(
                    validFieldsKeysLC.containsKey(k.toLowerCase()),
                    "JSON field label key not is not a schema or extra field: '" + k + "'");
            validFieldsKeysLC.put(v.toLowerCase(), k);
        });
    }

    /**
     * Determines output fields based on the provided filter fields.
     * If no filter fields are provided, default fields are used.
     */
    private void buildOutputFields(@Nullable Map<String, String> defaultLabels) {
        if (outputFields != null) {
            return;
        }

        buildFieldMaps();

        // Start with default fields.
        outputFields = LinkedHashMap.newLinkedHashMap(defaultFields.size());
        addFields(outputFields, defaultFields, defaultLabels);

        if (filterFields.isEmpty()) {
            return;
        }

        Set<String> columnSets = Set.of("schema", "default", "extra", "debug");

        for (String userField : filterFields) {
            String field = userField;
            String prefix = field.substring(0, 1);
            Map<String, String> selectFields = LinkedHashMap.newLinkedHashMap(validFieldsKeysLC.size());
            String fieldLabel = null;
            boolean forceLabel = false;

            if ("+".equals(prefix) || "-".equals(prefix)) {
                field = field.substring(1);
            }

            // field=label
            int eqIndex = field.indexOf('=');
            if (eqIndex > 0) {
                fieldLabel = StringUtils.substringAfter(field, "=");
                field = StringUtils.substringBefore(field, "=");
            }

            if (columnSets.contains(field) && fieldLabel != null) {
                throw new UserFacingException(
                        "Error: Invalid field syntax: '" + userField + "': Field set cannot be labeled.");
            }

            switch (field) {
                case "default":
                    addFields(selectFields, defaultFields, defaultLabels);
                    break;
                case "schema":
                    addFields(selectFields, schemaFields, defaultLabels);
                    break;
                case "extra":
                    addFields(selectFields, extraFields, defaultLabels);
                    break;
                case "debug":
                    // default fields go first
                    addFields(selectFields, defaultFields, defaultLabels);
                    addFields(selectFields, extraFields, defaultLabels);
                    addFields(selectFields, schemaFields, defaultLabels);
                    break;
                default:
                    String k = validFieldsKeysLC.get(field.toLowerCase());
                    if (k == null) {
                        throw new UserFacingException("Error: Unknown field: '" + userField + "'");
                    }

                    if (fieldLabel == null || fieldLabel.isBlank()) {
                        fieldLabel = fieldLabel(k, defaultLabels);
                        Objects.requireNonNull(fieldLabel);
                    }

                    selectFields.put(k, fieldLabel);
                    forceLabel = true;
                    break;
            }

            if ("+".equals(prefix)) {
                if (forceLabel) {
                    outputFields.putAll(selectFields);
                } else {
                    selectFields.forEach(outputFields::putIfAbsent);
                }
            } else if ("-".equals(prefix)) {
                outputFields.keySet().removeAll(selectFields.keySet());
            } else {
                outputFields.clear();
                outputFields.putAll(selectFields);
            }
        }

        if (outputFields.isEmpty()) {
            throw new UserFacingException("Error: No fields selected.");
        }
    }

    /**
     * Adds the specified fields to the target map with their corresponding labels.
     *
     * @param target the target map to which the fields will be added
     * @param fields the collection of field keys to add
     * @param labels the map of field labels to use for the fields
     */
    private void addFields(
            Map<String, String> target, Collection<String> fields, @Nullable Map<String, String> labels) {
        fields.forEach(k -> target.put(k, fieldLabel(k, labels)));
    }

    /**
     * Returns the label for the given field key, or the key itself if no label is found.
     *
     * @param k the field key
     * @param labels the map of field labels
     * @return the label for the field key, or the key itself if no label is found
     */
    private String fieldLabel(String k, @Nullable Map<String, String> labels) {
        if (labels == null || !labels.containsKey(k)) {
            return k;
        }
        return labels.get(k);
    }
}
