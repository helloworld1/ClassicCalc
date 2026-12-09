package org.liberty.android.classiccalc.engine.voyager;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * Immutable 10-digit BCD floating-point value ({@code ±9.999999999 × 10^±99}) with internal
 * high-precision guard arithmetic matching classic Voyager calculators.
 */
public final class VoyagerBcd {

    /** Wrapper returning a saturated BCD value together with whether exponent overflow occurred. */
    public static final class Result {
        public final VoyagerBcd value;
        public final boolean overflowed;

        public Result(VoyagerBcd value, boolean overflowed) {
            this.value = value;
            this.overflowed = overflowed;
        }
    }

    public static final MathContext MC_10 = new MathContext(10, RoundingMode.HALF_UP);
    public static final MathContext MC_13 = new MathContext(13, RoundingMode.HALF_UP);
    public static final MathContext MC_24 = new MathContext(24, RoundingMode.HALF_UP);

    private static final long MANTISSA_MIN = 1_000_000_000L;
    private static final long MANTISSA_MAX = 9_999_999_999L;
    private static final long[] POW10 = {
        1L,
        10L,
        100L,
        1_000L,
        10_000L,
        100_000L,
        1_000_000L,
        10_000_000L,
        100_000_000L,
        1_000_000_000L,
        10_000_000_000L
    };

    private static final BigDecimal BD_TWO = BigDecimal.valueOf(2L);
    private static final BigDecimal BD_LN2 = new BigDecimal(
            "0.693147180559945309417232121458176568");
    private static final BigDecimal BD_LN10 = new BigDecimal(
            "2.302585092994045684017991454684364208");
    private static final BigDecimal BD_HALF = new BigDecimal("0.5");
    private static final BigDecimal BD_EXP_MAX = new BigDecimal("231");
    private static final BigDecimal BD_EXP_MIN = new BigDecimal("-231");

    public static final VoyagerBcd ZERO = new VoyagerBcd(false, 0L, 0);
    public static final VoyagerBcd ONE = new VoyagerBcd(false, MANTISSA_MIN, 0);
    public static final VoyagerBcd TWO = new VoyagerBcd(false, 2_000_000_000L, 0);
    public static final VoyagerBcd TEN = new VoyagerBcd(false, MANTISSA_MIN, 1);
    public static final VoyagerBcd HUNDRED = new VoyagerBcd(false, MANTISSA_MIN, 2);
    public static final VoyagerBcd MAX_POS = new VoyagerBcd(false, MANTISSA_MAX, 99);
    public static final VoyagerBcd MAX_NEG = new VoyagerBcd(true, MANTISSA_MAX, 99);

    public final boolean negative;
    public final long mantissa10;
    public final int exponent;

    private VoyagerBcd(boolean negative, long mantissa10, int exponent) {
        this.negative = mantissa10 != 0L && negative;
        this.mantissa10 = mantissa10;
        this.exponent = mantissa10 == 0L ? 0 : exponent;
    }

    /** Constructs a canonical normalized {@link VoyagerBcd} from components. */
    public static VoyagerBcd ofRaw(boolean negative, long mantissa10, int exponent) {
        if (mantissa10 == 0L) {
            return ZERO;
        }
        if (mantissa10 < MANTISSA_MIN || mantissa10 > MANTISSA_MAX) {
            return fromBigDecimal(
                    BigDecimal.valueOf(negative ? -mantissa10 : mantissa10, 9 - exponent));
        }
        if (exponent > 99) {
            return negative ? MAX_NEG : MAX_POS;
        }
        if (exponent < -99) {
            return ZERO;
        }
        return new VoyagerBcd(negative, mantissa10, exponent);
    }

    public static VoyagerBcd fromLong(long value) {
        if (value == 0L) {
            return ZERO;
        }
        return fromBigDecimal(BigDecimal.valueOf(value));
    }

    public static VoyagerBcd fromDouble(double value) {
        if (value == 0.0 || Double.isNaN(value)) {
            return ZERO;
        }
        if (Double.isInfinite(value)) {
            return value < 0 ? MAX_NEG : MAX_POS;
        }
        return fromBigDecimal(BigDecimal.valueOf(value));
    }

    public static VoyagerBcd fromBigDecimal(BigDecimal bd) {
        return fromBigDecimalResult(bd).value;
    }

