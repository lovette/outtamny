package io.github.lovette.outtamny.commands;

import static io.github.lovette.outtamny.SharedUtils.getPathStem;
import static io.github.lovette.outtamny.SharedUtils.safeFileName;

import io.github.lovette.outtamny.App;
import io.github.lovette.outtamny.CommandBase;
import io.github.lovette.outtamny.UserFacingException;
import io.github.spannm.jackcess.Column;
import io.github.spannm.jackcess.DataType;
import io.github.spannm.jackcess.Database;
import io.github.spannm.jackcess.DatabaseBuilder;
import io.github.spannm.jackcess.encrypt.CryptCodecProvider;
import io.github.spannm.jackcess.encrypt.InvalidCredentialsException;
import io.github.spannm.jackcess.util.ErrorHandler.Location;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import picocli.CommandLine.Option;
import picocli.CommandLine.ParentCommand;

/**
 * Base class for all subcommands in the application that provides common
 * utilities for handling Money database files and passwords.
 */
public class SubcommandBase extends CommandBase {

    @ParentCommand
    @Nullable
    protected App parent; // Parent command reference

    @Option(
            names = {"-h", "--help"},
            usageHelp = true,
            description = "Display this help and exit",
            order = 20)
    private boolean help;

    protected static final String OUT_STDOUT = "-";

    /**
     * Resolves the Money database password from various sources (prompt, inline, environment
     * variable, or file) or empty string if none are provided.
     *
     * @return The resolved Money database password.
     * @throws FileNotFoundException
     * @throws IOException
     */
    protected String resolveMnyPassword() throws IOException {
        App app = Objects.requireNonNull(this.parent);

        if (app.mnyPasswordPrompt != null) {
            return app.mnyPasswordPrompt;
        }

        if (app.mnyPasswordInline != null) {
            return app.mnyPasswordInline;
        }

        if (app.mnyPasswordEnv != null) {
            String mnyPassword = System.getenv(app.mnyPasswordEnv);
            if (mnyPassword == null) {
                String errmsg = "Error: Environment variable '" + app.mnyPasswordEnv + "' is not set.";
                throw new UserFacingException(errmsg);
            }

            return mnyPassword;
        }

        if (app.mnyPasswordFile != null) {
            app.mnyPasswordFile = app.mnyPasswordFile.toAbsolutePath().normalize();
            if (!Files.isRegularFile(app.mnyPasswordFile)) {
                throw new FileNotFoundException("Error: '" + app.mnyPasswordFile + "': No such file.");
            }

            return Files.readString(app.mnyPasswordFile).stripTrailing();
        }

        return "";
    }

    /**
     * Opens the specified Money database file in read-only mode using the resolved password. Sets a
     * custom error handler for column read errors.
     *
     * @param mnyPath the path to the Money database file
     * @return the opened Money database instance
     * @throws IOException
     * @throws InvalidCredentialsException
     */
    protected Database openMnyFile(Path mnyPath) throws IOException, InvalidCredentialsException {
        String mnyPassword = resolveMnyPassword();

        Database db = new DatabaseBuilder()
                .withPath(mnyPath)
                .withReadOnly(true)
                .withCodecProvider(new CryptCodecProvider(mnyPassword))
                .open();

        db.setErrorHandler(this::handleColumnError);

        return db;
    }

    /**
     * Handles column read errors and provides a substitute value.
     *
     * @param column the column that caused the error
     * @param columnData the raw data of the column
     * @param location the location of the error in the database
     * @param error the exception that occurred
     * @return the substitute value for the column, or null if none is available
     */
    @Nullable
    Object handleColumnError(Column column, byte[] columnData, Location location, Exception error) {
        String err = String.format(
                "Error reading row/col value: %s(%s): %s",
                column.getTable().getName(), column.getName(), error.getMessage());

        Object ret = null; // substitute for value causing the exception

        if (error instanceof java.time.DateTimeException && columnData != null && columnData.length == 8) {
            // FWIW, Microsoft Access stores its DateTime fields as an 8-byte double.
            ret = java.time.LocalDateTime.of(1900, 1, 1, 0, 0);
            err = String.format("%s: using %s instead", err, ret);
        } else {
            err = String.format("%s: using NULL instead", err);
        }

        stdErr().println(err);

        return ret;
    }

