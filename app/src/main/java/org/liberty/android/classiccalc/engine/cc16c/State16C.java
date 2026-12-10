package org.liberty.android.classiccalc.engine.cc16c;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.liberty.android.classiccalc.engine.voyager.CalcErrorException;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd56Codec;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd;
import org.liberty.android.classiccalc.engine.voyager.VoyagerDisplay;
import org.liberty.android.classiccalc.engine.voyager.VoyagerNumberEntry;
import org.liberty.android.classiccalc.engine.voyager.VoyagerStack;
import org.liberty.android.classiccalc.engine.voyager.VoyagerStateCodec;

/**
 * Complete persistent and transient state of the pure-Java CC 16C engine, including the shared
 * 406-nibble ({@code 29 × 56-bit}) dynamic data/program memory pool, dual integer ({@code 1..64}
 * bit) and floating-point stacks, 68-bit index register {@code I}, {@code "VYGR"} persistence, and
 * lossless legacy {@code calc16} 2,048-byte RAM migration.
 */
public final class State16C {

    public static final int MODEL_16C = VoyagerStateCodec.MODEL_16C;
    public static final int FORMAT_VERSION = 1;
    public static final int POOL_WORDS = 29;
    public static final int POOL_NIBBLES = POOL_WORDS * 14; // 406 nibbles
    public static final int RETURN_STACK_DEPTH = 4;

    public static final int COMPL_UNSGN = 0;
    public static final int COMPL_ONES = 1;
    public static final int COMPL_TWOS = 2;

    public enum Base {
        HEX(16, 'h'),
        DEC(10, 'd'),
        OCT(8, 'o'),
        BIN(2, 'b');

        public final int radix;
        public final char suffix;

        Base(int radix, char suffix) {
            this.radix = radix;
            this.suffix = suffix;
        }
    }

    public enum Prefix {
        NONE,
        F,
        G,
        GTO,
        GTO_DOT,
        GSB,
        STO,
        STO_DOT,
        RCL,
        RCL_DOT,
        G_LBL,
        G_SF,
        G_CF,
        G_FQ,
        F_WINDOW,
        F_FLOAT
    }

    private static final char[] HEX_7SEG = {
        '0', '1', '2', '3', '4', '5', '6', '7',
        '8', '9', 'A', 'b', 'C', 'd', 'E', 'F'
    };

    // Integer stack (masked to wsize) and float stack
    public long intX = 0L;
    public long intY = 0L;
    public long intZ = 0L;
    public long intT = 0L;
    public long intLstX = 0L;

    public VoyagerBcd fltX = VoyagerBcd.ZERO;
    public VoyagerBcd fltY = VoyagerBcd.ZERO;
    public VoyagerBcd fltZ = VoyagerBcd.ZERO;
    public VoyagerBcd fltT = VoyagerBcd.ZERO;
    public VoyagerBcd fltLstX = VoyagerBcd.ZERO;

    public boolean stackLiftEnabled = true;
    public boolean intEntryActive = false;
    public int intEntryDigits = 0;
    public final VoyagerNumberEntry floatEntry = new VoyagerNumberEntry();

    // 68-bit integer I (low 64 bits + top 4-bit sign/data nibble) and float I
    public long intILow = 0L;
    public int intITop4 = 0;
    public VoyagerBcd fltI = VoyagerBcd.ZERO;

    // Shared 406-nibble data register pool & up to 203 program bytes
    public final byte[] poolNibbles = new byte[POOL_NIBBLES];
    public final List<Byte> program = new ArrayList<>();
    public int pc = 0;
    public final int[] returnStack = new int[RETURN_STACK_DEPTH];
    public int returnDepth = 0;

    // Mode, word size, flags (0..2 user, 3 leading zeros, 4 Carry C, 5 Out-of-range G)
    public Base base = Base.HEX;
    public int complement = COMPL_TWOS;
    public int wsize = 16;
    public boolean floatMode = false;
    public boolean floatSciMode = false;
    public int floatDigits = 4;
    public int windowScroll = 0;
    public final boolean[] flags = new boolean[6];
    public boolean commaDecimal = false;
    public boolean prgmMode = false;
    public int errorCode = -1;

    public Prefix prefix = Prefix.NONE;
    public int gtoDotCount = 0;
    public int gtoDotAccum = 0;

