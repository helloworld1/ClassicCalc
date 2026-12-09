package org.liberty.android.classiccalc.engine.cc15c;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.liberty.android.classiccalc.engine.voyager.VoyagerKeys;

/**
 * Structured 1-byte and 2-byte programmable instruction set (up to 448 bytes), 3-digit PRGM LCD
 * formatter, and legacy {@code calc15} bytecode codec for the CC 15C.
 */
public final class Program15C {

    public static final int MAX_POOL_BYTES = 448;

    // Normalized operand/target constants shared across instructions
    public static final int TARGET_DOT_BASE = 10;     // 10..19 -> .0.. .9
    public static final int TARGET_ALPHA_BASE = 20;   // 20..24 -> A..E
    public static final int TARGET_I = 25;            // Index register I
    public static final int TARGET_INDIRECT_I = 26;   // Indirect (i)

    public enum Kind {
        UNSHIFTED_KEY,  // arg = keyIndex (0..39)
        F_KEY,          // arg = keyIndex (x!, ->R, ..., RAN#, Py,x, FRAC, L.R.)
        G_KEY,          // arg = keyIndex (x^2, LN, ..., CLx, LSTx, Cy,x, INT, s, Sigma-)
        HYP,            // arg = trig keyIndex (12=SIN, 13=COS, 14=TAN)
        AHYP,           // arg = trig keyIndex (12=SIN, 13=COS, 14=TAN)
        LBL,            // arg = 0..24 (0..9, .0..9, A..E)
        GTO,            // arg = 0..25 (lbl or I)
        GSB,            // arg = 0..25 (lbl or I)
        STO,            // arg = 0..26 (R0..R9, .0..9, A..E, I, (i))
        RCL,            // arg = 0..26
        STO_OP,         // subOp = 0:+,1:-,2:*,3:/; arg = 0..19, 25, 26
        RCL_OP,         // subOp = 0:+,1:-,2:*,3:/; arg = 0..19, 25, 26
        STO_G,          // arg = 20..24 (A..E) or 26 ((i))
        RCL_G,          // arg = 20..24 (A..E) or 26 ((i))
        STO_MATRIX,     // arg = 0..4 (A..E)
        RCL_MATRIX,     // arg = 0..4 (A..E)
        STO_RESULT,     // STO RESULT
        RCL_RESULT,     // RCL RESULT
        STO_RAN,        // STO RAN#
        RCL_RAN,        // RCL RAN#
        RCL_SIGMA,      // RCL Σ+
        RCL_DIM,        // arg = 20..24 (A..E), 25 (I), 26 ((i))
        F_MATRIX,       // arg = 0..9
        FIX,            // arg = 0..9 or TARGET_I (25)
        SCI,            // arg = 0..9 or TARGET_I (25)
        ENG,            // arg = 0..9 or TARGET_I (25)
        SOLVE,          // arg = 0..24 (lbl)
        INTG,           // arg = 0..24 (lbl)
        DIM,            // arg = 20..24 (A..E), 25 (I), 26 ((i))
        RESULT,         // arg = 0..4 (A..E)
        X_EXCH,         // arg = 0..26
        DSE,            // arg = 0..26
        ISG,            // arg = 0..26
        SF,             // arg = 0..9 or TARGET_I (25)
        CF,             // arg = 0..9 or TARGET_I (25)
        F_QUERY,        // arg = 0..9 or TARGET_I (25)
        TEST            // arg = 0..9
    }

    public static final class Instruction {
        public final Kind kind;
        public final int arg;
        public final int subOp;
        public final int byteCost;
        public final int t1;
        public final int t2;
        public final int t3;

        public Instruction(Kind kind, int arg, int subOp, int byteCost, int t1, int t2, int t3) {
            this.kind = kind;
            this.arg = arg;
            this.subOp = subOp;
            this.byteCost = byteCost;
            this.t1 = t1;
            this.t2 = t2;
            this.t3 = t3;
        }
    }

