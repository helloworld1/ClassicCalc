package org.liberty.android.classiccalc.engine.cc16c;

import java.util.Locale;

/**
 * 1-byte programmable instruction table ({@code 0x00..0xff}), keystroke encoder, and 10-slot PRGM
 * LCD formatter for the CC 16C Computer Scientist calculator.
 */
public final class Program16C {

    public static final int MAX_PROG_BYTES = 203;

    /** Logical operation identity shared between RUN mode dispatch and PRGM opcode execution. */
    public enum OpKind {
        NONE,
        DIGIT_OR_HEX,
        DOT,
        CHS,
        EEX,
        ENTER,
        ADD,
        SUB,
        MUL,
        DIV,
        RMD,
        DBL_MUL,
        DBL_DIV,
        DBL_REM,
        SQRT,
        INV,
        ABS,
        AND,
        OR,
        XOR,
        NOT,
        SL,
        SR,
        ASR,
        LJ,
        RL,
        RR,
        RLC,
        RRC,
        RLN,
        RRN,
        RLCN,
        RRCN,
        MASKL,
        MASKR,
        SB,
        CB,
        BIT_TEST,
        POP_COUNT,
        SET_BASE,
        SET_COMPL,
        WSIZE,
        FLOAT_FIX,
        FLOAT_SCI,
        WINDOW,
        SCROLL_LEFT,
        SCROLL_RIGHT,
        SHOW_BASE,
        CLEAR_REG,
        CLX,
        SWAP_XY,
        ROLL_DOWN,
        ROLL_UP,
        LSTX,
        SWAP_X_I,
        SWAP_X_IND_I,
        STO,
        STO_I,
        STO_IND_I,
        RCL,
        RCL_I,
        RCL_IND_I,
        SF,
        CF,
        F_QUERY,
        DSZ,
        ISZ,
        COND_TEST,
        LBL,
        GTO,
        GTO_I,
        GSB,
        GSB_I,
        RTN,
        RS,
        PSE
    }

    /** Decoded opcode metadata. */
    public static final class DecodedOp {
        public final OpKind kind;
        public final int arg;

        DecodedOp(OpKind kind, int arg) {
            this.kind = kind;
            this.arg = arg;
        }
    }

    // Condition test indices for OpKind.COND_TEST
    public static final int TEST_X_NE_Y = 0;
    public static final int TEST_X_LE_Y = 1;
    public static final int TEST_X_LT_0 = 2;
    public static final int TEST_X_GT_Y = 3;
    public static final int TEST_X_GT_0 = 4;
    public static final int TEST_X_NE_0 = 5;
    public static final int TEST_X_EQ_Y = 6;
    public static final int TEST_X_EQ_0 = 7;

    // Key indices referenced inside decoded tables
    public static final int BASE_HEX = 0;
    public static final int BASE_DEC = 1;
    public static final int BASE_OCT = 2;
    public static final int BASE_BIN = 3;

    public static final int OP_INVALID = -1;
    public static final int OP_RTN = 0xd4;

    private static final String[] LCD_CODE = new String[256];
    private static final DecodedOp[] DECODED = new DecodedOp[256];

    private static final char[] HEX_7SEG = {
        '0', '1', '2', '3', '4', '5', '6', '7',
        '8', '9', 'A', 'b', 'C', 'd', 'E', 'F'
    };