    public void reset() {
        intX = 0L;
        intY = 0L;
        intZ = 0L;
        intT = 0L;
        intLstX = 0L;
        fltX = VoyagerBcd.ZERO;
        fltY = VoyagerBcd.ZERO;
        fltZ = VoyagerBcd.ZERO;
        fltT = VoyagerBcd.ZERO;
        fltLstX = VoyagerBcd.ZERO;
        stackLiftEnabled = true;
        intEntryActive = false;
        intEntryDigits = 0;
        floatEntry.cancel();
        intILow = 0L;
        intITop4 = 0;
        fltI = VoyagerBcd.ZERO;
        Arrays.fill(poolNibbles, (byte) 0);
        program.clear();
        pc = 0;
        Arrays.fill(returnStack, 0);
        returnDepth = 0;
        base = Base.HEX;
        complement = COMPL_TWOS;
        wsize = 16;
        floatMode = false;
        floatSciMode = false;
        floatDigits = 4;
        windowScroll = 0;
        Arrays.fill(flags, false);
        commaDecimal = false;
        prgmMode = false;
        errorCode = -1;
        prefix = Prefix.NONE;
        gtoDotCount = 0;
        gtoDotAccum = 0;
    }

    // -------------------------------------------------------------------------
    // Word Size, Bitmasks, Complements & 68-Bit Index Register Helpers
    // -------------------------------------------------------------------------

    public static long wordMask(int w) {
        return (w >= 64) ? -1L : ((1L << w) - 1L);
    }

    public static long signBit(int w) {
        return 1L << (w - 1);
    }

    public long mask() {
        return wordMask(wsize);
    }

    public static boolean isNegative(long raw, int w, int compl) {
        if (compl == COMPL_UNSGN) {
            return false;
        }
        return ((raw & wordMask(w)) & signBit(w)) != 0L;
    }

    public static boolean isNegZeroOnes(long raw, int w, int compl) {
        return compl == COMPL_ONES && (raw & wordMask(w)) == wordMask(w);
    }

    /** Returns the unsigned 64-bit magnitude of {@code raw} in the given word size and complement. */
    public static long magnitudeOf(long raw, int w, int compl) {
        long m = wordMask(w);
        long v = raw & m;
        if (compl == COMPL_UNSGN || (v & signBit(w)) == 0L) {
            return v;
        }
        return (compl == COMPL_ONES) ? ((~v) & m) : ((-v) & m);
    }

    public static BigInteger toBigInt(long raw, int w, int compl) {
        long m = wordMask(w);
        long v = raw & m;
        if (compl == COMPL_UNSGN || (v & signBit(w)) == 0L) {
            return toUnsignedBigInt(v);
        }
        long mag = (compl == COMPL_ONES) ? ((~v) & m) : ((-v) & m);
        return toUnsignedBigInt(mag).negate();
    }

    public static BigInteger toUnsignedBigInt(long unsignedVal) {
        if (unsignedVal >= 0L) {
            return BigInteger.valueOf(unsignedVal);
        }
        byte[] bytes = new byte[9];
        for (int i = 0; i < 8; i++) {
            bytes[8 - i] = (byte) ((unsignedVal >>> (i * 8)) & 0xffL);
        }
        return new BigInteger(1, bytes);
    }

    /** Encodes a BigInteger result into {@code w} bits according to {@code compl}, tracking overflow {@code G}. */
    public static long fromBigInt(BigInteger val, int w, int compl, boolean[] overflowOut) {
        long m = wordMask(w);
        if (compl == COMPL_UNSGN) {
            BigInteger limit = BigInteger.ONE.shiftLeft(w);
            if (overflowOut != null) {
                overflowOut[0] = val.signum() < 0 || val.compareTo(limit) >= 0;
            }
            return val.longValue() & m;
        }
        if (compl == COMPL_TWOS) {
            BigInteger max = BigInteger.ONE.shiftLeft(w - 1).subtract(BigInteger.ONE);
            BigInteger min = BigInteger.ONE.shiftLeft(w - 1).negate();
            if (overflowOut != null) {
                overflowOut[0] = val.compareTo(min) < 0 || val.compareTo(max) > 0;
            }
            return val.longValue() & m;
        }
        // 1's complement: [-maxMag .. +maxMag] where maxMag = 2^(w-1) - 1; wrap modulo (2^w - 1)?
        BigInteger maxMag = BigInteger.ONE.shiftLeft(w - 1).subtract(BigInteger.ONE);
        if (overflowOut != null) {
            overflowOut[0] = val.abs().compareTo(maxMag) > 0;
        }
        if (val.signum() >= 0) {
            return val.longValue() & m;
        }
        BigInteger abs = val.abs();
        long absBits = abs.longValue() & m;
        return (~absBits) & m;
    }