    // Legacy 1-byte -> keyIndex tables matching Nut calc15 layout
    private static final int[] LEGACY_UNSHIFTED_0XC0 = {
        37, 25, 20, 5, 22, 23, 15, 12, 13, 14, 0, 1, 2, 3, 4
    }; // 0xc0..0xce
    private static final int[] LEGACY_UNSHIFTED_0XF0 = {
        36, 26, 27, 28, 16, 17, 18, 6, 7, 8, 39, 29, 19, 9, 38
    }; // 0xf0..0xfe
    private static final int[] LEGACY_F_0XD0 = {
        36, 26, 27, 28, -1, -1, -1, -1, -1, -1, 39, 29, 20, 21, 38
    }; // 0xd0..0xd3, 0xda..0xde
    private static final int[] LEGACY_G_0XB0 = {
        37, 25, 21, 5, 22, 23, 15, 12, 13, 14, 0, 1, 2, 3, 4
    }; // 0xb0..0xbe
    private static final int[] LEGACY_G_0XE0 = {
        36, 26, 27, 28, -1, -1, -1, 6, 7, 8, 39, 33, 19, 9, 38
    }; // 0xe0..0xe3, 0xe7..0xee

    private Program15C() {}

    public static Instruction makeUnshiftedKey(int keyIndex) {
        return new Instruction(
                Kind.UNSHIFTED_KEY, keyIndex, 0, 1, VoyagerKeys.toVoyagerRowColCode(keyIndex), -1, -1);
    }

    public static Instruction makeFKey(int keyIndex) {
        return new Instruction(
                Kind.F_KEY, keyIndex, 0, 1, 42, VoyagerKeys.toVoyagerRowColCode(keyIndex), -1);
    }

    public static Instruction makeGKey(int keyIndex) {
        return new Instruction(
                Kind.G_KEY, keyIndex, 0, 1, 43, VoyagerKeys.toVoyagerRowColCode(keyIndex), -1);
    }

    public static Instruction makeHyp(boolean inverse, int trigKeyIndex) {
        return new Instruction(
                inverse ? Kind.AHYP : Kind.HYP,
                trigKeyIndex,
                0,
                1,
                inverse ? 43 : 42,
                22,
                VoyagerKeys.toVoyagerRowColCode(trigKeyIndex));
    }

    public static Instruction makeLbl(int target) {
        int cost = (target >= TARGET_DOT_BASE && target < TARGET_ALPHA_BASE) ? 2 : 1;
        return new Instruction(Kind.LBL, target, 0, cost, 42, 21, targetToDisplayToken(target));
    }

    public static Instruction makeJump(boolean isGsb, int target) {
        int cost = (target >= TARGET_DOT_BASE && target < TARGET_ALPHA_BASE) ? 2 : 1;
        return new Instruction(
                isGsb ? Kind.GSB : Kind.GTO,
                target,
                0,
                cost,
                isGsb ? 32 : 22,
                targetToDisplayToken(target),
                -1);
    }

    public static Instruction makeStoOrRcl(boolean isSto, int target) {
        return new Instruction(
                isSto ? Kind.STO : Kind.RCL,
                target,
                0,
                1,
                isSto ? 44 : 45,
                targetToDisplayToken(target),
                -1);
    }

    public static Instruction makeStoOrRclArith(boolean isSto, int op0To3, int target) {
        int opCode = opToCode(op0To3);
        return new Instruction(
                isSto ? Kind.STO_OP : Kind.RCL_OP,
                target,
                op0To3,
                2,
                isSto ? 44 : 45,
                opCode,
                targetToDisplayToken(target));
    }

    public static Instruction makeStoOrRclG(boolean isSto, int target) {
        int cost = (target == TARGET_INDIRECT_I) ? 2 : 1;
        return new Instruction(
                isSto ? Kind.STO_G : Kind.RCL_G,
                target,
                0,
                cost,
                isSto ? 44 : 45,
                43,
                targetToDisplayToken(target));
    }

    public static Instruction makeStoOrRclMatrix(boolean isSto, int matrixIdx) {
        return new Instruction(
                isSto ? Kind.STO_MATRIX : Kind.RCL_MATRIX,
                matrixIdx,
                0,
                isSto ? 2 : 1,
                isSto ? 44 : 45,
                16,
                11 + matrixIdx);
    }

    public static Instruction makeStoOrRclResult(boolean isSto) {
        return new Instruction(
                isSto ? Kind.STO_RESULT : Kind.RCL_RESULT,
                0,
                0,
                1,
                isSto ? 44 : 45,
                26,
                -1);
    }

