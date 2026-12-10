package org.liberty.android.classiccalc.engine.cc16c;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd56Codec;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd;
import org.liberty.android.classiccalc.engine.voyager.VoyagerStack;

/**
 * Floating-point ({@code FLOAT 0..9} / {@code FLOAT .}) operations and hardware-exact
 * {@code Integer <-> FLOAT} ({@code Y * 2^X}) conversions for CC 16C.
 */
public final class Float16C {

    private static final BigDecimal BD_TWO = BigDecimal.valueOf(2L);
    private static final BigDecimal POW2_31 = new BigDecimal(BigInteger.ONE.shiftLeft(31));
    private static final BigDecimal POW2_32 = new BigDecimal(BigInteger.ONE.shiftLeft(32));

    private Float16C() {}

    public static void add(State16C s) {
        VoyagerStack st = s.borrowFloatStack();
        VoyagerBcd.Result r = st.y.addWithOverflow(st.x);
        s.flags[5] = r.overflowed;
        st.binaryDrop(r.value);
        s.commitFloatStack(st);
    }

    public static void sub(State16C s) {
        VoyagerStack st = s.borrowFloatStack();
        VoyagerBcd.Result r = st.y.subWithOverflow(st.x);
        s.flags[5] = r.overflowed;
        st.binaryDrop(r.value);
        s.commitFloatStack(st);
    }

    public static void mul(State16C s) {
        VoyagerStack st = s.borrowFloatStack();
        VoyagerBcd.Result r = st.y.mulWithOverflow(st.x);
        s.flags[5] = r.overflowed;
        st.binaryDrop(r.value);
        s.commitFloatStack(st);
    }

    public static void div(State16C s) {
        VoyagerStack st = s.borrowFloatStack();
        VoyagerBcd.Result r = st.y.divWithOverflow(st.x);
        s.flags[5] = r.overflowed;
        st.binaryDrop(r.value);
        s.commitFloatStack(st);
    }

    public static void sqrt(State16C s) {
        VoyagerStack st = s.borrowFloatStack();
        VoyagerBcd res = st.x.sqrt();
        s.flags[5] = false;
        st.unaryReplace(res);
        s.commitFloatStack(st);
    }

    public static void reciprocal(State16C s) {
        VoyagerStack st = s.borrowFloatStack();
        VoyagerBcd.Result r = st.x.reciprocalWithOverflow();
        s.flags[5] = r.overflowed;
        st.unaryReplace(r.value);
        s.commitFloatStack(st);
    }

    public static void abs(State16C s) {
        VoyagerStack st = s.borrowFloatStack();
        s.flags[5] = false;
        st.unaryReplace(st.x.abs());
        s.commitFloatStack(st);
    }

    public static void chs(State16C s) {
        if (s.floatEntry.isActive()) {
            VoyagerStack st = s.borrowFloatStack();
            s.floatEntry.toggleChs(st);
            s.commitFloatStack(st);
            return;
        }
        s.fltX = s.fltX.negate();
        s.stackLiftEnabled = true;
    }

    public static boolean testCondition(State16C s, int testId) {
        int cmpXY = s.fltX.compareTo(s.fltY);
        int cmpX0 = s.fltX.compareTo(VoyagerBcd.ZERO);
        switch (testId) {
            case Program16C.TEST_X_NE_Y: return cmpXY != 0;
            case Program16C.TEST_X_LE_Y: return cmpXY <= 0;
            case Program16C.TEST_X_LT_0: return cmpX0 < 0;
            case Program16C.TEST_X_GT_Y: return cmpXY > 0;
            case Program16C.TEST_X_GT_0: return cmpX0 > 0;
            case Program16C.TEST_X_NE_0: return cmpX0 != 0;
            case Program16C.TEST_X_EQ_Y: return cmpXY == 0;
            case Program16C.TEST_X_EQ_0: return cmpX0 == 0;
            default: return false;
        }
    }

    /** Decrements or increments float {@code I} by 1.0 (truncating like hardware if needed). */
    public static boolean stepIndexCounter(State16C s, boolean increment) {
        VoyagerBcd next = increment ? s.fltI.add(VoyagerBcd.ONE) : s.fltI.sub(VoyagerBcd.ONE);
        s.fltI = next;
        return !next.isZero();
    }