    public void maskIntegerStackToWsize() {
        long m = mask();
        intX &= m;
        intY &= m;
        intZ &= m;
        intT &= m;
        intLstX &= m;
        windowScroll = 0;
    }

    /** Writes an integer value into 68-bit {@code I}, sign-extending if signed and negative. */
    public void writeIntI(long raw, int srcWsize, int compl) {
        long m = wordMask(srcWsize);
        long v = raw & m;
        boolean neg = isNegative(v, srcWsize, compl);
        if (neg && srcWsize < 64) {
            intILow = v | (~m);
            intITop4 = 0xf;
        } else {
            intILow = v;
            intITop4 = neg ? 0xf : 0x0;
        }
    }

    /** Reads 68-bit {@code I} as an unsigned or signed BigInteger under the active complement. */
    public BigInteger getIntIAsBigInt() {
        byte[] bytes = new byte[9];
        bytes[0] = (byte) (intITop4 & 0xf);
        for (int i = 0; i < 8; i++) {
            bytes[8 - i] = (byte) ((intILow >>> (i * 8)) & 0xffL);
        }
        BigInteger u68 = new BigInteger(1, bytes);
        if (complement == COMPL_UNSGN) {
            return u68;
        }
        if ((intITop4 & 0x8) == 0) {
            return u68;
        }
        BigInteger all68 = BigInteger.ONE.shiftLeft(68).subtract(BigInteger.ONE);
        if (complement == COMPL_ONES) {
            return all68.subtract(u68).negate();
        }
        return u68.subtract(BigInteger.ONE.shiftLeft(68));
    }

    /** Stores a 68-bit BigInteger into {@code (intILow, intITop4)} according to {@code compl}. */
    public void setIntIFromBigInt(BigInteger val) {
        if (complement == COMPL_ONES && val.signum() < 0) {
            BigInteger all68 = BigInteger.ONE.shiftLeft(68).subtract(BigInteger.ONE);
            val = all68.subtract(val.abs());
        } else if (val.signum() < 0) {
            val = BigInteger.ONE.shiftLeft(68).add(val);
        }
        intILow = val.longValue();
        intITop4 = val.shiftRight(64).intValue() & 0xf;
    }

    // -------------------------------------------------------------------------
    // Stack Manipulation Helpers
    // -------------------------------------------------------------------------

    public VoyagerStack borrowFloatStack() {
        VoyagerStack s = new VoyagerStack();
        s.x = fltX;
        s.y = fltY;
        s.z = fltZ;
        s.t = fltT;
        s.lstX = fltLstX;
        s.stackLiftEnabled = stackLiftEnabled;
        return s;
    }

    public void commitFloatStack(VoyagerStack s) {
        fltX = s.x;
        fltY = s.y;
        fltZ = s.z;
        fltT = s.t;
        fltLstX = s.lstX;
        stackLiftEnabled = s.stackLiftEnabled;
    }

    public void pushInt(long v) {
        if (stackLiftEnabled) {
            intT = intZ;
            intZ = intY;
            intY = intX;
        }
        intX = v & mask();
        stackLiftEnabled = true;
        windowScroll = 0;
    }

    public void unaryInt(long res) {
        intLstX = intX;
        intX = res & mask();
        stackLiftEnabled = true;
        windowScroll = 0;
    }

    public void binaryInt(long res) {
        intLstX = intX;
        intX = res & mask();
        intY = intZ;
        intZ = intT;
        stackLiftEnabled = true;
        windowScroll = 0;
    }

    public void enterInt() {
        intT = intZ;
        intZ = intY;
        intY = intX;
        stackLiftEnabled = false;
        intEntryActive = false;
        intEntryDigits = 0;
        windowScroll = 0;
    }

    public void clxInt() {
        intX = 0L;
        stackLiftEnabled = false;
        intEntryActive = false;
        intEntryDigits = 0;
        windowScroll = 0;
    }

    public void swapXYInt() {
        long tmp = intX;
        intX = intY;
        intY = tmp;
        stackLiftEnabled = true;
        windowScroll = 0;
    }

    public void rollDownInt() {
        long oldX = intX;
        intX = intY;
        intY = intZ;
        intZ = intT;
        intT = oldX;
        stackLiftEnabled = true;
        windowScroll = 0;
    }

    public void rollUpInt() {
        long oldT = intT;
        intT = intZ;
        intZ = intY;
        intY = intX;
        intX = oldT;
        stackLiftEnabled = true;
        windowScroll = 0;
    }

