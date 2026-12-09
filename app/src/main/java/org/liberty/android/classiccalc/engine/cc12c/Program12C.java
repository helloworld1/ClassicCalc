package org.liberty.android.classiccalc.engine.cc12c;

import java.util.Locale;

/**
 * 1-byte programmable instruction table ({@code 0x00..0xff}) and PRGM LCD formatter matching the
 * original 1981 CC 12C.
 */
public final class Program12C {

    private static final String[] HIGH_DISPLAY = new String[96]; // 0xa0..0xff

    static {
        HIGH_DISPLAY[0xa0 - 0xa0] = "48";
        HIGH_DISPLAY[0xa1 - 0xa0] = "26";
        HIGH_DISPLAY[0xa2 - 0xa0] = "16";
        HIGH_DISPLAY[0xa3 - 0xa0] = "31";
        HIGH_DISPLAY[0xa4 - 0xa0] = "35";
        HIGH_DISPLAY[0xa5 - 0xa0] = "34";
        HIGH_DISPLAY[0xa6 - 0xa0] = "11";
        HIGH_DISPLAY[0xa7 - 0xa0] = "12";
        HIGH_DISPLAY[0xa8 - 0xa0] = "13";
        HIGH_DISPLAY[0xa9 - 0xa0] = "14";
        HIGH_DISPLAY[0xaa - 0xa0] = "15";
        HIGH_DISPLAY[0xab - 0xa0] = "21";
        HIGH_DISPLAY[0xac - 0xa0] = "22";
        HIGH_DISPLAY[0xad - 0xa0] = "23";
        HIGH_DISPLAY[0xae - 0xa0] = "24";
        HIGH_DISPLAY[0xaf - 0xa0] = "25";

        HIGH_DISPLAY[0xb0 - 0xa0] = "42 48";
        HIGH_DISPLAY[0xb1 - 0xa0] = "20";
        HIGH_DISPLAY[0xb2 - 0xa0] = "30";
        HIGH_DISPLAY[0xb3 - 0xa0] = "10";
        HIGH_DISPLAY[0xb4 - 0xa0] = "40";
        HIGH_DISPLAY[0xb5 - 0xa0] = "42 34";
        HIGH_DISPLAY[0xb6 - 0xa0] = "42 11";
        HIGH_DISPLAY[0xb7 - 0xa0] = "42 12";
        HIGH_DISPLAY[0xb8 - 0xa0] = "42 13";
        HIGH_DISPLAY[0xb9 - 0xa0] = "42 14";
        HIGH_DISPLAY[0xba - 0xa0] = "42 15";
        HIGH_DISPLAY[0xbb - 0xa0] = "42 21";
        HIGH_DISPLAY[0xbc - 0xa0] = "42 22";
        HIGH_DISPLAY[0xbd - 0xa0] = "42 23";
        HIGH_DISPLAY[0xbe - 0xa0] = "42 24";
        HIGH_DISPLAY[0xbf - 0xa0] = "42 25";

        HIGH_DISPLAY[0xc0 - 0xa0] = "43 48";
        HIGH_DISPLAY[0xc1 - 0xa0] = "43 26";
        HIGH_DISPLAY[0xc2 - 0xa0] = "43 16";
        HIGH_DISPLAY[0xc3 - 0xa0] = "43 31";
        HIGH_DISPLAY[0xc4 - 0xa0] = "43 35";
        HIGH_DISPLAY[0xc5 - 0xa0] = "43 34";
        HIGH_DISPLAY[0xc6 - 0xa0] = "43 11";
        HIGH_DISPLAY[0xc7 - 0xa0] = "43 12";
        HIGH_DISPLAY[0xc8 - 0xa0] = "43 13";
        HIGH_DISPLAY[0xc9 - 0xa0] = "43 14";
        HIGH_DISPLAY[0xca - 0xa0] = "43 15";
        HIGH_DISPLAY[0xcb - 0xa0] = "43 21";
        HIGH_DISPLAY[0xcc - 0xa0] = "43 22";
        HIGH_DISPLAY[0xcd - 0xa0] = "43 23";
        HIGH_DISPLAY[0xce - 0xa0] = "43 24";
        HIGH_DISPLAY[0xcf - 0xa0] = "43 25";

        HIGH_DISPLAY[0xd0 - 0xa0] = "43  0";
        HIGH_DISPLAY[0xd1 - 0xa0] = "43  1";
        HIGH_DISPLAY[0xd2 - 0xa0] = "43  2";
        HIGH_DISPLAY[0xd3 - 0xa0] = "43  3";
        HIGH_DISPLAY[0xd4 - 0xa0] = "36";
        HIGH_DISPLAY[0xd5 - 0xa0] = "43 36";
        HIGH_DISPLAY[0xd6 - 0xa0] = "43  6";
        HIGH_DISPLAY[0xd7 - 0xa0] = "43  7";
        HIGH_DISPLAY[0xd8 - 0xa0] = "43  8";
        HIGH_DISPLAY[0xd9 - 0xa0] = "45,43 12";
        HIGH_DISPLAY[0xda - 0xa0] = "45,43 14";
        HIGH_DISPLAY[0xdb - 0xa0] = "45,43 31";
        HIGH_DISPLAY[0xdc - 0xa0] = "33";
        HIGH_DISPLAY[0xdd - 0xa0] = "42 32";
        HIGH_DISPLAY[0xde - 0xa0] = "45,43 15";
        HIGH_DISPLAY[0xdf - 0xa0] = "45,43 11";

        HIGH_DISPLAY[0xe0 - 0xa0] = "43 49";
        HIGH_DISPLAY[0xe1 - 0xa0] = "49";
        HIGH_DISPLAY[0xe2 - 0xa0] = "45 11";
        HIGH_DISPLAY[0xe3 - 0xa0] = "45 12";
        HIGH_DISPLAY[0xe4 - 0xa0] = "45 13";
        HIGH_DISPLAY[0xe5 - 0xa0] = "45 14";
        HIGH_DISPLAY[0xe6 - 0xa0] = "45 15";
        HIGH_DISPLAY[0xe7 - 0xa0] = "44 11";
        HIGH_DISPLAY[0xe8 - 0xa0] = "44 12";
        HIGH_DISPLAY[0xe9 - 0xa0] = "44 13";
        HIGH_DISPLAY[0xea - 0xa0] = "44 14";
        HIGH_DISPLAY[0xeb - 0xa0] = "44 15";
        HIGH_DISPLAY[0xec - 0xa0] = "44 40 0";
        HIGH_DISPLAY[0xed - 0xa0] = "44 40 1";
        HIGH_DISPLAY[0xee - 0xa0] = "44 40 2";
        HIGH_DISPLAY[0xef - 0xa0] = "44 40 3";

        HIGH_DISPLAY[0xf0 - 0xa0] = "44 40 4";
        HIGH_DISPLAY[0xf1 - 0xa0] = "44 30 0";
        HIGH_DISPLAY[0xf2 - 0xa0] = "44 30 1";
        HIGH_DISPLAY[0xf3 - 0xa0] = "44 30 2";
        HIGH_DISPLAY[0xf4 - 0xa0] = "44 30 3";
        HIGH_DISPLAY[0xf5 - 0xa0] = "44 30 4";
        HIGH_DISPLAY[0xf6 - 0xa0] = "44 20 0";
        HIGH_DISPLAY[0xf7 - 0xa0] = "44 20 1";
        HIGH_DISPLAY[0xf8 - 0xa0] = "44 20 2";
        HIGH_DISPLAY[0xf9 - 0xa0] = "44 20 3";
        HIGH_DISPLAY[0xfa - 0xa0] = "44 20 4";
        HIGH_DISPLAY[0xfb - 0xa0] = "44 10 0";
        HIGH_DISPLAY[0xfc - 0xa0] = "44 10 1";
        HIGH_DISPLAY[0xfd - 0xa0] = "44 10 2";
        HIGH_DISPLAY[0xfe - 0xa0] = "44 10 3";
        HIGH_DISPLAY[0xff - 0xa0] = "44 10 4";
    }

