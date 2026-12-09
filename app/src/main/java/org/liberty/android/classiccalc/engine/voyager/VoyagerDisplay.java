package org.liberty.android.classiccalc.engine.voyager;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Locale;

/**
 * Formats 10-digit {@link VoyagerBcd} values, live entry buffers, special status frames,
 * and the 11-character Voyager LCD annunciator mask consumed by {@code LcdView}.
 */
public final class VoyagerDisplay {

    /** Voyager 11-slot status annunciator indices shared across LCD layouts. */
    public static final int IND_MINUS = 0;
    public static final int IND_BAT = 1;
    public static final int IND_USER = 2;
    public static final int IND_F = 3;
    public static final int IND_G = 4;
    public static final int IND_BEGIN = 5;
    public static final int IND_BIG_G = 6;
    public static final int IND_RAD = 7;
    public static final int IND_DMY = 8;
    public static final int IND_C = 9;
    public static final int IND_PRGM = 10;

    /** CC 12C Platinum 11-slot status annunciator indices consumed by {@code LcdView}. */
    public static final int IND_12CP_MINUS = 0;
    public static final int IND_12CP_UNDO = 1;
    public static final int IND_12CP_RPN = 2;
    public static final int IND_12CP_ALG = 3;
    public static final int IND_12CP_PARENS = 4;
    public static final int IND_12CP_F = 5;
    public static final int IND_12CP_G = 6;
    public static final int IND_12CP_BEGIN = 7;
    public static final int IND_12CP_DMY = 8;
    public static final int IND_12CP_C = 9;
    public static final int IND_12CP_PRGM = 10;

    public enum Notation {
        FIX,
        SCI,
        ENG
    }

    /** Resolved numeric formatting mode for a value under active {@code FIX}/{@code SCI}/{@code ENG} settings. */
    public static final class FormatInfo {
        public final boolean useSci;
        public final int decimalPlaces;
        public final BigDecimal roundedAbs;

        FormatInfo(boolean useSci, int decimalPlaces, BigDecimal roundedAbs) {
            this.useSci = useSci;
            this.decimalPlaces = decimalPlaces;
            this.roundedAbs = roundedAbs;
        }
    }

    private VoyagerDisplay() {}

    /** Builds the 11-character indicator string from boolean flags. */
    public static String buildIndicators(
            boolean minus,
            boolean user,
            boolean fShift,
            boolean gShift,
            boolean begin,
            boolean bigG,
            boolean rad,
            boolean dmy,
            boolean cFlag,
            boolean prgm) {
        char[] c = {
            minus ? '1' : '0',
            '0',
            user ? '1' : '0',
            fShift ? '1' : '0',
            gShift ? '1' : '0',
            begin ? '1' : '0',
            bigG ? '1' : '0',
            rad ? '1' : '0',
            dmy ? '1' : '0',
            cFlag ? '1' : '0',
            prgm ? '1' : '0'
        };
        return new String(c);
    }

    /** Builds the 11-character indicator string for CC 12C Platinum ({@code - | RPN ALG ( ) f g BEGIN D.MY C PRGM}). */
    public static String buildIndicators12CP(
            boolean minus,
            boolean undoBar,
            boolean rpn,
            boolean alg,
            boolean parens,
            boolean fShift,
            boolean gShift,
            boolean begin,
            boolean dmy,
            boolean cFlag,
            boolean prgm) {
        char[] c = {
            minus ? '1' : '0',
            undoBar ? '1' : '0',
            rpn ? '1' : '0',
            alg ? '1' : '0',
            parens ? '1' : '0',
            fShift ? '1' : '0',
            gShift ? '1' : '0',
            begin ? '1' : '0',
            dmy ? '1' : '0',
            cFlag ? '1' : '0',
            prgm ? '1' : '0'
        };
        return new String(c);
    }

    /** Analyzes how {@code val} should be formatted under {@code FIX n} or {@code SCI}. */
    public static FormatInfo analyzeFormat(
            VoyagerBcd val, boolean sciMode, int fixDigits, boolean autoExpandSmallFix) {
        if (val.isZero()) {
            return new FormatInfo(sciMode, fixDigits, BigDecimal.ZERO);
        }
        if (sciMode) {
            return new FormatInfo(true, 6, val.toBigDecimal().abs());
        }

        BigDecimal abs = val.toBigDecimal().abs();
        int effDec = fixDigits;
        BigDecimal rounded = abs.setScale(effDec, RoundingMode.HALF_UP);

        if (autoExpandSmallFix && rounded.signum() == 0) {
            while (effDec < 9) {
                effDec++;
                rounded = abs.setScale(effDec, RoundingMode.HALF_UP);
                if (rounded.signum() != 0) {
                    break;
                }
            }
            if (rounded.signum() == 0) {
                return new FormatInfo(true, 6, abs);
            }
        }

        int intDigits = countIntDigits(rounded);
        if (intDigits > 10) {
            return new FormatInfo(true, 6, abs);
        }
        if (intDigits + effDec > 10) {
            effDec = 10 - intDigits;
            rounded = abs.setScale(effDec, RoundingMode.HALF_UP);
            intDigits = countIntDigits(rounded);
            if (intDigits > 10) {
                return new FormatInfo(true, 6, abs);
            }
        }
        return new FormatInfo(false, effDec, rounded);
    }