    // -------------------------------------------------------------------------
    // Shared 406-Nibble Pool Accounting & Register I/O
    // -------------------------------------------------------------------------

    public int getAllocatedProgBlocks() {
        return (program.size() + 6) / 7;
    }

    public int getAvailableNibbles() {
        return Math.max(0, (POOL_WORDS - getAllocatedProgBlocks()) * 14);
    }

    public int getNibblesPerRegister() {
        return floatMode ? 14 : ((wsize + 3) / 4);
    }

    public int getAvailableDataRegisters() {
        return getAvailableNibbles() / getNibblesPerRegister();
    }

    public void appendProgramByte(byte opcode) {
        if (program.size() >= Program16C.MAX_PROG_BYTES) {
            throw new CalcErrorException(4);
        }
        int insertAt = pc; // pc is 0..program.size(); inserts after step pc
        if (insertAt < 0 || insertAt > program.size()) {
            insertAt = program.size();
        }
        int oldBlocks = getAllocatedProgBlocks();
        program.add(insertAt, opcode);
        pc = insertAt + 1;
        int newBlocks = getAllocatedProgBlocks();
        if (newBlocks > oldBlocks) {
            // Hardware overwrites newly claimed top block(s) from the data pool
            int nibStart = (POOL_WORDS - newBlocks) * 14;
            int nibEnd = (POOL_WORDS - oldBlocks) * 14;
            Arrays.fill(poolNibbles, nibStart, nibEnd, (byte) 0);
        }
    }

    public void deleteCurrentProgramStep() {
        if (pc <= 0 || pc > program.size()) {
            return;
        }
        int oldBlocks = getAllocatedProgBlocks();
        program.remove(pc - 1);
        pc = pc - 1;
        int newBlocks = getAllocatedProgBlocks();
        if (newBlocks < oldBlocks) {
            int nibStart = (POOL_WORDS - oldBlocks) * 14;
            int nibEnd = (POOL_WORDS - newBlocks) * 14;
            Arrays.fill(poolNibbles, nibStart, nibEnd, (byte) 0);
        }
    }

    public void clearProgram() {
        program.clear();
        pc = 0;
        returnDepth = 0;
        Arrays.fill(returnStack, 0);
    }

    public void clearRegisters() {
        Arrays.fill(poolNibbles, 0, getAvailableNibbles(), (byte) 0);
    }

    public int resolveIndirectRegIndex() {
        if (floatMode) {
            if (fltI.isZero()) {
                return 0;
            }
            VoyagerBcd intPart = fltI.abs().intg();
            if (intPart.exponent >= 4) {
                throw new CalcErrorException(3);
            }
            return intPart.toBigDecimal().intValue();
        }
        BigInteger mag = getIntIAsBigInt().abs();
        if (mag.compareTo(BigInteger.valueOf(POOL_NIBBLES)) >= 0) {
            throw new CalcErrorException(3);
        }
        return mag.intValue();
    }

    public long readIntReg(int regIdx) {
        int nibs = getNibblesPerRegister();
        if (regIdx < 0 || regIdx >= getAvailableDataRegisters()) {
            throw new CalcErrorException(3);
        }
        int base = regIdx * nibs;
        long val = 0L;
        for (int i = 0; i < nibs; i++) {
            val |= ((long) (poolNibbles[base + i] & 0xf)) << (i * 4);
        }
        return val & mask();
    }

    public void writeIntReg(int regIdx, long raw) {
        int nibs = getNibblesPerRegister();
        if (regIdx < 0 || regIdx >= getAvailableDataRegisters()) {
            throw new CalcErrorException(3);
        }
        long v = raw & mask();
        int base = regIdx * nibs;
        for (int i = 0; i < nibs; i++) {
            poolNibbles[base + i] = (byte) ((v >>> (i * 4)) & 0xfL);
        }
    }

    public VoyagerBcd readFloatReg(int regIdx) {
        if (regIdx < 0 || regIdx >= getAvailableDataRegisters()) {
            throw new CalcErrorException(3);
        }
        int base = regIdx * 14;
        long word = 0L;
        for (int i = 0; i < 14; i++) {
            word |= ((long) (poolNibbles[base + i] & 0xf)) << (i * 4);
        }
        return VoyagerBcd56Codec.decodeBcd56(word);
    }

    public void writeFloatReg(int regIdx, VoyagerBcd val) {
        if (regIdx < 0 || regIdx >= getAvailableDataRegisters()) {
            throw new CalcErrorException(3);
        }
        long word = VoyagerBcd56Codec.encodeBcd56(val);
        int base = regIdx * 14;
        for (int i = 0; i < 14; i++) {
            poolNibbles[base + i] = (byte) ((word >>> (i * 4)) & 0xfL);
        }
    }

