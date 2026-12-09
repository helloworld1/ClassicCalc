package org.liberty.android.classiccalc.engine.cc15c;

import java.math.BigDecimal;
import java.math.MathContext;
import org.liberty.android.classiccalc.engine.voyager.CalcErrorException;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd;
import org.liberty.android.classiccalc.engine.voyager.VoyagerDisplay;

/**
 * Clean-room implementation of CC 15C {@code f SOLVE} (secant / Illinois-bracketing root finder)
 * and {@code f ∫_y^x} (Kahan endpoint-singularity-safe transformed Romberg quadrature with
 * display-precision convergence and uncertainty estimate).
 */
public final class SolverIntegrator15C {

    /** User program evaluator callback provided by {@link Engine15C}. */
    public interface ScalarFunction {
        /** Evaluates the target subroutine at scalar {@code x}; returns null if aborted by key. */
        VoyagerBcd eval(VoyagerBcd x);
    }

    private static final MathContext MC = VoyagerBcd.MC_24;
    private static final BigDecimal HALF = new BigDecimal("0.5");

    private SolverIntegrator15C() {}

    // -------------------------------------------------------------------------
    // f SOLVE lbl
    // -------------------------------------------------------------------------

    /**
     * Searches for a root of {@code fn(x) = 0} given initial guesses in {@code Y} and {@code X}.
     *
     * @return {@code true} if a root was found, {@code false} if no root was found (when running
     *     inside a program, the caller skips the next instruction; interactively it displays
     *     {@code Error 8} after placing best estimates on the stack).
     */
    public static boolean solve(State15C state, ScalarFunction fn) {
        double x0 = state.y.requireScalar().toDouble();
        double x1 = state.x.requireScalar().toDouble();
        if (x0 == x1) {
            x1 = (x0 == 0.0) ? 1.0e-3 : x0 * (1.0 + 1.0e-3);
        }

        VoyagerBcd fx0Bcd = fn.eval(doubleToBcd(x0));
        if (fx0Bcd == null) {
            return false;
        }
        double f0 = fx0Bcd.toDouble();
        if (f0 == 0.0) {
            storeSolveResult(state, x0, x1, 0.0);
            return true;
        }

        VoyagerBcd fx1Bcd = fn.eval(doubleToBcd(x1));
        if (fx1Bcd == null) {
            return false;
        }
        double f1 = fx1Bcd.toDouble();
        if (f1 == 0.0) {
            storeSolveResult(state, x1, x0, 0.0);
            return true;
        }

        double bestX = (Math.abs(f1) <= Math.abs(f0)) ? x1 : x0;
        double prevX = (bestX == x1) ? x0 : x1;
        double bestF = (bestX == x1) ? f1 : f0;

        boolean hasBracket = (f0 > 0.0 && f1 < 0.0) || (f0 < 0.0 && f1 > 0.0);
        double a = x0, b = x1, fa = f0, fb = f1;

        if (!hasBracket) {
            double cur0 = x0, cur1 = x1, fc0 = f0, fc1 = f1;
            for (int iter = 0; iter < 60; iter++) {
                double denom = fc1 - fc0;
                double step;
                if (denom == 0.0) {
                    step = Math.max(1e-4, Math.abs(cur1 - cur0)) * ((iter % 2 == 0) ? 1.6 : -2.5);
                } else {
                    step = -fc1 * (cur1 - cur0) / denom;
                }
                double maxStep = Math.max(1.0, Math.abs(cur1 - cur0) * 10.0 + Math.abs(cur1) * 2.0);
                if (Math.abs(step) > maxStep) {
                    step = Math.copySign(maxStep, step);
                }
                if (step == 0.0) {
                    break;
                }
                double next = cur1 + step;
                if (Double.isNaN(next) || Double.isInfinite(next) || Math.abs(next) > 1e99) {
                    break;
                }
                VoyagerBcd fNextBcd = fn.eval(doubleToBcd(next));
                if (fNextBcd == null) {
                    return false;
                }
                double fNext = fNextBcd.toDouble();
                if (Math.abs(fNext) < Math.abs(bestF)) {
                    prevX = bestX;
                    bestX = next;
                    bestF = fNext;
                }
                if (fNext == 0.0 || isClose10Digits(next, cur1)) {
                    if (Math.abs(fNext) <= Math.abs(fc1) * 1e-4 || fNext == 0.0) {
                        storeSolveResult(state, next, cur1, fNext);
                        return true;
                    }
                }
                if ((fc1 > 0.0 && fNext < 0.0) || (fc1 < 0.0 && fNext > 0.0)) {
                    hasBracket = true;
                    a = cur1;
                    b = next;
                    fa = fc1;
                    fb = fNext;
                    break;
                }
                if ((fc0 > 0.0 && fNext < 0.0) || (fc0 < 0.0 && fNext > 0.0)) {
                    hasBracket = true;
                    a = cur0;
                    b = next;
                    fa = fc0;
                    fb = fNext;
                    break;
                }
                cur0 = cur1;
                fc0 = fc1;
                cur1 = next;
                fc1 = fNext;
            }
        }

        if (hasBracket) {
            double prevIter = b;
            for (int iter = 0; iter < 80; iter++) {
                double m;
                if (iter % 3 == 2 || Math.abs(fb - fa) < 1e-300) {
                    m = 0.5 * (a + b);
                } else {
                    m = (a * fb - b * fa) / (fb - fa);
                    if (!(m > Math.min(a, b) && m < Math.max(a, b))) {
                        m = 0.5 * (a + b);
                    }
                }
                VoyagerBcd fmBcd = fn.eval(doubleToBcd(m));
                if (fmBcd == null) {
                    return false;
                }
                double fm = fmBcd.toDouble();
                if (fm == 0.0 || Math.abs(b - a) <= 1e-10 * (1.0 + Math.abs(m))) {
                    storeSolveResult(state, m, prevIter, fm);
                    return true;
                }
                prevIter = m;
                if ((fa > 0.0 && fm < 0.0) || (fa < 0.0 && fm > 0.0)) {
                    b = m;
                    fb = fm;
                    fa *= 0.5;
                } else {
                    a = m;
                    fa = fm;
                    fb *= 0.5;
                }
            }
            double finalM = 0.5 * (a + b);
            VoyagerBcd finalFm = fn.eval(doubleToBcd(finalM));
            if (finalFm == null) {
                return false;
            }
            storeSolveResult(state, finalM, prevIter, finalFm.toDouble());
            return true;
        }

        if (bestF == 0.0 || (Math.abs(bestF) < 1e-9 && isClose10Digits(bestX, prevX))) {
            storeSolveResult(state, bestX, prevX, bestF);
            return true;
        }

        storeSolveResult(state, bestX, prevX, bestF);
        return false;
    }

