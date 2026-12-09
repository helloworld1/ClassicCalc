package org.liberty.android.classiccalc.engine.cc12cp;

import java.util.Locale;

/**
 * 16-bit programmable instruction encoding ({@code uint16}) and 3-digit PRGM step LCD formatter
 * matching the CC 12C Platinum.
 */
public final class Program12CP {

    public static final int LOW_R_S = 31;
    public static final int LOW_STO = 44;
    public static final int LOW_RCL = 45;
    public static final int LOW_PSE = 111;
    public static final int LOW_GTO_000 = 123;
    public static final int LOW_GTO_LOW = 130;   // targets 1..255
    public static final int LOW_GTO_HIGH = 131;  // targets 256..399

    public static final int OPCODE_GTO_000 = 0xff00 | LOW_GTO_000;

    // 12CP special high bytes for LOW_RCL / LOW_STO register operations
    public static final int REG_OP_G_12X = 91;
    public static final int REG_OP_G_12DIV = 92;
    public static final int REG_OP_G_CFJ = 94;
    public static final int REG_OP_G_NJ = 95;
    public static final int REG_OP_G_RS = 111;

    private static final int[] F_DIGIT_TO_LOW = {
            50, 77, 78, 70, 67, 68, 69, 57, 58, 59
    };

    private Program12CP() {}

    /** Encodes a single unshifted key by its standard Voyager 2-digit code ({@code 0..49}). */
    public static int encodeUnshifted(int voyagerCode) {
        return 0xff00 | (voyagerCode & 0xff);
    }

    /** Encodes an {@code f}-shifted digit ({@code 0..9}) or {@code .} keystroke. */
    public static int encodeFDigit(int digit) {
        return 0xff00 | F_DIGIT_TO_LOW[digit];
    }

    /** Encodes {@code f .} (scientific notation). */
    public static int encodeFDot() {
        return 0xff00 | 60;
    }

    /** Encodes an {@code f}-shifted function key by its Voyager row-column code ({@code 11..36}). */
    public static int encodeFCode(int voyagerCode) {
        return 0xff00 | ((voyagerCode + 40) & 0xff);
    }

    /** Encodes a {@code g}-shifted key by its Voyager 2-digit code ({@code 0..49}). */
    public static int encodeGCode(int voyagerCode) {
        return 0xff00 | ((voyagerCode + 80) & 0xff);
    }

    /** Encodes {@code g GTO nnn} ({@code 0..399}). */
    public static int encodeGto(int targetStep) {
        if (targetStep <= 0) {
            return OPCODE_GTO_000;
        }
        if (targetStep < 256) {
            return ((targetStep & 0xff) << 8) | LOW_GTO_LOW;
        }
        return ((targetStep & 0xff) << 8) | LOW_GTO_HIGH;
    }

    /** Encodes direct {@code STO} or {@code RCL} on {@code R0..R9} ({@code 0..9}) or {@code R.0..9} ({@code 10..19}). */
    public static int encodeDirectReg(boolean isSto, int regIdx) {
        return ((regIdx & 0xff) << 8) | (isSto ? LOW_STO : LOW_RCL);
    }

    /** Encodes {@code STO} or {@code RCL} on a TVM register ({@code 0=n .. 4=FV}). */
    public static int encodeTvmReg(boolean isSto, int tvmIdx0To4) {
        return (((21 + tvmIdx0To4) & 0xff) << 8) | (isSto ? LOW_STO : LOW_RCL);
    }

    /**
     * Encodes {@code STO <op> 0..4} using engine op indices {@code 0=+, 1=-, 2=*, 3=/}.
     */
    public static int encodeStoArith(int engineOp0Add1Sub2Mul3Div, int regIdx) {
        int arithDigit;
        switch (engineOp0Add1Sub2Mul3Div) {
            case 0:
                arithDigit = 40; // +
                break;
            case 1:
                arithDigit = 30; // -
                break;
            case 2:
                arithDigit = 20; // *
                break;
            case 3:
                arithDigit = 10; // /
                break;
            default:
                arithDigit = 40;
                break;
        }
        int high = 100 + arithDigit + regIdx;
        return ((high & 0xff) << 8) | LOW_STO;
    }

