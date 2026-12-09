package org.liberty.android.classiccalc.engine.cc16c;

import java.math.BigInteger;
import org.liberty.android.classiccalc.engine.voyager.CalcErrorException;

/**
 * Bit-accurate 1..64-bit integer arithmetic ({@code 1'S}, {@code 2'S}, {@code UNSGN}), double-precision
 * ({@code DBL×}, {@code DBL÷}, {@code DBLR}), bitwise logical, shift/rotate, mask, bit test, and
 * loop/conditional helpers for CC 16C.
 */
public final class IntegerAlu16C {

    private IntegerAlu16C() {}

    public static void add(State16C s) {
        int w = s.wsize;
        long m = s.mask();
        long xRaw = s.intX & m;
        long yRaw = s.intY & m;
        if (s.complement == State16C.COMPL_ONES) {
            BigInteger sumU = State16C.toUnsignedBigInt(yRaw).add(State16C.toUnsignedBigInt(xRaw));
            BigInteger limit = BigInteger.ONE.shiftLeft(w);
            boolean carry = sumU.compareTo(limit) >= 0;
            if (carry) {
                sumU = sumU.subtract(limit).add(BigInteger.ONE);
            }
            s.flags[4] = carry;
            BigInteger signedSum = State16C.toBigInt(yRaw, w, State16C.COMPL_ONES)
                    .add(State16C.toBigInt(xRaw, w, State16C.COMPL_ONES));
            BigInteger maxMag = BigInteger.ONE.shiftLeft(w - 1).subtract(BigInteger.ONE);
            s.flags[5] = signedSum.abs().compareTo(maxMag) > 0;
            s.binaryInt(sumU.longValue() & m);
            return;
        }
        BigInteger sumU = State16C.toUnsignedBigInt(yRaw).add(State16C.toUnsignedBigInt(xRaw));
        BigInteger limit = BigInteger.ONE.shiftLeft(w);
        s.flags[4] = sumU.compareTo(limit) >= 0;
        boolean[] ovf = new boolean[1];
        BigInteger val = State16C.toBigInt(yRaw, w, s.complement)
                .add(State16C.toBigInt(xRaw, w, s.complement));
        State16C.fromBigInt(val, w, s.complement, ovf);
        s.flags[5] = ovf[0];
        s.binaryInt(sumU.longValue() & m);
    }

    public static void sub(State16C s) {
        int w = s.wsize;
        long m = s.mask();
        long xRaw = s.intX & m;
        long yRaw = s.intY & m;
        BigInteger yU = State16C.toUnsignedBigInt(yRaw);
        BigInteger xU = State16C.toUnsignedBigInt(xRaw);
        boolean borrow = yU.compareTo(xU) < 0;
        s.flags[4] = borrow;
        BigInteger signedDiff = State16C.toBigInt(yRaw, w, s.complement)
                .subtract(State16C.toBigInt(xRaw, w, s.complement));
        boolean[] ovf = new boolean[1];
        long res = State16C.fromBigInt(signedDiff, w, s.complement, ovf);
        if (s.complement == State16C.COMPL_ONES) {
            BigInteger diff = borrow
                    ? yU.subtract(xU).add(BigInteger.ONE.shiftLeft(w)).subtract(BigInteger.ONE)
                    : yU.subtract(xU);
            res = diff.longValue() & m;
        }
        s.flags[5] = ovf[0];
        s.binaryInt(res);
    }

    public static void mul(State16C s) {
        int w = s.wsize;
        BigInteger xVal = State16C.toBigInt(s.intX, w, s.complement);
        BigInteger yVal = State16C.toBigInt(s.intY, w, s.complement);
        BigInteger prod = yVal.multiply(xVal);
        boolean[] ovf = new boolean[1];
        long res = encodeMultProduct(prod, s.intY, s.intX, w, s.complement, ovf);
        s.flags[5] = ovf[0];
        s.binaryInt(res);
    }

    private static long encodeMultProduct(
            BigInteger prod,
            long yRaw,
            long xRaw,
            int w,
            int compl,
            boolean[] ovf) {
        if (compl == State16C.COMPL_ONES && prod.signum() == 0) {
            boolean negResult = State16C.isNegative(yRaw, w, compl)
                    != State16C.isNegative(xRaw, w, compl);
            ovf[0] = false;
            return negResult ? State16C.wordMask(w) : 0L;
        }
        long encoded = State16C.fromBigInt(prod, w, compl, ovf);
        if (!ovf[0] || compl == State16C.COMPL_UNSGN) {
            return encoded;
        }
        // Signed 16C hardware overflow preserves sign bit + low (w - 1) magnitude bits
        long magMask = (w <= 1) ? 0L : State16C.wordMask(w - 1);
        long lowMag = prod.abs().longValue() & magMask;
        boolean neg = prod.signum() < 0;
        if (!neg) {
            return lowMag;
        }
        long sign = State16C.signBit(w);
        if (compl == State16C.COMPL_TWOS) {
            return sign | ((-lowMag) & magMask);
        }
        return sign | ((~lowMag) & magMask);
    }

