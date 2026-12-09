package org.liberty.android.classiccalc.engine.voyager;

import java.math.BigDecimal;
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

    /** Resolved numeric formatting mode for a value under active {@code FIX}/{@code SCI} settings. */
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

    public static String formatError(int errorCode) {
        if (errorCode == CalcErrorException.PR_ERROR) {
            return " Pr Error ";
        }
        return " Error " + errorCode + "  ";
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
