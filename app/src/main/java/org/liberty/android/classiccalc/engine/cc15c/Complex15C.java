package org.liberty.android.classiccalc.engine.cc15c;

import java.math.BigDecimal;
import java.math.MathContext;
import org.liberty.android.classiccalc.engine.voyager.CalcErrorException;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd;
import org.liberty.android.classiccalc.engine.voyager.VoyagerDisplay;

/**
 * Complex arithmetic, transcendental, hyperbolic, and polar/rectangular operations for the CC 15C
 * when Flag 8 (Complex mode) is active or entered via {@code f I} / {@code f Re<>Im}.
 *
 * <p>All trig and inverse trig operations evaluate strictly in radians in Complex mode regardless
 * of {@link State15C#angleMode}, matching CC 15C hardware semantics. Only {@code ->P} and {@code
 * ->R} honor {@link State15C#angleMode}.
 */
public final class Complex15C {

    private static final MathContext MC_24 = VoyagerBcd.MC_24;
    private static final BigDecimal TWO = BigDecimal.valueOf(2);
    private static final BigDecimal HALF = new BigDecimal("0.5");
    private static final BigDecimal BD_PI = new BigDecimal("3.14159265358979323846264338328");
    private static final BigDecimal LN10 = VoyagerBcd.lnBig(BigDecimal.TEN);

    private static final class Pair {
        final VoyagerBcd re;
        final VoyagerBcd im;
        final boolean overflowed;

        Pair(VoyagerBcd re, VoyagerBcd im, boolean overflowed) {
            this.re = re;
            this.im = im;
            this.overflowed = overflowed;
        }
    }

    private Complex15C() {}

    /** Activates Complex mode ({@code Flag 8 = true}), allocating 5 pool registers or throwing Error 10. */
    public static void ensureComplexMode(State15C state) {
        if (!state.flags[8]) {
            state.checkPoolDelta(5);
            state.flags[8] = true;
            state.imX = VoyagerBcd.ZERO;
            state.imY = VoyagerBcd.ZERO;
            state.imZ = VoyagerBcd.ZERO;
            state.imT = VoyagerBcd.ZERO;
            state.imLstX = VoyagerBcd.ZERO;
        }
    }

    /** Deactivates Complex mode ({@code Flag 8 = false}), freeing the 5 imaginary stack registers. */
    public static void clearComplexMode(State15C state) {
        state.flags[8] = false;
        state.imX = VoyagerBcd.ZERO;
        state.imY = VoyagerBcd.ZERO;
        state.imZ = VoyagerBcd.ZERO;
        state.imT = VoyagerBcd.ZERO;
        state.imLstX = VoyagerBcd.ZERO;
    }

    /** {@code f I}: forms complex number {@code Y + i*X} and drops the stack. */
    public static void enterImaginary(State15C state) {
        VoyagerBcd reVal = state.y.requireScalar();
        VoyagerBcd imVal = state.x.requireScalar();
        ensureComplexMode(state);
        state.lstX = state.x;
        state.imLstX = state.imX;
        state.x = Value15C.scalar(reVal);
        state.imX = imVal;
        state.y = state.z;
        state.z = state.t;
        state.imY = state.imZ;
        state.imZ = state.imT;
        state.stackLiftEnabled = true;
    }

    /** {@code f Re<>Im}: enables Complex mode if needed and swaps {@code Re(X)} with {@code Im(X)}. */
    public static void swapRealImaginary(State15C state) {
        VoyagerBcd reVal = state.x.requireScalar();
        ensureComplexMode(state);
        state.x = Value15C.scalar(state.imX);
        state.imX = reVal;
        state.stackLiftEnabled = true;
    }

    // -------------------------------------------------------------------------
    // Complex Stack Arithmetic & Functions (called when flags[8] is active)
    // -------------------------------------------------------------------------