    /** Encodes {@code RCL g <target>} where {@code regOpHigh} is {@code REG_OP_G_*}. */
    public static int encodeRclG(int regOpHigh) {
        return ((regOpHigh & 0xff) << 8) | LOW_RCL;
    }

    /** Decodes a {@code g GTO} target step ({@code 0..399}) if {@code opcode} is a GTO instruction, else {@code -1}. */
    public static int decodeGtoTarget(int opcode) {
        int low = opcode & 0xff;
        int high = (opcode >>> 8) & 0xff;
        if (low == LOW_GTO_000) {
            return 0;
        }
        if (low == LOW_GTO_LOW) {
            return high;
        }
        if (low == LOW_GTO_HIGH) {
            return 256 + high;
        }
        return -1;
    }

    /** Maps a {@code 50..79} {@code f}-shifted low byte back to its Voyager 2-digit keycode ({@code 0..48}). */
    public static int decodeFLowToVoyagerCode(int low) {
        switch (low) {
            case 50: return 0;
            case 57: return 7;
            case 58: return 8;
            case 59: return 9;
            case 60: return 48;
            case 67: return 4;
            case 68: return 5;
            case 69: return 6;
            case 70: return 3;
            case 77: return 1;
            case 78: return 2;
            default: return low - 40;
        }
    }

    /**
     * Formats step {@code 0..399} into the exact 10-slot PRGM LCD string (plus attached comma/dot
     * separators) expected by {@link ProgramSerializer} and {@link org.liberty.android.classiccalc.ui.LcdView}.
     */
    public static String formatPrgmStep(int step, int opcode, boolean commaDecimal) {
        char sep = commaDecimal ? '.' : ',';
        if (step <= 0) {
            return String.format(Locale.US, "000%c       ", sep);
        }
        int low = opcode & 0xff;
        int high = (opcode >>> 8) & 0xff;

        int gto = decodeGtoTarget(opcode);
        if (gto >= 0) {
            return String.format(Locale.US, "%03d%c43%c33%c%03d", step, sep, sep, sep, gto);
        }

        if (low == LOW_STO || low == LOW_RCL) {
            if (high < 10) {
                return String.format(Locale.US, "%03d%c   %2d %d", step, sep, low, high);
            }
            if (high < 20) {
                return String.format(Locale.US, "%03d%c%2d 48 %d", step, sep, low, high - 10);
            }
            if (high >= 21 && high <= 25) {
                return String.format(Locale.US, "%03d%c  %2d %02d", step, sep, low, high - 10);
            }
            if (low == LOW_STO && high >= 110 && high <= 149) {
                int tens = ((high - 100) / 10) * 10;
                int reg = (high - 100) % 10;
                return String.format(Locale.US, "%03d%c%2d %2d %d", step, sep, low, tens, reg);
            }
            if (low == LOW_RCL && high >= 91) {
                int voyCode = decodeGLowToVoyagerCode(high);
                return formatPrefixedCode(step, sep, true, low, voyCode);
            }
        }

        if (low < 50) {
            if (low < 10) {
                return String.format(Locale.US, "%03d%c      %d", step, sep, low);
            }
            return String.format(Locale.US, "%03d%c     %02d", step, sep, low);
        }
        if (low < 80) {
            int voyCode = decodeFLowToVoyagerCode(low);
            return formatPrefixedCode(step, sep, false, 42, voyCode);
        }
        int voyCode = decodeGLowToVoyagerCode(low);
        return formatPrefixedCode(step, sep, false, 43, voyCode);
    }

    private static int decodeGLowToVoyagerCode(int low) {
        return (low - 80) & 0xff;
    }

    private static String formatPrefixedCode(
            int step, char sep, boolean isRclG, int leadCode, int voyCode) {
        if (isRclG) {
            if (voyCode < 10) {
                return String.format(Locale.US, "%03d%c%2d%c43 %d", step, sep, leadCode, sep, voyCode);
            }
            return String.format(Locale.US, "%03d%c%2d%c43 %02d", step, sep, leadCode, sep, voyCode);
        }
        if (voyCode < 10) {
            return String.format(Locale.US, "%03d%c  %2d  %d", step, sep, leadCode, voyCode);
        }
        return String.format(Locale.US, "%03d%c  %2d %02d", step, sep, leadCode, voyCode);
    }
}