    /** Rounds an arbitrary {@link BigDecimal} to 10-digit BCD, saturating on overflow and flushing underflow. */
    public static Result fromBigDecimalResult(BigDecimal bd) {
        if (bd == null || bd.signum() == 0) {
            return new Result(ZERO, false);
        }
        boolean neg = bd.signum() < 0;
        BigDecimal rounded = bd.abs().round(MC_10);
        if (rounded.signum() == 0) {
            return new Result(ZERO, false);
        }
        int precision = rounded.precision();
        int exp = (precision - 1) - rounded.scale();
        if (exp > 99) {
            return new Result(neg ? MAX_NEG : MAX_POS, true);
        }
        if (exp < -99) {
            return new Result(ZERO, false);
        }
        long mant = rounded.unscaledValue().longValue() * POW10[10 - precision];
        return new Result(new VoyagerBcd(neg, mant, exp), false);
    }

    /** Parses a string representation into {@link VoyagerBcd}. */
    public static VoyagerBcd parse(String text) {
        if (text == null || text.isEmpty()) {
            return ZERO;
        }
        return fromBigDecimal(new BigDecimal(text.trim()));
    }

    public boolean isZero() {
        return mantissa10 == 0L;
    }

    public boolean isNegative() {
        return negative && mantissa10 != 0L;
    }

    public BigDecimal toBigDecimal() {
        if (mantissa10 == 0L) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(negative ? -mantissa10 : mantissa10, 9 - exponent);
    }

    public double toDouble() {
        if (mantissa10 == 0L) {
            return 0.0;
        }
        return toBigDecimal().doubleValue();
    }

    /** Returns the 10 mantissa digits formatted with zero padding (e.g. {@code "1234567800"}). */
    public String toMantissaString10() {
        if (mantissa10 == 0L) {
            return "0000000000";
        }
        return Long.toString(mantissa10);
    }

    public VoyagerBcd negate() {
        if (mantissa10 == 0L) {
            return ZERO;
        }
        return new VoyagerBcd(!negative, mantissa10, exponent);
    }

    public VoyagerBcd abs() {
        if (mantissa10 == 0L || !negative) {
            return this;
        }
        return new VoyagerBcd(false, mantissa10, exponent);
    }

    public int compareTo(VoyagerBcd other) {
        if (this.mantissa10 == 0L && other.mantissa10 == 0L) {
            return 0;
        }
        if (this.negative != other.negative) {
            return this.negative ? -1 : 1;
        }
        int magCmp;
        if (this.mantissa10 == 0L) {
            magCmp = -1;
        } else if (other.mantissa10 == 0L) {
            magCmp = 1;
        } else if (this.exponent != other.exponent) {
            magCmp = Integer.compare(this.exponent, other.exponent);
        } else {
            magCmp = Long.compare(this.mantissa10, other.mantissa10);
        }
        return this.negative ? -magCmp : magCmp;
    }

    public boolean isInteger() {
        if (mantissa10 == 0L) {
            return true;
        }
        if (exponent < 0) {
            return false;
        }
        if (exponent >= 9) {
            return true;
        }
        return (mantissa10 % POW10[9 - exponent]) == 0L;
    }

    public VoyagerBcd intg() {
        if (mantissa10 == 0L || exponent < 0) {
            return ZERO;
        }
        if (exponent >= 9) {
            return this;
        }
        long factor = POW10[9 - exponent];
        long truncated = (mantissa10 / factor) * factor;
        return new VoyagerBcd(negative, truncated, exponent);
    }

    public VoyagerBcd frac() {
        if (mantissa10 == 0L || exponent < 0) {
            return this;
        }
        if (exponent >= 9) {
            return ZERO;
        }
        return sub(intg());
    }

    // -------------------------------------------------------------------------
    // 13-Digit Internal Arithmetic Round-Back to 10-Digit BCD
    // -------------------------------------------------------------------------

    public VoyagerBcd add(VoyagerBcd other) {
        return addWithOverflow(other).value;
    }

    public Result addWithOverflow(VoyagerBcd other) {
        if (this.isZero()) {
            return new Result(other, false);
        }
        if (other.isZero()) {
            return new Result(this, false);
        }
        BigDecimal sum = this.toBigDecimal().add(other.toBigDecimal(), MC_13);
        return fromBigDecimalResult(sum);
    }

    public VoyagerBcd sub(VoyagerBcd other) {
        return add(other.negate());
    }

    public Result subWithOverflow(VoyagerBcd other) {
        return addWithOverflow(other.negate());
    }

    public VoyagerBcd mul(VoyagerBcd other) {
        return mulWithOverflow(other).value;
    }

    public Result mulWithOverflow(VoyagerBcd other) {
        if (this.isZero() || other.isZero()) {
            return new Result(ZERO, false);
        }
        BigDecimal prod = this.toBigDecimal().multiply(other.toBigDecimal(), MC_13);
        return fromBigDecimalResult(prod);
    }