    public static Instruction makeStoOrRclRan(boolean isSto) {
        return new Instruction(
                isSto ? Kind.STO_RAN : Kind.RCL_RAN,
                0,
                0,
                1,
                isSto ? 44 : 45,
                36,
                -1);
    }

    public static Instruction makeRclSigma() {
        return new Instruction(Kind.RCL_SIGMA, 0, 0, 1, 45, 49, -1);
    }

    public static Instruction makeRclDim(int target) {
        return new Instruction(Kind.RCL_DIM, target, 0, 1, 45, 23, targetToDisplayToken(target));
    }

    public static Instruction makeFMatrix(int digit0To9) {
        return new Instruction(Kind.F_MATRIX, digit0To9, 0, 2, 42, 16, digit0To9);
    }

    public static Instruction makeFormat(Kind kind, int digitOrI) {
        int midTok = (kind == Kind.FIX) ? 7 : ((kind == Kind.SCI) ? 8 : 9);
        return new Instruction(kind, digitOrI, 0, 2, 42, midTok, targetToDisplayToken(digitOrI));
    }

    public static Instruction makeSolveOrIntg(boolean isIntg, int target) {
        return new Instruction(
                isIntg ? Kind.INTG : Kind.SOLVE,
                target,
                0,
                2,
                42,
                isIntg ? 20 : 10,
                targetToDisplayToken(target));
    }

    public static Instruction makeDim(int target) {
        return new Instruction(Kind.DIM, target, 0, 1, 42, 23, targetToDisplayToken(target));
    }

    public static Instruction makeResult(int matrixIdx) {
        return new Instruction(Kind.RESULT, matrixIdx, 0, 1, 42, 26, 11 + matrixIdx);
    }

    public static Instruction makeLoopOrExch(Kind kind, int target) {
        int midTok = (kind == Kind.X_EXCH) ? 4 : ((kind == Kind.DSE) ? 5 : 6);
        int cost = (target == 0 || target == 1 || target == TARGET_I || target == TARGET_INDIRECT_I)
                ? 1 : 2;
        return new Instruction(kind, target, 0, cost, 42, midTok, targetToDisplayToken(target));
    }

    public static Instruction makeFlagOp(Kind kind, int digitOrI) {
        int midTok = (kind == Kind.SF) ? 4 : ((kind == Kind.CF) ? 5 : 6);
        return new Instruction(kind, digitOrI, 0, 2, 43, midTok, targetToDisplayToken(digitOrI));
    }

    public static Instruction makeTest(int digit0To9) {
        return new Instruction(Kind.TEST, digit0To9, 0, 1, 43, 30, digit0To9);
    }

    public static int targetToDisplayToken(int target) {
        if (target >= 0 && target <= 9) {
            return target;
        }
        if (target >= TARGET_DOT_BASE && target < TARGET_ALPHA_BASE) {
            return 100 + (target - TARGET_DOT_BASE);
        }
        if (target >= TARGET_ALPHA_BASE && target < TARGET_I) {
            return 11 + (target - TARGET_ALPHA_BASE);
        }
        if (target == TARGET_I) {
            return 25;
        }
        if (target == TARGET_INDIRECT_I) {
            return 24;
        }
        return target;
    }

    private static int opToCode(int op0To3) {
        switch (op0To3) {
            case 0: return 40;
            case 1: return 30;
            case 2: return 20;
            case 3: return 10;
            default: return 40;
        }
    }

    /** Formats step {@code 0..448} into the exact 10-slot PRGM LCD string matching {@code NutEmulator}. */
    public static String formatPrgmStep(int step, Instruction inst) {
        if (step <= 0 || inst == null) {
            return "000-      ";
        }
        if (inst.t2 < 0) {
            return String.format(Locale.US, "%03d-%6s", step, String.valueOf(inst.t1));
        }
        if (inst.t3 < 0) {
            if (inst.t2 >= 100) {
                return String.format(Locale.US, "%03d-  %2d .%d", step, inst.t1, inst.t2 - 100);
            }
            if (inst.t2 < 10) {
                return String.format(Locale.US, "%03d-  %2d %d", step, inst.t1, inst.t2);
            }
            return String.format(Locale.US, "%03d- %2d %2d", step, inst.t1, inst.t2);
        }
        String tok3 = (inst.t3 >= 100)
                ? (" ." + (inst.t3 - 100))
                : String.format(Locale.US, "%2d", inst.t3);
        return String.format(Locale.US, "%03d-%2d,%2d,%2s", step, inst.t1, inst.t2, tok3);
    }