    /**
     * Returns the list of table names in the Money database, sorted alphabetically.
     *
     * @param db the Money database instance
     * @param filterTables the list of table names to include, or null to include all tables
     * @return the list of table names in the Money database, sorted alphabetically
     * @throws IOException
     */
    protected List<String> getMnyTableNames(Database db, @Nullable Collection<String> filterTables) throws IOException {
        List<String> tableNames = new ArrayList<>(db.getTableNames());
        tableNames.sort(null);

        validateAndFilterList(tableNames, filterTables, "No such table.");

        return tableNames;
    }

    /**
     * Converts a Java object to its SQL value such as "null > NULL" or "true > 1".
     *
     * @param obj the value to convert
     * @return the SQL value
     */
    protected String sqlValue(@Nullable Object obj) {
        return switch (obj) {
            case null -> "NULL";
            case Boolean b -> Boolean.TRUE.equals(b) ? "1" : "0";
            case Float f -> (Float.isNaN(f) || Float.isInfinite(f)) ? "NULL" : f.toString();
            case Double d -> (Double.isNaN(d) || Double.isInfinite(d)) ? "NULL" : d.toString();
            case java.math.BigDecimal bd -> "'" + bd.toPlainString() + "'"; // let SQlite convert to float itself
            case Number _ -> obj.toString(); // Byte _, Short _, Integer _, Long _, java.math.BigInteger
            case byte[] bytes -> "X'" + java.util.HexFormat.of().formatHex(bytes) + "'";
            default -> "'" + obj.toString().replace("'", "''") + "'";
        };
    }

    /**
     * Returns the SQLite data type corresponding to the given Jackcess DataType.
     *
     * @param t the Jackcess DataType to convert
     * @return the SQLite data type as a string
     */
    protected String sqliteDataType(DataType t) {
        switch (t) {
            case BOOLEAN, BYTE, INT, LONG, BIG_INT:
                return "INTEGER";
            case FLOAT, DOUBLE:
                return "REAL";
            case MONEY, NUMERIC:
                return "NUMERIC";
            case BINARY, OLE, BIG_BINARY, UNSUPPORTED_FIXEDLEN, UNSUPPORTED_VARLEN:
                return "BLOB";
            default: // TEXT, MEMO, GUID, dates, complex types
                return "TEXT";
        }
    }

    /**
     * Returns a SQL identifier stripped of all non-alphanumeric or underscore characters, replacing
     * them with an underscore.
     *
     * @param name a SQL identifier (e.g. table or column name)
     * @return the new identifier
     */
    public static String sqlNameU(String name) {
        return name.replaceAll("\\W+", "_");
    }

