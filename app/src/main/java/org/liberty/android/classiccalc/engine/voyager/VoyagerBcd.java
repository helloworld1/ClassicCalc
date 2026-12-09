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

    public enum AngleMode {
        DEG,
        RAD,
        GRD
    }

    /** Polar conversion result ({@code r, theta}). */
    public static final class PolarResult {
        public final VoyagerBcd r;
        public final VoyagerBcd theta;
        public final boolean overflowed;

        public PolarResult(VoyagerBcd r, VoyagerBcd theta, boolean overflowed) {
            this.r = r;
            this.theta = theta;
            this.overflowed = overflowed;
        }
    }

    /** Rectangular conversion result ({@code x, y}). */
    public static final class RectResult {
        public final VoyagerBcd x;
        public final VoyagerBcd y;
        public final boolean overflowed;

        public RectResult(VoyagerBcd x, VoyagerBcd y, boolean overflowed) {
            this.x = x;
            this.y = y;
            this.overflowed = overflowed;
        }
    }

    public static final MathContext MC_10 = new MathContext(10, RoundingMode.HALF_UP);
    public static final MathContext MC_13 = new MathContext(13, RoundingMode.HALF_UP);
    public static final MathContext MC_24 = new MathContext(24, RoundingMode.HALF_UP);
    public static final MathContext MC_30 = new MathContext(30, RoundingMode.HALF_UP);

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
    private static final BigDecimal BD_PI = new BigDecimal(
            "3.141592653589793238462643383279502884");
    private static final BigDecimal BD_HALF_PI = BD_PI.divide(BD_TWO, MC_30);
    private static final BigDecimal BD_TWO_PI = BD_PI.multiply(BD_TWO, MC_30);
    private static final BigDecimal BD_LN_SQRT_2PI = new BigDecimal(
            "0.918938533204672741780329736405617639");
    private static final BigDecimal BD_180 = BigDecimal.valueOf(180L);
    private static final BigDecimal BD_200 = BigDecimal.valueOf(200L);
    private static final BigDecimal BD_360 = BigDecimal.valueOf(360L);
    private static final BigDecimal BD_400 = BigDecimal.valueOf(400L);
    private static final BigDecimal BD_60 = BigDecimal.valueOf(60L);
    private static final BigDecimal BD_3600 = BigDecimal.valueOf(3600L);
    private static final BigDecimal BD_HALF = new BigDecimal("0.5");
    private static final BigDecimal BD_99 = BigDecimal.valueOf(99L);
    private static final BigDecimal BD_NEG_99 = BigDecimal.valueOf(-99L);
    private static final BigDecimal BD_EXP_MAX = new BigDecimal("231");
    private static final BigDecimal BD_EXP_MIN = new BigDecimal("-231");
    private static final BigDecimal BD_SQRT3 = new BigDecimal(
            "1.732050807568877293527446341505872367");
    private static final BigDecimal BD_TAN_PI_12 = new BigDecimal("0.2679491924311227064725536585");
    private static final BigDecimal BD_PI_6 = BD_PI.divide(BigDecimal.valueOf(6L), MC_30);

    public static final VoyagerBcd ZERO = new VoyagerBcd(false, 0L, 0);
    public static final VoyagerBcd ONE = new VoyagerBcd(false, MANTISSA_MIN, 0);
    public static final VoyagerBcd TWO = new VoyagerBcd(false, 2_000_000_000L, 0);
    public static final VoyagerBcd TEN = new VoyagerBcd(false, MANTISSA_MIN, 1);
    public static final VoyagerBcd HUNDRED = new VoyagerBcd(false, MANTISSA_MIN, 2);
    public static final VoyagerBcd PI = new VoyagerBcd(false, 3_141_592_654L, 0);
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
        return reciprocalWithOverflow().value;
    }

    public Result reciprocalWithOverflow() {
        return ONE.divWithOverflow(this);
    }

    public VoyagerBcd square() {
        return squareWithOverflow().value;
    }

    public Result squareWithOverflow() {
        return mulWithOverflow(this);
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

    public VoyagerBcd log10() {
        if (isZero() || negative) {
            throw new CalcErrorException(0);
        }
        if (mantissa10 == MANTISSA_MIN) {
            return fromLong(exponent);
        }
        return fromBigDecimal(lnBig(toBigDecimal()).divide(BD_LN10, MC_24));
    }

    public VoyagerBcd exp() {
        return expWithOverflow().value;
    }

    public Result expWithOverflow() {
        if (isZero()) {
            return new Result(ONE, false);
        }
        BigDecimal x = toBigDecimal();
        if (x.compareTo(BD_EXP_MAX) > 0) {
            return new Result(MAX_POS, true);
        }
        if (x.compareTo(BD_EXP_MIN) < 0) {
            return new Result(ZERO, false);
        }
        return fromBigDecimalResult(expBig(x));
    }

    public VoyagerBcd exp10() {
        return exp10WithOverflow().value;
    }

    public Result exp10WithOverflow() {
        if (isZero()) {
            return new Result(ONE, false);
        }
        BigDecimal x = toBigDecimal();
        if (x.compareTo(BD_99) > 0) {
            if (!isInteger() || x.compareTo(BigDecimal.valueOf(100L)) >= 0) {
                return new Result(MAX_POS, true);
            }
        }
        if (x.compareTo(BD_NEG_99) < 0) {
            return new Result(ZERO, false);
        }
        if (isInteger()) {
            return new Result(ofRaw(false, MANTISSA_MIN, x.intValue()), false);
        }
        BigDecimal prod = x.multiply(BD_LN10, MC_24);
        if (prod.compareTo(BD_EXP_MAX) > 0) {
            return new Result(MAX_POS, true);
        }
        if (prod.compareTo(BD_EXP_MIN) < 0) {
            return new Result(ZERO, false);
        }
        return fromBigDecimalResult(expBig(prod));
    }

    /** Computes {@code this^exp} following exact Voyager domain rules. */
    public VoyagerBcd pow(VoyagerBcd expVal) {
        return powWithOverflow(expVal).value;
    }

    /** Computes {@code this^exp}, reporting exponent overflow for CC 15C Flag 9. */
    public Result powWithOverflow(VoyagerBcd expVal) {
        if (expVal.isZero()) {
            if (this.isZero()) {
                throw new CalcErrorException(0);
            }
            return new Result(ONE, false);
        }
        if (this.isZero()) {
            if (expVal.negative) {
                throw new CalcErrorException(0);
            }
            return new Result(ZERO, false);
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
                BigDecimal logCheck = lnBig(baseBd).multiply(expBd, MC_24);
                if (logCheck.compareTo(BD_EXP_MAX) > 0) {
                    return new Result(resultNegative ? MAX_NEG : MAX_POS, true);
                }
                if (logCheck.compareTo(BD_EXP_MIN) < 0) {
                    return new Result(ZERO, false);
                }
                BigDecimal powVal = powIntBig(baseBd, intExp);
                if (resultNegative) {
                    powVal = powVal.negate();
                }
                return fromBigDecimalResult(powVal);
            }
        }
        BigDecimal logProduct = lnBig(baseBd).multiply(expBd, MC_24);
        if (logProduct.compareTo(BD_EXP_MAX) > 0) {
            return new Result(resultNegative ? MAX_NEG : MAX_POS, true);
        }
        if (logProduct.compareTo(BD_EXP_MIN) < 0) {
            return new Result(ZERO, false);
        }
        BigDecimal res = expBig(logProduct);
        if (resultNegative) {
            res = res.negate();
        }
        return fromBigDecimalResult(res);
    }

    /** Generalized factorial {@code Gamma(x + 1)} returning saturated overflow + flag status. */
    public Result gammaFactorialWithOverflow() {
        if (isInteger()) {
            if (negative) {
                // CC 15C saturates negative integers to -9.999999999e99 and sets Flag 9.
                return new Result(MAX_NEG, true);
            }
            return factorialWithOverflow();
        }
        BigDecimal x = toBigDecimal();
        if (!negative) {
            if (x.compareTo(BigDecimal.valueOf(70L)) >= 0) {
                return new Result(MAX_POS, true);
            }
            BigDecimal lnVal = lnGammaPositiveBig(x.add(BigDecimal.ONE, MC_24));
            if (lnVal.compareTo(BD_EXP_MAX) > 0) {
                return new Result(MAX_POS, true);
            }
            return fromBigDecimalResult(expBig(lnVal));
        }
        BigDecimal u = x.add(BigDecimal.ONE, MC_24);
        BigDecimal sinPiU = sinHalfTurnsBig(u);
        if (sinPiU.signum() == 0) {
            return new Result(MAX_NEG, true);
        }
        BigDecimal lnNum = lnBig(BD_PI.divide(sinPiU.abs(), MC_24));
        BigDecimal lnDen = lnGammaPositiveBig(x.negate());
        BigDecimal lnMag = lnNum.subtract(lnDen, MC_24);
        if (lnMag.compareTo(BD_EXP_MAX) > 0) {
            return new Result(sinPiU.signum() < 0 ? MAX_NEG : MAX_POS, true);
        }
        if (lnMag.compareTo(BD_EXP_MIN) < 0) {
            return new Result(ZERO, false);
        }
        BigDecimal mag = expBig(lnMag);
        return fromBigDecimalResult(sinPiU.signum() < 0 ? mag.negate() : mag);
    }

    /** Computes permutations {@code P(y, x) = y! / (y - x)!}. */
    public static Result permutationsWithOverflow(VoyagerBcd y, VoyagerBcd x) {
        long n = requireCombOperand(y);
        long r = requireCombOperand(x);
        if (r > n || n > 100_000_000_000L) {
            throw new CalcErrorException(0);
        }
        BigDecimal prod = BigDecimal.ONE;
        BigDecimal limit = new BigDecimal("1e100");
        for (long i = 0; i < r; i++) {
            prod = prod.multiply(BigDecimal.valueOf(n - i), MC_24);
            if (prod.compareTo(limit) >= 0) {
                return new Result(MAX_POS, true);
            }
        }
        return fromBigDecimalResult(prod.round(MC_13));
    }

    /** Computes combinations {@code C(y, x) = y! / (x!(y - x)!)}. */
    public static Result combinationsWithOverflow(VoyagerBcd y, VoyagerBcd x) {
        long n = requireCombOperand(y);
        long r = requireCombOperand(x);
        if (r > n || n > 100_000_000_000L) {
            throw new CalcErrorException(0);
        }
        long k = Math.min(r, n - r);
        BigDecimal prod = BigDecimal.ONE;
        BigDecimal limit = new BigDecimal("1e102");
        for (long i = 1; i <= k; i++) {
            prod = prod.multiply(BigDecimal.valueOf(n - k + i), MC_24)
                    .divide(BigDecimal.valueOf(i), MC_24);
            if (prod.compareTo(limit) >= 0 && i == k) {
                break;
            }
        }
        return fromBigDecimalResult(prod.round(MC_13));
    }

    private static long requireCombOperand(VoyagerBcd v) {
        if (v.negative || !v.isInteger() || v.exponent >= 10) {
            throw new CalcErrorException(0);
        }
        return v.toBigDecimal().longValueExact();
    }

    // -------------------------------------------------------------------------
    // Trigonometric, Hyperbolic & Coordinate Conversions
    // -------------------------------------------------------------------------

    public VoyagerBcd sin(AngleMode mode) {
        if (isZero()) {
            return ZERO;
        }
        return fromBigDecimal(sinBigAngle(toBigDecimal(), mode));
    }

    public VoyagerBcd cos(AngleMode mode) {
        if (isZero()) {
            return ONE;
        }
        return fromBigDecimal(cosBigAngle(toBigDecimal(), mode));
    }

    public Result tanWithOverflow(AngleMode mode) {
        if (isZero()) {
            return new Result(ZERO, false);
        }
        BigDecimal x = toBigDecimal();
        BigDecimal sin = sinBigAngle(x, mode);
        BigDecimal cos = cosBigAngle(x, mode);
        if (cos.signum() == 0 || cos.abs().compareTo(new BigDecimal("1e-24")) < 0) {
            return new Result(sin.signum() < 0 ? MAX_NEG : MAX_POS, true);
        }
        return fromBigDecimalResult(sin.divide(cos, MC_24));
    }

    public VoyagerBcd asin(AngleMode mode) {
        BigDecimal x = toBigDecimal();
        if (x.abs().compareTo(BigDecimal.ONE) > 0) {
            throw new CalcErrorException(0);
        }
        BigDecimal rad;
        if (x.signum() == 0) {
            return ZERO;
        } else if (x.compareTo(BigDecimal.ONE) == 0) {
            rad = BD_HALF_PI;
        } else if (x.compareTo(BigDecimal.ONE.negate()) == 0) {
            rad = BD_HALF_PI.negate();
        } else {
            BigDecimal den = sqrtBig(BigDecimal.ONE.subtract(x.multiply(x, MC_24), MC_24));
            rad = atanBig(x.divide(den, MC_24));
        }
        return fromBigDecimal(radiansToAngleBig(rad, mode));
    }

    public VoyagerBcd acos(AngleMode mode) {
        BigDecimal x = toBigDecimal();
        if (x.abs().compareTo(BigDecimal.ONE) > 0) {
            throw new CalcErrorException(0);
        }
        BigDecimal rad;
        if (x.compareTo(BigDecimal.ONE) == 0) {
            return ZERO;
        } else if (x.compareTo(BigDecimal.ONE.negate()) == 0) {
            rad = BD_PI;
        } else {
            BigDecimal num = BigDecimal.ONE.subtract(x, MC_24);
            BigDecimal den = BigDecimal.ONE.add(x, MC_24);
            rad = BD_TWO.multiply(atanBig(sqrtBig(num.divide(den, MC_24))), MC_24);
        }
        return fromBigDecimal(radiansToAngleBig(rad, mode));
    }

    public VoyagerBcd atan(AngleMode mode) {
        if (isZero()) {
            return ZERO;
        }
        BigDecimal rad = atanBig(toBigDecimal());
        return fromBigDecimal(radiansToAngleBig(rad, mode));
    }

    public Result sinhWithOverflow() {
        if (isZero()) {
            return new Result(ZERO, false);
        }
        BigDecimal x = toBigDecimal();
        if (x.abs().compareTo(new BigDecimal("1e-3")) < 0) {
            return fromBigDecimalResult(sinhSmallBig(x));
        }
        if (x.abs().compareTo(BD_EXP_MAX) > 0) {
            return new Result(x.signum() < 0 ? MAX_NEG : MAX_POS, true);
        }
        BigDecimal ex = expBig(x);
        BigDecimal enx = BigDecimal.ONE.divide(ex, MC_24);
        return fromBigDecimalResult(ex.subtract(enx, MC_24).multiply(BD_HALF, MC_24));
    }

    public Result coshWithOverflow() {
        if (isZero()) {
            return new Result(ONE, false);
        }
        BigDecimal x = toBigDecimal().abs();
        if (x.compareTo(BD_EXP_MAX) > 0) {
            return new Result(MAX_POS, true);
        }
        BigDecimal ex = expBig(x);
        BigDecimal enx = BigDecimal.ONE.divide(ex, MC_24);
        return fromBigDecimalResult(ex.add(enx, MC_24).multiply(BD_HALF, MC_24));
    }

    public VoyagerBcd tanh() {
        if (isZero()) {
            return ZERO;
        }
        BigDecimal x = toBigDecimal();
        if (x.abs().compareTo(new BigDecimal("1e-3")) < 0) {
            BigDecimal sh = sinhSmallBig(x);
            BigDecimal ch = sqrtBig(BigDecimal.ONE.add(sh.multiply(sh, MC_24), MC_24));
            return fromBigDecimal(sh.divide(ch, MC_24));
        }
        if (x.compareTo(BigDecimal.valueOf(35L)) > 0) {
            return ONE;
        }
        if (x.compareTo(BigDecimal.valueOf(-35L)) < 0) {
            return ONE.negate();
        }
        BigDecimal e2x = expBig(x.multiply(BD_TWO, MC_24));
        BigDecimal num = e2x.subtract(BigDecimal.ONE, MC_24);
        BigDecimal den = e2x.add(BigDecimal.ONE, MC_24);
        return fromBigDecimal(num.divide(den, MC_24));
    }

    public VoyagerBcd asinh() {
        if (isZero()) {
            return ZERO;
        }
        BigDecimal x = toBigDecimal();
        boolean neg = x.signum() < 0;
        BigDecimal ax = x.abs();
        BigDecimal res;
        if (ax.compareTo(new BigDecimal("1e-3")) < 0) {
            // x - x^3/6 + 3x^5/40 - 5x^7/112
            BigDecimal x2 = ax.multiply(ax, MC_24);
            res = ax.subtract(ax.multiply(x2, MC_24).divide(BigDecimal.valueOf(6L), MC_24), MC_24)
                    .add(ax.multiply(x2, MC_24).multiply(x2, MC_24).multiply(BigDecimal.valueOf(3L), MC_24)
                            .divide(BigDecimal.valueOf(40L), MC_24), MC_24);
        } else if (ax.compareTo(new BigDecimal("1e12")) > 0) {
            res = lnBig(ax).add(BD_LN2, MC_24);
        } else {
            BigDecimal inner = ax.add(sqrtBig(ax.multiply(ax, MC_24).add(BigDecimal.ONE, MC_24)), MC_24);
            res = lnBig(inner);
        }
        return fromBigDecimal(neg ? res.negate() : res);
    }

    public VoyagerBcd acosh() {
        BigDecimal x = toBigDecimal();
        if (x.compareTo(BigDecimal.ONE) < 0) {
            throw new CalcErrorException(0);
        }
        if (x.compareTo(BigDecimal.ONE) == 0) {
            return ZERO;
        }
        if (x.compareTo(new BigDecimal("1e12")) > 0) {
            return fromBigDecimal(lnBig(x).add(BD_LN2, MC_24));
        }
        BigDecimal dm1 = x.subtract(BigDecimal.ONE, MC_24);
        BigDecimal dp1 = x.add(BigDecimal.ONE, MC_24);
        return fromBigDecimal(lnBig(x.add(sqrtBig(dm1.multiply(dp1, MC_24)), MC_24)));
    }

    public VoyagerBcd atanh() {
        BigDecimal x = toBigDecimal();
        if (x.abs().compareTo(BigDecimal.ONE) >= 0) {
            throw new CalcErrorException(0);
        }
        if (x.signum() == 0) {
            return ZERO;
        }
        BigDecimal num = BigDecimal.ONE.add(x, MC_24);
        BigDecimal den = BigDecimal.ONE.subtract(x, MC_24);
        return fromBigDecimal(BD_HALF.multiply(lnBig(num.divide(den, MC_24)), MC_24));
    }

    /** Converts decimal hours {@code ±H.ffff} to {@code ±H.MMSSss}. */
    public VoyagerBcd toHms() {
        if (isZero()) {
            return ZERO;
        }
        boolean neg = negative;
        BigDecimal ax = toBigDecimal().abs();
        BigDecimal h = BigDecimal.valueOf(ax.toBigInteger().longValue());
        BigDecimal remMin = ax.subtract(h, MC_24).multiply(BD_60, MC_24);
        int m = remMin.intValue();
        BigDecimal sec = remMin.subtract(BigDecimal.valueOf(m), MC_24).multiply(BD_60, MC_24);
        if (sec.compareTo(BD_60) >= 0) {
            sec = sec.subtract(BD_60, MC_24);
            m++;
        }
        if (m >= 60) {
            m -= 60;
            h = h.add(BigDecimal.ONE, MC_24);
        }
        BigDecimal hms = h.add(BigDecimal.valueOf(m).movePointLeft(2), MC_24)
                .add(sec.movePointLeft(4), MC_24);
        return fromBigDecimal(neg ? hms.negate() : hms);
    }

    /** Converts {@code ±H.MMSSss} to decimal hours. */
    public VoyagerBcd fromHms() {
        if (isZero()) {
            return ZERO;
        }
        boolean neg = negative;
        BigDecimal ax = toBigDecimal().abs();
        BigDecimal h = new BigDecimal(ax.toBigInteger());
        BigDecimal frac100 = ax.subtract(h, MC_24).movePointRight(2);
        BigDecimal m = new BigDecimal(frac100.toBigInteger());
        BigDecimal s = frac100.subtract(m, MC_24).movePointRight(2);
        BigDecimal dec = h.add(m.divide(BD_60, MC_24), MC_24).add(s.divide(BD_3600, MC_24), MC_24);
        return fromBigDecimal(neg ? dec.negate() : dec);
    }

    public Result toRadWithOverflow() {
        return fromBigDecimalResult(toBigDecimal().multiply(BD_PI, MC_24).divide(BD_180, MC_24));
    }

    public Result toDegWithOverflow() {
        return fromBigDecimalResult(toBigDecimal().multiply(BD_180, MC_24).divide(BD_PI, MC_24));
    }

    /** Converts rectangular {@code (x, y)} to polar {@code (r, theta)} in {@code mode}. */
    public static PolarResult toPolarWithOverflow(VoyagerBcd xVal, VoyagerBcd yVal, AngleMode mode) {
        if (xVal.isZero() && yVal.isZero()) {
            return new PolarResult(ZERO, ZERO, false);
        }
        BigDecimal x = xVal.toBigDecimal();
        BigDecimal y = yVal.toBigDecimal();
        BigDecimal ax = x.abs();
        BigDecimal ay = y.abs();
        BigDecimal max = ax.max(ay);
        BigDecimal rx = x.divide(max, MC_24);
        BigDecimal ry = y.divide(max, MC_24);
        BigDecimal rBd = max.multiply(sqrtBig(rx.multiply(rx, MC_24).add(ry.multiply(ry, MC_24), MC_24)), MC_24);
        Result rRes = fromBigDecimalResult(rBd);

        BigDecimal thetaRad;
        if (x.signum() > 0) {
            thetaRad = atanBig(y.divide(x, MC_24));
        } else if (x.signum() < 0) {
            BigDecimal base = atanBig(y.divide(x, MC_24));
            thetaRad = (y.signum() >= 0) ? base.add(BD_PI, MC_24) : base.subtract(BD_PI, MC_24);
        } else {
            thetaRad = (y.signum() >= 0) ? BD_HALF_PI : BD_HALF_PI.negate();
        }
        Result thetaRes = fromBigDecimalResult(radiansToAngleBig(thetaRad, mode));
        return new PolarResult(rRes.value, thetaRes.value, rRes.overflowed || thetaRes.overflowed);
    }

    /** Converts polar {@code (r, theta)} in {@code mode} to rectangular {@code (x, y)}. */
    public static RectResult toRectWithOverflow(VoyagerBcd rVal, VoyagerBcd thetaVal, AngleMode mode) {
        if (rVal.isZero()) {
            return new RectResult(ZERO, ZERO, false);
        }
        BigDecimal r = rVal.toBigDecimal();
        BigDecimal theta = thetaVal.toBigDecimal();
        Result xRes = fromBigDecimalResult(r.multiply(cosBigAngle(theta, mode), MC_24));
        Result yRes = fromBigDecimalResult(r.multiply(sinBigAngle(theta, mode), MC_24));
        return new RectResult(xRes.value, yRes.value, xRes.overflowed || yRes.overflowed);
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

    private static final BigDecimal[] STIRLING_COEFFS = {
        BigDecimal.ONE.divide(BigDecimal.valueOf(12L), MC_24),
        BigDecimal.ONE.divide(BigDecimal.valueOf(-360L), MC_24),
        BigDecimal.ONE.divide(BigDecimal.valueOf(1260L), MC_24),
        BigDecimal.ONE.divide(BigDecimal.valueOf(-1680L), MC_24),
        BigDecimal.ONE.divide(BigDecimal.valueOf(1188L), MC_24),
        BigDecimal.valueOf(-691L).divide(BigDecimal.valueOf(360360L), MC_24),
        BigDecimal.ONE.divide(BigDecimal.valueOf(156L), MC_24),
        BigDecimal.valueOf(-3617L).divide(BigDecimal.valueOf(122400L), MC_24)
    };

    private static BigDecimal lnGammaPositiveBig(BigDecimal posZ) {
        BigDecimal z = posZ;
        BigDecimal prod = BigDecimal.ONE;
        BigDecimal twelve = BigDecimal.valueOf(12L);
        while (z.compareTo(twelve) < 0) {
            prod = prod.multiply(z, MC_24);
            z = z.add(BigDecimal.ONE, MC_24);
        }
        BigDecimal invZ = BigDecimal.ONE.divide(z, MC_24);
        BigDecimal invZ2 = invZ.multiply(invZ, MC_24);
        BigDecimal asymp = BigDecimal.ZERO;
        BigDecimal invZPow = invZ;
        for (BigDecimal coeff : STIRLING_COEFFS) {
            asymp = asymp.add(coeff.multiply(invZPow, MC_24), MC_24);
            invZPow = invZPow.multiply(invZ2, MC_24);
        }
        BigDecimal lnStirling = z.subtract(BD_HALF, MC_24).multiply(lnBig(z), MC_24)
                .subtract(z, MC_24)
                .add(BD_LN_SQRT_2PI, MC_24)
                .add(asymp, MC_24);
        return prod.compareTo(BigDecimal.ONE) == 0 ? lnStirling : lnStirling.subtract(lnBig(prod), MC_24);
    }

    public static BigDecimal sinBigRad(BigDecimal rad) {
        return sinCosAngleBig(rad, AngleMode.RAD, false);
    }

    public static BigDecimal cosBigRad(BigDecimal rad) {
        return sinCosAngleBig(rad, AngleMode.RAD, true);
    }

    private static BigDecimal sinBigAngle(BigDecimal x, AngleMode mode) {
        return sinCosAngleBig(x, mode, false);
    }

    private static BigDecimal cosBigAngle(BigDecimal x, AngleMode mode) {
        return sinCosAngleBig(x, mode, true);
    }

    private static BigDecimal sinHalfTurnsBig(BigDecimal halfTurns) {
        return sinCosAngleBig(halfTurns.multiply(BD_180, MC_24), AngleMode.DEG, false);
    }

    private static BigDecimal sinCosAngleBig(BigDecimal x, AngleMode mode, boolean wantCos) {
        BigDecimal rad;
        if (mode == AngleMode.DEG || mode == AngleMode.GRD) {
            BigDecimal fullTurn = (mode == AngleMode.DEG) ? BD_360 : BD_400;
            BigDecimal rightAngle = (mode == AngleMode.DEG) ? BigDecimal.valueOf(90L) : BigDecimal.valueOf(100L);
            BigDecimal reduced = x.remainder(fullTurn, MC_24);
            BigDecimal qDec = reduced.divide(rightAngle, 0, RoundingMode.HALF_EVEN);
            int q = ((qDec.intValue() % 4) + 4) % 4;
            BigDecimal delta = reduced.subtract(qDec.multiply(rightAngle, MC_24), MC_24);
            if (delta.signum() == 0) {
                int effQ = wantCos ? ((q + 1) & 3) : q;
                if (effQ == 0 || effQ == 2) return BigDecimal.ZERO;
                return (effQ == 1) ? BigDecimal.ONE : BigDecimal.ONE.negate();
            }
            BigDecimal halfTurn = (mode == AngleMode.DEG) ? BD_180 : BD_200;
            rad = delta.multiply(BD_PI, MC_24).divide(halfTurn, MC_24);
            return evalSinCosQuadrant(rad, wantCos ? ((q + 1) & 3) : q);
        }
        BigDecimal fullDec = x.divide(BD_TWO_PI, 0, RoundingMode.HALF_EVEN);
        BigDecimal reducedRad = x.subtract(fullDec.multiply(BD_TWO_PI, MC_30), MC_24);
        BigDecimal qDec = reducedRad.divide(BD_HALF_PI, 0, RoundingMode.HALF_EVEN);
        int q = ((qDec.intValue() % 4) + 4) % 4;
        BigDecimal t = reducedRad.subtract(qDec.multiply(BD_HALF_PI, MC_24), MC_24);
        return evalSinCosQuadrant(t, wantCos ? ((q + 1) & 3) : q);
    }

    private static BigDecimal evalSinCosQuadrant(BigDecimal t, int quadrantMod4) {
        switch (quadrantMod4) {
            case 0: return sinSmallSeriesBig(t);
            case 1: return cosSmallSeriesBig(t);
            case 2: return sinSmallSeriesBig(t).negate();
            case 3:
            default: return cosSmallSeriesBig(t).negate();
        }
    }

    private static BigDecimal sinSmallSeriesBig(BigDecimal t) {
        if (t.signum() == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal t2 = t.multiply(t, MC_24).negate();
        BigDecimal term = t;
        BigDecimal sum = t;
        for (int n = 1; n <= 16; n++) {
            term = term.multiply(t2, MC_24).divide(BigDecimal.valueOf((2L * n) * (2L * n + 1L)), MC_24);
            sum = sum.add(term, MC_24);
            if (term.abs().compareTo(new BigDecimal("1e-26")) < 0) {
                break;
            }
        }
        return sum;
    }

    private static BigDecimal cosSmallSeriesBig(BigDecimal t) {
        if (t.signum() == 0) {
            return BigDecimal.ONE;
        }
        BigDecimal t2 = t.multiply(t, MC_24).negate();
        BigDecimal term = BigDecimal.ONE;
        BigDecimal sum = BigDecimal.ONE;
        for (int n = 1; n <= 16; n++) {
            term = term.multiply(t2, MC_24).divide(BigDecimal.valueOf((2L * n - 1L) * (2L * n)), MC_24);
            sum = sum.add(term, MC_24);
            if (term.abs().compareTo(new BigDecimal("1e-26")) < 0) {
                break;
            }
        }
        return sum;
    }

    private static BigDecimal sinhSmallBig(BigDecimal x) {
        BigDecimal x2 = x.multiply(x, MC_24);
        BigDecimal term = x;
        BigDecimal sum = x;
        for (int n = 1; n <= 10; n++) {
            term = term.multiply(x2, MC_24).divide(BigDecimal.valueOf((2L * n) * (2L * n + 1L)), MC_24);
            sum = sum.add(term, MC_24);
            if (term.abs().compareTo(new BigDecimal("1e-26")) < 0) {
                break;
            }
        }
        return sum;
    }

    public static BigDecimal atanBig(BigDecimal x) {
        if (x.signum() == 0) {
            return BigDecimal.ZERO;
        }
        boolean neg = x.signum() < 0;
        BigDecimal ax = x.abs();
        boolean inverted = false;
        if (ax.compareTo(BigDecimal.ONE) > 0) {
            ax = BigDecimal.ONE.divide(ax, MC_24);
            inverted = true;
        }
        boolean shifted = false;
        if (ax.compareTo(BD_TAN_PI_12) > 0) {
            BigDecimal num = ax.multiply(BD_SQRT3, MC_24).subtract(BigDecimal.ONE, MC_24);
            BigDecimal den = ax.add(BD_SQRT3, MC_24);
            ax = num.divide(den, MC_24);
            shifted = true;
        }
        BigDecimal a2 = ax.multiply(ax, MC_24).negate();
        BigDecimal term = ax;
        BigDecimal sum = BigDecimal.ZERO;
        for (int k = 1; k <= 55; k += 2) {
            BigDecimal add = term.divide(BigDecimal.valueOf(k), MC_24);
            sum = sum.add(add, MC_24);
            if (add.abs().compareTo(new BigDecimal("1e-26")) < 0) {
                break;
            }
            term = term.multiply(a2, MC_24);
        }
        if (shifted) {
            sum = sum.add(BD_PI_6, MC_24);
        }
        if (inverted) {
            sum = BD_HALF_PI.subtract(sum, MC_24);
        }
        return neg ? sum.negate() : sum;
    }

    private static BigDecimal radiansToAngleBig(BigDecimal rad, AngleMode mode) {
        if (mode == AngleMode.DEG) {
            return rad.multiply(BD_180, MC_24).divide(BD_PI, MC_24);
        }
        if (mode == AngleMode.GRD) {
            return rad.multiply(BD_200, MC_24).divide(BD_PI, MC_24);
        }
        return rad;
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
