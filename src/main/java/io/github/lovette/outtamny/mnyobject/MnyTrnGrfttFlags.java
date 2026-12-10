package io.github.lovette.outtamny.mnyobject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Helper class for inspecting Money's 'grftt' (Group of Flags for Transaction Type) bitmask.
 * The value represents a bitfield / bitmask that describe transaction attributes.
 */
public final class MnyTrnGrfttFlags {

    public enum Flag {
        XFER_FROM(1 << 1, "xfer_from"),
        XFER_TO(1 << 2, "xfer_to"),
        INVESTMENT(1 << 4, "investment"),
        SPLIT_PARENT(1 << 5, "split_parent"),
        SPLIT_CHILD(1 << 6, "split_child"),
        LOAN(1 << 7, "loan"),
        VOID(1 << 8, "void"),
        ORPHANED(1 << 14, "orphaned"),
        INVESTMENT_XFER(1 << 20, "investment_xfer"), // Transfer In/Out
        UNKNOWN_17(1 << 17, "UNKNOWN_17"),
        UNKNOWN_18(1 << 18, "UNKNOWN_18"),
        DETACHED(1 << 21, "detached");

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

    private MnyTrnGrfttFlags(int grftt) {
        this.mask = grftt;
    }

    static MnyTrnGrfttFlags of(int grftt) {
        return new MnyTrnGrfttFlags(grftt);
    }

    public boolean hasFlag(Flag flag) {
        return (mask & flag.bit) == flag.bit;
    }

    public boolean hasOnly(Flag flag) {
        return mask == flag.bit;
    }

    public boolean isXferFrom() {
        return hasFlag(Flag.XFER_FROM);
    }

    public boolean isXferTo() {
        return hasFlag(Flag.XFER_TO);
    }

    public boolean isInvestmentActivity() {
        return hasFlag(Flag.INVESTMENT);
    }

    /**
     * Returns true if this transaction is an investment transfer (IN/OUT), false otherwise.
     *
     * Always assigned to transactions with activity types:
     * InvestmentActivityType.TRANSFER_IN
     * InvestmentActivityType.TRANSFER_OUT
     *
     * @return True if the transaction is an investment transfer, false otherwise.
     */
    public boolean isInvestmentXfer() {
        return hasFlag(Flag.INVESTMENT_XFER);
    }

    public boolean isOnlyInv() {
        return hasOnly(Flag.INVESTMENT);
    }

    public boolean isSplitParent() {
        return hasFlag(Flag.SPLIT_PARENT);
    }

    public boolean isSplitChild() {
        return hasFlag(Flag.SPLIT_CHILD);
    }

    public boolean isLoan() {
        return hasFlag(Flag.LOAN);
    }

    public boolean isVoid() {
        return hasFlag(Flag.VOID);
    }

    public boolean isDetached() {
        // Detached transactions are not visible to the user and do not affect balances.
        // Bill templates are marked detached as well.
        return hasFlag(Flag.DETACHED);
    }

    public boolean isOrphaned() {
        // True meaning is unknown but is always assigned to a transaction
        // whose 'hacct' is NULL or is linked to such a transaction.
        return hasFlag(Flag.ORPHANED);
    }

    public boolean hasUnknownFlags() {
        return (mask & ~KNOWN_MASK) != 0;
    }

    /**
     * Returns the bit positions (0..31) of any unrecognized flags set in this mask.
     * Keeps KNOWN_MASK encapsulated inside GrfttFlags.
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

    public int getSplitChildMask() {
        return Flag.SPLIT_CHILD.ordinal();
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

        void add(MnyTrnGrfttFlags flags) {
            for (int bitPos : flags.getUnknownBitPositions()) {
                bitCounts.merge(bitPos, 1, Integer::sum);
            }
        }

        boolean hasUnknowns() {
            return !bitCounts.isEmpty();
        }

        String getSummary(String accountName) {
            if (bitCounts.isEmpty()) {
                return "No unknown grftt flags found for account: " + accountName;
            }

            StringBuilder sb = new StringBuilder("Unknown grftt flags detected for account: " + accountName + "\n");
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
