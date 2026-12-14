package io.github.lovette.outtamny.mnyobject;

import io.github.spannm.jackcess.Row;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Base class for all Money objects that wraps a database row or map.
 * Provides utility methods for accessing typed values from the underlying data.
 */
public abstract class MnyObject extends HashMap<String, Object> {

    // ------------------------------------------------------------------------
    // Static properties

    // Money uses the magic date "+10000-02-28T00:00" to represent null dates in NOT NULL columns.
    // We treat it as null internally.
    private static final Integer NULL_YEAR = 9999;

    private static final int DECIMAL_SCALE = 6;
    private static final BigDecimal DECIMAL_SNAP_ZERO = new BigDecimal("0.000005");

    // ------------------------------------------------------------------------
    // Methods

    /**
     * Constructs a MnyObject from a database row.
     *
     * @param row The database row to wrap.
     */
    protected MnyObject(Row row) {
        super(row);
    }

    /**
     * Constructs a MnyObject from a map of column values.
     *
     * @param map The map of column values to wrap.
     * @see #init()
     */
    protected MnyObject(Map<String, Object> map) {
        super(map);
    }

    /**
     * Constructs a MnyObject by copying another MnyObject.
     *
     * @param obj The MnyObject to copy.
     * @see #init()
     */
    protected MnyObject(MnyObject obj) {
        super(obj);
    }

    /**
     * Initializes the MnyObject.
     * Must be invoked after the constructor.
     */
    public abstract void init();

    /**
     * Initializes extra fields to null.
     * Extra fields are typically set in 'postLoad'.
     *
     * @param extra The collection of extra field names to initialize.
     */
    protected void initExtraFields(Collection<String> extra) {
        extra.forEach(key -> put(key, null));
    }

    /**
     * Initializes extra fields to the provided map.
     * Extra fields are typically set in 'postLoad'.
     *
     * @param extra The map of extra fields to initialize.
     */
    protected void initExtraFields(Map<String, @Nullable String> extra) {
        putAll(extra);
    }

    /**
     * Invoked after the MnyFile has loaded all entities such as accounts, payees, etc.
     *
     * @param mnyFile The MnyFile instance.
     */
    protected abstract void postLoad(IMnyFile mnyFile);

    /**
     * Validates the internal state of the object.
     *
     * @throws IllegalStateException if the object is in an invalid state.
     */
    protected abstract void validateState(IMnyFile mnyFile);

    /**
     * Returns the ID of this object.
     *
     * @return The ID of this object.
     */
    public abstract int getId();

    /**
     * Returns the string value associated with the given key.
     *
     * @param key The key whose associated value is to be returned.
     * @return The string value associated with the given key, or null if not present.
     */
    @Nullable
    public String getString(String key) {
        Object val = get(key);
        return switch (val) {
            case null -> null;
            case String s -> s;
            default -> val.toString();
        };
    }

    /**
     * Returns the integer value associated with the given key.
     * If the value is a string, it will attempt to parse it as an integer.
     *
     * @param key The key whose associated value is to be returned.
     * @return The integer value associated with the given key, or null if not present.
     */
    @Nullable
    public Integer getInt(String key) {
        return switch (get(key)) {
            case Integer i -> i;
            case Number n -> n.intValue();
            case String s -> {
                try {
                    yield Integer.valueOf(s);
                } catch (NumberFormatException _) {
                    yield null;
                }
            }
            case null, default -> null;
        };
    }

    /**
     * Returns the LocalDateTime value associated with the given key.
     * If the value is a string, it will attempt to parse it as a LocalDateTime.
     * Returns null if not present or if parsing fails or if the year is greater than 9999.
     *
     * @param key The key whose associated value is to be returned.
     * @return The LocalDateTime value associated with the given key, or null.
     */
    @Nullable
    public LocalDateTime getLocalDateTime(String key) {
        LocalDateTime dtx = switch (get(key)) {
            case LocalDate ld -> ld.atStartOfDay();
            case LocalDateTime dt -> dt;
            case String s -> {
                try {
                    yield LocalDateTime.parse(s);
                } catch (DateTimeParseException _) {
                    yield null;
                }
            }
            case null, default -> null;
        };

        if (dtx != null && dtx.getYear() > NULL_YEAR) {
            return null;
        }

        return dtx;
    }

    /**
     * Returns the LocalDate value associated with the given key.
     * If the value is a string, it will attempt to parse it as a LocalDate.
     * Returns null if not present or if parsing fails or if the year is greater than 9999.
     *
     * @param key The key whose associated value is to be returned.
     * @return The LocalDate value associated with the given key, or null.
     */
    @Nullable
    public LocalDate getLocalDate(String key) {
        LocalDate dtx = switch (get(key)) {
            case LocalDate ld -> ld;
            case LocalDateTime dt -> dt.toLocalDate();
            case String s -> {
                try {
                    yield LocalDate.parse(s);
                } catch (DateTimeParseException _) {
                    yield null;
                }
            }
            case null, default -> null;
        };

        if (dtx != null && dtx.getYear() > NULL_YEAR) {
            return null;
        }

        return dtx;
    }

