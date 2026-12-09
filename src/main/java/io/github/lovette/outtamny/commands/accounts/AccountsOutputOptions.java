package io.github.lovette.outtamny.commands.accounts;

import io.github.lovette.outtamny.commands.OutputFilterOptions;
import java.util.Collection;
import java.util.Map;

public class AccountsOutputOptions extends OutputFilterOptions {
    /**
     * Constructs a new AccountsOutputOptions instance with the specified default fields, schema fields, and extra fields.
     *
     * @param defaultFields The collection of default fields.
     * @param schemaFields The collection of schema fields.
     * @param extraFields The collection of extra fields.
     * @param jsonFieldMap The map of JSON field mappings.
     */
    public AccountsOutputOptions(
            Collection<String> defaultFields,
            Collection<String> schemaFields,
            Collection<String> extraFields,
            Map<String, String> jsonFieldMap) {
        super(defaultFields, schemaFields, extraFields, jsonFieldMap);
    }
}