    static {
        DecodedOp invalid = new DecodedOp(OpKind.NONE, 0);
        for (int i = 0; i < 256; i++) {
            LCD_CODE[i] = "      ";
            DECODED[i] = invalid;
        }

        // 0x00..0x0f: g LBL 0..F
        for (int i = 0; i < 16; i++) {
            LCD_CODE[i] = "43,22, " + HEX_7SEG[i];
            DECODED[i] = new DecodedOp(OpKind.LBL, i);
        }
        // 0x10..0x15: g SF 0..5 ; 0x16..0x1d: f WINDOW 0..7
        for (int i = 0; i <= 5; i++) {
            LCD_CODE[0x10 + i] = "43, 4, " + i;
            DECODED[0x10 + i] = new DecodedOp(OpKind.SF, i);
        }
        for (int i = 0; i <= 7; i++) {
            LCD_CODE[0x16 + i] = "42,36, " + i;
            DECODED[0x16 + i] = new DecodedOp(OpKind.WINDOW, i);
        }
        // 0x20..0x25: g CF 0..5 ; 0x26..0x2b: f FLOAT 0..5
        for (int i = 0; i <= 5; i++) {
            LCD_CODE[0x20 + i] = "43, 5, " + i;
            DECODED[0x20 + i] = new DecodedOp(OpKind.CF, i);
            LCD_CODE[0x26 + i] = "42,45, " + i;
            DECODED[0x26 + i] = new DecodedOp(OpKind.FLOAT_FIX, i);
        }
        // 0x30..0x35: g F? 0..5 ; 0x36..0x39: f FLOAT 6..9 ; 0x3a: f FLOAT .
        for (int i = 0; i <= 5; i++) {
            LCD_CODE[0x30 + i] = "43, 6, " + i;
            DECODED[0x30 + i] = new DecodedOp(OpKind.F_QUERY, i);
        }
        for (int i = 6; i <= 9; i++) {
            LCD_CODE[0x30 + i] = "42,45, " + i;
            DECODED[0x30 + i] = new DecodedOp(OpKind.FLOAT_FIX, i);
        }
        LCD_CODE[0x3a] = "42,45,48";
        DECODED[0x3a] = new DecodedOp(OpKind.FLOAT_SCI, 0);

        // 0x40..0x9f: GTO, GSB, RCL 0..F, RCL .0...F, STO 0..F, STO .0...F
        for (int i = 0; i < 16; i++) {
            char h = HEX_7SEG[i];
            LCD_CODE[0x40 + i] = "  22 " + h;
            DECODED[0x40 + i] = new DecodedOp(OpKind.GTO, i);
            LCD_CODE[0x50 + i] = "  21 " + h;
            DECODED[0x50 + i] = new DecodedOp(OpKind.GSB, i);
            LCD_CODE[0x60 + i] = "  45 " + h;
            DECODED[0x60 + i] = new DecodedOp(OpKind.RCL, i);
            LCD_CODE[0x70 + i] = "  45 ." + h;
            DECODED[0x70 + i] = new DecodedOp(OpKind.RCL, 16 + i);
            LCD_CODE[0x80 + i] = "  44 " + h;
            DECODED[0x80 + i] = new DecodedOp(OpKind.STO, i);
            LCD_CODE[0x90 + i] = "  44 ." + h;
            DECODED[0x90 + i] = new DecodedOp(OpKind.STO, 16 + i);
        }

        // 0xa1..0xaf: g-shifted functions
        reg(0xa1, " 43 23", OpKind.DSZ, 0);
        reg(0xa2, " 43 24", OpKind.ISZ, 0);
        reg(0xa3, " 43 25", OpKind.SQRT, 0);
        reg(0xa4, " 43 26", OpKind.INV, 0);
        reg(0xa5, " 43 33", OpKind.ROLL_UP, 0);
        reg(0xa6, " 43 36", OpKind.LSTX, 0);
        reg(0xa7, " 43 45", OpKind.SCROLL_RIGHT, 0);
        reg(0xa8, " 43 44", OpKind.SCROLL_LEFT, 0);
        reg(0xa9, " 43 48", OpKind.COND_TEST, TEST_X_NE_0);
        reg(0xaa, " 43 34", OpKind.PSE, 0);
        reg(0xab, " 43 49", OpKind.COND_TEST, TEST_X_EQ_Y);
        reg(0xac, " 43 40", OpKind.COND_TEST, TEST_X_EQ_0);
        reg(0xad, " 43 30", OpKind.COND_TEST, TEST_X_GT_0);
        reg(0xae, " 43 20", OpKind.DBL_MUL, 0);
        reg(0xaf, " 43 10", OpKind.DBL_DIV, 0);

        // 0xb1..0xbf: f SHOW, I/(i), WSIZE, x<>(i), CLEAR REG, EEX, logic
        reg(0xb1, " 42 23", OpKind.SHOW_BASE, BASE_HEX);
        reg(0xb2, " 42 24", OpKind.SHOW_BASE, BASE_DEC);
        reg(0xb3, " 42 25", OpKind.SHOW_BASE, BASE_OCT);
        reg(0xb4, " 42 26", OpKind.SHOW_BASE, BASE_BIN);
        reg(0xb5, " 45 31", OpKind.RCL_IND_I, 0);
        reg(0xb6, " 45 32", OpKind.RCL_I, 0);
        reg(0xb7, " 22 32", OpKind.GTO_I, 0);
        reg(0xb8, " 42 44", OpKind.WSIZE, 0);
        reg(0xb9, " 42 21", OpKind.SWAP_X_IND_I, 0);
        reg(0xba, " 42 34", OpKind.CLEAR_REG, 0);
        reg(0xbb, " 42 49", OpKind.EEX, 0);
        reg(0xbc, " 42 40", OpKind.OR, 0);
        reg(0xbd, " 42 30", OpKind.NOT, 0);
        reg(0xbe, " 42 20", OpKind.AND, 0);
        reg(0xbf, " 42 10", OpKind.XOR, 0);

        // 0xc0..0xcf: CLx, radix keys, stack/control, arithmetic
        reg(0xc0, " 43 35", OpKind.CLX, 0);
        reg(0xc1, "    23", OpKind.SET_BASE, BASE_HEX);
        reg(0xc2, "    24", OpKind.SET_BASE, BASE_DEC);
        reg(0xc3, "    25", OpKind.SET_BASE, BASE_OCT);
        reg(0xc4, "    26", OpKind.SET_BASE, BASE_BIN);
        reg(0xc5, "    33", OpKind.ROLL_DOWN, 0);
        reg(0xc6, "    36", OpKind.ENTER, 0);
        reg(0xc7, " 21 32", OpKind.GSB_I, 0);
        reg(0xc8, "    31", OpKind.RS, 0);
        reg(0xc9, "    48", OpKind.DOT, 0);
        reg(0xca, "    34", OpKind.SWAP_XY, 0);
        reg(0xcb, "    49", OpKind.CHS, 0);
        reg(0xcc, "    40", OpKind.ADD, 0);
        reg(0xcd, "    30", OpKind.SUB, 0);
        reg(0xce, "    20", OpKind.MUL, 0);
        reg(0xcf, "    10", OpKind.DIV, 0);

        // 0xd0..0xdf: tests, RTN, STO (i)/I, #B/ABS/DBLR, g A..F (LJ/ASR/RLC/RRC/RLCn/RRCn)
        reg(0xd0, "  43 0", OpKind.COND_TEST, TEST_X_NE_Y);
        reg(0xd1, "  43 1", OpKind.COND_TEST, TEST_X_LE_Y);
        reg(0xd2, "  43 2", OpKind.COND_TEST, TEST_X_LT_0);
        reg(0xd3, "  43 3", OpKind.COND_TEST, TEST_X_GT_Y);
        reg(0xd4, " 43 21", OpKind.RTN, 0);
        reg(0xd5, " 44 31", OpKind.STO_IND_I, 0);
        reg(0xd6, " 44 32", OpKind.STO_I, 0);
        reg(0xd7, "  43 7", OpKind.POP_COUNT, 0);
        reg(0xd8, "  43 8", OpKind.ABS, 0);
        reg(0xd9, "  43 9", OpKind.DBL_REM, 0);
        reg(0xda, "  43 A", OpKind.LJ, 0);
        reg(0xdb, "  43 b", OpKind.ASR, 0);
        reg(0xdc, "  43 C", OpKind.RLC, 0);
        reg(0xdd, "  43 d", OpKind.RRC, 0);
        reg(0xde, "  43 E", OpKind.RLCN, 0);
        reg(0xdf, "  43 F", OpKind.RRCN, 0);

        // 0xe0..0xef: x<>I, complements, bit ops, masks, RMD, shifts/rotates
        reg(0xe0, " 42 22", OpKind.SWAP_X_I, 0);
        reg(0xe1, "  42 1", OpKind.SET_COMPL, State16C.COMPL_ONES);
        reg(0xe2, "  42 2", OpKind.SET_COMPL, State16C.COMPL_TWOS);
        reg(0xe3, "  42 3", OpKind.SET_COMPL, State16C.COMPL_UNSGN);
        reg(0xe4, "  42 4", OpKind.SB, 0);
        reg(0xe5, "  42 5", OpKind.CB, 0);
        reg(0xe6, "  42 6", OpKind.BIT_TEST, 0);
        reg(0xe7, "  42 7", OpKind.MASKL, 0);
        reg(0xe8, "  42 8", OpKind.MASKR, 0);
        reg(0xe9, "  42 9", OpKind.RMD, 0);
        reg(0xea, "  42 A", OpKind.SL, 0);
        reg(0xeb, "  42 b", OpKind.SR, 0);
        reg(0xec, "  42 C", OpKind.RL, 0);
        reg(0xed, "  42 d", OpKind.RR, 0);
        reg(0xee, "  42 E", OpKind.RLN, 0);
        reg(0xef, "  42 F", OpKind.RRN, 0);

        // 0xf0..0xff: 0..F literals
        for (int i = 0; i < 16; i++) {
            LCD_CODE[0xf0 + i] = "     " + HEX_7SEG[i];
            DECODED[0xf0 + i] = new DecodedOp(OpKind.DIGIT_OR_HEX, i);
        }
    }