    public static void dblMul(State16C s) {
        int w = s.wsize;
        long m = s.mask();
        BigInteger xVal = State16C.toBigInt(s.intX, w, s.complement);
        BigInteger yVal = State16C.toBigInt(s.intY, w, s.complement);
        BigInteger prod = yVal.multiply(xVal);

        BigInteger low;
        BigInteger high;
        if (s.complement == State16C.COMPL_ONES && prod.signum() < 0) {
            BigInteger enc = BigInteger.ONE.shiftLeft(2 * w).subtract(BigInteger.ONE).subtract(prod.abs());
            low = enc.and(BigInteger.ONE.shiftLeft(w).subtract(BigInteger.ONE));
            high = enc.shiftRight(w);
        } else if (s.complement == State16C.COMPL_ONES && prod.signum() == 0) {
            boolean neg = State16C.isNegative(s.intY, w, s.complement)
                    != State16C.isNegative(s.intX, w, s.complement);
            low = neg ? BigInteger.ONE.shiftLeft(w).subtract(BigInteger.ONE) : BigInteger.ZERO;
            high = low;
        } else {
            low = prod;
            high = prod.shiftRight(w);
        }

        s.intLstX = s.intX;
        s.intY = low.longValue() & m;
        s.intX = high.longValue() & m;
        s.stackLiftEnabled = true;
        s.windowScroll = 0;
        s.flags[5] = false;
    }

    public static void div(State16C s) {
        int w = s.wsize;
        BigInteger xVal = State16C.toBigInt(s.intX, w, s.complement);
        if (xVal.signum() == 0) {
            throw new CalcErrorException(0);
        }
        BigInteger yVal = State16C.toBigInt(s.intY, w, s.complement);
        BigInteger q = yVal.divide(xVal);
        BigInteger r = yVal.remainder(xVal);
        s.flags[4] = r.signum() != 0;
        boolean[] ovf = new boolean[1];
        long res = encodeDivQuotient(q, s.intY, s.intX, w, s.complement, ovf);
        s.flags[5] = ovf[0];
        s.binaryInt(res);
    }

    public static void rmd(State16C s) {
        int w = s.wsize;
        BigInteger xVal = State16C.toBigInt(s.intX, w, s.complement);
        if (xVal.signum() == 0) {
            throw new CalcErrorException(0);
        }
        BigInteger yVal = State16C.toBigInt(s.intY, w, s.complement);
        BigInteger r = yVal.remainder(xVal);
        long res = encodeDivQuotient(r, s.intY, s.intX, w, s.complement, new boolean[1]);
        s.binaryInt(res);
    }

    private static long encodeDivQuotient(
            BigInteger q, long yRaw, long xRaw, int w, int compl, boolean[] ovf) {
        if (compl == State16C.COMPL_ONES && q.signum() == 0) {
            ovf[0] = false;
            boolean negY = State16C.isNegative(yRaw, w, compl);
            boolean negX = State16C.isNegative(xRaw, w, compl);
            return (negY != negX) ? State16C.wordMask(w) : 0L;
        }
        return State16C.fromBigInt(q, w, compl, ovf);
    }

    public static void dblDiv(State16C s, boolean remainderMode) {
        int w = s.wsize;
        long m = s.mask();
        BigInteger xVal = State16C.toBigInt(s.intX, w, s.complement);
        if (xVal.signum() == 0) {
            throw new CalcErrorException(0);
        }
        BigInteger u2w = State16C.toUnsignedBigInt(s.intY & m)
                .shiftLeft(w)
                .or(State16C.toUnsignedBigInt(s.intZ & m));
        BigInteger dividend;
        if (s.complement == State16C.COMPL_UNSGN || !u2w.testBit(2 * w - 1)) {
            dividend = u2w;
        } else if (s.complement == State16C.COMPL_ONES) {
            dividend = BigInteger.ONE.shiftLeft(2 * w).subtract(BigInteger.ONE).subtract(u2w).negate();
        } else {
            dividend = u2w.subtract(BigInteger.ONE.shiftLeft(2 * w));
        }

        BigInteger q = dividend.divide(xVal);
        BigInteger r = dividend.remainder(xVal);
        boolean[] ovf = new boolean[1];
        long qEnc = State16C.fromBigInt(q, w, s.complement, ovf);
        if (ovf[0]) {
            throw new CalcErrorException(0);
        }

        long res;
        if (remainderMode) {
            boolean[] rOvf = new boolean[1];
            res = State16C.fromBigInt(r, w, s.complement, rOvf);
        } else {
            res = qEnc;
            s.flags[4] = r.signum() != 0;
        }
        s.flags[5] = false;
        s.intLstX = s.intX;
        s.intX = res;
        s.intY = s.intT;
        s.intZ = s.intT;
        s.stackLiftEnabled = true;
        s.windowScroll = 0;
    }