    public VoyagerBcd div(VoyagerBcd divisor) {
        return divWithOverflow(divisor).value;
    }

    public Result divWithOverflow(VoyagerBcd divisor) {
        if (divisor.isZero()) {
            throw new CalcErrorException(0);
        }
        if (this.isZero()) {
            return new Result(ZERO, false);
        }
        BigDecimal quot = this.toBigDecimal().divide(divisor.toBigDecimal(), MC_24);
        return fromBigDecimalResult(quot.round(MC_13));
    }

    public VoyagerBcd reciprocal() {
        return ONE.div(this);
    }

    public VoyagerBcd square() {
        return mul(this);
    }

    public VoyagerBcd sqrt() {
        if (negative) {
            throw new CalcErrorException(0);
        }
        if (isZero()) {
            return ZERO;
        }
        return fromBigDecimal(sqrtBig(toBigDecimal()));
    }

    public VoyagerBcd ln() {
        if (isZero() || negative) {
            throw new CalcErrorException(0);
        }
        return fromBigDecimal(lnBig(toBigDecimal()));
    }

    public VoyagerBcd exp() {
        if (isZero()) {
            return ONE;
        }
        BigDecimal x = toBigDecimal();
        if (x.compareTo(BD_EXP_MAX) > 0) {
            return MAX_POS;
        }
        if (x.compareTo(BD_EXP_MIN) < 0) {
            return ZERO;
        }
        return fromBigDecimal(expBig(x));
    }

    /** Computes {@code this^exp} following exact CC 12C domain rules. */
    public VoyagerBcd pow(VoyagerBcd expVal) {
        if (expVal.isZero()) {
            if (this.isZero()) {
                throw new CalcErrorException(0);
            }
            return ONE;
        }
        if (this.isZero()) {
            if (expVal.negative) {
                throw new CalcErrorException(0);
            }
            return ZERO;
        }
        boolean resultNegative = false;
        BigDecimal baseBd = toBigDecimal();
        if (this.negative) {
            if (!expVal.isInteger()) {
                throw new CalcErrorException(0);
            }
            baseBd = baseBd.abs();
            resultNegative = isOddInteger(expVal);
        }
        BigDecimal expBd = expVal.toBigDecimal();
        if (expVal.isInteger() && expVal.exponent <= 8) {
            long intExp = expBd.longValue();
            if (Math.abs(intExp) <= 1000) {
                BigDecimal powVal = powIntBig(baseBd, intExp);
                if (resultNegative) {
                    powVal = powVal.negate();
                }
                return fromBigDecimal(powVal);
            }
        }
        BigDecimal logProduct = lnBig(baseBd).multiply(expBd, MC_24);
        if (logProduct.compareTo(BD_EXP_MAX) > 0) {
            return resultNegative ? MAX_NEG : MAX_POS;
        }
        if (logProduct.compareTo(BD_EXP_MIN) < 0) {
            return ZERO;
        }
        BigDecimal res = expBig(logProduct);
        if (resultNegative) {
            res = res.negate();
        }
        return fromBigDecimal(res);
    }

    public VoyagerBcd factorial() {
        return factorialWithOverflow().value;
    }

    /** Computes {@code n!} ({@code 0..69}, saturating for integers {@code >= 70}, {@code Error 0} otherwise). */
    public Result factorialWithOverflow() {
        if (negative || !isInteger()) {
            throw new CalcErrorException(0);
        }
        if (isZero()) {
            return new Result(ONE, false);
        }
        if (exponent >= 2 || mantissa10 >= 7_000_000_000L && exponent == 1) {
            return new Result(MAX_POS, true);
        }
        int n = toBigDecimal().intValue();
        BigDecimal prod = BigDecimal.ONE;
        for (int k = 2; k <= n; k++) {
            prod = prod.multiply(BigDecimal.valueOf(k), MC_24);
        }
        return fromBigDecimalResult(prod.round(MC_13));
    }

    /** Rounds {@code this} to the precision shown by the active display mode. */
    public VoyagerBcd roundToDisplay(boolean sciMode, int fixDigits, boolean autoExpandSmallFix) {
        if (isZero() || sciMode) {
            return this;
        }
        VoyagerDisplay.FormatInfo info =
                VoyagerDisplay.analyzeFormat(this, false, fixDigits, false);
        if (info.useSci) {
            return this;
        }
        BigDecimal rounded = toBigDecimal().setScale(info.decimalPlaces, RoundingMode.HALF_UP);
        return fromBigDecimal(rounded);
    }