    /** Formats a 10-slot numeric display (excluding the {@code -} sign annunciator). */
    public static String formatNumber(
            VoyagerBcd val,
            boolean sciMode,
            int fixDigits,
            boolean commaDecimal,
            boolean autoExpandSmallFix) {
        FormatInfo info = analyzeFormat(val, sciMode, fixDigits, autoExpandSmallFix);
        char decChar = commaDecimal ? ',' : '.';
        char grpChar = commaDecimal ? '.' : ',';

        if (info.useSci) {
            if (val.isZero()) {
                return "0" + decChar + "000000 00";
            }
            // Authentic CC 12C SCI mode displays the top 7 mantissa digits without rounding into e100.
            long mant7 = val.mantissa10 / 1000L;
            String digits7 = Long.toString(mant7);
            int exp = val.exponent;
            StringBuilder sb = new StringBuilder(11);
            sb.append(digits7.charAt(0)).append(decChar).append(digits7, 1, 7);
            sb.append(exp < 0 ? '-' : ' ');
            int absExp = Math.abs(exp);
            sb.append((char) ('0' + (absExp / 10)));
            sb.append((char) ('0' + (absExp % 10)));
            return sb.toString();
        }

        String plain = info.roundedAbs.toPlainString();
        int dotIdx = plain.indexOf('.');
        String intPart = dotIdx >= 0 ? plain.substring(0, dotIdx) : plain;
        String fracPart = dotIdx >= 0 ? plain.substring(dotIdx + 1) : "";

        int intLen = intPart.length();
        StringBuilder out = new StringBuilder(16);
        int slots = 0;
        for (int i = 0; i < intLen; i++) {
            out.append(intPart.charAt(i));
            slots++;
            if (i == intLen - 1) {
                out.append(decChar);
            } else if ((intLen - 1 - i) % 3 == 0) {
                out.append(grpChar);
            }
        }
        for (int i = 0; i < info.decimalPlaces; i++) {
            out.append(i < fracPart.length() ? fracPart.charAt(i) : '0');
            slots++;
        }
        while (slots < 10) {
            out.append(' ');
            slots++;
        }
        return out.toString();
    }

    /** Formats a CC 15C 10-slot numeric display in {@code FIX}, {@code SCI}, or {@code ENG} mode. */
    public static String formatNumber15C(
            VoyagerBcd val, Notation notation, int digits, boolean commaDecimal) {
        char decChar = commaDecimal ? ',' : '.';
        if (notation == Notation.FIX) {
            if (val.isZero()) {
                return formatNumber(val, false, digits, commaDecimal, false);
            }
            BigDecimal abs = val.toBigDecimal().abs();
            BigDecimal rounded = abs.setScale(digits, RoundingMode.HALF_UP);
            if (rounded.signum() == 0 || countIntDigits(rounded) > 10) {
                return formatSciOrEng15C(val, Notation.FIX, digits, decChar);
            }
            return formatNumber(val, false, digits, commaDecimal, false);
        }
        return formatSciOrEng15C(val, notation, digits, decChar);
    }