    /**
     * Returns the double value associated with the given key, or 0.0 if not present or not a number.
     *
     * @param key The key whose associated value is to be returned.
     * @return The double value associated with the given key, or 0.0 if not present or not a number.
     */
    public double getDoubleOrZero(String key) {
        Object val = get(key);
        return (val instanceof Number n) ? n.doubleValue() : 0.0;
    }

    /**
     * Returns the BigDecimal value associated with the given key whose scale is set to 6.
     *
     * @param key The key whose associated value is to be returned.
     * @return The BigDecimal value associated with the given key, or null if not present or not a number.
     */
    @Nullable
    public BigDecimal getDecimal(String key) {
        BigDecimal d = switch (get(key)) {
            case BigDecimal bd -> bd;
            case Integer i -> BigDecimal.valueOf(i);
            case Number n -> BigDecimal.valueOf(n.doubleValue());
            case null, default -> null;
        };

        return d != null ? d.setScale(DECIMAL_SCALE, RoundingMode.HALF_UP) : null;
    }

    /**
     * Returns the BigDecimal value associated with the given key whose scale is set to 6.
     *
     * @param key The key whose associated value is to be returned.
     * @return The BigDecimal value associated with the given key, or BigDecimal.ZERO if not present or not a number.
     */
    public BigDecimal getDecimalOrZero(String key) {
        BigDecimal d = getDecimal(key);
        return d != null ? d : BigDecimal.ZERO;
    }

    /**
     * Returns the boolean value associated with the given key.
     * True includes non-zero numbers and strings with value of "true" (case insensitive).
     *
     * @param key The key whose associated value is to be returned.
     * @return The boolean value associated with the given key, or false if not present or not a valid boolean.
     */
    public boolean getBool(String key) {
        Object val = get(key);
        return switch (val) {
            case Boolean b -> b;
            case Number n -> n.intValue() != 0;
            case String s -> Boolean.parseBoolean(s);
            case null, default -> false;
        };
    }

    @Override
    public boolean equals(Object obj) {
        return super.equals(obj);
    }

    @Override
    public int hashCode() {
        return super.hashCode();
    }

    /**
     * Sorts the given map of MnyObjects by the natural ordering of values.
     *
     * @param <T> The type of objects in the map, which must extend MnyObject and be Comparable.
     * @param objects The map of objects to be resorted.
     */
    public static <T extends MnyObject & Comparable<? super T>> void resortObjects(Map<Integer, T> objects) {
        List<T> sorted = new ArrayList<>(objects.values());
        sorted.sort(null);
        objects.clear();
        for (T object : sorted) {
            objects.put(object.getId(), object);
        }
    }

    /**
     * Returns the result of adding two BigDecimal values, rounded if applicable.
     *
     * @param a The first BigDecimal value.
     * @param augend value to be added to this {@code BigDecimal}.
     * @return {@code this + augend}, rounded if applicable.
     */
    public static BigDecimal decimalAdd(BigDecimal a, BigDecimal augend) {
        return a.add(augend).setScale(DECIMAL_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Returns a BigDecimal whose value is (this - subtrahend), and whose scale is 6.
     *
     * @param a The minuend BigDecimal value.
     * @param subtrahend value to be subtracted from this {@code BigDecimal}.
     * @return {@code this - subtrahend}, rounded and snapped to zero if applicable.
     */
    public static BigDecimal decimalSub(BigDecimal a, BigDecimal subtrahend) {
        return decimalZero(a.subtract(subtrahend));
    }

    /**
     * Returns a BigDecimal whose value is (this × multiplicand), and whose scale is 6.
     *
     * @param a The first BigDecimal value.
     * @param  multiplicand value to be multiplied by this {@code BigDecimal}.
     * @return {@code this * multiplicand}, rounded and snapped to zero if applicable.
     */
    public static BigDecimal decimalMul(BigDecimal a, BigDecimal multiplicand) {
        return decimalZero(a.multiply(multiplicand));
    }

    /**
     * Returns the given BigDecimal rounded to the defined decimal scale, snapping to zero if within the snap threshold.
     *
     * @param bd The BigDecimal value to be rounded and snapped to zero if applicable.
     * @return The rounded BigDecimal value, or BigDecimal.ZERO if within the snap threshold.
     */
    public static BigDecimal decimalZero(BigDecimal bd) {
        BigDecimal rounded = bd.setScale(DECIMAL_SCALE, RoundingMode.HALF_UP);
        if (rounded.abs().compareTo(DECIMAL_SNAP_ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        return rounded;
    }
}
