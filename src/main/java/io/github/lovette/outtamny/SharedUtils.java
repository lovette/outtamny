package io.github.lovette.outtamny;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.apache.commons.io.file.PathUtils;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

public class SharedUtils {
    /**
     * Verbosity levels for controlling output detail. ERROR: Only error messages. WARN: Warnings
     * and errors. INFO: Informational messages, warnings, and errors. DEBUG: Debug messages,
     * informational messages, warnings, and errors. TRACE: All messages including trace-level
     * details.
     */
    public enum Verbosity {
        ERROR(0), // default
        WARN(1), // -v
        INFO(2), // -vv
        DEBUG(3), // -vvv
        TRACE(4); // -vvvv

        private final int verbosityLevel;
        private static final Map<Integer, Verbosity> BY_LEVEL =
                Arrays.stream(values()).collect(Collectors.toMap(Verbosity::getVerbosityLevel, Function.identity()));

        Verbosity(int verbosityLevel) {
            this.verbosityLevel = verbosityLevel;
        }

        /**
         * Returns the Verbosity level corresponding to the given integer level. If the level is not
         * recognized, it defaults to TRACE.
         *
         * @param level the integer verbosity level
         * @return the corresponding Verbosity enum value
         */
        public static Verbosity fromLevel(int level) {
            return BY_LEVEL.getOrDefault(level, TRACE);
        }

        /**
         * Returns the integer verbosity level associated with this Verbosity.
         *
         * @return the integer verbosity level
         */
        public int getVerbosityLevel() {
            return verbosityLevel;
        }

        /**
         * Checks if this verbosity level is the given verbosity level or higher.
         *
         * @param other the other verbosity level to compare against
         * @return true if this verbosity level is greater than or equal to the other, false
         *     otherwise
         */
        public boolean isAtLeast(Verbosity other) {
            return this.verbosityLevel >= other.verbosityLevel;
        }

        /**
         * Checks if this verbosity level is strictly higher than the given verbosity level.
         *
         * @param other the other verbosity level to compare against
         * @return true if this verbosity level is greater than the other, false otherwise
         */
        public boolean isMoreThan(Verbosity other) {
            return this.verbosityLevel > other.verbosityLevel;
        }
    }

    private static final Pattern RE_ILLEGAL_CHARS = Pattern.compile("[\\\\/:*?\"<>|\\x00-\\x1F\\x7F]+");
    private static final Pattern RE_WHITESPACE = Pattern.compile("\\s+");

    /**
     * Returns a safe file name for the given name by removing illegal characters.
     *
     * @param name the name to convert
     * @return the safe file name
     * @throws UserFacingException if the resulting safe file name is empty
     */
    public static String safeFileName(String name) {
        String safe = RE_ILLEGAL_CHARS.matcher(name).replaceAll("");
        safe = RE_WHITESPACE.matcher(safe).replaceAll(" ").trim();
        safe = StringUtils.stripEnd(safe, ". ");

        if (safe.isEmpty()) {
            throw new UserFacingException("Error: " + name + ": Entire file name contains illegal characters!");
        }

        return safe;
    }

    /**
     * Returns the stem of the file name (i.e., the file name without its extension).
     *
     * @param p the path to the file
     * @return the stem of the file name (without its extension)
     */
    public static String getPathStem(Path p) {
        String base = PathUtils.getBaseName(p);
        if (base == null) {
            throw new IllegalArgumentException("Error: '" + p + "': Unable to determine file base name.");
        }

        return base;
    }

    /**
     * Returns the suffix (extension) of the file name.
     *
     * @param p the path to the file
     * @return the suffix (extension) or an empty string if none exists
     */
    public static String getPathSuffix(Path p) {
        String suffix = PathUtils.getExtension(p);
        if (suffix == null) {
            throw new IllegalArgumentException("Error: '" + p + "': Unable to determine file extension.");
        }

        return suffix;
    }

    /**
     * Joins the elements of the given array with commas and wraps them in parentheses.
     *
     * @param arr the array of strings to join
     * @return the joined string wrapped in parentheses
     */
    public static String joinWithParens(String[] arr) {
        return "(" + StringUtils.join(arr, ", ") + ")";
    }

    /**
     * Formats an IOException into a user-friendly error message.
     *
     * @param e the IOException to format
     * @return a user-friendly error message describing the IOException
     */
    public static String formatIoError(IOException e) {
        return switch (e) {
            case NoSuchFileException nsf -> nsf.getFile() + ": No such file.";
            case AccessDeniedException ad -> ad.getFile() + ": Permission denied.";
            case FileAlreadyExistsException fae -> fae.getFile() + ": File already exists.";
            case DirectoryNotEmptyException dne -> dne.getFile() + ": Directory is not empty.";
            case FileSystemException fse ->
                (fse.getReason() != null)
                        ? fse.getFile() + ": " + fse.getReason()
                        : fse.getFile() + ": File system error.";
            default -> (e.getMessage() != null) ? e.getMessage() : e.getClass().getSimpleName();
        };
    }

    /**
     * Creates an ordered map from the given entries. The map preserves the order
     * of the entries and throws an exception if there are duplicate keys.
     * Wrap returned map with 'Collections.unmodifiableMap' to make it unmodifiable.
     *
     * @param <K> the type of keys maintained by the map
     * @param <V> the type of mapped values
     * @param entries the entries to include in the map
     * @return an ordered map containing the given entries
     */
    @SafeVarargs
    public static <K, V> Map<K, V> orderedMapOf(Map.Entry<K, V>... entries) {
        Map<K, V> map = LinkedHashMap.newLinkedHashMap(entries.length);
        for (Map.Entry<K, V> entry : entries) {
            if (map.put(entry.getKey(), entry.getValue()) != null) {
                throw new IllegalArgumentException("Duplicate key: " + entry.getKey());
            }
        }
        return map;
    }

    /***
     * Removes items from a list that are not in the filter.
     *
     * @param items list of strings to filter (modified in-place.)
     * @param includeItems collection of strings to filter against.
     * @param includeItemNotFound error message to display if a filter item is not found in the items list.
     * @throws UserFacingException if any include item is not found in the items list.
     */
    public static void validateAndFilterList(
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
