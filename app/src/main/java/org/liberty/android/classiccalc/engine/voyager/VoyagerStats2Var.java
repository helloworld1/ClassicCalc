package org.liberty.android.classiccalc.engine.voyager;

import java.math.BigDecimal;

/**
 * Shared 2-variable statistics and linear regression ({@code Σ+, Σ-, x̄, x̄w, s, x̂,r, ŷ,r})
 * parameterized by the starting storage register index ({@code 1} for 12C, {@code 2} for 15C).
 */
public final class VoyagerStats2Var {

    private final int baseReg; // R[baseReg + 0..5] = {n, sumX, sumX2, sumY, sumY2, sumXY}

    public VoyagerStats2Var(int baseReg) {
        this.baseReg = baseReg;
    }

    /** Accumulates {@code (X, Y)} ({@code sign = +1}) or removes it ({@code sign = -1}). */
    public void accumulate(VoyagerStack stack, VoyagerBcd[] regs, int sign) {
        VoyagerBcd x = stack.x;
        VoyagerBcd y = stack.y;

        VoyagerBcd deltaN = sign > 0 ? VoyagerBcd.ONE : VoyagerBcd.ONE.negate();
        VoyagerBcd deltaX = sign > 0 ? x : x.negate();
        VoyagerBcd deltaX2 = x.mul(x);
        if (sign < 0) {
            deltaX2 = deltaX2.negate();
        }
        VoyagerBcd deltaY = sign > 0 ? y : y.negate();
        VoyagerBcd deltaY2 = y.mul(y);
        if (sign < 0) {
            deltaY2 = deltaY2.negate();
        }
        VoyagerBcd deltaXY = x.mul(y);
        if (sign < 0) {
            deltaXY = deltaXY.negate();
        }

        regs[baseReg] = regs[baseReg].add(deltaN);
        regs[baseReg + 1] = regs[baseReg + 1].add(deltaX);
        regs[baseReg + 2] = regs[baseReg + 2].add(deltaX2);
        regs[baseReg + 3] = regs[baseReg + 3].add(deltaY);
        regs[baseReg + 4] = regs[baseReg + 4].add(deltaY2);
        regs[baseReg + 5] = regs[baseReg + 5].add(deltaXY);

        stack.lstX = x;
        stack.x = regs[baseReg];
        stack.stackLiftEnabled = false;
    }

    public void clear(VoyagerStack stack, VoyagerBcd[] regs) {
        for (int i = 0; i < 6; i++) {
            regs[baseReg + i] = VoyagerBcd.ZERO;
        }
        stack.x = VoyagerBcd.ZERO;
        stack.y = VoyagerBcd.ZERO;
        stack.z = VoyagerBcd.ZERO;
        stack.t = VoyagerBcd.ZERO;
        stack.stackLiftEnabled = false;
    }

    /** Puts {@code x̄} in {@code X} and {@code ȳ} in {@code Y} (preserving {@code LSTx}). */
    public void computeMean(VoyagerStack stack, VoyagerBcd[] regs) {
        VoyagerBcd n = regs[baseReg];
        if (n.isZero()) {
            throw new CalcErrorException(2);
        }
        VoyagerBcd meanX = regs[baseReg + 1].div(n);
        VoyagerBcd meanY = regs[baseReg + 3].div(n);
        pushTwoResults(stack, meanX, meanY);
    }

    /** Puts weighted mean {@code Σxy / Σx} in {@code X}. */
    public void computeWeightedMean(VoyagerStack stack, VoyagerBcd[] regs) {
        VoyagerBcd sumX = regs[baseReg + 1];
        if (sumX.isZero()) {
            throw new CalcErrorException(2);
        }
        stack.push(regs[baseReg + 5].div(sumX));
    }

    /** Puts sample standard deviations {@code s_x} in {@code X} and {@code s_y} in {@code Y}. */
    public void computeStdDev(VoyagerStack stack, VoyagerBcd[] regs) {
        VoyagerBcd n = regs[baseReg];
        if (n.compareTo(VoyagerBcd.ONE) <= 0) {
            throw new CalcErrorException(2);
        }
        BigDecimal bdN = n.toBigDecimal();
        BigDecimal bdNMinus1 = bdN.subtract(BigDecimal.ONE, VoyagerBcd.MC_24);

        BigDecimal sx = computeSampleStdDev(
                bdN, bdNMinus1, regs[baseReg + 1].toBigDecimal(), regs[baseReg + 2].toBigDecimal());
        BigDecimal sy = computeSampleStdDev(
                bdN, bdNMinus1, regs[baseReg + 3].toBigDecimal(), regs[baseReg + 4].toBigDecimal());
        pushTwoResults(stack, VoyagerBcd.fromBigDecimal(sx), VoyagerBcd.fromBigDecimal(sy));
    }