    private Program16C() {}

    private static void reg(int opcode, String lcdCode, OpKind kind, int arg) {
        LCD_CODE[opcode] = lcdCode;
        DECODED[opcode] = new DecodedOp(kind, arg);
    }

    public static DecodedOp decode(int opcode) {
        return DECODED[opcode & 0xff];
    }

    /** Formats step {@code 0..203} into the exact 10-slot PRGM LCD string of CC 16C. */
    public static String formatPrgmStep(int step, int opcode) {
        if (step <= 0) {
            return "000-      ";
        }
        return String.format(Locale.US, "%03d-%s", step, LCD_CODE[opcode & 0xff]);
    }

    /** Encodes a 0..15 hex/digit operand for prefix instructions, or {@link #OP_INVALID}. */
    public static int encodeGto(int target0To15) {
        return (target0To15 >= 0 && target0To15 < 16) ? (0x40 + target0To15) : OP_INVALID;
    }

    public static int encodeGsb(int target0To15) {
        return (target0To15 >= 0 && target0To15 < 16) ? (0x50 + target0To15) : OP_INVALID;
    }

    public static int encodeLbl(int label0To15) {
        return (label0To15 >= 0 && label0To15 < 16) ? label0To15 : OP_INVALID;
    }

    public static int encodeSto(int reg0To31) {
        return (reg0To31 >= 0 && reg0To31 < 32) ? (0x80 + reg0To31) : OP_INVALID;
    }