    private static void storeSolveResult(State15C state, double root, double prev, double fRoot) {
        state.x = Value15C.scalar(doubleToBcd(root));
        state.y = Value15C.scalar(doubleToBcd(prev));
        state.z = Value15C.scalar(doubleToBcd(fRoot));
        if (state.flags[8]) {
            state.imX = VoyagerBcd.ZERO;
            state.imY = VoyagerBcd.ZERO;
            state.imZ = VoyagerBcd.ZERO;
        }
        state.stackLiftEnabled = true;
    }

    private static boolean isClose10Digits(double u, double v) {
        double scale = Math.max(Math.abs(u), Math.abs(v));
        if (scale == 0.0) {
            return true;
        }
        return Math.abs(u - v) <= scale * 1e-10;
    }

    // -------------------------------------------------------------------------
    // f ∫_y^x lbl (Kahan Transformed Romberg Quadrature)
    // -------------------------------------------------------------------------

    /**
     * Numerically integrates {@code fn(t)} from lower limit {@code Y = a} to upper limit
     * {@code X = b} using Kahan's cubic substitution {@code x(u) = m + h*(3u/2 - u^3/2)} and
     * extended midpoint Romberg extrapolation matched to the current display format/digits.
     */
    public static void integrate(State15C state, ScalarFunction fn) {
        VoyagerBcd aBcd = state.y.requireScalar();
        VoyagerBcd bBcd = state.x.requireScalar();
        BigDecimal a = aBcd.toBigDecimal();
        BigDecimal b = bBcd.toBigDecimal();

        if (a.compareTo(b) == 0) {
            storeIntegrateResult(state, VoyagerBcd.ZERO, VoyagerBcd.ZERO, bBcd, aBcd);
            return;
        }

        BigDecimal mid = a.add(b, MC).multiply(HALF, MC);
        BigDecimal halfSpan = b.subtract(a, MC).multiply(HALF, MC);
        double tolScale = computeDispTolerance(state);

        final int maxOrder = 9;
        double[][] r = new double[maxOrder + 1][maxOrder + 1];
        double prevEst = 0.0;
        double est = 0.0;
        double uncertainty = 0.0;
        boolean converged = false;

        for (int k = 0; k <= maxOrder; k++) {
            int n = 1 << k;
            double du = 2.0 / n;
            double sum = 0.0;
            for (int i = 0; i < n; i++) {
                double u = -1.0 + (i + 0.5) * du;
                double weight = 1.5 * (1.0 - u * u);
                double xShift = 0.5 * (3.0 * u - u * u * u);
                BigDecimal xNode = mid.add(halfSpan.multiply(BigDecimal.valueOf(xShift), MC), MC);
                VoyagerBcd fx = fn.eval(VoyagerBcd.fromBigDecimalResult(xNode).value);
                if (fx == null) {
                    return;
                }
                sum += weight * fx.toDouble();
            }
            r[k][0] = halfSpan.doubleValue() * du * sum;
            for (int j = 1; j <= k; j++) {
                double factor = Math.pow(4.0, j);
                r[k][j] = r[k][j - 1] + (r[k][j - 1] - r[k - 1][j - 1]) / (factor - 1.0);
            }
            est = r[k][k];
            if (k >= 2) {
                double diff = Math.abs(est - prevEst);
                double tol = (state.notation == VoyagerDisplay.Notation.FIX)
                        ? tolScale
                        : tolScale * Math.max(Math.abs(est), 1e-12);
                uncertainty = Math.max(diff, Math.abs(r[k][k] - r[k][k - 1]));
                if (k >= 3 && diff <= tol) {
                    converged = true;
                    break;
                }
            }
            prevEst = est;
        }
        if (!converged && uncertainty == 0.0) {
            uncertainty = Math.abs(r[maxOrder][maxOrder] - r[maxOrder][maxOrder - 1]);
        }
        storeIntegrateResult(state, doubleToBcd(est), doubleToBcd(uncertainty), bBcd, aBcd);
    }