    public static void add(State15C state) {
        VoyagerBcd reX = state.x.requireScalar();
        VoyagerBcd reY = state.y.requireScalar();
        VoyagerBcd.Result rRe = reY.addWithOverflow(reX);
        VoyagerBcd.Result rIm = state.imY.addWithOverflow(state.imX);
        applyBinaryOverflow(state, rRe.value, rIm.value, rRe.overflowed || rIm.overflowed);
    }

    public static void sub(State15C state) {
        VoyagerBcd reX = state.x.requireScalar();
        VoyagerBcd reY = state.y.requireScalar();
        VoyagerBcd.Result rRe = reY.subWithOverflow(reX);
        VoyagerBcd.Result rIm = state.imY.subWithOverflow(state.imX);
        applyBinaryOverflow(state, rRe.value, rIm.value, rRe.overflowed || rIm.overflowed);
    }

    public static void mul(State15C state) {
        BigDecimal a = state.y.requireScalar().toBigDecimal();
        BigDecimal b = state.imY.toBigDecimal();
        BigDecimal c = state.x.requireScalar().toBigDecimal();
        BigDecimal d = state.imX.toBigDecimal();
        BigDecimal re = a.multiply(c, MC_24).subtract(b.multiply(d, MC_24), MC_24);
        BigDecimal im = a.multiply(d, MC_24).add(b.multiply(c, MC_24), MC_24);
        Pair p = packPair(re, im);
        applyBinaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void div(State15C state) {
        BigDecimal a = state.y.requireScalar().toBigDecimal();
        BigDecimal b = state.imY.toBigDecimal();
        BigDecimal c = state.x.requireScalar().toBigDecimal();
        BigDecimal d = state.imX.toBigDecimal();
        Pair p = divComplex(a, b, c, d);
        applyBinaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void chs(State15C state) {
        VoyagerBcd reX = state.x.requireScalar();
        state.x = Value15C.scalar(reX.negate());
        state.imX = state.imX.negate();
        state.stackLiftEnabled = true;
    }

    public static void abs(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        BigDecimal mag = hypotBig(a, b);
        VoyagerBcd.Result r = VoyagerBcd.fromBigDecimalResult(mag);
        applyUnaryOverflow(state, r.value, VoyagerBcd.ZERO, r.overflowed);
    }

    public static void reciprocal(State15C state) {
        BigDecimal c = state.x.requireScalar().toBigDecimal();
        BigDecimal d = state.imX.toBigDecimal();
        Pair p = divComplex(BigDecimal.ONE, BigDecimal.ZERO, c, d);
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void square(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        BigDecimal re = a.multiply(a, MC_24).subtract(b.multiply(b, MC_24), MC_24);
        BigDecimal im = TWO.multiply(a, MC_24).multiply(b, MC_24);
        Pair p = packPair(re, im);
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void sqrt(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        BigDecimal[] uv = sqrtComplexBig(a, b);
        Pair p = packPair(uv[0], uv[1]);
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void ln(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        BigDecimal[] w = lnComplexBig(a, b);
        Pair p = packPair(w[0], w[1]);
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void log10(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        BigDecimal[] w = lnComplexBig(a, b);
        Pair p = packPair(w[0].divide(LN10, MC_24), w[1].divide(LN10, MC_24));
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void exp(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        BigDecimal[] w = expComplexBig(a, b);
        if (w == null) {
            clampExpOverflow(state, b);
            return;
        }
        Pair p = packPair(w[0], w[1]);
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void exp10(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        BigDecimal[] w = expComplexBig(a.multiply(LN10, MC_24), b.multiply(LN10, MC_24));
        if (w == null) {
            clampExpOverflow(state, b.multiply(LN10, MC_24));
            return;
        }
        Pair p = packPair(w[0], w[1]);
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void pow(State15C state) {
        BigDecimal yr = state.y.requireScalar().toBigDecimal();
        BigDecimal yi = state.imY.toBigDecimal();
        BigDecimal xr = state.x.requireScalar().toBigDecimal();
        BigDecimal xi = state.imX.toBigDecimal();

        if (yr.signum() == 0 && yi.signum() == 0) {
            if (xr.signum() > 0) {
                applyBinaryOverflow(state, VoyagerBcd.ZERO, VoyagerBcd.ZERO, false);
                return;
            }
            throw new CalcErrorException(0);
        }
        if (yi.signum() == 0 && xi.signum() == 0) {
            VoyagerBcd.Result r = state.y.bcd.powWithOverflow(state.x.bcd);
            applyBinaryOverflow(state, r.value, VoyagerBcd.ZERO, r.overflowed);
            return;
        }

        BigDecimal[] lnY = lnComplexBig(yr, yi);
        BigDecimal pr = xr.multiply(lnY[0], MC_24).subtract(xi.multiply(lnY[1], MC_24), MC_24);
        BigDecimal pi = xr.multiply(lnY[1], MC_24).add(xi.multiply(lnY[0], MC_24), MC_24);
        BigDecimal[] res = expComplexBig(pr, pi);
        if (res == null) {
            VoyagerBcd cosSign = (VoyagerBcd.cosBigRad(pi).signum() < 0)
                    ? VoyagerBcd.MAX_NEG : VoyagerBcd.MAX_POS;
            VoyagerBcd sinSign = (VoyagerBcd.sinBigRad(pi).signum() < 0)
                    ? VoyagerBcd.MAX_NEG : VoyagerBcd.MAX_POS;
            applyBinaryOverflow(state, cosSign, sinSign, true);
            return;
        }
        Pair p = packPair(res[0], res[1]);
        applyBinaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void sin(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        if (b.signum() == 0) {
            VoyagerBcd.Result r = VoyagerBcd.fromBigDecimalResult(VoyagerBcd.sinBigRad(a));
            applyUnaryOverflow(state, r.value, VoyagerBcd.ZERO, r.overflowed);
            return;
        }
        if (b.abs().compareTo(new BigDecimal("235")) > 0) {
            boolean sinNeg = VoyagerBcd.sinBigRad(a).signum() < 0;
            boolean cosNeg = VoyagerBcd.cosBigRad(a).signum() < 0;
            VoyagerBcd reClamp = sinNeg ? VoyagerBcd.MAX_NEG : VoyagerBcd.MAX_POS;
            boolean imNeg = cosNeg ^ (b.signum() < 0);
            VoyagerBcd imClamp = imNeg ? VoyagerBcd.MAX_NEG : VoyagerBcd.MAX_POS;
            applyUnaryOverflow(state, reClamp, imClamp, true);
            return;
        }
        BigDecimal[] shch = sinhCoshBig(b);
        BigDecimal re = VoyagerBcd.sinBigRad(a).multiply(shch[1], MC_24);
        BigDecimal im = VoyagerBcd.cosBigRad(a).multiply(shch[0], MC_24);
        Pair p = packPair(re, im);
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void cos(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        if (b.signum() == 0) {
            VoyagerBcd.Result r = VoyagerBcd.fromBigDecimalResult(VoyagerBcd.cosBigRad(a));
            applyUnaryOverflow(state, r.value, VoyagerBcd.ZERO, r.overflowed);
            return;
        }
        if (b.abs().compareTo(new BigDecimal("235")) > 0) {
            boolean cosNeg = VoyagerBcd.cosBigRad(a).signum() < 0;
            boolean sinNeg = VoyagerBcd.sinBigRad(a).signum() < 0;
            VoyagerBcd reClamp = cosNeg ? VoyagerBcd.MAX_NEG : VoyagerBcd.MAX_POS;
            boolean imNeg = (!sinNeg) ^ (b.signum() < 0);
            VoyagerBcd imClamp = imNeg ? VoyagerBcd.MAX_NEG : VoyagerBcd.MAX_POS;
            applyUnaryOverflow(state, reClamp, imClamp, true);
            return;
        }
        BigDecimal[] shch = sinhCoshBig(b);
        BigDecimal re = VoyagerBcd.cosBigRad(a).multiply(shch[1], MC_24);
        BigDecimal im = VoyagerBcd.sinBigRad(a).multiply(shch[0], MC_24).negate();
        Pair p = packPair(re, im);
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void tan(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        if (b.signum() == 0) {
            VoyagerBcd.Result r = state.x.bcd.tanWithOverflow(VoyagerBcd.AngleMode.RAD);
            applyUnaryOverflow(state, r.value, VoyagerBcd.ZERO, r.overflowed);
            return;
        }
        if (b.abs().compareTo(new BigDecimal("25")) > 0) {
            Pair p = packPair(BigDecimal.ZERO, b.signum() < 0 ? BigDecimal.ONE.negate() : BigDecimal.ONE);
            applyUnaryOverflow(state, p.re, p.im, p.overflowed);
            return;
        }
        BigDecimal twoA = TWO.multiply(a, MC_24);
        BigDecimal twoB = TWO.multiply(b, MC_24);
        BigDecimal[] shch = sinhCoshBig(twoB);
        BigDecimal denom = VoyagerBcd.cosBigRad(twoA).add(shch[1], MC_24);
        if (denom.signum() == 0) {
            applyUnaryOverflow(state, VoyagerBcd.MAX_POS, VoyagerBcd.ZERO, true);
            return;
        }
        BigDecimal re = VoyagerBcd.sinBigRad(twoA).divide(denom, MC_24);
        BigDecimal im = shch[0].divide(denom, MC_24);
        Pair p = packPair(re, im);
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void sinh(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        if (a.abs().compareTo(new BigDecimal("235")) > 0) {
            clampSinhOverflow(state, a, b, true);
            return;
        }
        BigDecimal[] shch = sinhCoshBig(a);
        BigDecimal re = shch[0].multiply(VoyagerBcd.cosBigRad(b), MC_24);
        BigDecimal im = shch[1].multiply(VoyagerBcd.sinBigRad(b), MC_24);
        Pair p = packPair(re, im);
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void cosh(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        if (a.abs().compareTo(new BigDecimal("235")) > 0) {
            clampSinhOverflow(state, a, b, false);
            return;
        }
        BigDecimal[] shch = sinhCoshBig(a);
        BigDecimal re = shch[1].multiply(VoyagerBcd.cosBigRad(b), MC_24);
        BigDecimal im = shch[0].multiply(VoyagerBcd.sinBigRad(b), MC_24);
        Pair p = packPair(re, im);
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void tanh(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        if (a.abs().compareTo(new BigDecimal("25")) > 0) {
            Pair p = packPair(a.signum() < 0 ? BigDecimal.ONE.negate() : BigDecimal.ONE, BigDecimal.ZERO);
            applyUnaryOverflow(state, p.re, p.im, p.overflowed);
            return;
        }
        BigDecimal twoA = TWO.multiply(a, MC_24);
        BigDecimal twoB = TWO.multiply(b, MC_24);
        BigDecimal[] shch = sinhCoshBig(twoA);
        BigDecimal denom = shch[1].add(VoyagerBcd.cosBigRad(twoB), MC_24);
        if (denom.signum() == 0) {
            applyUnaryOverflow(state, VoyagerBcd.MAX_POS, VoyagerBcd.ZERO, true);
            return;
        }
        BigDecimal re = shch[0].divide(denom, MC_24);
        BigDecimal im = VoyagerBcd.sinBigRad(twoB).divide(denom, MC_24);
        Pair p = packPair(re, im);
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void asin(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        BigDecimal[] w = asinhComplexBig(b.negate(), a);
        Pair p = packPair(w[1], w[0].negate());
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void acos(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        BigDecimal[] w = asinhComplexBig(b.negate(), a);
        BigDecimal asinRe = w[1];
        BigDecimal asinIm = w[0].negate();
        BigDecimal halfPi = BD_PI.divide(TWO, MC_24);
        Pair p = packPair(halfPi.subtract(asinRe, MC_24), asinIm.negate());
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void atan(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        BigDecimal[] w = atanhComplexBig(b.negate(), a);
        Pair p = packPair(w[1], w[0].negate());
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void asinh(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        BigDecimal[] w = asinhComplexBig(a, b);
        Pair p = packPair(w[0], w[1]);
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void acosh(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        BigDecimal[] w = acoshComplexBig(a, b);
        Pair p = packPair(w[0], w[1]);
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    public static void atanh(State15C state) {
        BigDecimal a = state.x.requireScalar().toBigDecimal();
        BigDecimal b = state.imX.toBigDecimal();
        BigDecimal[] w = atanhComplexBig(a, b);
        Pair p = packPair(w[0], w[1]);
        applyUnaryOverflow(state, p.re, p.im, p.overflowed);
    }

    /** {@code g ->P} in Complex mode: replaces {@code X = a + bi} with {@code r + theta*i} using {@link State15C#angleMode}. */
    public static void toPolar(State15C state) {
        VoyagerBcd re = state.x.requireScalar();
        VoyagerBcd.PolarResult pr = VoyagerBcd.toPolarWithOverflow(re, state.imX, state.angleMode);
        applyUnaryOverflow(state, pr.r, pr.theta, pr.overflowed);
    }

    /** {@code f ->R} in Complex mode: replaces {@code X = r + theta*i} with {@code x + y*i} using {@link State15C#angleMode}. */
    public static void toRect(State15C state) {
        VoyagerBcd r = state.x.requireScalar();
        VoyagerBcd.RectResult rr = VoyagerBcd.toRectWithOverflow(r, state.imX, state.angleMode);
        applyUnaryOverflow(state, rr.x, rr.y, rr.overflowed);
    }

    /** {@code g RND} in Complex mode: rounds both {@code Re(X)} and {@code Im(X)}. */
    public static void roundComplex(State15C state) {
        VoyagerBcd re = state.x.requireScalar();
        VoyagerBcd newRe = VoyagerDisplay.roundToDisplay15C(re, state.notation, state.displayDigits);
        VoyagerBcd newIm = VoyagerDisplay.roundToDisplay15C(state.imX, state.notation, state.displayDigits);
        state.lstX = state.x;
        state.imLstX = state.imX;
        state.x = Value15C.scalar(newRe);
        state.imX = newIm;
        state.stackLiftEnabled = true;
    }

    // -------------------------------------------------------------------------
    // High-Precision Complex Helpers
    // -------------------------------------------------------------------------

    private static BigDecimal hypotBig(BigDecimal a, BigDecimal b) {
        BigDecimal absA = a.abs();
        BigDecimal absB = b.abs();
        if (absA.signum() == 0) return absB;
        if (absB.signum() == 0) return absA;
        BigDecimal max = absA.compareTo(absB) >= 0 ? absA : absB;
        BigDecimal min = absA.compareTo(absB) >= 0 ? absB : absA;
        BigDecimal ratio = min.divide(max, MC_24);
        return max.multiply(VoyagerBcd.sqrtBig(BigDecimal.ONE.add(ratio.multiply(ratio, MC_24), MC_24)), MC_24);
    }

    private static Pair divComplex(BigDecimal a, BigDecimal b, BigDecimal c, BigDecimal d) {
        if (c.signum() == 0 && d.signum() == 0) {
            throw new CalcErrorException(0);
        }
        BigDecimal re;
        BigDecimal im;
        if (c.abs().compareTo(d.abs()) >= 0) {
            BigDecimal r = d.divide(c, MC_24);
            BigDecimal denom = c.add(d.multiply(r, MC_24), MC_24);
            re = a.add(b.multiply(r, MC_24), MC_24).divide(denom, MC_24);
            im = b.subtract(a.multiply(r, MC_24), MC_24).divide(denom, MC_24);
        } else {
            BigDecimal r = c.divide(d, MC_24);
            BigDecimal denom = d.add(c.multiply(r, MC_24), MC_24);
            re = a.multiply(r, MC_24).add(b, MC_24).divide(denom, MC_24);
            im = b.multiply(r, MC_24).subtract(a, MC_24).divide(denom, MC_24);
        }
        return packPair(re, im);
    }

    private static BigDecimal[] sqrtComplexBig(BigDecimal a, BigDecimal b) {
        if (a.signum() == 0 && b.signum() == 0) {
            return new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO};
        }
        BigDecimal r = hypotBig(a, b);
        if (a.signum() >= 0) {
            BigDecimal u = VoyagerBcd.sqrtBig(r.add(a, MC_24).multiply(HALF, MC_24));
            BigDecimal v = (u.signum() == 0) ? BigDecimal.ZERO : b.divide(TWO.multiply(u, MC_24), MC_24);
            return new BigDecimal[]{u, v};
        }
        BigDecimal vAbs = VoyagerBcd.sqrtBig(r.subtract(a, MC_24).multiply(HALF, MC_24));
        BigDecimal v = (b.signum() < 0) ? vAbs.negate() : vAbs;
        BigDecimal u = (v.signum() == 0) ? BigDecimal.ZERO : b.divide(TWO.multiply(v, MC_24), MC_24);
        return new BigDecimal[]{u, v};
    }

    private static BigDecimal[] lnComplexBig(BigDecimal a, BigDecimal b) {
        if (a.signum() == 0 && b.signum() == 0) {
            throw new CalcErrorException(0);
        }
        BigDecimal r = hypotBig(a, b);
        BigDecimal re = VoyagerBcd.lnBig(r);
        BigDecimal im = atan2Big(b, a);
        return new BigDecimal[]{re, im};
    }

    private static BigDecimal atan2Big(BigDecimal y, BigDecimal x) {
        if (x.signum() > 0) {
            return VoyagerBcd.atanBig(y.divide(x, MC_24));
        }
        if (x.signum() < 0) {
            BigDecimal raw = VoyagerBcd.atanBig(y.divide(x, MC_24));
            return (y.signum() >= 0) ? raw.add(BD_PI, MC_24) : raw.subtract(BD_PI, MC_24);
        }
        if (y.signum() > 0) {
            return BD_PI.divide(TWO, MC_24);
        }
        if (y.signum() < 0) {
            return BD_PI.divide(TWO, MC_24).negate();
        }
        return BigDecimal.ZERO;
    }

    private static BigDecimal[] expComplexBig(BigDecimal a, BigDecimal b) {
        if (a.compareTo(new BigDecimal("235")) > 0) {
            return null;
        }
        if (a.compareTo(new BigDecimal("-235")) < 0) {
            return new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO};
        }
        BigDecimal ea = VoyagerBcd.expBig(a);
        BigDecimal re = ea.multiply(VoyagerBcd.cosBigRad(b), MC_24);
        BigDecimal im = ea.multiply(VoyagerBcd.sinBigRad(b), MC_24);
        return new BigDecimal[]{re, im};
    }

    private static BigDecimal[] sinhCoshBig(BigDecimal a) {
        BigDecimal ea = VoyagerBcd.expBig(a);
        BigDecimal eNeg = BigDecimal.ONE.divide(ea, MC_24);
        return new BigDecimal[]{
                ea.subtract(eNeg, MC_24).multiply(HALF, MC_24),
                ea.add(eNeg, MC_24).multiply(HALF, MC_24)
        };
    }

    private static BigDecimal[] asinhComplexBig(BigDecimal a, BigDecimal b) {
        if (a.signum() < 0) {
            BigDecimal[] pos = asinhComplexBig(a.negate(), b.negate());
            return new BigDecimal[]{pos[0].negate(), pos[1].negate()};
        }
        BigDecimal z2r = a.multiply(a, MC_24).subtract(b.multiply(b, MC_24), MC_24).add(BigDecimal.ONE, MC_24);
        BigDecimal z2i = TWO.multiply(a, MC_24).multiply(b, MC_24);
        BigDecimal[] s = sqrtComplexBig(z2r, z2i);
        if (a.signum() == 0 && b.abs().compareTo(BigDecimal.ONE) > 0) {
            if (b.signum() < 0 && s[1].signum() > 0) {
                s[0] = s[0].negate();
                s[1] = s[1].negate();
            }
        }
        return lnComplexBig(a.add(s[0], MC_24), b.add(s[1], MC_24));
    }

    private static BigDecimal[] acoshComplexBig(BigDecimal a, BigDecimal b) {
        BigDecimal[] sp = sqrtComplexBig(a.add(BigDecimal.ONE, MC_24).multiply(HALF, MC_24),
                b.multiply(HALF, MC_24));
        BigDecimal[] sm = sqrtComplexBig(a.subtract(BigDecimal.ONE, MC_24).multiply(HALF, MC_24),
                b.multiply(HALF, MC_24));
        BigDecimal[] l = lnComplexBig(sp[0].add(sm[0], MC_24), sp[1].add(sm[1], MC_24));
        return new BigDecimal[]{TWO.multiply(l[0], MC_24), TWO.multiply(l[1], MC_24)};
    }

    private static BigDecimal[] atanhComplexBig(BigDecimal a, BigDecimal b) {
        BigDecimal numR = BigDecimal.ONE.add(a, MC_24);
        BigDecimal numI = b;
        BigDecimal denR = BigDecimal.ONE.subtract(a, MC_24);
        BigDecimal denI = b.negate();
        if (denR.signum() == 0 && denI.signum() == 0) {
            throw new CalcErrorException(0);
        }
        BigDecimal denomSq = denR.multiply(denR, MC_24).add(denI.multiply(denI, MC_24), MC_24);
        BigDecimal qr = numR.multiply(denR, MC_24).add(numI.multiply(denI, MC_24), MC_24).divide(denomSq, MC_24);
        BigDecimal qi = numI.multiply(denR, MC_24).subtract(numR.multiply(denI, MC_24), MC_24).divide(denomSq, MC_24);
        BigDecimal[] l = lnComplexBig(qr, qi);
        return new BigDecimal[]{l[0].multiply(HALF, MC_24), l[1].multiply(HALF, MC_24)};
    }

    private static Pair packPair(BigDecimal re, BigDecimal im) {
        VoyagerBcd.Result rRe = VoyagerBcd.fromBigDecimalResult(re);
        VoyagerBcd.Result rIm = VoyagerBcd.fromBigDecimalResult(im);
        return new Pair(rRe.value, rIm.value, rRe.overflowed || rIm.overflowed);
    }

    private static void clampExpOverflow(State15C state, BigDecimal b) {
        VoyagerBcd cosSign = (VoyagerBcd.cosBigRad(b).signum() < 0)
                ? VoyagerBcd.MAX_NEG : VoyagerBcd.MAX_POS;
        VoyagerBcd sinSign = (VoyagerBcd.sinBigRad(b).signum() < 0)
                ? VoyagerBcd.MAX_NEG : VoyagerBcd.MAX_POS;
        applyUnaryOverflow(state, cosSign, sinSign, true);
    }

    private static void clampSinhOverflow(State15C state, BigDecimal a, BigDecimal b, boolean isSinh) {
        boolean cosNeg = VoyagerBcd.cosBigRad(b).signum() < 0;
        boolean sinNeg = VoyagerBcd.sinBigRad(b).signum() < 0;
        boolean reNeg = isSinh ? (cosNeg ^ (a.signum() < 0)) : cosNeg;
        boolean imNeg = isSinh ? sinNeg : (sinNeg ^ (a.signum() < 0));
        applyUnaryOverflow(
                state,
                reNeg ? VoyagerBcd.MAX_NEG : VoyagerBcd.MAX_POS,
                imNeg ? VoyagerBcd.MAX_NEG : VoyagerBcd.MAX_POS,
                true);
    }

    private static void applyUnaryOverflow(State15C state, VoyagerBcd re, VoyagerBcd im, boolean overflowed) {
        state.unaryReplaceScalar(re, im, false);
        if (overflowed) {
            state.flags[9] = true;
            state.updateBlinkFlag();
        }
    }

    private static void applyBinaryOverflow(State15C state, VoyagerBcd re, VoyagerBcd im, boolean overflowed) {
        state.binaryDropScalar(re, im);
        if (overflowed) {
            state.flags[9] = true;
            state.updateBlinkFlag();
        }
    }
}