    public static int encodeRcl(int reg0To31) {
        return (reg0To31 >= 0 && reg0To31 < 32) ? (0x60 + reg0To31) : OP_INVALID;
    }

    public static int encodeSf(int flag0To5) {
        return (flag0To5 >= 0 && flag0To5 <= 5) ? (0x10 + flag0To5) : OP_INVALID;
    }

    public static int encodeCf(int flag0To5) {
        return (flag0To5 >= 0 && flag0To5 <= 5) ? (0x20 + flag0To5) : OP_INVALID;
    }

    public static int encodeFQuery(int flag0To5) {
        return (flag0To5 >= 0 && flag0To5 <= 5) ? (0x30 + flag0To5) : OP_INVALID;
    }

    public static int encodeWindow(int win0To7) {
        return (win0To7 >= 0 && win0To7 <= 7) ? (0x16 + win0To7) : OP_INVALID;
    }

    public static int encodeFloat(int digits0To9) {
        if (digits0To9 >= 0 && digits0To9 <= 5) {
            return 0x26 + digits0To9;
        }
        if (digits0To9 >= 6 && digits0To9 <= 9) {
            return 0x30 + digits0To9;
        }
        return OP_INVALID;
    }

    /** Encodes an unshifted key {@code 0..39} (excluding multi-key prefixes and non-programmable keys). */
    public static int encodeUnshifted(int keyCode) {
        switch (keyCode) {
            case 0: case 1: case 2: case 3: case 4: case 5:
                return 0xfa + keyCode;
            case 6: case 7: case 8:
                return 0xf1 + keyCode; // 7, 8, 9 -> 0xf7..0xf9
            case 9: return 0xcf;  // ÷
            case 12: return 0xc1; // HEX
            case 13: return 0xc2; // DEC
            case 14: return 0xc3; // OCT
            case 15: return 0xc4; // BIN
            case 16: return 0xf4; // 4
            case 17: return 0xf5; // 5
            case 18: return 0xf6; // 6
            case 19: return 0xce; // ×
            case 20: return 0xc8; // R/S
            case 22: return 0xc5; // R↓
            case 23: return 0xca; // x<>y
            case 25: case 35: return 0xc6; // ENTER
            case 26: return 0xf1; // 1
            case 27: return 0xf2; // 2
            case 28: return 0xf3; // 3
            case 29: return 0xcd; // -
            case 36: return 0xf0; // 0
            case 37: return 0xc9; // .
            case 38: return 0xcb; // CHS
            case 39: return 0xcc; // +
            default: return OP_INVALID;
        }
    }