    /** Converts {@code Integer (Y, X)} -> {@code FLOAT} ({@code X = Y * 2^X}). */
    public static void convertIntToFloat(State16C s, int floatDigits, boolean sciMode) {
        int w = s.wsize;
        BigInteger xExp = State16C.toBigInt(s.intX, w, s.complement);
        BigInteger yMant = State16C.toBigInt(s.intY, w, s.complement);

        VoyagerBcd converted;
        boolean overflow = false;
        if (yMant.signum() == 0) {
            converted = VoyagerBcd.ZERO;
        } else if (xExp.compareTo(BigInteger.valueOf(340)) > 0) {
            converted = yMant.signum() < 0 ? VoyagerBcd.MAX_NEG : VoyagerBcd.MAX_POS;
            overflow = true;
        } else if (xExp.compareTo(BigInteger.valueOf(-340)) < 0) {
            converted = VoyagerBcd.ZERO;
        } else {
            int e = xExp.intValue();
            BigDecimal mantBd = new BigDecimal(yMant);
            BigDecimal prod;
            if (e >= 0) {
                prod = mantBd.multiply(new BigDecimal(BigInteger.ONE.shiftLeft(e)));
            } else {
                prod = mantBd.divide(
                        new BigDecimal(BigInteger.ONE.shiftLeft(-e)), VoyagerBcd.MC_24);
            }
            VoyagerBcd.Result r = VoyagerBcd.fromBigDecimalResult(prod);
            converted = r.value;
            overflow = r.overflowed;
        }

        s.fltLstX = VoyagerBcd56Codec.decodeBcd56(s.intX);
        s.fltX = converted;
        s.fltY = VoyagerBcd56Codec.decodeBcd56(s.intZ);
        s.fltZ = VoyagerBcd56Codec.decodeBcd56(s.intT);
        s.fltT = s.fltZ;
        s.fltI = VoyagerBcd56Codec.decodeBcd56(s.intILow);

        s.floatMode = true;
        s.floatSciMode = sciMode;
        s.floatDigits = floatDigits;
        s.wsize = 56;
        s.windowScroll = 0;
        s.stackLiftEnabled = true;
        s.intEntryActive = false;
        s.floatEntry.cancel();
        s.flags[5] = overflow;
    }

    /** Converts {@code FLOAT} -> {@code Integer} ({@code wsize = 56, 2'S}), setting {@code Y * 2^X = X_float}. */
    public static void convertFloatToInt(State16C s, State16C.Base targetBase) {
        long w56Mask = State16C.wordMask(56);
        VoyagerBcd val = s.fltX;

        long exp2Out = 0L;
        long mantOut = 0L;
        if (!val.isZero()) {
            BigDecimal abs = val.toBigDecimal().abs();
            // Estimate binary exponent e such that abs * 2^(-e) is in [2^31, 2^32)
            double approxLog2 = abs.precision() - 1 - abs.scale();
            int estE = (int) Math.floor(approxLog2 * 3.321928094887362 - 31.0);
            BigDecimal scaled = scaleByPow2(abs, -estE);
            while (scaled.compareTo(POW2_31) < 0) {
                estE--;
                scaled = scaled.multiply(BD_TWO, VoyagerBcd.MC_24);
            }
            while (scaled.compareTo(POW2_32) >= 0) {
                estE++;
                scaled = scaled.divide(BD_TWO, VoyagerBcd.MC_24);
            }
            BigInteger mantMag = scaled.setScale(0, RoundingMode.HALF_UP).toBigIntegerExact();
            if (mantMag.compareTo(POW2_32.toBigIntegerExact()) >= 0) {
                mantMag = mantMag.shiftRight(1);
                estE++;
            }
            BigInteger signedMant = val.isNegative() ? mantMag.negate() : mantMag;
            mantOut = signedMant.longValue() & w56Mask;
            exp2Out = ((long) estE) & w56Mask;
        }

        // Hardware lifts raw Y -> Z -> T and writes (Y_mant, X_exp2) while preserving raw I/LSTx
        s.intLstX = VoyagerBcd56Codec.encodeBcd56(s.fltLstX);
        s.intT = VoyagerBcd56Codec.encodeBcd56(s.fltZ);
        s.intZ = VoyagerBcd56Codec.encodeBcd56(s.fltY);
        s.intY = mantOut;
        s.intX = exp2Out;
        s.intILow = VoyagerBcd56Codec.encodeBcd56(s.fltI);
        s.intITop4 = 0;

        s.floatMode = false;
        s.base = targetBase;
        s.wsize = 56;
        s.complement = State16C.COMPL_TWOS;
        s.windowScroll = 0;
        s.stackLiftEnabled = true;
        s.floatEntry.cancel();
        s.intEntryActive = false;
    }

    private static BigDecimal scaleByPow2(BigDecimal x, int power) {
        if (power == 0) {
            return x;
        }
        if (power > 0) {
            return x.multiply(new BigDecimal(BigInteger.ONE.shiftLeft(power)), VoyagerBcd.MC_24);
        }
        return x.divide(new BigDecimal(BigInteger.ONE.shiftLeft(-power)), VoyagerBcd.MC_24);
    }
}