    // -------------------------------------------------------------------------
    // High-Precision Pure-Java BigDecimal Transcendentals (MC_24)
    // -------------------------------------------------------------------------

    public static BigDecimal sqrtBig(BigDecimal x) {
        if (x.signum() == 0) {
            return BigDecimal.ZERO;
        }
        // Seed initial estimate via scaled double so huge/tiny exponents (up to 1e±99) never underflow
        int shift = (x.precision() - 1) - x.scale();
        int evenShift = (shift % 2 == 0) ? shift : (shift - 1);
        BigDecimal normalized = x.movePointLeft(evenShift);
        BigDecimal root = BigDecimal.valueOf(Math.sqrt(normalized.doubleValue()))
                .movePointRight(evenShift / 2);
        for (int iter = 0; iter < 6; iter++) {
            root = root.add(x.divide(root, MC_24), MC_24).multiply(BD_HALF, MC_24);
        }
        return root;
    }

    public static BigDecimal lnBig(BigDecimal x) {
        int exp10 = (x.precision() - 1) - x.scale();
        BigDecimal scaled = x.movePointLeft(exp10);
        // Scale into [sqrt(0.5), sqrt(2)] using factors of 2 for rapid atanh convergence
        int exp2 = 0;
        while (scaled.compareTo(BD_TWO) >= 0) {
            scaled = scaled.divide(BD_TWO, MC_24);
            exp2++;
        }
        while (scaled.compareTo(BD_HALF) < 0) {
            scaled = scaled.multiply(BD_TWO, MC_24);
            exp2--;
        }
        BigDecimal num = scaled.subtract(BigDecimal.ONE, MC_24);
        BigDecimal den = scaled.add(BigDecimal.ONE, MC_24);
        BigDecimal u = num.divide(den, MC_24);
        BigDecimal u2 = u.multiply(u, MC_24);
        BigDecimal sum = BigDecimal.ZERO;
        BigDecimal term = u;
        for (int k = 1; k <= 55; k += 2) {
            BigDecimal addTerm = term.divide(BigDecimal.valueOf(k), MC_24);
            sum = sum.add(addTerm, MC_24);
            if (addTerm.abs().compareTo(new BigDecimal("1e-26")) < 0) {
                break;
            }
            term = term.multiply(u2, MC_24);
        }
        BigDecimal lnScaled = sum.multiply(BD_TWO, MC_24);
        BigDecimal total = lnScaled
                .add(BD_LN2.multiply(BigDecimal.valueOf(exp2), MC_24), MC_24)
                .add(BD_LN10.multiply(BigDecimal.valueOf(exp10), MC_24), MC_24);
        return total;
    }

    public static BigDecimal expBig(BigDecimal x) {
        if (x.signum() == 0) {
            return BigDecimal.ONE;
        }
        // Argument reduction: x = k * ln(2) + r where |r| <= ln(2)/2
        BigDecimal kDec = x.divide(BD_LN2, 0, RoundingMode.HALF_EVEN);
        int k = kDec.intValue();
        BigDecimal r = x.subtract(kDec.multiply(BD_LN2, MC_24), MC_24);

        BigDecimal sum = BigDecimal.ONE;
        BigDecimal term = BigDecimal.ONE;
        for (int n = 1; n <= 45; n++) {
            term = term.multiply(r, MC_24).divide(BigDecimal.valueOf(n), MC_24);
            sum = sum.add(term, MC_24);
            if (term.abs().compareTo(new BigDecimal("1e-26")) < 0) {
                break;
            }
        }
        if (k == 0) {
            return sum;
        }
        if (k > 0) {
            return sum.multiply(powIntBig(BD_TWO, k), MC_24);
        }
        return sum.divide(powIntBig(BD_TWO, -k), MC_24);
    }

    private static BigDecimal powIntBig(BigDecimal base, long exp) {
        if (exp == 0L) {
            return BigDecimal.ONE;
        }
        if (exp < 0L) {
            BigDecimal pos = powIntBig(base, -exp);
            return BigDecimal.ONE.divide(pos, MC_24);
        }
        BigDecimal res = BigDecimal.ONE;
        BigDecimal cur = base;
        long e = exp;
        while (e > 0L) {
            if ((e & 1L) != 0L) {
                res = res.multiply(cur, MC_24);
            }
            e >>>= 1;
            if (e > 0L) {
                cur = cur.multiply(cur, MC_24);
            }
        }
        return res;
    }

    private static boolean isOddInteger(VoyagerBcd v) {
        if (v.exponent >= 10) {
            return false;
        }
        return (v.toBigDecimal().longValue() & 1L) != 0L;
    }
}