    public static void sqrt(State16C s) {
        int w = s.wsize;
        if (State16C.isNegative(s.intX, w, s.complement)
                && !State16C.isNegZeroOnes(s.intX, w, s.complement)) {
            throw new CalcErrorException(0);
        }
        BigInteger val = State16C.toBigInt(s.intX, w, s.complement);
        BigInteger root = bigIntSqrt(val);
        s.flags[4] = root.multiply(root).compareTo(val) != 0;
        s.flags[5] = false;
        s.unaryInt(root.longValue() & s.mask());
    }

    public static void abs(State16C s) {
        int w = s.wsize;
        if (s.complement == State16C.COMPL_UNSGN) {
            s.flags[5] = false;
            s.unaryInt(s.intX);
            return;
        }
        BigInteger val = State16C.toBigInt(s.intX, w, s.complement).abs();
        boolean[] ovf = new boolean[1];
        long res = State16C.fromBigInt(val, w, s.complement, ovf);
        s.flags[5] = ovf[0];
        s.unaryInt(res);
    }

    public static void chs(State16C s) {
        int w = s.wsize;
        long m = s.mask();
        long v = s.intX & m;
        long res;
        if (s.complement == State16C.COMPL_ONES) {
            res = (~v) & m;
            s.flags[5] = false;
        } else if (s.complement == State16C.COMPL_TWOS) {
            res = (-v) & m;
            s.flags[5] = (v == State16C.signBit(w));
        } else {
            res = (-v) & m;
            s.flags[5] = (res != 0L);
        }
        s.intX = res;
        s.stackLiftEnabled = true;
        s.windowScroll = 0;
    }

    public static void and(State16C s) {
        s.binaryInt((s.intY & s.intX) & s.mask());
    }

    public static void or(State16C s) {
        s.binaryInt((s.intY | s.intX) & s.mask());
    }

    public static void xor(State16C s) {
        s.binaryInt((s.intY ^ s.intX) & s.mask());
    }

    public static void not(State16C s) {
        s.unaryInt((~s.intX) & s.mask());
    }

    public static void shiftLeft1(State16C s) {
        int w = s.wsize;
        long v = s.intX & s.mask();
        s.flags[4] = (v & State16C.signBit(w)) != 0L;
        s.unaryInt((v << 1) & s.mask());
    }

    public static void shiftRight1(State16C s) {
        long v = s.intX & s.mask();
        s.flags[4] = (v & 1L) != 0L;
        s.unaryInt((v >>> 1) & s.mask());
    }

    public static void arithShiftRight1(State16C s) {
        int w = s.wsize;
        long v = s.intX & s.mask();
        s.flags[4] = (v & 1L) != 0L;
        long msb = (s.complement != State16C.COMPL_UNSGN) ? (v & State16C.signBit(w)) : 0L;
        s.unaryInt(((v >>> 1) | msb) & s.mask());
    }

    public static void leftJustify(State16C s) {
        int w = s.wsize;
        long m = s.mask();
        long sb = State16C.signBit(w);
        long v = s.intX & m;
        s.intLstX = s.intX;
        s.intT = s.intZ;
        s.intZ = s.intY;
        if (v == 0L) {
            s.intY = 0L;
            s.intX = 0L;
        } else {
            int shifts = 0;
            while ((v & sb) == 0L) {
                v = (v << 1) & m;
                shifts++;
            }
            s.intY = v;
            s.intX = shifts & m;
        }
        s.stackLiftEnabled = true;
        s.windowScroll = 0;
    }

    public static void rotateLeft1(State16C s, boolean throughCarry) {
        int w = s.wsize;
        long v = s.intX & s.mask();
        boolean newC = ((v >>> (w - 1)) & 1L) != 0L;
        long fillBit = throughCarry ? (s.flags[4] ? 1L : 0L) : (newC ? 1L : 0L);
        s.flags[4] = newC;
        s.unaryInt(((v << 1) | fillBit) & s.mask());
    }

    public static void rotateRight1(State16C s, boolean throughCarry) {
        int w = s.wsize;
        long v = s.intX & s.mask();
        boolean newC = (v & 1L) != 0L;
        long fillBit = throughCarry ? (s.flags[4] ? 1L : 0L) : (newC ? 1L : 0L);
        s.flags[4] = newC;
        s.unaryInt(((v >>> 1) | (fillBit << (w - 1))) & s.mask());
    }