    // -------------------------------------------------------------------------
    // Legacy calc15 Bytecode Decoder (for automatic 2,048-byte RAM migration)
    // -------------------------------------------------------------------------

    /**
     * Decodes {@code totalBytes} from a legacy {@code calc15} program buffer ({@code 0x7e0} downward)
     * into structured {@link Instruction} steps, also translating {@code pcByteCount} into 1-based step index.
     */
    public static int decodeLegacyProgram(
            byte[] rawBytes, int totalBytes, int pcByteCount, List<Instruction> outProgram) {
        outProgram.clear();
        int idx = 0;
        int resolvedPc = 0;
        while (idx < totalBytes) {
            if (idx == pcByteCount) {
                resolvedPc = outProgram.size();
            }
            int b = rawBytes[idx] & 0xff;
            if (b == 0xaf || b == 0xcf || b == 0xdf || b == 0xef || b == 0xff) {
                if (idx + 1 >= totalBytes) {
                    break;
                }
                int sub = rawBytes[idx + 1] & 0xff;
                Instruction inst = decodeLegacyTwoByte(b, sub);
                if (inst != null) {
                    outProgram.add(inst);
                }
                idx += 2;
            } else {
                Instruction inst = decodeLegacyOneByte(b);
                if (inst != null) {
                    outProgram.add(inst);
                }
                idx += 1;
            }
        }
        if (pcByteCount >= totalBytes && !outProgram.isEmpty()) {
            resolvedPc = outProgram.size();
        }
        return resolvedPc;
    }