    private static String formatSciOrEng15C(
            VoyagerBcd val, Notation notation, int digits, char decChar) {
        if (val.isZero()) {
            int zeroFrac = (notation == Notation.ENG) ? Math.min(6, digits) : Math.min(6, digits);
            StringBuilder sb = new StringBuilder(11);
            sb.append('0').append(decChar);
            for (int i = 0; i < zeroFrac; i++) {
                sb.append('0');
            }
            while (sb.length() < 8) { // 7 digits + 1 decimal point
                sb.append(' ');
            }
            return sb.append(" 00").toString();
        }

        // Auto-SCI fallback from FIX mode displays 7 mantissa digits on the CC 15C
        int sig = (notation == Notation.FIX) ? 7 : Math.min(10, Math.max(1, digits + 1));
        BigDecimal abs = val.toBigDecimal().abs();
        BigDecimal rounded = abs.round(new MathContext(sig, RoundingMode.HALF_UP));
        int precision = rounded.precision();
        int exp = (precision - 1) - rounded.scale();
        String mantStr;
        if (exp > 99) {
            // Preserve e99 ceiling instead of displaying exponent 00
            exp = val.exponent;
            mantStr = val.toMantissaString10();
        } else {
            long mant10 = rounded.unscaledValue().longValue();
            while (mant10 < 1_000_000_000L) {
                mant10 *= 10L;
            }
            mantStr = Long.toString(mant10);
        }

        int dispExp = (notation == Notation.ENG) ? (Math.floorDiv(exp, 3) * 3) : exp;
        int intDigits = (exp - dispExp) + 1;
        int totalShownDigits = Math.max(intDigits, Math.min(7, sig));

        StringBuilder sb = new StringBuilder(11);
        for (int i = 0; i < totalShownDigits; i++) {
            sb.append(i < mantStr.length() ? mantStr.charAt(i) : '0');
            if (i + 1 == intDigits) {
                sb.append(decChar);
            }
        }
        while (sb.length() < 8) { // 7 mantissa slots + 1 attached decChar
            sb.append(' ');
        }
        sb.append(dispExp < 0 ? '-' : ' ');
        int absExp = Math.abs(dispExp);
        sb.append((char) ('0' + (absExp / 10)));
        sb.append((char) ('0' + (absExp % 10)));
        return sb.toString();
    }

    /** Rounds {@code val} to the active CC 15C display precision ({@code g RND}). */
    public static VoyagerBcd roundToDisplay15C(VoyagerBcd val, Notation notation, int digits) {
        if (val.isZero()) {
            return VoyagerBcd.ZERO;
        }
        if (notation == Notation.FIX) {
            BigDecimal bd = val.toBigDecimal();
            BigDecimal rounded = bd.setScale(digits, RoundingMode.HALF_UP);
            if (rounded.signum() != 0 && countIntDigits(rounded.abs()) <= 10) {
                return VoyagerBcd.fromBigDecimal(rounded);
            }
            // Fall through to SCI n significant digits when outside FIX range
        }
        int sig = Math.min(10, Math.max(1, digits + 1));
        return VoyagerBcd.fromBigDecimal(val.toBigDecimal().round(new MathContext(sig, RoundingMode.HALF_UP)));
    }

    public static String formatError(int errorCode) {
        if (errorCode == CalcErrorException.PR_ERROR) {
            return " Pr Error ";
        }
        return " Error " + errorCode + "  ";
    }

    public static String formatError15C(int errorCode) {
        if (errorCode == CalcErrorException.PR_ERROR) {
            return " Pr Error ";
        }
        return String.format(Locale.US, " Error %2d ", errorCode);
    }

    public static String formatRunning() {
        return " RUNNIN9  ";
    }

    public static String formatMemoryStatus(int programSteps, int dataRegisters) {
        return String.format(Locale.US, "P-%02d  r-%02d", programSteps, dataRegisters);
    }

    /** Formats CC 12C Platinum {@code g MEM} display ({@code P-008 r-20} .. {@code P-399 r-20}). */
    public static String formatMemoryStatus12CP(int programSteps, int dataRegisters) {
        return String.format(Locale.US, "P-%03d r-%02d", programSteps, dataRegisters);
    }

    /** Formats CC 15C {@code g MEM} display ({@code 19 46  0-0}). */
    public static String formatMemoryStatus15C(
            int maxDataReg, int freePoolRegs, int progRegs, int freeProgBytes) {
        return String.format(Locale.US, "%2d %2d %2d-%d", maxDataReg, freePoolRegs, progRegs, freeProgBytes);
    }

    /** Formats CC 15C matrix descriptor display ({@code A     2  3} or {@code A--   2  2}). */
    public static String formatMatrixDescriptor15C(int matrixIdx, int rows, int cols, boolean isLu) {
        char letter = (char) ('A' + matrixIdx);
        return isLu
                ? String.format(Locale.US, "%c-- %3d %2d", letter, rows, cols)
                : String.format(Locale.US, "%c   %3d %2d", letter, rows, cols);
    }

    /** Formats a 10-digit numeric date result as {@code MM,DD,YYYY W} or {@code DD,MM,YYYY W}. */
    public static String formatDateDisplay(
            int firstTwoDigits, int middleTwoDigits, int year, int dayOfWeek1To7, boolean commaSep) {
        char sep = commaSep ? '.' : ',';
        return String.format(
                Locale.US,
                "%d%d%c%02d%c%04d %d",
                firstTwoDigits / 10,
                firstTwoDigits % 10,
                sep,
                middleTwoDigits,
                sep,
                year,
                dayOfWeek1To7);
    }

    private static int countIntDigits(BigDecimal roundedAbs) {
        if (roundedAbs.compareTo(BigDecimal.ONE) < 0) {
            return 1;
        }
        return roundedAbs.precision() - roundedAbs.scale();
    }
}