    /** Puts linear regression estimate {@code ŷ} ({@code forecastY == true}) or {@code x̂} in {@code X} and {@code r} in {@code Y}. */
    public void computeRegressionEstimate(
            VoyagerStack stack, VoyagerBcd[] regs, boolean forecastY) {
        VoyagerBcd nBcd = regs[baseReg];
        if (nBcd.compareTo(VoyagerBcd.ONE) <= 0) {
            throw new CalcErrorException(2);
        }
        BigDecimal n = nBcd.toBigDecimal();
        BigDecimal sumX = regs[baseReg + 1].toBigDecimal();
        BigDecimal sumX2 = regs[baseReg + 2].toBigDecimal();
        BigDecimal sumY = regs[baseReg + 3].toBigDecimal();
        BigDecimal sumY2 = regs[baseReg + 4].toBigDecimal();
        BigDecimal sumXY = regs[baseReg + 5].toBigDecimal();

        BigDecimal mNum = n.multiply(sumXY, VoyagerBcd.MC_24)
                .subtract(sumX.multiply(sumY, VoyagerBcd.MC_24), VoyagerBcd.MC_24);
        BigDecimal varX = n.multiply(sumX2, VoyagerBcd.MC_24)
                .subtract(sumX.multiply(sumX, VoyagerBcd.MC_24), VoyagerBcd.MC_24);
        BigDecimal varY = n.multiply(sumY2, VoyagerBcd.MC_24)
                .subtract(sumY.multiply(sumY, VoyagerBcd.MC_24), VoyagerBcd.MC_24);

        if (varX.signum() <= 0 || varY.signum() <= 0) {
            throw new CalcErrorException(2);
        }

        BigDecimal slope = mNum.divide(varX, VoyagerBcd.MC_24);
        BigDecimal meanX = sumX.divide(n, VoyagerBcd.MC_24);
        BigDecimal meanY = sumY.divide(n, VoyagerBcd.MC_24);
        BigDecimal intercept = meanY.subtract(slope.multiply(meanX, VoyagerBcd.MC_24), VoyagerBcd.MC_24);
        BigDecimal xInput = stack.x.toBigDecimal();

        BigDecimal estimate;
        if (forecastY) {
            estimate = slope.multiply(xInput, VoyagerBcd.MC_24).add(intercept, VoyagerBcd.MC_24);
        } else {
            if (slope.signum() == 0) {
                throw new CalcErrorException(2);
            }
            estimate = xInput.subtract(intercept, VoyagerBcd.MC_24).divide(slope, VoyagerBcd.MC_24);
        }

        BigDecimal rDen = VoyagerBcd.sqrtBig(varX.multiply(varY, VoyagerBcd.MC_24));
        if (rDen.signum() == 0) {
            throw new CalcErrorException(2);
        }
        BigDecimal r = mNum.divide(rDen, VoyagerBcd.MC_24);
        if (r.compareTo(BigDecimal.ONE) > 0) {
            r = BigDecimal.ONE;
        } else if (r.compareTo(BigDecimal.ONE.negate()) < 0) {
            r = BigDecimal.ONE.negate();
        }

        stack.lstX = stack.x;
        stack.liftUnconditionally();
        stack.y = VoyagerBcd.fromBigDecimal(r);
        stack.x = VoyagerBcd.fromBigDecimal(estimate);
        stack.stackLiftEnabled = true;
    }

    /**
     * Puts linear regression coefficients for {@code y = m x + b} ({@code b} in {@code X},
     * {@code m} in {@code Y}), preserving {@code LSTx}.
     */
    public void computeLinearRegression(VoyagerStack stack, VoyagerBcd[] regs) {
        VoyagerBcd nBcd = regs[baseReg];
        if (nBcd.compareTo(VoyagerBcd.ONE) <= 0) {
            throw new CalcErrorException(2);
        }
        BigDecimal n = nBcd.toBigDecimal();
        BigDecimal sumX = regs[baseReg + 1].toBigDecimal();
        BigDecimal sumX2 = regs[baseReg + 2].toBigDecimal();
        BigDecimal sumY = regs[baseReg + 3].toBigDecimal();
        BigDecimal sumXY = regs[baseReg + 5].toBigDecimal();

        BigDecimal mNum = n.multiply(sumXY, VoyagerBcd.MC_24)
                .subtract(sumX.multiply(sumY, VoyagerBcd.MC_24), VoyagerBcd.MC_24);
        BigDecimal varX = n.multiply(sumX2, VoyagerBcd.MC_24)
                .subtract(sumX.multiply(sumX, VoyagerBcd.MC_24), VoyagerBcd.MC_24);
        if (varX.signum() <= 0) {
            throw new CalcErrorException(2);
        }

        BigDecimal slope = mNum.divide(varX, VoyagerBcd.MC_24);
        BigDecimal meanX = sumX.divide(n, VoyagerBcd.MC_24);
        BigDecimal meanY = sumY.divide(n, VoyagerBcd.MC_24);
        BigDecimal intercept = meanY.subtract(slope.multiply(meanX, VoyagerBcd.MC_24), VoyagerBcd.MC_24);
        pushTwoResults(stack, VoyagerBcd.fromBigDecimal(intercept), VoyagerBcd.fromBigDecimal(slope));
    }

    /** Recalls {@code Σx} into {@code X} and {@code Σy} into {@code Y} ({@code RCL Σ+}). */
    public void recallSums(VoyagerStack stack, VoyagerBcd[] regs) {
        pushTwoResults(stack, regs[baseReg + 1], regs[baseReg + 3]);
    }

    private static BigDecimal computeSampleStdDev(
            BigDecimal n, BigDecimal nMinus1, BigDecimal sum, BigDecimal sumSq) {
        BigDecimal num = n.multiply(sumSq, VoyagerBcd.MC_24)
                .subtract(sum.multiply(sum, VoyagerBcd.MC_24), VoyagerBcd.MC_24);
        if (num.signum() < 0) {
            throw new CalcErrorException(2);
        }
        BigDecimal den = n.multiply(nMinus1, VoyagerBcd.MC_24);
        return VoyagerBcd.sqrtBig(num.divide(den, VoyagerBcd.MC_24));
    }

    private static void pushTwoResults(VoyagerStack stack, VoyagerBcd firstX, VoyagerBcd secondY) {
        stack.push(secondY);
        stack.liftUnconditionally();
        stack.x = firstX;
        stack.stackLiftEnabled = true;
    }
}