    private static void storeIntegrateResult(
            State15C state,
            VoyagerBcd integral,
            VoyagerBcd uncertainty,
            VoyagerBcd bBcd,
            VoyagerBcd aBcd) {
        state.x = Value15C.scalar(integral);
        state.y = Value15C.scalar(uncertainty);
        state.z = Value15C.scalar(bBcd);
        state.t = Value15C.scalar(aBcd);
        if (state.flags[8]) {
            state.imX = VoyagerBcd.ZERO;
            state.imY = VoyagerBcd.ZERO;
            state.imZ = VoyagerBcd.ZERO;
            state.imT = VoyagerBcd.ZERO;
        }
        state.stackLiftEnabled = true;
    }

    private static double computeDispTolerance(State15C state) {
        int d = Math.max(0, Math.min(9, state.displayDigits));
        if (state.notation == VoyagerDisplay.Notation.FIX) {
            return 0.5 * Math.pow(10.0, -d);
        }
        return Math.pow(10.0, -d);
    }

    private static VoyagerBcd doubleToBcd(double d) {
        if (Double.isNaN(d) || Double.isInfinite(d)) {
            throw new CalcErrorException(0);
        }
        if (d == 0.0) {
            return VoyagerBcd.ZERO;
        }
        return VoyagerBcd.fromBigDecimalResult(new BigDecimal(d, MathContext.DECIMAL128)).value;
    }
}
