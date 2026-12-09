package org.liberty.android.classiccalc.engine.cc12c;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.liberty.android.classiccalc.engine.voyager.CalcErrorException;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd;
import org.liberty.android.classiccalc.engine.voyager.VoyagerDisplay;
import org.liberty.android.classiccalc.engine.voyager.VoyagerStack;

/**
 * Pure-Java financial, cash-flow ({@code NPV/IRR}), bond ({@code PRICE/YTM}), amortization,
 * depreciation ({@code SL/SOYD/DB}), and actual/30-360 Gregorian calendar algorithms shared across
 * CC 12C and CC 12C Platinum.
 */
public final class Financial12C {

    private static final int MIN_YEAR = 1582;
    private static final int MAX_YEAR = 4046;
    private static final long MIN_EPOCH_DAY = toEpochDay(1582, 10, 15);
    private static final long MAX_EPOCH_DAY = toEpochDay(4046, 11, 25);

    private Financial12C() {}

    /** Applies {@code STO +, -, *, /} arithmetic between {@code current} register value and {@code operand}. */
    public static VoyagerBcd applyRegisterArithmetic(VoyagerBcd current, int op, VoyagerBcd operand) {
        VoyagerBcd.Result res;
        switch (op) {
            case 0:
                res = current.addWithOverflow(operand);
                break;
            case 1:
                res = current.subWithOverflow(operand);
                break;
            case 2:
                res = current.mulWithOverflow(operand);
                break;
            case 3:
                res = current.divWithOverflow(operand);
                break;
            default:
                return current;
        }
        if (res.overflowed) {
            throw new CalcErrorException(1);
        }
        return res.value;
    }

    // -------------------------------------------------------------------------
    // Time Value of Money (n, i, PV, PMT, FV) & Simple Interest / Amortization
    // -------------------------------------------------------------------------

    /** Evaluates TVM balance in 24-digit decimal arithmetic for given period count {@code nVal}. */
    private static BigDecimal tvmBalance(
            BigDecimal nVal,
            BigDecimal r,
            BigDecimal pv,
            BigDecimal pmt,
            BigDecimal fv,
            boolean beginMode,
            boolean compoundC) {
        if (r.signum() == 0) {
            return pv.add(pmt.multiply(nVal, VoyagerBcd.MC_24), VoyagerBcd.MC_24)
                    .add(fv, VoyagerBcd.MC_24);
        }
        BigDecimal onePlusR = BigDecimal.ONE.add(r, VoyagerBcd.MC_24);
        if (onePlusR.signum() <= 0) {
            throw new CalcErrorException(5);
        }
        BigDecimal intN = nVal.setScale(0, RoundingMode.DOWN);
        BigDecimal fracN = nVal.subtract(intN, VoyagerBcd.MC_24);

        BigDecimal oddFactor = BigDecimal.ONE;
        if (fracN.signum() != 0) {
            if (compoundC) {
                oddFactor = powBig(onePlusR, fracN);
            } else {
                oddFactor = BigDecimal.ONE.add(r.multiply(fracN, VoyagerBcd.MC_24), VoyagerBcd.MC_24);
            }
        }
        BigDecimal powNegN = powBig(onePlusR, intN.negate());
        BigDecimal begFactor = beginMode ? onePlusR : BigDecimal.ONE;
        BigDecimal annuity = BigDecimal.ONE.subtract(powNegN, VoyagerBcd.MC_24)
                .divide(r, VoyagerBcd.MC_24)
                .multiply(begFactor, VoyagerBcd.MC_24);

        return pv.multiply(oddFactor, VoyagerBcd.MC_24)
                .add(pmt.multiply(annuity, VoyagerBcd.MC_24), VoyagerBcd.MC_24)
                .add(fv.multiply(powNegN, VoyagerBcd.MC_24), VoyagerBcd.MC_24);
    }

    public static void solveTvm(FinancialState12C s, int target0To4) {
        VoyagerStack stack = s.getStack();
        BigDecimal n = s.getTvmN().toBigDecimal();
        BigDecimal r = s.getTvmI().toBigDecimal().divide(BigDecimal.valueOf(100L), VoyagerBcd.MC_24);
        BigDecimal pv = s.getTvmPv().toBigDecimal();
        BigDecimal pmt = s.getTvmPmt().toBigDecimal();
        BigDecimal fv = s.getTvmFv().toBigDecimal();
        boolean beg = s.isBeginMode();
        boolean cFlag = s.isCompoundOddPeriodC();

        switch (target0To4) {
            case 0: // solve n
                VoyagerBcd solvedN = solveTvmN(r, pv, pmt, fv, beg);
                s.setTvmN(solvedN);
                stack.push(solvedN);
                break;
            case 1: // solve i
                VoyagerBcd solvedI = solveTvmI(n, pv, pmt, fv, beg, cFlag);
                s.setTvmI(solvedI);
                stack.push(solvedI);
                break;
            case 2: // solve PV
                VoyagerBcd solvedPv = solveTvmLinear(0, n, r, pv, pmt, fv, beg, cFlag);
                s.setTvmPv(solvedPv);
                stack.push(solvedPv);
                break;
            case 3: // solve PMT
                VoyagerBcd solvedPmt = solveTvmLinear(1, n, r, pv, pmt, fv, beg, cFlag);
                s.setTvmPmt(solvedPmt);
                stack.push(solvedPmt);
                break;
            case 4: // solve FV
                VoyagerBcd solvedFv = solveTvmLinear(2, n, r, pv, pmt, fv, beg, cFlag);
                s.setTvmFv(solvedFv);
                stack.push(solvedFv);
                break;
            default:
                break;
        }
        s.setTvmSolveReady(true);
    }