    /** Encodes {@code f + keyCode} (excluding {@code FLOAT}, {@code WINDOW}, and non-programmable keys). */
    public static int encodeFKey(int keyCode) {
        switch (keyCode) {
            case 0: case 1: case 2: case 3: case 4: case 5:
                return 0xea + keyCode; // SL..RRn
            case 6: return 0xe7;  // MASKL
            case 7: return 0xe8;  // MASKR
            case 8: return 0xe9;  // RMD
            case 9: return 0xbf;  // XOR
            case 10: return 0xb9; // x<>(i)
            case 11: return 0xe0; // x<>I
            case 12: return 0xb1; // SHOW HEX
            case 13: return 0xb2; // SHOW DEC
            case 14: return 0xb3; // SHOW OCT
            case 15: return 0xb4; // SHOW BIN
            case 16: return 0xe4; // SB
            case 17: return 0xe5; // CB
            case 18: return 0xe6; // B?
            case 19: return 0xbe; // AND
            case 20: return 0xb5; // (i)
            case 21: return 0xb6; // I
            case 23: return 0xba; // CLEAR REG
            case 26: return 0xe1; // 1'S
            case 27: return 0xe2; // 2'S
            case 28: return 0xe3; // UNSGN
            case 29: return 0xbd; // NOT
            case 33: return 0xb8; // WSIZE
            case 38: return 0xbb; // EEX
            case 39: return 0xbc; // OR
            default: return OP_INVALID;
        }
    }

    /** Encodes {@code g + keyCode} (excluding multi-key prefixes and non-programmable keys). */
    public static int encodeGKey(int keyCode) {
        switch (keyCode) {
            case 0: case 1: case 2: case 3: case 4: case 5:
                return 0xda + keyCode; // LJ..RRCn
            case 6: return 0xd7;  // #B
            case 7: return 0xd8;  // ABS
            case 8: return 0xd9;  // DBLR
            case 9: return 0xaf;  // DBL÷
            case 10: return 0xd4; // RTN
            case 12: return 0xa1; // DSZ
            case 13: return 0xa2; // ISZ
            case 14: return 0xa3; // √x
            case 15: return 0xa4; // 1/x
            case 19: return 0xae; // DBL×
            case 22: return 0xa5; // R↑
            case 23: return 0xaa; // PSE
            case 24: return 0xc0; // CLx
            case 25: case 35: return 0xa6; // LSTx
            case 26: return 0xd1; // x<=y
            case 27: return 0xd2; // x<0
            case 28: return 0xd3; // x>y
            case 29: return 0xad; // x>0
            case 33: return 0xa8; // <
            case 34: return 0xa7; // >
            case 36: return 0xd0; // x!=y
            case 37: return 0xa9; // x!=0
            case 38: return 0xab; // x=y
            case 39: return 0xac; // x=0
            default: return OP_INVALID;
        }
    }
}