    // -------------------------------------------------------------------------
    // LCD Formatting & Status Indicators
    // -------------------------------------------------------------------------

    public String getStatusIndicators() {
        return getStatusIndicators(isMainDisplayMinusLit());
    }

    public String getStatusIndicators(boolean minusLit) {
        if (errorCode >= 0) {
            return VoyagerDisplay.buildIndicators(
                    false,
                    false,
                    prefix == Prefix.F,
                    prefix == Prefix.G,
                    false,
                    flags[5],
                    false,
                    false,
                    flags[4],
                    prgmMode);
        }
        return VoyagerDisplay.buildIndicators(
                minusLit,
                false,
                prefix == Prefix.F,
                prefix == Prefix.G,
                false,
                flags[5],
                false,
                false,
                flags[4],
                prgmMode);
    }

    private boolean isMainDisplayMinusLit() {
        if (errorCode >= 0 || prgmMode) {
            return false;
        }
        if (floatMode) {
            return floatEntry.isActive() ? floatEntry.isNegativeDisplay() : fltX.isNegative();
        }
        FormattedInt fmt = formatInteger(intX, base, wsize, complement, flags[3], windowScroll);
        return fmt.indMinus;
    }

    public String formatLcd() {
        if (errorCode >= 0) {
            return VoyagerDisplay.formatError(errorCode) + getStatusIndicators(false);
        }
        if (prgmMode) {
            int opcode = (pc > 0 && pc <= program.size()) ? (program.get(pc - 1) & 0xff) : 0;
            return Program16C.formatPrgmStep(pc, opcode) + getStatusIndicators(false);
        }
        if (floatMode) {
            String digits = floatEntry.isActive()
                    ? floatEntry.formatDisplay(commaDecimal, true)
                    : VoyagerDisplay.formatNumber(fltX, floatSciMode, floatDigits, commaDecimal, true);
            boolean minus = floatEntry.isActive() ? floatEntry.isNegativeDisplay() : fltX.isNegative();
            return digits + getStatusIndicators(minus);
        }
        FormattedInt fmt = formatInteger(
                intX, base, wsize, complement, flags[3], windowScroll, intEntryActive ? intEntryDigits : 0);
        return fmt.lcd + getStatusIndicators(fmt.indMinus);
    }

    public String formatShowBasePreview(Base previewBase) {
        FormattedInt fmt = formatInteger(intX, previewBase, wsize, complement, flags[3], 0);
        return fmt.lcd + VoyagerDisplay.buildIndicators(
                fmt.indMinus, false, false, false, false, flags[5], false, false, flags[4], prgmMode);
    }

    public String formatStatusPreview() {
        String digits = String.format(
                Locale.US,
                " %d-%02d-%c%c%c%c",
                complement,
                wsize,
                flags[3] ? '1' : '0',
                flags[2] ? '1' : '0',
                flags[1] ? '1' : '0',
                flags[0] ? '1' : '0');
        return digits + VoyagerDisplay.buildIndicators(
                false, false, false, false, false, flags[5], false, false, flags[4], prgmMode);
    }

    public String formatMemPreview() {
        int freeInBlock = (7 - (program.size() % 7)) % 7;
        String digits = String.format(
                Locale.US, "P-%d  r-%03d", freeInBlock, getAvailableDataRegisters());
        return digits + VoyagerDisplay.buildIndicators(
                false, false, false, false, false, flags[5], false, false, flags[4], prgmMode);
    }

    public String formatClearPrefixFloatMantissa() {
        VoyagerBcd v = floatEntry.isActive() ? floatEntry.toVoyagerBcd() : fltX;
        return v.toMantissaString10() + getStatusIndicators(false);
    }

    public static int maxDigitsInBase(Base b, int w) {
        switch (b) {
            case HEX: return (w + 3) / 4;
            case OCT: return (w + 2) / 3;
            case BIN: return w;
            case DEC:
            default:
                return Long.toUnsignedString(wordMask(w), 10).length();
        }
    }

    /** Result of formatting an integer into the 10-slot CC 16C LCD with windowing dots and `-`. */
    public static final class FormattedInt {
        public final String lcd;
        public final boolean indMinus;
        public final boolean leftDot;
        public final boolean rightDot;

        FormattedInt(String lcd, boolean indMinus, boolean leftDot, boolean rightDot) {
            this.lcd = lcd;
            this.indMinus = indMinus;
            this.leftDot = leftDot;
            this.rightDot = rightDot;
        }
    }