    private static VoyagerBcd solveTvmLinear(
            int which, // 0=PV, 1=PMT, 2=FV
            BigDecimal n,
            BigDecimal r,
            BigDecimal pv,
            BigDecimal pmt,
            BigDecimal fv,
            boolean beg,
            boolean cFlag) {
        if (r.compareTo(BigDecimal.ONE.negate()) <= 0 && n.signum() != 0) {
            throw new CalcErrorException(5);
        }
        if (r.signum() == 0) {
            if (which == 0) {
                return VoyagerBcd.fromBigDecimal(
                        pmt.multiply(n, VoyagerBcd.MC_24).add(fv, VoyagerBcd.MC_24).negate());
            } else if (which == 1) {
                if (n.signum() == 0) {
                    throw new CalcErrorException(5);
                }
                return VoyagerBcd.fromBigDecimal(
                        pv.add(fv, VoyagerBcd.MC_24).negate().divide(n, VoyagerBcd.MC_24));
            } else {
                return VoyagerBcd.fromBigDecimal(
                        pv.add(pmt.multiply(n, VoyagerBcd.MC_24), VoyagerBcd.MC_24).negate());
            }
        }
        BigDecimal onePlusR = BigDecimal.ONE.add(r, VoyagerBcd.MC_24);
        BigDecimal intN = n.setScale(0, RoundingMode.DOWN);
        BigDecimal fracN = n.subtract(intN, VoyagerBcd.MC_24);
        BigDecimal oddFactor = BigDecimal.ONE;
        if (fracN.signum() != 0) {
            oddFactor = cFlag
                    ? powBig(onePlusR, fracN)
                    : BigDecimal.ONE.add(r.multiply(fracN, VoyagerBcd.MC_24), VoyagerBcd.MC_24);
        }
        if (oddFactor.signum() == 0) {
            throw new CalcErrorException(5);
        }
        BigDecimal powNegN = powBig(onePlusR, intN.negate());
        BigDecimal begFactor = beg ? onePlusR : BigDecimal.ONE;
        BigDecimal annuity = BigDecimal.ONE.subtract(powNegN, VoyagerBcd.MC_24)
                .divide(r, VoyagerBcd.MC_24)
                .multiply(begFactor, VoyagerBcd.MC_24);

        BigDecimal res;
        if (which == 0) {
            res = pmt.multiply(annuity, VoyagerBcd.MC_24)
                    .add(fv.multiply(powNegN, VoyagerBcd.MC_24), VoyagerBcd.MC_24)
                    .negate()
                    .divide(oddFactor, VoyagerBcd.MC_24);
        } else if (which == 1) {
            if (annuity.signum() == 0) {
                throw new CalcErrorException(5);
            }
            res = pv.multiply(oddFactor, VoyagerBcd.MC_24)
                    .add(fv.multiply(powNegN, VoyagerBcd.MC_24), VoyagerBcd.MC_24)
                    .negate()
                    .divide(annuity, VoyagerBcd.MC_24);
        } else {
            if (powNegN.signum() == 0) {
                throw new CalcErrorException(5);
            }
            res = pv.multiply(oddFactor, VoyagerBcd.MC_24)
                    .add(pmt.multiply(annuity, VoyagerBcd.MC_24), VoyagerBcd.MC_24)
                    .negate()
                    .divide(powNegN, VoyagerBcd.MC_24);
        }
        return VoyagerBcd.fromBigDecimal(res);
    }

    /**
     * Solves TVM for {@code n} using the exact CC 12C round-up-to-next-integer rule when the
     * continuous fractional solution is not within near-integer tolerance.
     */
    private static VoyagerBcd solveTvmN(
            BigDecimal r, BigDecimal pv, BigDecimal pmt, BigDecimal fv, boolean beg) {
        if (r.compareTo(BigDecimal.ONE.negate()) <= 0) {
            throw new CalcErrorException(5);
        }
        BigDecimal continuousN;
        if (r.signum() == 0) {
            if (pmt.signum() == 0) {
                throw new CalcErrorException(5);
            }
            continuousN = pv.add(fv, VoyagerBcd.MC_24).negate().divide(pmt, VoyagerBcd.MC_24);
        } else {
            BigDecimal onePlusR = BigDecimal.ONE.add(r, VoyagerBcd.MC_24);
            BigDecimal begFactor = beg ? onePlusR : BigDecimal.ONE;
            BigDecimal pmtAdj = pmt.multiply(begFactor, VoyagerBcd.MC_24);

            // pv + pmtAdj*(1 - u)/r + fv*u = 0 where u = (1+r)^(-n)
            // => u * (fv - pmtAdj/r) = -(pv + pmtAdj/r)
            BigDecimal pmtOverR = pmtAdj.divide(r, VoyagerBcd.MC_24);
            BigDecimal coeff = fv.subtract(pmtOverR, VoyagerBcd.MC_24);
            BigDecimal rhs = pv.add(pmtOverR, VoyagerBcd.MC_24).negate();
            if (coeff.signum() == 0) {
                throw new CalcErrorException(5);
            }
            BigDecimal u = rhs.divide(coeff, VoyagerBcd.MC_24);
            if (u.signum() <= 0) {
                throw new CalcErrorException(5);
            }
            continuousN = VoyagerBcd.lnBig(u).negate()
                    .divide(VoyagerBcd.lnBig(onePlusR), VoyagerBcd.MC_24);
        }

        if (continuousN.signum() < 0) {
            throw new CalcErrorException(5);
        }
        BigDecimal rounded = roundCc12cN(continuousN);
        return VoyagerBcd.fromBigDecimal(rounded);
    }

