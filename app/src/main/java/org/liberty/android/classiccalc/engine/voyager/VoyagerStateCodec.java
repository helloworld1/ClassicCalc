package org.liberty.android.classiccalc.engine.voyager;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.zip.CRC32;

/**
 * Shared {@code "VYGR"} versioned binary state envelope + CRC32 framing across pure-Java Voyager
 * calculator models ({@code CC 12C}, {@code CC 12CP}, and future {@code 15C}/{@code 16C}).
 */
public final class VoyagerStateCodec {

    public static final int MAGIC_VYGR = 0x56594752; // "VYGR"
    public static final int MODEL_12C = 12;
    public static final int MODEL_12CP = 120;
    public static final int MODEL_15C = 15;
    public static final int MODEL_16C = 16;

    private static final int HEADER_SIZE = 16;
    private static final int TRAILER_SIZE = 8;

    private VoyagerStateCodec() {}

    public static boolean isVygrState(byte[] data) {
        if (data == null || data.length < HEADER_SIZE + TRAILER_SIZE) {
            return false;
        }
        return ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).getInt(0) == MAGIC_VYGR;
    }

    public static byte[] encode(int modelId, int version, byte[] payloadBytes) {
        CRC32 crc = new CRC32();
        crc.update(payloadBytes);

        ByteBuffer out = ByteBuffer.allocate(HEADER_SIZE + payloadBytes.length + TRAILER_SIZE)
                .order(ByteOrder.LITTLE_ENDIAN);
        out.putInt(MAGIC_VYGR);
        out.putInt(modelId);
        out.putInt(version);
        out.putInt(payloadBytes.length);
        out.put(payloadBytes);
        out.putLong(crc.getValue());
        return out.array();
    }

    /** Validates framing and CRC32 and returns payload bytes, or {@code null} on mismatch/corruption. */
    public static byte[] decodePayload(byte[] data, int expectedModelId, int expectedVersion) {
        if (!isVygrState(data)) {
            return null;
        }
        ByteBuffer in = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int magic = in.getInt();
        int model = in.getInt();
        int version = in.getInt();
        int payloadLen = in.getInt();
        if (magic != MAGIC_VYGR
                || model != expectedModelId
                || version != expectedVersion
                || payloadLen <= 0
                || data.length != HEADER_SIZE + payloadLen + TRAILER_SIZE) {
            return null;
        }
        byte[] payloadBytes = new byte[payloadLen];
        in.get(payloadBytes);
        long expectedCrc = in.getLong();
        CRC32 crc = new CRC32();
        crc.update(payloadBytes);
        if (crc.getValue() != expectedCrc) {
            return null;
        }
        return payloadBytes;
    }

    public static void writeBcd(ByteBuffer bb, VoyagerBcd v) {
        bb.put((byte) (v.negative ? 1 : 0));
        bb.putInt(v.exponent);
        bb.putLong(v.mantissa10);
    }

    public static VoyagerBcd readBcd(ByteBuffer bb) {
        boolean neg = bb.get() != 0;
        int exp = bb.getInt();
        long mant = bb.getLong();
        return VoyagerBcd.ofRaw(neg, mant, exp);
    }
}
