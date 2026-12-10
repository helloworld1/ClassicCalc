package org.liberty.android.classiccalc.engine.voyager;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Encodes and decodes 56-bit Voyager BCD register words and imports legacy 2,048-byte
 * continuous-memory state snapshots into {@link VoyagerBcd} values for automatic upgrade
 * migration across Voyager calculator modes.
 */
public final class VoyagerBcd56Codec {

    public static final int LEGACY_STATE_SIZE = 0x800;
    public static final int LEGACY_MAGIC_OFFSET = 0x7f0;
    public static final long LEGACY_MAGIC_VALUE = 0x12bc67d9fe3954afL;

    private VoyagerBcd56Codec() {}

    /**
     * Returns {@code true} if {@code data} has the 2,048-byte legacy continuous-memory layout and
     * magic marker.
     */
    public static boolean isLegacyState2048(byte[] data) {
        if (data == null || data.length != LEGACY_STATE_SIZE) {
            return false;
        }
        ByteBuffer bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        return bb.getLong(LEGACY_MAGIC_OFFSET) == LEGACY_MAGIC_VALUE;
    }

    /**
     * Decodes a 56-bit Voyager BCD register word ({@code [sign:4][mantissa10:40][exp10sComp:12]})
     * into a normalized {@link VoyagerBcd}. Returns {@link VoyagerBcd#ZERO} on non-BCD words.
     */
    public static VoyagerBcd decodeBcd56(long word) {
        int signNib = (int) ((word >>> 52) & 0xfL);
        boolean negative = signNib == 9;

        long mantissa = 0L;
        for (int nib = 12; nib >= 3; nib--) {
            int digit = (int) ((word >>> (nib * 4)) & 0xfL);
            if (digit > 9) {
                return VoyagerBcd.ZERO;
            }
            mantissa = mantissa * 10L + digit;
        }
        if (mantissa == 0L) {
            return VoyagerBcd.ZERO;
        }

        int e2 = (int) ((word >>> 8) & 0xfL);
        int e1 = (int) ((word >>> 4) & 0xfL);
        int e0 = (int) (word & 0xfL);
        if (e2 > 9 || e1 > 9 || e0 > 9) {
            return VoyagerBcd.ZERO;
        }
        int rawExp = e2 * 100 + e1 * 10 + e0;
        int exponent = (rawExp >= 500) ? (rawExp - 1000) : rawExp;
        return VoyagerBcd.ofRaw(negative, mantissa, exponent);
    }

    /**
     * Encodes a {@link VoyagerBcd} into a 56-bit Voyager BCD word
     * ({@code [sign:4][mantissa10:40][exp10sComp:12]}).
     */
    public static long encodeBcd56(VoyagerBcd v) {
        if (v == null || v.isZero()) {
            return 0L;
        }
        long word = v.negative ? (9L << 52) : 0L;
        long m = v.mantissa10;
        for (int nib = 3; nib <= 12; nib++) {
            word |= (m % 10L) << (nib * 4);
            m /= 10L;
        }
        int rawExp = (v.exponent >= 0) ? v.exponent : (1000 + v.exponent);
        word |= ((long) (rawExp / 100) & 0xfL) << 8;
        word |= ((long) ((rawExp / 10) % 10) & 0xfL) << 4;
        word |= (long) (rawExp % 10) & 0xfL;
        return word;
    }

    /** Reads a 2-digit packed BCD count ({@code 00..99}) from the given nibble-aligned byte in a word. */
    public static int readByte(byte[] data, int wordOffset, int byteIndex) {
        return data[wordOffset + byteIndex] & 0xff;
    }
}