    private Program12C() {}

    public static int encodeDigit(int d) {
        return (d << 4) | 0x0f;
    }

    public static int encodeFDigit(int d) {
        return (d << 4) | 0x0e;
    }

    public static int encodeSto(int reg0To19) {
        if (reg0To19 < 10) {
            return (reg0To19 << 4) | 0x0c;
        }
        return ((reg0To19 - 10) << 4) | 0x0a;
    }

    public static int encodeRcl(int reg0To19) {
        if (reg0To19 < 10) {
            return (reg0To19 << 4) | 0x0d;
        }
        return ((reg0To19 - 10) << 4) | 0x0b;
    }

    public static int encodeStoArith(int arithOpIndex0Add1Sub2Mul3Div, int reg0To4) {
        return 0xec + arithOpIndex0Add1Sub2Mul3Div * 5 + reg0To4;
    }

    public static int encodeGto(int step0To99) {
        int tens = step0To99 / 10;
        int ones = step0To99 % 10;
        return (tens << 4) | ones;
    }

    /** Formats a 10-slot CC 12C PRGM display string for {@code step} ({@code 0..99}). */
    public static String formatPrgmStep(int step, int opcode) {
        if (step == 0) {
            return "00-       ";
        }
        int op = opcode & 0xff;
        String codeStr;
        if (op < 0xa0) {
            int high = (op >>> 4) & 0xf;
            int low = op & 0xf;
            switch (low) {
                case 0xa:
                    codeStr = "44 48 " + high;
                    break;
                case 0xb:
                    codeStr = "45 48 " + high;
                    break;
                case 0xc:
                    codeStr = "44 " + high;
                    break;
                case 0xd:
                    codeStr = "45 " + high;
                    break;
                case 0xe:
                    codeStr = "42 " + high;
                    break;
                case 0xf:
                    codeStr = String.valueOf(high);
                    break;
                default:
                    codeStr = String.format(Locale.US, "43,33 %d%d", high, low);
                    break;
            }
        } else {
            codeStr = HIGH_DISPLAY[op - 0xa0];
        }
        // Comma does not occupy its own 7-segment slot on LCD, so 8-char codes with comma fill all 7 slots
        int width = codeStr.indexOf(',') >= 0 ? 8 : 7;
        String padded = String.format(Locale.US, "%" + width + "s", codeStr);
        return String.format(Locale.US, "%02d-%s", step, padded);
    }
}