    public static FormattedInt formatInteger(
            long raw, Base b, int w, int compl, boolean leadingZeros, int scroll) {
        return formatInteger(raw, b, w, compl, leadingZeros, scroll, 0);
    }

    public static FormattedInt formatInteger(
            long raw, Base b, int w, int compl, boolean leadingZeros, int scroll, int entryMinDigits) {
        long masked = raw & wordMask(w);
        boolean decNeg = false;
        String digits;
        if (b == Base.DEC) {
            decNeg = isNegative(masked, w, compl);
            long mag = magnitudeOf(masked, w, compl);
            digits = Long.toUnsignedString(mag, 10);
        } else {
            digits = toBaseDigits(masked, b);
        }
        int padTarget = (b != Base.DEC && leadingZeros) ? maxDigitsInBase(b, w) : 0;
        if (entryMinDigits > digits.length()) {
            padTarget = Math.max(padTarget, Math.min(8, entryMinDigits));
        }
        if (digits.length() < padTarget) {
            StringBuilder pad = new StringBuilder(padTarget);
            for (int i = digits.length(); i < padTarget; i++) {
                pad.append('0');
            }
            pad.append(digits);
            digits = pad.toString();
        }

        int len = digits.length();
        int effScroll = Math.max(0, Math.min(len, scroll));
        int end = len - effScroll;
        int start = Math.max(0, end - 8);
        String vis = (end <= 0) ? "" : digits.substring(start, end);
        boolean rightDot = effScroll > 0;
        boolean leftDot = start > 0;
        boolean indMinus = false;

        if (decNeg) {
            if (!leftDot && vis.length() <= 7) {
                vis = "-" + vis;
            } else {
                indMinus = true;
            }
        }

        StringBuilder out = new StringBuilder(12);
        for (int i = vis.length(); i < 8; i++) {
            out.append(' ');
        }
        out.append(vis);
        out.append(leftDot ? " ." : " ");
        out.append(b.suffix);
        if (rightDot) {
            out.append('.');
        }
        return new FormattedInt(out.toString(), indMinus, leftDot, rightDot);
    }

    private static String toBaseDigits(long unsignedVal, Base b) {
        if (unsignedVal == 0L) {
            return "0";
        }
        if (b == Base.HEX) {
            StringBuilder sb = new StringBuilder(16);
            long v = unsignedVal;
            while (v != 0L) {
                sb.append(HEX_7SEG[(int) (v & 0xfL)]);
                v >>>= 4;
            }
            return sb.reverse().toString();
        }
        return Long.toUnsignedString(unsignedVal, b.radix);
    }

    // -------------------------------------------------------------------------
    // Versioned Pure-Java Binary State ("VYGR") + Legacy calc16 Importer
    // -------------------------------------------------------------------------

    public byte[] exportBytes() {
        ByteBuffer p = ByteBuffer.allocate(2048).order(ByteOrder.LITTLE_ENDIAN);
        p.putLong(intX);
        p.putLong(intY);
        p.putLong(intZ);
        p.putLong(intT);
        p.putLong(intLstX);
        p.putLong(intILow);
        p.put((byte) (intITop4 & 0xf));

        VoyagerStateCodec.writeBcd(p, fltX);
        VoyagerStateCodec.writeBcd(p, fltY);
        VoyagerStateCodec.writeBcd(p, fltZ);
        VoyagerStateCodec.writeBcd(p, fltT);
        VoyagerStateCodec.writeBcd(p, fltLstX);
        VoyagerStateCodec.writeBcd(p, fltI);

        p.put((byte) base.ordinal());
        p.put((byte) complement);
        p.put((byte) wsize);
        p.put((byte) floatDigits);
        p.put((byte) windowScroll);
        int modeBits = (floatMode ? 1 : 0)
                | (floatSciMode ? 2 : 0)
                | (commaDecimal ? 4 : 0)
                | (prgmMode ? 8 : 0)
                | (stackLiftEnabled ? 16 : 0);
        p.put((byte) modeBits);
        int flagBits = 0;
        for (int i = 0; i < 6; i++) {
            if (flags[i]) {
                flagBits |= (1 << i);
            }
        }
        p.put((byte) flagBits);
        p.put(poolNibbles);

        p.putInt(program.size());
        p.putInt(pc);
        p.put((byte) returnDepth);
        for (int i = 0; i < RETURN_STACK_DEPTH; i++) {
            p.putInt(returnStack[i]);
        }
        for (byte op : program) {
            p.put(op);
        }

        byte[] payloadBytes = Arrays.copyOf(p.array(), p.position());
        return VoyagerStateCodec.encode(MODEL_16C, FORMAT_VERSION, payloadBytes);
    }