    private static Instruction decodeLegacyOneByte(int b) {
        int high = (b >>> 4) & 0xf;
        int low = b & 0xf;
        switch (high) {
            case 0x0:
                if (low <= 0xe) {
                    return makeLbl(low <= 9 ? low : (TARGET_ALPHA_BASE + low - 0xa));
                }
                return null;
            case 0x1:
                if (low <= 0xe) {
                    return makeJump(false, low <= 9 ? low : (TARGET_ALPHA_BASE + low - 0xa));
                }
                return null;
            case 0x2:
                if (low <= 0xe) {
                    return makeJump(true, low <= 9 ? low : (TARGET_ALPHA_BASE + low - 0xa));
                }
                return null;
            case 0x3:
                if (low <= 0xe) {
                    return makeStoOrRcl(false, low <= 9 ? low : (TARGET_ALPHA_BASE + low - 0xa));
                }
                return null;
            case 0x4:
                if (low <= 0xe) {
                    return makeStoOrRcl(true, low <= 9 ? low : (TARGET_ALPHA_BASE + low - 0xa));
                }
                return null;
            case 0x5:
                if (low <= 9) return makeStoOrRcl(false, TARGET_DOT_BASE + low);
                if (low <= 0xe) return makeStoOrRclG(false, TARGET_ALPHA_BASE + low - 0xa);
                return null;
            case 0x6:
                if (low <= 9) return makeStoOrRcl(true, TARGET_DOT_BASE + low);
                if (low <= 0xe) return makeStoOrRclG(true, TARGET_ALPHA_BASE + low - 0xa);
                return null;
            case 0x7:
                if (low <= 9) return makeTest(low);
                if (low <= 0xe) return makeStoOrRclMatrix(false, low - 0xa);
                return null;
            case 0x8:
                switch (low) {
                    case 0x0: return makeLoopOrExch(Kind.X_EXCH, 0);
                    case 0x1: return makeLoopOrExch(Kind.X_EXCH, TARGET_INDIRECT_I);
                    case 0x2: return makeLoopOrExch(Kind.DSE, 0);
                    case 0x3: return makeLoopOrExch(Kind.DSE, TARGET_INDIRECT_I);
                    case 0x4: return makeLoopOrExch(Kind.ISG, 0);
                    case 0x5: return makeLoopOrExch(Kind.ISG, TARGET_INDIRECT_I);
                    case 0x6: return makeStoOrRcl(false, TARGET_INDIRECT_I);
                    case 0x7: return makeStoOrRcl(false, TARGET_I);
                    case 0x8: return makeJump(false, TARGET_I);
                    case 0x9: return makeJump(true, TARGET_I);
                    case 0xa:
                    case 0xb:
                    case 0xc:
                    case 0xd:
                    case 0xe: return makeResult(low - 0xa);
                    default: return null;
                }
            case 0x9:
                switch (low) {
                    case 0x0: return makeLoopOrExch(Kind.X_EXCH, 1);
                    case 0x1: return makeLoopOrExch(Kind.X_EXCH, TARGET_I);
                    case 0x2: return makeLoopOrExch(Kind.DSE, 1);
                    case 0x3: return makeLoopOrExch(Kind.DSE, TARGET_I);
                    case 0x4: return makeLoopOrExch(Kind.ISG, 1);
                    case 0x5: return makeLoopOrExch(Kind.ISG, TARGET_I);
                    case 0x6: return makeStoOrRcl(true, TARGET_INDIRECT_I);
                    case 0x7: return makeStoOrRcl(true, TARGET_I);
                    case 0x8: return makeDim(TARGET_INDIRECT_I);
                    case 0x9: return makeDim(TARGET_I);
                    case 0xa:
                    case 0xb:
                    case 0xc:
                    case 0xd:
                    case 0xe: return makeDim(TARGET_ALPHA_BASE + low - 0xa);
                    default: return null;
                }
            case 0xa:
                switch (low) {
                    case 0x0: return makeFKey(37); // f yhat,r (f .)
                    case 0x1: return makeFKey(25); // f RAN#
                    case 0x2: return makeGKey(24); // g CLx
                    case 0x3: return makeFKey(33); // f FRAC (f STO)
                    case 0x4: return makeFKey(14); // f I
                    case 0x5: return makeFKey(23); // f CLEAR REG
                    case 0x6: return makeStoOrRclResult(true);
                    case 0x7: return makeRclSigma();
                    case 0x8: return makeRclDim(TARGET_INDIRECT_I);
                    case 0x9: return makeRclDim(TARGET_I);
                    case 0xa:
                    case 0xb:
                    case 0xc:
                    case 0xd:
                    case 0xe: return makeRclDim(TARGET_ALPHA_BASE + low - 0xa);
                    default: return null;
                }
            case 0xb:
                if (low <= 0xe) {
                    return makeGKey(LEGACY_G_0XB0[low]);
                }
                return null;
            case 0xc:
                if (low <= 0xe) {
                    return makeUnshiftedKey(LEGACY_UNSHIFTED_0XC0[low]);
                }
                return null;
            case 0xd:
                if (low >= 0x4 && low <= 0x6) {
                    return makeHyp(false, 12 + (low - 0x4));
                }
                if (low == 0x7) return makeStoOrRclResult(false);
                if (low == 0x8) return makeStoOrRclRan(false);
                if (low == 0x9) return makeStoOrRclRan(true);
                if (low <= 0xe && LEGACY_F_0XD0[low] >= 0) {
                    return makeFKey(LEGACY_F_0XD0[low]);
                }
                return null;
            case 0xe:
                if (low >= 0x4 && low <= 0x6) {
                    return makeHyp(true, 12 + (low - 0x4));
                }
                if (low <= 0xe && LEGACY_G_0XE0[low] >= 0) {
                    return makeGKey(LEGACY_G_0XE0[low]);
                }
                return null;
            case 0xf:
                if (low <= 0xe) {
                    return makeUnshiftedKey(LEGACY_UNSHIFTED_0XF0[low]);
                }
                return null;
            default:
                return null;
        }
    }