    private static BigDecimal roundCc12cN(BigDecimal nCont) {
        if (nCont.signum() == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal floorN = nCont.setScale(0, RoundingMode.DOWN);
        BigDecimal frac = nCont.subtract(floorN, VoyagerBcd.MC_24);
        // CC 12C keeps integer N when mathematical n exceeds floor(N) by less than ~0.005
        if (frac.compareTo(new BigDecimal("0.005")) <= 0) {
            return floorN;
        }
        if (new BigDecimal("0.999999").compareTo(frac) <= 0) {
            return floorN.add(BigDecimal.ONE);
        }
        return floorN.add(BigDecimal.ONE);
    }

    private static VoyagerBcd solveTvmI(
            BigDecimal n,
            BigDecimal pv,
            BigDecimal pmt,
            BigDecimal fv,
            boolean beg,
            boolean cFlag) {
        if (n.signum() <= 0) {
            throw new CalcErrorException(5);
        }
        // Must have at least one cash-flow sign reversal
        boolean hasPos = pv.signum() > 0 || pmt.signum() > 0 || fv.signum() > 0;
        boolean hasNeg = pv.signum() < 0 || pmt.signum() < 0 || fv.signum() < 0;
        if (!hasPos || !hasNeg) {
            throw new CalcErrorException(5);
        }

        double[] guesses = {0.01, -0.01, 0.05, 0.10, 0.001, -0.05, 0.25, -0.25, 0.5, -0.5, 1.0, 2.0, -0.8};
        double root = Double.NaN;
        for (double g : guesses) {
            double solved = solveTvmSecantDouble(n.doubleValue(), pv.doubleValue(), pmt.doubleValue(),
                    fv.doubleValue(), beg, cFlag, g);
            if (!Double.isNaN(solved)) {
                root = solved;
                break;
            }
        }
        if (Double.isNaN(root)) {
            throw new CalcErrorException(5);
        }

        // Refine root in high-precision BigDecimal using secant / Newton iterations
        BigDecimal x0 = BigDecimal.valueOf(root);
        BigDecimal delta = x0.abs().multiply(new BigDecimal("1e-7"), VoyagerBcd.MC_24);
        if (delta.compareTo(new BigDecimal("1e-10")) < 0) {
            delta = new BigDecimal("1e-10");
        }
        BigDecimal x1 = x0.add(delta, VoyagerBcd.MC_24);
        BigDecimal f0 = tvmBalance(n, x0, pv, pmt, fv, beg, cFlag);
        BigDecimal f1 = tvmBalance(n, x1, pv, pmt, fv, beg, cFlag);

        for (int iter = 0; iter < 30; iter++) {
            if (f1.abs().compareTo(new BigDecimal("1e-16")) < 0) {
                break;
            }
            BigDecimal df = f1.subtract(f0, VoyagerBcd.MC_24);
            if (df.signum() == 0) {
                break;
            }
            BigDecimal next = x1.subtract(
                    f1.multiply(x1.subtract(x0, VoyagerBcd.MC_24), VoyagerBcd.MC_24)
                            .divide(df, VoyagerBcd.MC_24),
                    VoyagerBcd.MC_24);
            if (next.compareTo(new BigDecimal("-0.999999999")) <= 0) {
                next = new BigDecimal("-0.999999999");
            }
            x0 = x1;
            f0 = f1;
            x1 = next;
            f1 = tvmBalance(n, x1, pv, pmt, fv, beg, cFlag);
            if (x1.subtract(x0, VoyagerBcd.MC_24).abs().compareTo(new BigDecimal("1e-16")) < 0) {
                break;
            }
        }
        BigDecimal finalErr = tvmBalance(n, x1, pv, pmt, fv, beg, cFlag).abs();
        BigDecimal scaleRef = pv.abs().add(fv.abs()).add(pmt.abs().multiply(n.abs(), VoyagerBcd.MC_24));
        if (scaleRef.signum() > 0
                && finalErr.compareTo(scaleRef.multiply(new BigDecimal("1e-6"), VoyagerBcd.MC_24)) > 0) {
            throw new CalcErrorException(5);
        }
        return VoyagerBcd.fromBigDecimal(x1.multiply(VoyagerBcd.HUNDRED.toBigDecimal(), VoyagerBcd.MC_24));
    }

    private static double solveTvmSecantDouble(
            double n, double pv, double pmt, double fv, boolean beg, boolean cFlag, double guess) {
        double r0 = guess;
        double r1 = guess + 1e-5;
        double f0 = tvmDouble(n, r0, pv, pmt, fv, beg, cFlag);
        double f1 = tvmDouble(n, r1, pv, pmt, fv, beg, cFlag);
        for (int iter = 0; iter < 80; iter++) {
            if (Double.isNaN(f1) || Double.isInfinite(f1)) {
                return Double.NaN;
            }
            if (Math.abs(f1) < 1e-11) {
                return r1;
            }
            double df = f1 - f0;
            if (Math.abs(df) < 1e-22) {
                return Math.abs(f1) < 1e-7 ? r1 : Double.NaN;
            }
            double step = f1 * (r1 - r0) / df;
            if (Double.isNaN(step) || Double.isInfinite(step)) {
                return Double.NaN;
            }
            // Clamp huge steps to keep r > -1
            double next = r1 - Math.max(-0.4, Math.min(2.0, step));
            if (next <= -0.9999999) {
                next = -0.99 + r1 * 0.01;
            }
            if (next > 100.0) {
                return Double.NaN;
            }
            r0 = r1;
            f0 = f1;
            r1 = next;
            f1 = tvmDouble(n, r1, pv, pmt, fv, beg, cFlag);
            if (Math.abs(r1 - r0) < 1e-13 && Math.abs(f1) < 1e-6) {
                return r1;
            }
        }
        return Math.abs(f1) < 1e-5 ? r1 : Double.NaN;
    }

    private static double tvmDouble(
            double n, double r, double pv, double pmt, double fv, boolean beg, boolean cFlag) {
        if (r <= -1.0) {
            return Double.NaN;
        }
        if (Math.abs(r) < 1e-13) {
            return pv + pmt * n + fv;
        }
        double intN = Math.floor(n);
        double fracN = n - intN;
        double oddFactor = 1.0;
        if (fracN != 0.0) {
            oddFactor = cFlag ? Math.pow(1.0 + r, fracN) : (1.0 + r * fracN);
        }
        double powNegN = Math.pow(1.0 + r, -intN);
        double annuity = ((1.0 - powNegN) / r) * (beg ? (1.0 + r) : 1.0);
        return pv * oddFactor + pmt * annuity + fv * powNegN;
    }

    /** Computes simple 360-day (`X`) and 365-day (`Z`) interest via {@code f INT}. */
    public static void computeSimpleInterest(FinancialState12C s) {
        VoyagerStack stack = s.getStack();
        BigDecimal n = s.getTvmN().toBigDecimal();
        BigDecimal iPct = s.getTvmI().toBigDecimal();
        BigDecimal negPv = s.getTvmPv().negate().toBigDecimal();

        BigDecimal baseInt = negPv.multiply(iPct, VoyagerBcd.MC_24)
                .divide(BigDecimal.valueOf(100L), VoyagerBcd.MC_24)
                .multiply(n, VoyagerBcd.MC_24);

        VoyagerBcd int360 = VoyagerBcd.fromBigDecimal(
                baseInt.divide(BigDecimal.valueOf(360L), VoyagerBcd.MC_24));
        VoyagerBcd int365 = VoyagerBcd.fromBigDecimal(
                baseInt.divide(BigDecimal.valueOf(365L), VoyagerBcd.MC_24));
        VoyagerBcd yNegPv = VoyagerBcd.fromBigDecimal(negPv);

        stack.push(int365);
        stack.push(yNegPv);
        stack.push(int360);
    }

    /** Executes {@code f AMORT} for {@code k = X} periods using display-rounded currency amounts. */
    public static void amortize(FinancialState12C s) {
        VoyagerStack stack = s.getStack();
        if (!stack.x.isInteger() || stack.x.compareTo(VoyagerBcd.ONE) < 0 || stack.x.exponent >= 5) {
            throw new CalcErrorException(5);
        }
        int periods = stack.x.toBigDecimal().intValue();
        int nStart = s.getTvmN().isZero() ? 0 : s.getTvmN().toBigDecimal().intValue();
        BigDecimal r = s.getTvmI().toBigDecimal().divide(BigDecimal.valueOf(100L), VoyagerBcd.MC_24);
        boolean sciMode = s.isSciMode();
        int fixDigits = s.getFixDigits();

        VoyagerBcd pvRounded = s.getTvmPv().roundToDisplay(sciMode, fixDigits, true);
        VoyagerBcd pmtRounded = s.getTvmPmt().roundToDisplay(sciMode, fixDigits, true);
        BigDecimal bal = pvRounded.toBigDecimal();
        BigDecimal pmt = pmtRounded.toBigDecimal();

        BigDecimal sumInt = BigDecimal.ZERO;
        BigDecimal sumPrin = BigDecimal.ZERO;

        for (int p = 1; p <= periods; p++) {
            BigDecimal periodInt;
            if (s.isBeginMode() && nStart == 0 && p == 1) {
                periodInt = BigDecimal.ZERO;
            } else {
                VoyagerBcd rawInt = VoyagerBcd.fromBigDecimal(
                        bal.negate().multiply(r, VoyagerBcd.MC_24));
                periodInt = rawInt.roundToDisplay(sciMode, fixDigits, true).toBigDecimal();
            }
            BigDecimal periodPrin = pmt.subtract(periodInt, VoyagerBcd.MC_24);
            bal = bal.add(periodPrin, VoyagerBcd.MC_24);
            sumInt = sumInt.add(periodInt, VoyagerBcd.MC_24);
            sumPrin = sumPrin.add(periodPrin, VoyagerBcd.MC_24);
        }

        VoyagerBcd oldX = stack.x;
        s.setTvmPv(VoyagerBcd.fromBigDecimal(bal));
        s.setTvmN(s.getTvmN().add(oldX));
        s.setTvmSolveReady(true);

        stack.t = stack.y;
        stack.z = oldX;
        stack.y = VoyagerBcd.fromBigDecimal(sumPrin);
        stack.x = VoyagerBcd.fromBigDecimal(sumInt);
        stack.stackLiftEnabled = true;
    }

    // -------------------------------------------------------------------------
    // Cash Flows (g CF0, g CFj, g Nj, RCL g CFj/Nj, f NPV, f IRR, RCL g R/S)
    // -------------------------------------------------------------------------

    public static void storeCf0(FinancialState12C s) {
        if (!s.canStoreCashFlow(0)) {
            throw new CalcErrorException(6);
        }
        VoyagerStack stack = s.getStack();
        s.setCashFlow(0, stack.x);
        s.setTvmN(VoyagerBcd.ZERO);
        s.setNj(0, 1);
        stack.stackLiftEnabled = true;
    }

    public static void storeCfj(FinancialState12C s) {
        VoyagerBcd n = s.getTvmN();
        if (!n.isInteger() || n.negative || n.exponent >= 3) {
            throw new CalcErrorException(6);
        }
        int nextJ = n.toBigDecimal().intValue() + 1;
        if (!s.canStoreCashFlow(nextJ)) {
            throw new CalcErrorException(6);
        }
        VoyagerStack stack = s.getStack();
        s.setCashFlow(nextJ, stack.x);
        s.setNj(nextJ, 1);
        s.setTvmN(VoyagerBcd.fromLong(nextJ));
        stack.stackLiftEnabled = true;
    }

    public static void storeNj(FinancialState12C s) {
        VoyagerBcd n = s.getTvmN();
        if (!n.isInteger() || n.negative || n.exponent >= 3) {
            throw new CalcErrorException(6);
        }
        int j = n.toBigDecimal().intValue();
        if (j < 0 || j > s.getMaxCashFlowIndex()) {
            throw new CalcErrorException(6);
        }
        VoyagerStack stack = s.getStack();
        if (!stack.x.isInteger() || stack.x.negative || stack.x.exponent >= 2) {
            throw new CalcErrorException(6);
        }
        int count = stack.x.toBigDecimal().intValue();
        if (count < 0 || count > 99) {
            throw new CalcErrorException(6);
        }
        s.setNj(j, count);
        stack.stackLiftEnabled = true;
    }

    public static void recallCfj(FinancialState12C s) {
        VoyagerBcd n = s.getTvmN();
        if (!n.isInteger() || n.negative || n.exponent >= 3) {
            throw new CalcErrorException(6);
        }
        int j = n.toBigDecimal().intValue();
        if (!s.canStoreCashFlow(j)) {
            throw new CalcErrorException(6);
        }
        s.getStack().push(s.getCashFlow(j));
        if (j > 0) {
            s.setTvmN(VoyagerBcd.fromLong(j - 1));
        }
    }

    public static void recallNj(FinancialState12C s) {
        VoyagerBcd n = s.getTvmN();
        if (!n.isInteger() || n.negative || n.exponent >= 3) {
            throw new CalcErrorException(6);
        }
        int j = n.toBigDecimal().intValue();
        if (j < 0 || j > s.getMaxCashFlowIndex()) {
            throw new CalcErrorException(6);
        }
        s.getStack().push(VoyagerBcd.fromLong(s.getNj(j)));
    }

    public static void solveNpv(FinancialState12C s) {
        int count = validateCashFlowCount(s);
        BigDecimal r = s.getTvmI().toBigDecimal().divide(BigDecimal.valueOf(100L), VoyagerBcd.MC_24);
        if (r.compareTo(BigDecimal.ONE.negate()) <= 0) {
            throw new CalcErrorException(5);
        }
        BigDecimal npv = evalNpv(s, count, r);
        s.getStack().push(VoyagerBcd.fromBigDecimal(npv));
    }

    public static void solveIrr(FinancialState12C s, boolean useCustomGuess) {
        int count = validateCashFlowCount(s);
        boolean hasPos = false;
        boolean hasNeg = false;
        int cfSignChanges = 0;
        int prevCfSign = 0;
        BigDecimal cumSum = BigDecimal.ZERO;
        int cumSignChanges = 0;
        int prevCumSign = 0;

        for (int j = 0; j <= count; j++) {
            int rep = s.getNj(j);
            if (rep == 0) {
                continue;
            }
            BigDecimal cf = s.getCashFlow(j).toBigDecimal();
            int sg = cf.signum();
            if (sg > 0) hasPos = true;
            if (sg < 0) hasNeg = true;
            if (sg != 0) {
                if (prevCfSign != 0 && sg != prevCfSign) {
                    cfSignChanges++;
                }
                prevCfSign = sg;
            }
            for (int k = 0; k < rep; k++) {
                cumSum = cumSum.add(cf, VoyagerBcd.MC_24);
                int csg = cumSum.signum();
                if (csg != 0) {
                    if (prevCumSign != 0 && csg != prevCumSign) {
                        cumSignChanges++;
                    }
                    prevCumSign = csg;
                }
            }
        }
        if (!hasPos || !hasNeg) {
            throw new CalcErrorException(7);
        }
        if (!useCustomGuess
                && cfSignChanges > 1
                && (cumSignChanges != 1 || cumSum.signum() == 0)) {
            throw new CalcErrorException(3);
        }

        BigDecimal v;
        if (useCustomGuess) {
            BigDecimal onePlusR = BigDecimal.ONE.add(
                    s.getStack().x.toBigDecimal().divide(BigDecimal.valueOf(100L), VoyagerBcd.MC_24),
                    VoyagerBcd.MC_24);
            if (onePlusR.signum() <= 0) {
                throw new CalcErrorException(3);
            }
            v = BigDecimal.ONE.divide(onePlusR, VoyagerBcd.MC_24);
        } else {
            v = BigDecimal.ONE;
        }

        boolean converged = false;
        BigDecimal maxV = new BigDecimal("1e12");
        BigDecimal tol = new BigDecimal("1e-16");
        for (int iter = 0; iter < 200; iter++) {
            BigDecimal p = BigDecimal.ZERO;
            BigDecimal dp = BigDecimal.ZERO;
            for (int j = count; j >= 0; j--) {
                BigDecimal cf = s.getCashFlow(j).toBigDecimal();
                int rep = s.getNj(j);
                for (int k = 0; k < rep; k++) {
                    dp = dp.multiply(v, VoyagerBcd.MC_24).add(p, VoyagerBcd.MC_24);
                    p = p.multiply(v, VoyagerBcd.MC_24).add(cf, VoyagerBcd.MC_24);
                }
            }
            if (p.signum() == 0) {
                converged = true;
                break;
            }
            if (dp.signum() == 0) {
                throw new CalcErrorException(0);
            }
            BigDecimal step = p.divide(dp, VoyagerBcd.MC_24);
            BigDecimal nextV = v.subtract(step, VoyagerBcd.MC_24);
            if (nextV.abs().compareTo(maxV) > 0) {
                throw new CalcErrorException(3);
            }
            if (nextV.signum() > 0
                    && step.abs().compareTo(nextV.abs().multiply(tol, VoyagerBcd.MC_24)) <= 0) {
                v = nextV;
                converged = true;
                break;
            }
            v = nextV;
        }
        if (!converged || v.signum() <= 0) {
            throw new CalcErrorException(3);
        }

        BigDecimal irrBd = BigDecimal.ONE
                .divide(v, VoyagerBcd.MC_24)
                .subtract(BigDecimal.ONE, VoyagerBcd.MC_24)
                .multiply(BigDecimal.valueOf(100L), VoyagerBcd.MC_24);
        VoyagerBcd irrPct = VoyagerBcd.fromBigDecimal(irrBd);
        s.setTvmI(irrPct);
        s.getStack().push(irrPct);
    }

    private static BigDecimal evalNpv(FinancialState12C s, int maxJ, BigDecimal r) {
        BigDecimal factor = BigDecimal.ONE.add(r, VoyagerBcd.MC_24);
        BigDecimal invFactor = BigDecimal.ONE.divide(factor, VoyagerBcd.MC_24);
        BigDecimal disc = BigDecimal.ONE;
        BigDecimal sum = BigDecimal.ZERO;
        for (int j = 0; j <= maxJ; j++) {
            BigDecimal cf = s.getCashFlow(j).toBigDecimal();
            int rep = s.getNj(j);
            if (j == 0) {
                if (rep > 0) {
                    sum = sum.add(cf, VoyagerBcd.MC_24);
                }
                continue;
            }
            for (int k = 0; k < rep; k++) {
                disc = disc.multiply(invFactor, VoyagerBcd.MC_24);
                sum = sum.add(cf.multiply(disc, VoyagerBcd.MC_24), VoyagerBcd.MC_24);
            }
        }
        return sum;
    }

    private static int validateCashFlowCount(FinancialState12C s) {
        VoyagerBcd nBcd = s.getTvmN();
        if (!nBcd.isInteger() || nBcd.negative || nBcd.exponent >= 3) {
            throw new CalcErrorException(6);
        }
        int n = nBcd.toBigDecimal().intValue();
        if (!s.canSolveCashFlows(n)) {
            throw new CalcErrorException(6);
        }
        return n;
    }

    // -------------------------------------------------------------------------
    // Bonds (f PRICE, f YTM)
    // -------------------------------------------------------------------------

    private static final class BondSchedule {
        final int remainingCoupons;
        final BigDecimal dsc;
        final BigDecimal e;
        final BigDecimal accrued;
        final BigDecimal semiCoupon;

        BondSchedule(int remainingCoupons, BigDecimal dsc, BigDecimal e, BigDecimal accrued, BigDecimal semiCoupon) {
            this.remainingCoupons = remainingCoupons;
            this.dsc = dsc;
            this.e = e;
            this.accrued = accrued;
            this.semiCoupon = semiCoupon;
        }
    }

    private static BondSchedule buildBondSchedule(FinancialState12C s) {
        VoyagerStack stack = s.getStack();
        boolean dmy = s.isDmyMode();
        int[] buy = parseDate(stack.y, dmy, 8);
        int[] mat = parseDate(stack.x, dmy, 8);
        long buyEpoch = toEpochDay(buy[0], buy[1], buy[2]);
        long matEpoch = toEpochDay(mat[0], mat[1], mat[2]);
        if (buyEpoch >= matEpoch) {
            throw new CalcErrorException(8);
        }

        // Step backward in 6-month coupon periods using maturity's day-of-month; only the
        // bracketing coupon dates (prev, next) are validated against actual month lengths (Error 8).
        int k = 0;
        int nextY = mat[0];
        int nextM = mat[1];
        int prevY;
        int prevM;
        while (true) {
            k++;
            int totalMonths = (mat[0] * 12 + (mat[1] - 1)) - 6 * k;
            prevY = Math.floorDiv(totalMonths, 12);
            prevM = Math.floorMod(totalMonths, 12) + 1;
            if (compareYmd(prevY, prevM, mat[2], buy[0], buy[1], buy[2]) <= 0) {
                break;
            }
            nextY = prevY;
            nextM = prevM;
        }
        if (mat[2] > daysInMonth(prevY, prevM) || mat[2] > daysInMonth(nextY, nextM)) {
            throw new CalcErrorException(8);
        }
        long prevEpoch = toEpochDay(prevY, prevM, mat[2]);
        long nextEpoch = toEpochDay(nextY, nextM, mat[2]);

        BigDecimal e = BigDecimal.valueOf(nextEpoch - prevEpoch);
        BigDecimal dsc = BigDecimal.valueOf(nextEpoch - buyEpoch);
        BigDecimal a = BigDecimal.valueOf(buyEpoch - prevEpoch);
        BigDecimal annualCpn = s.getTvmPmt().toBigDecimal();
        BigDecimal semiCpn = annualCpn.divide(BigDecimal.valueOf(2L), VoyagerBcd.MC_24);
        BigDecimal accrued = semiCpn.multiply(a, VoyagerBcd.MC_24).divide(e, VoyagerBcd.MC_24);
        return new BondSchedule(k, dsc, e, accrued, semiCpn);
    }

    public static void bondPrice(FinancialState12C s) {
        BondSchedule b = buildBondSchedule(s);
        BigDecimal yPct = s.getTvmI().toBigDecimal();
        if (yPct.compareTo(BigDecimal.valueOf(-200L)) <= 0) {
            throw new CalcErrorException(8);
        }
        VoyagerBcd price = VoyagerBcd.fromBigDecimal(evalBondCleanPrice(b, yPct));
        s.setTvmPv(price);
        VoyagerStack stack = s.getStack();
        stack.push(VoyagerBcd.fromBigDecimal(b.accrued));
        stack.push(price);
    }

    public static void bondYtm(FinancialState12C s) {
        BondSchedule b = buildBondSchedule(s);
        BigDecimal targetPrice = s.getTvmPv().toBigDecimal();
        if (targetPrice.signum() <= 0) {
            throw new CalcErrorException(8);
        }

        BigDecimal y0 = BigDecimal.valueOf(8L);
        BigDecimal y1 = new BigDecimal("8.001");
        BigDecimal f0 = evalBondCleanPrice(b, y0).subtract(targetPrice, VoyagerBcd.MC_24);
        BigDecimal f1 = evalBondCleanPrice(b, y1).subtract(targetPrice, VoyagerBcd.MC_24);
        for (int iter = 0; iter < 40; iter++) {
            if (f1.abs().compareTo(new BigDecimal("1e-13")) < 0) {
                break;
            }
            BigDecimal df = f1.subtract(f0, VoyagerBcd.MC_24);
            if (df.signum() == 0) {
                break;
            }
            BigDecimal step = f1.multiply(y1.subtract(y0, VoyagerBcd.MC_24), VoyagerBcd.MC_24)
                    .divide(df, VoyagerBcd.MC_24);
            if (step.abs().compareTo(BigDecimal.TEN) > 0) {
                step = BigDecimal.valueOf(step.signum() * 10L);
            }
            BigDecimal next = y1.subtract(step, VoyagerBcd.MC_24);
            if (next.compareTo(BigDecimal.valueOf(-199L)) < 0) {
                next = BigDecimal.valueOf(-199L);
            }
            y0 = y1;
            f0 = f1;
            y1 = next;
            f1 = evalBondCleanPrice(b, y1).subtract(targetPrice, VoyagerBcd.MC_24);
            if (y1.subtract(y0, VoyagerBcd.MC_24).abs().compareTo(new BigDecimal("1e-13")) < 0) {
                break;
            }
        }
        VoyagerBcd ytm = VoyagerBcd.fromBigDecimal(y1);
        s.setTvmI(ytm);
        s.getStack().push(ytm);
    }

    private static BigDecimal evalBondCleanPrice(BondSchedule b, BigDecimal yPct) {
        BigDecimal r = yPct.divide(BigDecimal.valueOf(200L), VoyagerBcd.MC_24);
        BigDecimal frac = b.dsc.divide(b.e, VoyagerBcd.MC_24);
        BigDecimal par = BigDecimal.valueOf(100L);
        if (b.remainingCoupons == 1) {
            BigDecimal denom = BigDecimal.ONE.add(r.multiply(frac, VoyagerBcd.MC_24), VoyagerBcd.MC_24);
            if (denom.signum() <= 0) {
                throw new CalcErrorException(8);
            }
            return par.add(b.semiCoupon, VoyagerBcd.MC_24)
                    .divide(denom, VoyagerBcd.MC_24)
                    .subtract(b.accrued, VoyagerBcd.MC_24);
        }
        BigDecimal onePlusR = BigDecimal.ONE.add(r, VoyagerBcd.MC_24);
        BigDecimal dirty;
        if (r.signum() == 0) {
            dirty = par.add(b.semiCoupon.multiply(BigDecimal.valueOf(b.remainingCoupons), VoyagerBcd.MC_24),
                    VoyagerBcd.MC_24);
        } else {
            BigDecimal nMinus1PlusFrac = BigDecimal.valueOf(b.remainingCoupons - 1).add(frac, VoyagerBcd.MC_24);
            BigDecimal pvRedemp = par.multiply(powBig(onePlusR, nMinus1PlusFrac.negate()), VoyagerBcd.MC_24);
            BigDecimal powNegN = powBig(onePlusR, BigDecimal.valueOf(-b.remainingCoupons));
            BigDecimal annuityAtPrev = BigDecimal.ONE.subtract(powNegN, VoyagerBcd.MC_24).divide(r, VoyagerBcd.MC_24);
            BigDecimal pvCoupons = b.semiCoupon.multiply(annuityAtPrev, VoyagerBcd.MC_24)
                    .multiply(powBig(onePlusR, BigDecimal.ONE.subtract(frac, VoyagerBcd.MC_24)), VoyagerBcd.MC_24);
            dirty = pvRedemp.add(pvCoupons, VoyagerBcd.MC_24);
        }
        return dirty.subtract(b.accrued, VoyagerBcd.MC_24);
    }

    // -------------------------------------------------------------------------
    // Depreciation (f SL, f SOYD, f DB)
    // -------------------------------------------------------------------------

    public static void depreciation(FinancialState12C s, int method0Sl1Soyd2Db) {
        VoyagerStack stack = s.getStack();
        if (!stack.x.isInteger() || stack.x.compareTo(VoyagerBcd.ONE) < 0
                || s.getTvmN().compareTo(VoyagerBcd.ZERO) <= 0) {
            throw new CalcErrorException(5);
        }
        int year = stack.x.toBigDecimal().intValue();
        BigDecimal cost = s.getTvmPv().toBigDecimal();
        BigDecimal salvage = s.getTvmFv().toBigDecimal();
        BigDecimal life = s.getTvmN().toBigDecimal();
        BigDecimal deprTotal = cost.subtract(salvage, VoyagerBcd.MC_24);
        if (deprTotal.signum() < 0) {
            throw new CalcErrorException(5);
        }

        BigDecimal remaining = deprTotal;
        BigDecimal yearDepr = BigDecimal.ZERO;

        int maxWholeYear = (int) Math.ceil(life.doubleValue());
        if (year <= maxWholeYear + 1) {
            BigDecimal dbFactor = s.getTvmI().toBigDecimal()
                    .divide(life.multiply(BigDecimal.valueOf(100L), VoyagerBcd.MC_24), VoyagerBcd.MC_24);
            BigDecimal fullYears = life.setScale(0, RoundingMode.DOWN);
            BigDecimal soy = fullYears.multiply(fullYears.add(BigDecimal.ONE), VoyagerBcd.MC_24)
                    .divide(BigDecimal.valueOf(2L), VoyagerBcd.MC_24);

            for (int k = 1; k <= year; k++) {
                BigDecimal bk = BigDecimal.valueOf(k);
                BigDecimal d;
                if (bk.compareTo(life) <= 0) {
                    if (method0Sl1Soyd2Db == 0) {
                        d = deprTotal.divide(life, VoyagerBcd.MC_24);
                    } else if (method0Sl1Soyd2Db == 1) {
                        if (life.stripTrailingZeros().scale() <= 0) {
                            d = deprTotal.multiply(life.subtract(bk, VoyagerBcd.MC_24).add(BigDecimal.ONE),
                                    VoyagerBcd.MC_24).divide(soy, VoyagerBcd.MC_24);
                        } else {
                            // Fractional-life SOYD
                            BigDecimal w = life.subtract(fullYears, VoyagerBcd.MC_24);
                            BigDecimal soyFrac = life.add(w, VoyagerBcd.MC_24)
                                    .multiply(fullYears.add(BigDecimal.ONE), VoyagerBcd.MC_24)
                                    .divide(BigDecimal.valueOf(2L), VoyagerBcd.MC_24);
                            BigDecimal num = life.subtract(bk, VoyagerBcd.MC_24).add(BigDecimal.ONE);
                            d = deprTotal.multiply(num, VoyagerBcd.MC_24).divide(soyFrac, VoyagerBcd.MC_24);
                        }
                    } else {
                        BigDecimal book = remaining.add(salvage, VoyagerBcd.MC_24);
                        d = book.multiply(dbFactor, VoyagerBcd.MC_24);
                    }
                    if (d.compareTo(remaining) > 0) {
                        d = remaining;
                    }
                } else {
                    d = remaining;
                }
                remaining = remaining.subtract(d, VoyagerBcd.MC_24);
                yearDepr = d;
            }
        }

        VoyagerBcd oldX = stack.x;
        stack.t = stack.y;
        stack.z = oldX;
        stack.y = VoyagerBcd.fromBigDecimal(remaining);
        stack.x = VoyagerBcd.fromBigDecimal(yearDepr);
        stack.stackLiftEnabled = true;
    }

    // -------------------------------------------------------------------------
    // Gregorian Calendar (g DATE, g ΔDYS)
    // -------------------------------------------------------------------------

    public static void addDaysToDate(FinancialState12C s) {
        VoyagerStack stack = s.getStack();
        boolean dmy = s.isDmyMode();
        int[] base = parseDate(stack.y, dmy, 8);
        if (!stack.x.isInteger() || stack.x.exponent >= 7) {
            throw new CalcErrorException(8);
        }
        long deltaDays = stack.x.toBigDecimal().longValue();
        long targetEpoch = toEpochDay(base[0], base[1], base[2]) + deltaDays;
        if (targetEpoch < MIN_EPOCH_DAY || targetEpoch > MAX_EPOCH_DAY) {
            throw new CalcErrorException(8);
        }
        int[] res = fromEpochDay(targetEpoch);
        int year = res[0];
        int month = res[1];
        int day = res[2];
        int first = dmy ? day : month;
        int second = dmy ? month : day;

        String numStr = String.format(java.util.Locale.US, "%d.%02d%04d", first, second, year);
        VoyagerBcd resultBcd = VoyagerBcd.parse(numStr);
        int dow = (int) (Math.floorMod(targetEpoch + 3L, 7L) + 1L); // 1 = Mon .. 7 = Sun

        stack.lstX = stack.x;
        stack.x = resultBcd;
        stack.y = stack.z;
        stack.z = stack.t;
        stack.stackLiftEnabled = true;
        s.setDateDisplayOverride(VoyagerDisplay.formatDateDisplay(
                first, second, year, dow, s.isCommaDecimal()));
    }

    public static void deltaDays(FinancialState12C s) {
        VoyagerStack stack = s.getStack();
        boolean dmy = s.isDmyMode();
        int[] d1 = parseDate(stack.y, dmy, 8);
        int[] d2 = parseDate(stack.x, dmy, 8);

        long actual = toEpochDay(d2[0], d2[1], d2[2]) - toEpochDay(d1[0], d1[1], d1[2]);
        int day1 = d1[2] == 31 ? 30 : d1[2];
        int day2 = (d2[2] == 31 && day1 == 30) ? 30 : d2[2];
        long d360 = 360L * (d2[0] - d1[0]) + 30L * (d2[1] - d1[1]) + (day2 - day1);

        stack.lstX = stack.x;
        stack.y = VoyagerBcd.fromLong(d360);
        stack.x = VoyagerBcd.fromLong(actual);
        stack.stackLiftEnabled = true;
    }

    public static int[] parseDate(VoyagerBcd dateBcd, boolean dmyMode, int errCode) {
        if (dateBcd.negative || dateBcd.isZero() || dateBcd.exponent > 1 || dateBcd.exponent < 0) {
            throw new CalcErrorException(errCode);
        }
        BigDecimal bd = dateBcd.toBigDecimal();
        int first = bd.intValue();
        int frac6 = bd.subtract(BigDecimal.valueOf(first))
                .movePointRight(6)
                .setScale(0, RoundingMode.DOWN)
                .intValue();
        int second = frac6 / 10000;
        int year = frac6 % 10000;

        int month = dmyMode ? second : first;
        int day = dmyMode ? first : second;
        if (year < MIN_YEAR || year > MAX_YEAR || month < 1 || month > 12) {
            throw new CalcErrorException(errCode);
        }
        int dim = daysInMonth(year, month);
        if (day < 1 || day > dim) {
            throw new CalcErrorException(errCode);
        }
        long epoch = toEpochDay(year, month, day);
        if (epoch < MIN_EPOCH_DAY || epoch > MAX_EPOCH_DAY) {
            throw new CalcErrorException(errCode);
        }
        return new int[]{year, month, day};
    }

    private static int daysInMonth(int y, int m) {
        switch (m) {
            case 2:
                return ((y % 4 == 0 && y % 100 != 0) || (y % 400 == 0)) ? 29 : 28;
            case 4:
            case 6:
            case 9:
            case 11:
                return 30;
            default:
                return 31;
        }
    }

    private static int compareYmd(int y1, int m1, int d1, int y2, int m2, int d2) {
        if (y1 != y2) {
            return Integer.compare(y1, y2);
        }
        if (m1 != m2) {
            return Integer.compare(m1, m2);
        }
        return Integer.compare(d1, d2);
    }

    private static long toEpochDay(int year, int month, int day) {
        long y = year;
        long m = month;
        if (m <= 2) {
            y--;
            m += 12;
        }
        long era = (y >= 0 ? y : y - 399) / 400;
        long yoe = y - era * 400;
        long doy = (153 * (m - 3) + 2) / 5 + day - 1;
        long doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
        return era * 146097 + doe - 719468;
    }

    private static int[] fromEpochDay(long epochDay) {
        long z = epochDay + 719468;
        long era = (z >= 0 ? z : z - 146096) / 146097;
        long doe = z - era * 146097;
        long yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365;
        long y = yoe + era * 400;
        long doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
        long mp = (5 * doy + 2) / 153;
        int d = (int) (doy - (153 * mp + 2) / 5 + 1);
        int m = (int) (mp + (mp < 10 ? 3 : -9));
        y += (m <= 2) ? 1 : 0;
        return new int[]{(int) y, m, d};
    }

    private static BigDecimal powBig(BigDecimal base, BigDecimal exp) {
        return VoyagerBcd.expBig(VoyagerBcd.lnBig(base).multiply(exp, VoyagerBcd.MC_24));
    }
}