    public boolean importBytes(byte[] data) {
        if (data == null) {
            return false;
        }
        if (VoyagerStateCodec.isVygrState(data)) {
            return importVygrBytes(data);
        }
        if (VoyagerBcd56Codec.isLegacyState2048(data)) {
            return importLegacy2048Bytes(data);
        }
        return false;
    }

    private boolean importVygrBytes(byte[] data) {
        byte[] payload = VoyagerStateCodec.decodePayload(data, MODEL_16C, FORMAT_VERSION);
        if (payload == null) {
            return false;
        }
        reset();
        ByteBuffer p = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN);
        try {
            intX = p.getLong();
            intY = p.getLong();
            intZ = p.getLong();
            intT = p.getLong();
            intLstX = p.getLong();
            intILow = p.getLong();
            intITop4 = p.get() & 0xf;

            fltX = VoyagerStateCodec.readBcd(p);
            fltY = VoyagerStateCodec.readBcd(p);
            fltZ = VoyagerStateCodec.readBcd(p);
            fltT = VoyagerStateCodec.readBcd(p);
            fltLstX = VoyagerStateCodec.readBcd(p);
            fltI = VoyagerStateCodec.readBcd(p);

            int baseOrd = p.get() & 0xff;
            Base[] bases = Base.values();
            base = (baseOrd >= 0 && baseOrd < bases.length) ? bases[baseOrd] : Base.HEX;
            int c = p.get() & 0xff;
            complement = (c >= 0 && c <= 2) ? c : COMPL_TWOS;
            wsize = Math.max(1, Math.min(64, p.get() & 0xff));
            floatDigits = Math.max(0, Math.min(9, p.get() & 0xff));
            windowScroll = Math.max(0, Math.min(64, p.get() & 0xff));

            int modeBits = p.get() & 0xff;
            floatMode = (modeBits & 1) != 0;
            floatSciMode = (modeBits & 2) != 0;
            commaDecimal = (modeBits & 4) != 0;
            prgmMode = (modeBits & 8) != 0;
            stackLiftEnabled = (modeBits & 16) != 0;

            int flagBits = p.get() & 0xff;
            for (int i = 0; i < 6; i++) {
                flags[i] = (flagBits & (1 << i)) != 0;
            }

            p.get(poolNibbles);
            int progLen = Math.max(0, Math.min(Program16C.MAX_PROG_BYTES, p.getInt()));
            pc = p.getInt();
            returnDepth = Math.max(0, Math.min(RETURN_STACK_DEPTH, p.get() & 0xff));
            for (int i = 0; i < RETURN_STACK_DEPTH; i++) {
                returnStack[i] = p.getInt();
            }
            for (int i = 0; i < progLen; i++) {
                program.add(p.get());
            }
            pc = Math.max(0, Math.min(program.size(), pc));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Losslessly imports legacy 2,048-byte {@code calc16} continuous-memory snapshots. */
    private boolean importLegacy2048Bytes(byte[] data) {
        reset();
        ByteBuffer bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);

        int b98 = data[0x098] & 0xff;
        int b99 = data[0x099] & 0xff;
        int b9b = data[0x09b] & 0xff;
        int b9c = data[0x09c] & 0xff;
        int b9d = data[0x09d] & 0xff;
        int b9e = data[0x09e] & 0xff;

        prgmMode = (b98 & 0x01) != 0;
        floatSciMode = (b99 & 0x01) != 0;
        stackLiftEnabled = (b99 & 0x02) == 0;
        for (int i = 0; i < 6; i++) {
            flags[i] = (b9b & (1 << i)) != 0;
        }
        commaDecimal = (b9b & 0x80) != 0;
        windowScroll = b9c & 0x3f;

        int nibs = 16 - ((b9d >>> 4) & 0xf);
        int topBits = Integer.bitCount(b9d & 0xf);
        wsize = Math.max(1, Math.min(64, (nibs - 1) * 4 + (topBits == 0 ? 4 : topBits)));

        complement = Math.min(2, b9e & 0x03);
        int baseNib = (b9e >>> 4) & 0xf;
        if (baseNib == 0x0c) {
            floatMode = true;
            wsize = 56;
            floatDigits = floatSciMode ? 4 : Math.min(9, data[0x038] & 0xf);
        } else {
            floatMode = false;
            if (baseNib == 0x08) {
                base = Base.DEC;
            } else if (baseNib == 0x02) {
                base = Base.OCT;
            } else if (baseNib == 0x04) {
                base = Base.BIN;
            } else {
                base = Base.HEX;
            }
        }

        long rawX = bb.getLong(0x018);
        long rawY = bb.getLong(0x068);
        long rawZ = bb.getLong(0x070);
        long rawT = bb.getLong(0x078);
        long rawLstX = bb.getLong(0x080);
        long rawI = bb.getLong(0x7d0);

        if (floatMode) {
            fltX = VoyagerBcd56Codec.decodeBcd56(rawX);
            fltY = VoyagerBcd56Codec.decodeBcd56(rawY);
            fltZ = VoyagerBcd56Codec.decodeBcd56(rawZ);
            fltT = VoyagerBcd56Codec.decodeBcd56(rawT);
            fltLstX = VoyagerBcd56Codec.decodeBcd56(rawLstX);
            fltI = VoyagerBcd56Codec.decodeBcd56(rawI);
            intX = rawX & 0x00ff_ffff_ffff_ffffL;
            intY = rawY & 0x00ff_ffff_ffff_ffffL;
            intZ = rawZ & 0x00ff_ffff_ffff_ffffL;
            intT = rawT & 0x00ff_ffff_ffff_ffffL;
            intLstX = rawLstX & 0x00ff_ffff_ffff_ffffL;
            intILow = rawI & 0x00ff_ffff_ffff_ffffL;
        } else {
            long wA0 = bb.getLong(0x0a0);
            long m = wordMask(wsize);
            intX = ((rawX & 0x00ff_ffff_ffff_ffffL) | ((wA0 & 0xffL) << 56)) & m;
            intY = ((rawY & 0x00ff_ffff_ffff_ffffL) | (((wA0 >>> 12) & 0xffL) << 56)) & m;
            intZ = ((rawZ & 0x00ff_ffff_ffff_ffffL) | (((wA0 >>> 20) & 0xffL) << 56)) & m;
            intT = ((rawT & 0x00ff_ffff_ffff_ffffL) | (((wA0 >>> 28) & 0xffL) << 56)) & m;
            intLstX = ((rawLstX & 0x00ff_ffff_ffff_ffffL) | (((wA0 >>> 36) & 0xffL) << 56)) & m;
            long w7d8 = bb.getLong(0x7d8);
            intILow = (rawI & 0x00ff_ffff_ffff_ffffL) | (((w7d8 >>> 12) & 0xffL) << 56);
            intITop4 = (int) ((w7d8 >>> 20) & 0xfL);
            fltX = VoyagerBcd56Codec.decodeBcd56(rawX);
            fltY = VoyagerBcd56Codec.decodeBcd56(rawY);
            fltZ = VoyagerBcd56Codec.decodeBcd56(rawZ);
            fltT = VoyagerBcd56Codec.decodeBcd56(rawT);
            fltLstX = VoyagerBcd56Codec.decodeBcd56(rawLstX);
            fltI = VoyagerBcd56Codec.decodeBcd56(rawI);
        }

        // 406-nibble shared pool at 0x6e8 .. 0x7c8
        for (int w = 0; w < POOL_WORDS; w++) {
            long word = bb.getLong(0x6e8 + w * 8);
            for (int n = 0; n < 14; n++) {
                poolNibbles[w * 14 + n] = (byte) ((word >>> (n * 4)) & 0xfL);
            }
        }

        // Program bytes from 0x7c8 downward, 7 bytes per 8-byte word
        int endPtr = bb.getShort(0x7d8) & 0xffff;
        if (endPtr != 0) {
            int progLen = decodeLegacyStepPtr(endPtr);
            progLen = Math.max(0, Math.min(Program16C.MAX_PROG_BYTES, progLen));
            for (int i = 0; i < progLen; i++) {
                int regIdx = i / 7;
                int byteIdx = i % 7;
                program.add(data[0x7c8 - regIdx * 8 + byteIdx]);
            }
            long w7e0 = bb.getLong(0x7e0);
            int pcPtr = (int) (w7e0 & 0xfffL);
            pc = Math.max(0, Math.min(program.size(), decodeLegacyStepPtr(pcPtr)));
        }

        return true;
    }

    private static int decodeLegacyStepPtr(int ptr12) {
        if (ptr12 == 0) {
            return 0;
        }
        int low = ptr12 & 0xff;
        int high = (ptr12 >>> 8) & 0xf;
        return Math.max(0, (0xfc - low) * 7 + high);
    }
}