    private static Instruction decodeLegacyTwoByte(int prefix, int sub) {
        if (prefix == 0xff) {
            int hi = (sub >>> 4) & 0xf;
            int lo = sub & 0xf;
            switch (hi) {
                case 0x0: return (lo <= 9) ? makeLbl(TARGET_DOT_BASE + lo) : null;
                case 0x1: return (lo <= 9) ? makeJump(false, TARGET_DOT_BASE + lo) : null;
                case 0x2: return (lo <= 9) ? makeJump(true, TARGET_DOT_BASE + lo) : null;
                case 0x3: return (lo <= 9 || lo == 0xe) ? makeFlagOp(Kind.SF, lo == 0xe ? TARGET_I : lo) : null;
                case 0x4: return (lo <= 9 || lo == 0xe) ? makeFlagOp(Kind.CF, lo == 0xe ? TARGET_I : lo) : null;
                case 0x5: return (lo <= 9 || lo == 0xe) ? makeFlagOp(Kind.F_QUERY, lo == 0xe ? TARGET_I : lo) : null;
                case 0x6: return (lo <= 9 || lo == 0xe) ? makeFormat(Kind.FIX, lo == 0xe ? TARGET_I : lo) : null;
                case 0x7: return (lo <= 9 || lo == 0xe) ? makeFormat(Kind.SCI, lo == 0xe ? TARGET_I : lo) : null;
                case 0x8: return (lo <= 9 || lo == 0xe) ? makeFormat(Kind.ENG, lo == 0xe ? TARGET_I : lo) : null;
                case 0x9: return (lo <= 9) ? makeFMatrix(lo) : null;
                case 0xa: return (lo >= 0xa && lo <= 0xe) ? makeStoOrRclMatrix(true, lo - 0xa) : null;
                default: return null;
            }
        }
        if (prefix == 0xaf) {
            if (sub == 0x5d) return makeStoOrRclG(false, TARGET_INDIRECT_I);
            if (sub == 0x6d) return makeStoOrRclG(true, TARGET_INDIRECT_I);
            return null;
        }
        if (prefix == 0xcf || prefix == 0xdf) {
            boolean isSto = (prefix == 0xdf);
            int op = ((sub >>> 5) & 0x3); // 0x80->4(0), 0xa0->5(1), 0xc0->6(2), 0xe0->7(3)
            int arithIdx = (((sub >>> 4) & 0xf) - 8) / 2;
            if (arithIdx < 0 || arithIdx > 3) {
                return null;
            }
            int code = sub & 0x1f;
            int target;
            if (code <= 9) {
                target = code;
            } else if (code >= 0x10 && code <= 0x19) {
                target = TARGET_DOT_BASE + (code - 0x10);
            } else if (code == 0x1d) {
                target = TARGET_INDIRECT_I;
            } else if (code == 0x1e) {
                target = TARGET_I;
            } else {
                return null;
            }
            return makeStoOrRclArith(isSto, arithIdx, target);
        }
        if (prefix == 0xef) {
            int hi = (sub >>> 4) & 0xf;
            int lo = sub & 0xf;
            switch (hi) {
                case 0x1:
                    return (lo <= 0xe)
                            ? makeSolveOrIntg(false, lo <= 9 ? lo : (TARGET_ALPHA_BASE + lo - 0xa))
                            : null;
                case 0x2:
                    return (lo <= 9) ? makeSolveOrIntg(false, TARGET_DOT_BASE + lo) : null;
                case 0x3:
                    return (lo <= 0xe)
                            ? makeSolveOrIntg(true, lo <= 9 ? lo : (TARGET_ALPHA_BASE + lo - 0xa))
                            : null;
                case 0x4:
                    return (lo <= 9) ? makeSolveOrIntg(true, TARGET_DOT_BASE + lo) : null;
                case 0x5:
                    return (lo <= 0xe)
                            ? makeLoopOrExch(Kind.X_EXCH, lo <= 9 ? lo : (TARGET_ALPHA_BASE + lo - 0xa))
                            : null;
                case 0x6:
                    return (lo <= 9) ? makeLoopOrExch(Kind.X_EXCH, TARGET_DOT_BASE + lo) : null;
                case 0x7:
                    return (lo <= 0xe)
                            ? makeLoopOrExch(Kind.DSE, lo <= 9 ? lo : (TARGET_ALPHA_BASE + lo - 0xa))
                            : null;
                case 0x8:
                    return (lo <= 9) ? makeLoopOrExch(Kind.DSE, TARGET_DOT_BASE + lo) : null;
                case 0x9:
                    return (lo <= 0xe)
                            ? makeLoopOrExch(Kind.ISG, lo <= 9 ? lo : (TARGET_ALPHA_BASE + lo - 0xa))
                            : null;
                case 0xa:
                    return (lo <= 9) ? makeLoopOrExch(Kind.ISG, TARGET_DOT_BASE + lo) : null;
                default:
                    return null;
            }
        }
        return null;
    }
}
