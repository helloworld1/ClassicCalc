package org.liberty.android.classiccalc.engine.voyager;

/**
 * Shared physical 40-key Voyager layout indices ({@code 0..39}, row-major 4×10), digit decoding,
 * and standard Voyager row-column display code conversions shared across CC 12C, CC 12CP, CC 15C,
 * and CC 16C.
 */
public final class VoyagerKeys {

    // Physical keys shared identically across all 4 Voyager calculator layouts
    public static final int KEY_DIV = 9;
    public static final int KEY_7 = 6;
    public static final int KEY_8 = 7;
    public static final int KEY_9 = 8;

    public static final int KEY_4 = 16;
    public static final int KEY_5 = 17;
    public static final int KEY_6 = 18;
    public static final int KEY_MUL = 19;

    public static final int KEY_ENTER = 25;
    public static final int KEY_1 = 26;
    public static final int KEY_2 = 27;
    public static final int KEY_3 = 28;
    public static final int KEY_SUB = 29;

    public static final int KEY_ON = 30;
    public static final int KEY_F = 31;
    public static final int KEY_G = 32;
    public static final int KEY_STO = 33;
    public static final int KEY_RCL = 34;
    public static final int KEY_0 = 36;
    public static final int KEY_DOT = 37;
    public static final int KEY_ADD = 39;

    private static final int[] ROW_COL_BY_INDEX = {
        11, 12, 13, 14, 15, 16, 7, 8, 9, 10,
        21, 22, 23, 24, 25, 26, 4, 5, 6, 20,
        31, 32, 33, 34, 35, 36, 1, 2, 3, 30,
        41, 42, 43, 44, 45, -1, 0, 48, 49, 40
    };

    private static final int[] INDEX_BY_ROW_COL = new int[50];

    static {
        java.util.Arrays.fill(INDEX_BY_ROW_COL, -1);
        for (int idx = 0; idx < ROW_COL_BY_INDEX.length; idx++) {
            int code = ROW_COL_BY_INDEX[idx];
            if (code >= 0 && code < INDEX_BY_ROW_COL.length) {
                INDEX_BY_ROW_COL[code] = idx;
            }
        }
    }

    private VoyagerKeys() {}

    /** Returns numeric digit {@code 0..9} if {@code keyCode} is a digit key, else {@code -1}. */
    public static int keyToDigit(int keyCode) {
        switch (keyCode) {
            case KEY_0: return 0;
            case KEY_1: return 1;
            case KEY_2: return 2;
            case KEY_3: return 3;
            case KEY_4: return 4;
            case KEY_5: return 5;
            case KEY_6: return 6;
            case KEY_7: return 7;
            case KEY_8: return 8;
            case KEY_9: return 9;
            default: return -1;
        }
    }

    /** Maps a {@code 0..39} key index to its classic Voyager row-column display code ({@code 0..49}). */
    public static int toVoyagerRowColCode(int keyIndex) {
        if (keyIndex < 0 || keyIndex >= ROW_COL_BY_INDEX.length) {
            return -1;
        }
        return ROW_COL_BY_INDEX[keyIndex];
    }

    /** Maps a Voyager row-column display code ({@code 0..49}) back to a {@code 0..39} key index. */
    public static int fromVoyagerRowColCode(int rowColCode) {
        if (rowColCode < 0 || rowColCode >= INDEX_BY_ROW_COL.length) {
            return -1;
        }
        return INDEX_BY_ROW_COL[rowColCode];
    }
}
