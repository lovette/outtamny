package io.github.lovette.outtamny.mnyobject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Helper class for inspecting Money's 'grfstem' (Group of Flags) bitmask.
 * The value represents a bitfield / bitmask that describe transaction attributes.
 */
public final class MnyTrnGrfstemFlags {

    public enum Flag {
        UNKNOWN_0(1 << 0, "UNKNOWN_0"),
        UNKNOWN_1(1 << 1, "UNKNOWN_1"),
        UNKNOWN_2(1 << 2, "UNKNOWN_2"),
        UNKNOWN_7(1 << 7, "UNKNOWN_7"),
        UNKNOWN_11(1 << 11, "UNKNOWN_11");

        private final int bit;
        private final String label;

        Flag(int bit, String label) {
            this.bit = bit;
            this.label = label;
        }
    }

    // Bitwise OR of all recognized flags
    private static final int KNOWN_MASK =
            Arrays.stream(Flag.values()).mapToInt(f -> f.bit).reduce(0, (a, b) -> a | b);

    private final int mask;

    private MnyTrnGrfstemFlags(int grfstem) {
        this.mask = grfstem;
    }

    static MnyTrnGrfstemFlags of(int grfstem) {
        return new MnyTrnGrfstemFlags(grfstem);
    }

    public boolean hasFlag(Flag flag) {
        return (mask & flag.bit) == flag.bit;
    }

    public boolean hasOnly(Flag flag) {
        return mask == flag.bit;
    }

    public boolean hasUnknownFlags() {
        return (mask & ~KNOWN_MASK) != 0;
    }

    /**
     * Returns the bit positions (0..31) of any unrecognized flags set in this mask.
     * Keeps KNOWN_MASK encapsulated inside grfstemFlags.
     */
    public List<Integer> getUnknownBitPositions() {
        int unknown = mask & ~KNOWN_MASK;
        if (unknown == 0) {
            return List.of();
        }

        List<Integer> positions = new ArrayList<>(Integer.bitCount(unknown));
        while (unknown != 0) {
            int lowestBit = Integer.lowestOneBit(unknown);
            positions.add(Integer.numberOfTrailingZeros(lowestBit));
            unknown ^= lowestBit;
        }

        return Collections.unmodifiableList(positions);
    }

    /**
     * Returns labels for all recognized flags, plus "unknown_bit_<n>" for any unrecognized bits.
     */
    public List<String> getLabels() {
        List<String> labels = new ArrayList<>(Integer.bitCount(mask));

        for (Flag flag : Flag.values()) {
            if (hasFlag(flag)) {
                labels.add(flag.label);
            }
        }

        for (int bitPos : getUnknownBitPositions()) {
            labels.add("unknown_bit_" + bitPos);
        }

        return Collections.unmodifiableList(labels);
    }

    public String labelsToString() {
        // Integer.toBinaryString(mask) if you want 000100...
        List<String> labels = getLabels();
        return labels.isEmpty() ? "" : labels.toString();
    }

    // Builds a combined int bitmask from one or more Flag constants
    public static int toMask(Flag... flags) {
        int result = 0;
        for (Flag flag : flags) {
            result |= flag.bit;
        }
        return result;
    }

    // ------------------------------------------------------------------------
    // UnknownFlagsCollector

    static final class UnknownFlagsCollector {
        private final Map<Integer, Integer> bitCounts = new TreeMap<>();

        void add(MnyTrnGrfstemFlags flags) {
            for (int bitPos : flags.getUnknownBitPositions()) {
                bitCounts.merge(bitPos, 1, Integer::sum);
            }
        }

        boolean hasUnknowns() {
            return !bitCounts.isEmpty();
        }

        String getSummary(String accountName) {
            if (bitCounts.isEmpty()) {
                return "No unknown grfstem flags found for account: " + accountName;
            }

            StringBuilder sb = new StringBuilder("Unknown grfstem flags detected for account: " + accountName + "\n");
            for (Map.Entry<Integer, Integer> entry : bitCounts.entrySet()) {
                int bitPos = entry.getKey();
                int count = entry.getValue();
                sb.append(String.format(
                        "  - bit %-2d (1 << %-2d = %d): %d transaction(s)%n", bitPos, bitPos, (1 << bitPos), count));
            }

            return sb.toString();
        }
    }
}