    // Not the best way to do this but we don't have access to SQLite
    // `sqlite3_keyword_*` functions.
    // https://www.sqlite.org/lang_keywords.html
    static final Set<String> SQLITE_KEYWORDS = new HashSet<>(Arrays.asList(
            "ABORT",
            "ACTION",
            "ADD",
            "AFTER",
            "ALL",
            "ALTER",
            "ALWAYS",
            "ANALYZE",
            "AND",
            "AS",
            "ASC",
            "ATTACH",
            "AUTOINCREMENT",
            "BEFORE",
            "BEGIN",
            "BETWEEN",
            "BY",
            "CASCADE",
            "CASE",
            "CAST",
            "CHECK",
            "COLLATE",
            "COLUMN",
            "COMMIT",
            "CONFLICT",
            "CONSTRAINT",
            "CREATE",
            "CROSS",
            "CURRENT",
            "CURRENT_DATE",
            "CURRENT_TIME",
            "CURRENT_TIMESTAMP",
            "DATABASE",
            "DEFAULT",
            "DEFERRABLE",
            "DEFERRED",
            "DELETE",
            "DESC",
            "DETACH",
            "DISTINCT",
            "DO",
            "DROP",
            "EACH",
            "ELSE",
            "END",
            "ESCAPE",
            "EXCEPT",
            "EXCLUDE",
            "EXCLUSIVE",
            "EXISTS",
            "EXPLAIN",
            "FAIL",
            "FILTER",
            "FIRST",
            "FOLLOWING",
            "FOR",
            "FOREIGN",
            "FROM",
            "FULL",
            "GENERATED",
            "GLOB",
            "GROUP",
            "GROUPS",
            "HAVING",
            "IF",
            "IGNORE",
            "IMMEDIATE",
            "IN",
            "INDEX",
            "INDEXED",
            "INITIALLY",
            "INNER",
            "INSERT",
            "INSTEAD",
            "INTERSECT",
            "INTO",
            "IS",
            "ISNULL",
            "JOIN",
            "KEY",
            "LAST",
            "LEFT",
            "LIKE",
            "LIMIT",
            "MATCH",
            "MATERIALIZED",
            "NATURAL",
            "NO",
            "NOT",
            "NOTHING",
            "NOTNULL",
            "NULL",
            "NULLS",
            "OF",
            "OFFSET",
            "ON",
            "OR",
            "ORDER",
            "OTHERS",
            "OUTER",
            "OVER",
            "PARTITION",
            "PLAN",
            "PRAGMA",
            "PRECEDING",
            "PRIMARY",
            "QUERY",
            "RAISE",
            "RANGE",
            "RECURSIVE",
            "REFERENCES",
            "REGEXP",
            "REINDEX",
            "RELEASE",
            "RENAME",
            "REPLACE",
            "RESTRICT",
            "RETURNING",
            "RIGHT",
            "ROLLBACK",
            "ROW",
            "ROWS",
            "SAVEPOINT",
            "SELECT",
            "SET",
            "TABLE",
            "TEMP",
            "TEMPORARY",
            "THEN",
            "TIES",
            "TO",
            "TRANSACTION",
            "TRIGGER",
            "UNBOUNDED",
            "UNION",
            "UNIQUE",
            "UPDATE",
            "USING",
            "VACUUM",
            "VALUES",
            "VIEW",
            "VIRTUAL",
            "WHEN",
            "WHERE",
            "WINDOW",
            "WITH",
            "WITHOUT"));

    /**
     * Returns a SQL identifier quoted with double quotes if necessary.
     *
     * @param name a SQL identifier (e.g. table or column name)
     * @return the new identifier
     */
    public static String sqlNameQ(String name) {
        if (name.equals(sqlNameU(name)) && !SQLITE_KEYWORDS.contains(name.toUpperCase())) {
            return name;
        }
        return StringUtils.wrap(name.replace("\"", ""), '"');
    }

    /**
     * Returns the output path for a Money file based on the input file path, output directory, and
     * optional file name.
     *
     * @param inFilePath the path to the input Money file
     * @param outDirPath the base output directory
     * @param fileName the optional file name for the output file; if null, returns the output
     *     directory path
     * @return the output path for the Money file
     */
    public static Path getMnyFileOutPath(Path inFilePath, Path outDirPath, @Nullable String fileName) {
        String safeInFileName = safeFileName(getPathStem(inFilePath));

        outDirPath = outDirPath.resolve(safeInFileName);
        if (fileName == null) {
            return outDirPath;
        }

        return outDirPath.resolve(fileName);
    }

    /***
     * Removes items from a list that are not in the filter.
     *
     * @param items list of strings to filter.
     * @param includeItems collection of strings to filter against.
     * @param includeItemNotFound error message to display if a filter item is not found in the items list.
     * @throws UserFacingException if any include item is not found in the items list.
     */
    public void validateAndFilterList(
            List<String> items, @Nullable Collection<String> includeItems, String includeItemNotFound) {

        if (includeItems != null && !includeItems.isEmpty()) {
            // Accept names containing spaces wrapped with double quotes.
            includeItems =
                    includeItems.stream().map(t -> StringUtils.unwrap(t, '"')).toList();

            Set<String> itemsLowerSet = items.stream().map(String::toLowerCase).collect(Collectors.toSet());

            for (String filterItem : includeItems) {
                if (!itemsLowerSet.contains(filterItem.toLowerCase())) {
                    throw new UserFacingException("Error: '" + filterItem + "': " + includeItemNotFound);
                }
            }

            Set<String> filterLowerSet =
                    includeItems.stream().map(String::toLowerCase).collect(Collectors.toSet());

            items.removeIf(e -> !filterLowerSet.contains(e.toLowerCase()));
        }
    }
}