    public static void rotateN(State16C s, boolean left, boolean throughCarry) {
        int w = s.wsize;
        long count = State16C.magnitudeOf(s.intX, w, s.complement);
        if (Long.compareUnsigned(count, w) > 0) {
            throw new CalcErrorException(2);
        }
        long val = s.intY & s.mask();
        long m = s.mask();
        boolean carry = s.flags[4];
        int n = (int) count;
        for (int i = 0; i < n; i++) {
            if (left) {
                boolean msb = ((val >>> (w - 1)) & 1L) != 0L;
                long fill = throughCarry ? (carry ? 1L : 0L) : (msb ? 1L : 0L);
                carry = msb;
                val = ((val << 1) | fill) & m;
            } else {
                boolean lsb = (val & 1L) != 0L;
                long fill = throughCarry ? (carry ? 1L : 0L) : (lsb ? 1L : 0L);
                carry = lsb;
                val = ((val >>> 1) | (fill << (w - 1))) & m;
            }
        }
        s.flags[4] = carry;
        s.binaryInt(val);
    }

    public static void mask(State16C s, boolean left) {
        int w = s.wsize;
        long count = State16C.magnitudeOf(s.intX, w, s.complement);
        if (Long.compareUnsigned(count, w) > 0) {
            throw new CalcErrorException(2);
        }
        int n = (int) count;
        long res;
        if (n == 0) {
            res = 0L;
        } else if (left) {
            res = (n == 64) ? -1L : (((-1L) << (w - n)) & s.mask());
        } else {
            res = State16C.wordMask(n);
        }
        s.unaryInt(res);
    }

    public static void setOrClearBit(State16C s, boolean set) {
        int w = s.wsize;
        long bit = State16C.magnitudeOf(s.intX, w, s.complement);
        if (Long.compareUnsigned(bit, w) >= 0) {
            throw new CalcErrorException(2);
        }
        long bMask = 1L << (int) bit;
        long res = set ? (s.intY | bMask) : (s.intY & ~bMask);
        s.binaryInt(res & s.mask());
    }

    public static boolean testBit(State16C s) {
        int w = s.wsize;
        long bit = State16C.magnitudeOf(s.intX, w, s.complement);
        if (Long.compareUnsigned(bit, w) >= 0) {
            throw new CalcErrorException(2);
        }
        boolean isSet = (s.intY & (1L << (int) bit)) != 0L;
        s.binaryInt(s.intY & s.mask());
        return isSet;
    }

    public static void popCount(State16C s) {
        s.unaryInt(Long.bitCount(s.intX & s.mask()));
    }

    public static boolean testCondition(State16C s, int testId) {
        BigInteger xVal = State16C.toBigInt(s.intX, s.wsize, s.complement);
        BigInteger yVal = State16C.toBigInt(s.intY, s.wsize, s.complement);
        switch (testId) {
            case Program16C.TEST_X_NE_Y: return xVal.compareTo(yVal) != 0;
            case Program16C.TEST_X_LE_Y: return xVal.compareTo(yVal) <= 0;
            case Program16C.TEST_X_LT_0: return xVal.signum() < 0;
            case Program16C.TEST_X_GT_Y: return xVal.compareTo(yVal) > 0;
            case Program16C.TEST_X_GT_0: return xVal.signum() > 0;
            case Program16C.TEST_X_NE_0: return xVal.signum() != 0;
            case Program16C.TEST_X_EQ_Y: return xVal.compareTo(yVal) == 0;
            case Program16C.TEST_X_EQ_0: return xVal.signum() == 0;
            default: return false;
        }
    }

    /** Decrements or increments 68-bit {@code I} by 1, returning {@code true} if result is non-zero (execute next step). */
    public static boolean stepIndexCounter(State16C s, boolean increment) {
        BigInteger val = s.getIntIAsBigInt();
        BigInteger next = increment ? val.add(BigInteger.ONE) : val.subtract(BigInteger.ONE);
        s.setIntIFromBigInt(next);
        return next.signum() != 0;
    }

    private static BigInteger bigIntSqrt(BigInteger n) {
        if (n.signum() <= 0) {
            return BigInteger.ZERO;
        }
        int bitLen = n.bitLength();
        BigInteger root = BigInteger.ONE.shiftLeft((bitLen + 1) / 2);
        while (true) {
            BigInteger next = root.add(n.divide(root)).shiftRight(1);
            if (next.compareTo(root) >= 0) {
                return root;
            }
            root = next;
        }
    }
}
