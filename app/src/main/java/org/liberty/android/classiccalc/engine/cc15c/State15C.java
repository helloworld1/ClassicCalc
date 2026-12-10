package org.liberty.android.classiccalc.engine.cc15c;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.liberty.android.classiccalc.engine.voyager.CalcErrorException;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd56Codec;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd;
import org.liberty.android.classiccalc.engine.voyager.VoyagerDisplay;
import org.liberty.android.classiccalc.engine.voyager.VoyagerNumberEntry;
import org.liberty.android.classiccalc.engine.voyager.VoyagerStack;
import org.liberty.android.classiccalc.engine.voyager.VoyagerStateCodec;

/**
 * Complete persistent and transient state of the pure-Java CC 15C engine, including the shared
 * 64-register memory pool (data registers {@code R2..Rn}, Complex stack, matrices {@code A..E},
 * and up to 448 program bytes), {@code "VYGR"} persistence, and lossless legacy {@code calc15}
 * 2,048-byte RAM importer.
 */
public final class State15C {

    public static final int MODEL_15C = VoyagerStateCodec.MODEL_15C;
    public static final int FORMAT_VERSION = 1;
    public static final int MAX_POOL_REGS = 64;
    public static final int DEFAULT_MAX_DATA_REG = 19; // R0..R19 (18 pool regs + R0, R1)
    public static final int RETURN_STACK_DEPTH = 7;

    public enum Prefix {
        NONE,
        F,
        G,
        GTO,
        GTO_DOT,
        GTO_CHS,
        GSB,
        GSB_DOT,
        STO,
        STO_DOT,
        STO_OP,
        STO_G,
        STO_MATRIX,
        RCL,
        RCL_DOT,
        RCL_OP,
        RCL_G,
        RCL_MATRIX,
        RCL_DIM,
        F_HYP,
        G_HYP_INV,
        F_LBL,
        F_LBL_DOT,
        F_MATRIX,
        F_FIX,
        F_SCI,
        F_ENG,
        F_SOLVE,
        F_SOLVE_DOT,
        F_INTG,
        F_INTG_DOT,
        F_DIM,
        F_RESULT,
        F_XEXCH,
        F_XEXCH_DOT,
        F_DSE,
        F_DSE_DOT,
        F_ISG,
        F_ISG_DOT,
        G_SF,
        G_CF,
        G_F_QUERY,
        G_TEST
    }

    /** Matrix container (0×0 when undimensioned) supporting optional LU-factored form. */
    public static final class MatrixObj {
        public int rows = 0;
        public int cols = 0;
        public VoyagerBcd[] data = new VoyagerBcd[0];
        public boolean isLu = false;
        public int[] luRowPerm = new int[0];
        public int luParity = 1;

        public void clear() {
            rows = 0;
            cols = 0;
            data = new VoyagerBcd[0];
            isLu = false;
            luRowPerm = new int[0];
            luParity = 1;
        }

        public void alloc(int r, int c) {
            rows = r;
            cols = c;
            int n = r * c;
            data = new VoyagerBcd[n];
            Arrays.fill(data, VoyagerBcd.ZERO);
            isLu = false;
            luRowPerm = new int[0];
            luParity = 1;
        }

        public int elementCount() {
            return rows * cols;
        }
    }

    // Real stack + live entry buffer
    public Value15C x = Value15C.ZERO;
    public Value15C y = Value15C.ZERO;
    public Value15C z = Value15C.ZERO;
    public Value15C t = Value15C.ZERO;
    public Value15C lstX = Value15C.ZERO;
    public boolean stackLiftEnabled = true;

    // Parallel imaginary stack (active in pool when flags[8] is set)
    public VoyagerBcd imX = VoyagerBcd.ZERO;
    public VoyagerBcd imY = VoyagerBcd.ZERO;
    public VoyagerBcd imZ = VoyagerBcd.ZERO;
    public VoyagerBcd imT = VoyagerBcd.ZERO;
    public VoyagerBcd imLstX = VoyagerBcd.ZERO;

    public final VoyagerNumberEntry entry = new VoyagerNumberEntry();

    // Permanent registers R0, R1, I and dynamic pool registers R2..R(maxDataReg)
    public Value15C r0 = Value15C.ZERO;
    public Value15C r1 = Value15C.ZERO;
    public Value15C regI = Value15C.ZERO;
    public int maxDataReg = DEFAULT_MAX_DATA_REG; // 1..65
    public final Value15C[] poolRegs = new Value15C[66]; // indices 2..65

    // Matrices A..E (0..4)
    public final MatrixObj[] matrices = new MatrixObj[5];

    // Program memory & call stack
    public final List<Program15C.Instruction> program = new ArrayList<>();
    public int totalProgramBytes = 0;
    public int pc = 0; // 0..program.size()
    public final int[] returnStack = new int[RETURN_STACK_DEPTH];
    public int returnDepth = 0;

    // Modes & flags
    public VoyagerDisplay.Notation notation = VoyagerDisplay.Notation.FIX;
    public int displayDigits = 4;
    public VoyagerBcd.AngleMode angleMode = VoyagerBcd.AngleMode.DEG;
    public final boolean[] flags = new boolean[10]; // 0..7 user, 8=Complex, 9=Overflow/Blink
    public boolean userMode = false;
    public boolean commaDecimal = false;
    public boolean prgmMode = false;
    public int resultMatrix = 0; // 0..4 = A..E
    public long ranSeed10 = 0L; // 0..9_999_999_999L

    // Transient UI & prefix state
    public Prefix prefix = Prefix.NONE;
    public int stoRclOp = 0; // 0:+, 1:-, 2:*, 3:/
    public int gtoChsDigits = 0;
    public int gtoChsAccum = 0;
    public int errorCode = -1;
    public boolean isProgramRunning = false;
    public volatile boolean displayBlinking = false;

    public State15C() {
        for (int i = 0; i < 5; i++) {
            matrices[i] = new MatrixObj();
        }
        reset();
    }

    public void reset() {
        x = Value15C.ZERO;
        y = Value15C.ZERO;
        z = Value15C.ZERO;
        t = Value15C.ZERO;
        lstX = Value15C.ZERO;
        stackLiftEnabled = true;

        imX = VoyagerBcd.ZERO;
        imY = VoyagerBcd.ZERO;
        imZ = VoyagerBcd.ZERO;
        imT = VoyagerBcd.ZERO;
        imLstX = VoyagerBcd.ZERO;
        entry.cancel();

        r0 = Value15C.ZERO;
        r1 = Value15C.ZERO;
        regI = Value15C.ZERO;
        maxDataReg = DEFAULT_MAX_DATA_REG;
        Arrays.fill(poolRegs, Value15C.ZERO);

        for (int i = 0; i < 5; i++) {
            matrices[i].clear();
        }

        program.clear();
        totalProgramBytes = 0;
        pc = 0;
        Arrays.fill(returnStack, 0);
        returnDepth = 0;

        notation = VoyagerDisplay.Notation.FIX;
        displayDigits = 4;
        angleMode = VoyagerBcd.AngleMode.DEG;
        Arrays.fill(flags, false);
        userMode = false;
        commaDecimal = false;
        prgmMode = false;
        resultMatrix = 0;
        ranSeed10 = 0L;

        clearTransientState();
        updateBlinkFlag();
    }

    public void clearTransientState() {
        prefix = Prefix.NONE;
        stoRclOp = 0;
        gtoChsDigits = 0;
        gtoChsAccum = 0;
        errorCode = -1;
        isProgramRunning = false;
        updateBlinkFlag();
    }

    public void updateBlinkFlag() {
        displayBlinking = flags[9] && errorCode < 0 && !prgmMode;
    }

    // -------------------------------------------------------------------------
    // Dynamic 64-Register Pool Accounting
    // -------------------------------------------------------------------------

    public int getProgramRegisters() {
        return (totalProgramBytes + 6) / 7;
    }

    public int getFreeBytesInLastProgReg() {
        return (totalProgramBytes == 0) ? 0 : (getProgramRegisters() * 7 - totalProgramBytes);
    }

    public int getUsedMatrixRegisters() {
        int sum = 0;
        for (MatrixObj m : matrices) {
            sum += m.elementCount();
        }
        return sum;
    }

    public int getUsedPoolRegisters() {
        int complexRegs = flags[8] ? 5 : 0;
        int dataPoolRegs = Math.max(0, maxDataReg - 1);
        return complexRegs + dataPoolRegs + getUsedMatrixRegisters() + getProgramRegisters();
    }

    public int getFreePoolRegisters() {
        return MAX_POOL_REGS - getUsedPoolRegisters();
    }

    public void checkPoolDelta(int deltaPoolRegs) {
        if (getUsedPoolRegisters() + deltaPoolRegs > MAX_POOL_REGS) {
            throw new CalcErrorException(10);
        }
    }

    // -------------------------------------------------------------------------
    // Stack & Entry Helpers
    // -------------------------------------------------------------------------

    public void syncEntryScalarToX(VoyagerStack tempStack) {
        x = Value15C.scalar(tempStack.x);
        if (flags[8]) {
            imX = VoyagerBcd.ZERO;
        }
    }

    public void liftStack() {
        t = z;
        z = y;
        y = x;
        if (flags[8]) {
            imT = imZ;
            imZ = imY;
            imY = imX;
        }
    }

    public void dropStack() {
        y = z;
        z = t;
        if (flags[8]) {
            imY = imZ;
            imZ = imT;
        }
    }

    public void pushScalar(VoyagerBcd val) {
        pushValue(Value15C.scalar(val), VoyagerBcd.ZERO);
    }

    public void pushValue(Value15C val, VoyagerBcd imVal) {
        if (stackLiftEnabled) {
            liftStack();
        }
        x = val;
        if (flags[8]) {
            imX = val.isScalar() ? imVal : VoyagerBcd.ZERO;
        }
        stackLiftEnabled = true;
    }

    public void unaryReplaceScalar(VoyagerBcd newRe, VoyagerBcd newIm, boolean preserveIm) {
        lstX = x;
        if (flags[8]) {
            imLstX = x.isScalar() ? imX : VoyagerBcd.ZERO;
            imX = preserveIm ? imX : newIm;
        }
        x = Value15C.scalar(newRe);
        stackLiftEnabled = true;
    }

    public void binaryDropScalar(VoyagerBcd newRe, VoyagerBcd newIm) {
        lstX = x;
        if (flags[8]) {
            imLstX = x.isScalar() ? imX : VoyagerBcd.ZERO;
            imX = newIm;
            imY = imZ;
            imZ = imT;
        }
        x = Value15C.scalar(newRe);
        y = z;
        z = t;
        stackLiftEnabled = true;
    }

    public void swapXY() {
        Value15C tmp = x;
        x = y;
        y = tmp;
        if (flags[8]) {
            VoyagerBcd tmpIm = imX;
            imX = imY;
            imY = tmpIm;
        }
        stackLiftEnabled = true;
    }

    public void rollDown() {
        Value15C oldX = x;
        x = y;
        y = z;
        z = t;
        t = oldX;
        if (flags[8]) {
            VoyagerBcd oldImX = imX;
            imX = imY;
            imY = imZ;
            imZ = imT;
            imT = oldImX;
        }
        stackLiftEnabled = true;
    }

    public void rollUp() {
        Value15C oldT = t;
        t = z;
        z = y;
        y = x;
        x = oldT;
        if (flags[8]) {
            VoyagerBcd oldImT = imT;
            imT = imZ;
            imZ = imY;
            imY = imX;
            imX = oldImT;
        }
        stackLiftEnabled = true;
    }

    public void syncScalarStackOut(VoyagerStack dst) {
        dst.x = x.requireScalar();
        dst.y = y.isScalar() ? y.bcd : VoyagerBcd.ZERO;
        dst.z = z.isScalar() ? z.bcd : VoyagerBcd.ZERO;
        dst.t = t.isScalar() ? t.bcd : VoyagerBcd.ZERO;
        dst.lstX = lstX.isScalar() ? lstX.bcd : VoyagerBcd.ZERO;
        dst.stackLiftEnabled = stackLiftEnabled;
    }

    public void syncScalarStackIn(VoyagerStack src, boolean zeroNewIm) {
        x = Value15C.scalar(src.x);
        y = Value15C.scalar(src.y);
        z = Value15C.scalar(src.z);
        t = Value15C.scalar(src.t);
        lstX = Value15C.scalar(src.lstX);
        stackLiftEnabled = src.stackLiftEnabled;
        if (flags[8] && zeroNewIm) {
            imX = VoyagerBcd.ZERO;
        }
    }

    /** Extracts a 6-element scalar array {@code R2..R7} for {@link org.liberty.android.classiccalc.engine.voyager.VoyagerStats2Var}. */
    public VoyagerBcd[] snapshotStatsRegsR0ToR7() {
        if (maxDataReg < 7) {
            throw new CalcErrorException(3);
        }
        VoyagerBcd[] regs = new VoyagerBcd[8];
        regs[0] = r0.isScalar() ? r0.bcd : VoyagerBcd.ZERO;
        regs[1] = r1.isScalar() ? r1.bcd : VoyagerBcd.ZERO;
        for (int i = 2; i <= 7; i++) {
            regs[i] = poolRegs[i].isScalar() ? poolRegs[i].bcd : VoyagerBcd.ZERO;
        }
        return regs;
    }

    public void applyStatsRegsR2ToR7(VoyagerBcd[] regs) {
        for (int i = 2; i <= 7; i++) {
            poolRegs[i] = Value15C.scalar(regs[i]);
        }
    }

    // -------------------------------------------------------------------------
    // Register Read/Write & Indirect Addressing
    // -------------------------------------------------------------------------

    public Value15C readRegister(int regIdx) {
        if (regIdx == 0) return r0;
        if (regIdx == 1) return r1;
        if (regIdx == Program15C.TARGET_I) return regI;
        if (regIdx < 2 || regIdx > maxDataReg) {
            throw new CalcErrorException(3);
        }
        return poolRegs[regIdx];
    }

    public void writeRegister(int regIdx, Value15C val) {
        if (regIdx == 0) {
            r0 = val;
        } else if (regIdx == 1) {
            r1 = val;
        } else if (regIdx == Program15C.TARGET_I) {
            regI = val;
        } else if (regIdx >= 2 && regIdx <= maxDataReg) {
            poolRegs[regIdx] = val;
        } else {
            throw new CalcErrorException(3);
        }
    }

    public int resolveIndirectRegIndex() {
        if (regI.isMatrix()) {
            return Program15C.TARGET_ALPHA_BASE + regI.matrixIdx;
        }
        VoyagerBcd intI = regI.bcd.abs().intg();
        if (intI.exponent >= 3) {
            throw new CalcErrorException(3);
        }
        int idx = intI.toBigDecimal().intValue();
        if (idx > maxDataReg) {
            throw new CalcErrorException(3);
        }
        return idx;
    }

    // -------------------------------------------------------------------------
    // Formatting & Status Annunciators
    // -------------------------------------------------------------------------

    public String getStatusIndicators() {
        boolean minus = false;
        if (errorCode < 0 && !prgmMode) {
            if (entry.isActive()) {
                minus = entry.isNegativeDisplay();
            } else if (x.isScalar()) {
                minus = x.bcd.isNegative();
            }
        }
        boolean fInd = (prefix == Prefix.F
                || prefix == Prefix.F_HYP
                || prefix == Prefix.F_LBL
                || prefix == Prefix.F_LBL_DOT
                || prefix == Prefix.F_MATRIX
                || prefix == Prefix.F_FIX
                || prefix == Prefix.F_SCI
                || prefix == Prefix.F_ENG
                || prefix == Prefix.F_SOLVE
                || prefix == Prefix.F_SOLVE_DOT
                || prefix == Prefix.F_INTG
                || prefix == Prefix.F_INTG_DOT
                || prefix == Prefix.F_DIM
                || prefix == Prefix.F_RESULT
                || prefix == Prefix.F_XEXCH
                || prefix == Prefix.F_XEXCH_DOT
                || prefix == Prefix.F_DSE
                || prefix == Prefix.F_DSE_DOT
                || prefix == Prefix.F_ISG
                || prefix == Prefix.F_ISG_DOT);
        boolean gInd = (prefix == Prefix.G
                || prefix == Prefix.G_HYP_INV
                || prefix == Prefix.G_SF
                || prefix == Prefix.G_CF
                || prefix == Prefix.G_F_QUERY
                || prefix == Prefix.G_TEST
                || prefix == Prefix.STO_G
                || prefix == Prefix.RCL_G);
        return VoyagerDisplay.buildIndicators(
                minus,
                userMode,
                fInd,
                gInd,
                false,
                angleMode == VoyagerBcd.AngleMode.GRD,
                angleMode == VoyagerBcd.AngleMode.RAD,
                false,
                flags[8],
                prgmMode);
    }

    public String formatLcd() {
        String digits;
        if (errorCode >= 0) {
            digits = VoyagerDisplay.formatError15C(errorCode);
        } else if (prgmMode) {
            Program15C.Instruction inst = (pc > 0 && pc <= program.size()) ? program.get(pc - 1) : null;
            digits = Program15C.formatPrgmStep(pc, inst);
        } else if (entry.isActive()) {
            digits = entry.formatDisplay(commaDecimal);
        } else if (x.isMatrix()) {
            MatrixObj m = matrices[x.matrixIdx];
            digits = VoyagerDisplay.formatMatrixDescriptor15C(x.matrixIdx, m.rows, m.cols, m.isLu);
        } else {
            digits = VoyagerDisplay.formatNumber15C(x.bcd, notation, displayDigits, commaDecimal);
        }
        return digits + getStatusIndicators();
    }

    // -------------------------------------------------------------------------
    // Versioned Pure-Java Binary State ("VYGR") + Legacy calc15 RAM Importer
    // -------------------------------------------------------------------------

    private static void writeValue(ByteBuffer bb, Value15C v) {
        if (v.isMatrix()) {
            bb.put((byte) 1);
            bb.put((byte) v.matrixIdx);
        } else {
            bb.put((byte) 0);
            VoyagerStateCodec.writeBcd(bb, v.bcd);
        }
    }

    private static Value15C readValue(ByteBuffer bb) {
        int kind = bb.get() & 0xff;
        if (kind == 1) {
            int idx = bb.get() & 0xff;
            return (idx >= 0 && idx < 5) ? Value15C.matrix(idx) : Value15C.ZERO;
        }
        return Value15C.scalar(VoyagerStateCodec.readBcd(bb));
    }

    public byte[] exportBytes() {
        ByteBuffer payload = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN);
        writeValue(payload, x);
        writeValue(payload, y);
        writeValue(payload, z);
        writeValue(payload, t);
        writeValue(payload, lstX);
        VoyagerStateCodec.writeBcd(payload, imX);
        VoyagerStateCodec.writeBcd(payload, imY);
        VoyagerStateCodec.writeBcd(payload, imZ);
        VoyagerStateCodec.writeBcd(payload, imT);
        VoyagerStateCodec.writeBcd(payload, imLstX);

        writeValue(payload, r0);
        writeValue(payload, r1);
        writeValue(payload, regI);
        payload.putInt(maxDataReg);
        for (int i = 2; i <= maxDataReg; i++) {
            writeValue(payload, poolRegs[i]);
        }

        for (int mIdx = 0; mIdx < 5; mIdx++) {
            MatrixObj m = matrices[mIdx];
            payload.putInt(m.rows);
            payload.putInt(m.cols);
            payload.put((byte) (m.isLu ? 1 : 0));
            for (VoyagerBcd v : m.data) {
                VoyagerStateCodec.writeBcd(payload, v);
            }
            if (m.isLu) {
                payload.putInt(m.luParity);
                payload.putInt(m.luRowPerm.length);
                for (int permIdx : m.luRowPerm) {
                    payload.putInt(permIdx);
                }
            }
        }

        payload.putInt(totalProgramBytes);
        payload.putInt(pc);
        payload.putInt(program.size());
        for (Program15C.Instruction inst : program) {
            payload.put((byte) inst.kind.ordinal());
            payload.putInt(inst.arg);
            payload.putInt(inst.subOp);
            payload.putInt(inst.byteCost);
            payload.putInt(inst.t1);
            payload.putInt(inst.t2);
            payload.putInt(inst.t3);
        }
        payload.putInt(returnDepth);
        for (int r : returnStack) {
            payload.putInt(r);
        }

        payload.put((byte) notation.ordinal());
        payload.put((byte) displayDigits);
        payload.put((byte) angleMode.ordinal());
        int flagMask = 0;
        for (int i = 0; i < 10; i++) {
            if (flags[i]) {
                flagMask |= (1 << i);
            }
        }
        payload.putInt(flagMask);
        int modeBits = 0;
        if (userMode) modeBits |= 1;
        if (commaDecimal) modeBits |= 2;
        if (prgmMode) modeBits |= 4;
        if (stackLiftEnabled) modeBits |= 8;
        payload.putInt(modeBits);
        payload.put((byte) resultMatrix);
        payload.putLong(ranSeed10);

        byte[] payloadBytes = Arrays.copyOf(payload.array(), payload.position());
        return VoyagerStateCodec.encode(MODEL_15C, FORMAT_VERSION, payloadBytes);
    }

    public boolean importBytes(byte[] data) {
        if (data == null) {
            return false;
        }
        if (VoyagerStateCodec.isVygrState(data)) {
            return importVygrBytes(data);
        }
        if (VoyagerBcd56Codec.isLegacyState2048(data)) {
            return importLegacy2048Bytes(data);
        }
        return false;
    }

    private boolean importVygrBytes(byte[] data) {
        byte[] payloadBytes = VoyagerStateCodec.decodePayload(data, MODEL_15C, FORMAT_VERSION);
        if (payloadBytes == null) {
            return false;
        }
        try {
            reset();
            ByteBuffer p = ByteBuffer.wrap(payloadBytes).order(ByteOrder.LITTLE_ENDIAN);
            x = readValue(p);
            y = readValue(p);
            z = readValue(p);
            t = readValue(p);
            lstX = readValue(p);
            imX = VoyagerStateCodec.readBcd(p);
            imY = VoyagerStateCodec.readBcd(p);
            imZ = VoyagerStateCodec.readBcd(p);
            imT = VoyagerStateCodec.readBcd(p);
            imLstX = VoyagerStateCodec.readBcd(p);

            r0 = readValue(p);
            r1 = readValue(p);
            regI = readValue(p);
            maxDataReg = Math.max(1, Math.min(65, p.getInt()));
            for (int i = 2; i <= maxDataReg; i++) {
                poolRegs[i] = readValue(p);
            }

            Program15C.Kind[] allKinds = Program15C.Kind.values();
            for (int mIdx = 0; mIdx < 5; mIdx++) {
                int rows = p.getInt();
                int cols = p.getInt();
                boolean isLu = p.get() != 0;
                if (rows < 0 || cols < 0 || rows * cols > MAX_POOL_REGS) {
                    return false;
                }
                matrices[mIdx].alloc(rows, cols);
                matrices[mIdx].isLu = isLu;
                for (int i = 0; i < rows * cols; i++) {
                    matrices[mIdx].data[i] = VoyagerStateCodec.readBcd(p);
                }
                if (isLu) {
                    matrices[mIdx].luParity = p.getInt();
                    int permLen = p.getInt();
                    matrices[mIdx].luRowPerm = new int[permLen];
                    for (int k = 0; k < permLen; k++) {
                        matrices[mIdx].luRowPerm[k] = p.getInt();
                    }
                }
            }

            totalProgramBytes = Math.max(0, Math.min(Program15C.MAX_POOL_BYTES, p.getInt()));
            int loadedPc = p.getInt();
            int progSize = p.getInt();
            if (progSize < 0 || progSize > Program15C.MAX_POOL_BYTES) {
                return false;
            }
            for (int i = 0; i < progSize; i++) {
                int kindOrd = p.get() & 0xff;
                if (kindOrd >= allKinds.length) {
                    return false;
                }
                int arg = p.getInt();
                int subOp = p.getInt();
                int cost = p.getInt();
                int t1 = p.getInt();
                int t2 = p.getInt();
                int t3 = p.getInt();
                program.add(new Program15C.Instruction(
                        allKinds[kindOrd], arg, subOp, cost, t1, t2, t3));
            }
            pc = Math.max(0, Math.min(program.size(), loadedPc));

            returnDepth = Math.max(0, Math.min(RETURN_STACK_DEPTH, p.getInt()));
            for (int i = 0; i < RETURN_STACK_DEPTH; i++) {
                returnStack[i] = p.getInt();
            }

            int notOrd = p.get() & 0xff;
            notation = (notOrd < VoyagerDisplay.Notation.values().length)
                    ? VoyagerDisplay.Notation.values()[notOrd] : VoyagerDisplay.Notation.FIX;
            displayDigits = Math.max(0, Math.min(9, p.get() & 0xff));
            int angOrd = p.get() & 0xff;
            angleMode = (angOrd < VoyagerBcd.AngleMode.values().length)
                    ? VoyagerBcd.AngleMode.values()[angOrd] : VoyagerBcd.AngleMode.DEG;
            int flagMask = p.getInt();
            for (int i = 0; i < 10; i++) {
                flags[i] = (flagMask & (1 << i)) != 0;
            }
            int modeBits = p.getInt();
            userMode = (modeBits & 1) != 0;
            commaDecimal = (modeBits & 2) != 0;
            prgmMode = (modeBits & 4) != 0;
            stackLiftEnabled = (modeBits & 8) != 0;
            resultMatrix = Math.max(0, Math.min(4, p.get() & 0xff));
            ranSeed10 = Math.max(0L, Math.min(9_999_999_999L, p.getLong()));
            updateBlinkFlag();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static Value15C decodeLegacyValue(long word) {
        int signNib = (int) ((word >>> 52) & 0xfL);
        int topMantNib = (int) ((word >>> 48) & 0xfL);
        if (signNib == 1 && topMantNib >= 0xa && topMantNib <= 0xe) {
            return Value15C.matrix(topMantNib - 0xa);
        }
        return Value15C.scalar(VoyagerBcd56Codec.decodeBcd56(word));
    }

    /** Losslessly imports legacy 2,048-byte {@code calc15} continuous-memory snapshots. */
    private boolean importLegacy2048Bytes(byte[] data) {
        reset();
        ByteBuffer bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);

        // Flags, display notation, trig mode, result matrix
        int fmtByte = data[0x038] & 0xff;
        int notNib = (fmtByte >>> 4) & 0xf;
        notation = (notNib == 1)
                ? VoyagerDisplay.Notation.SCI
                : ((notNib == 2) ? VoyagerDisplay.Notation.ENG : VoyagerDisplay.Notation.FIX);
        displayDigits = Math.min(9, fmtByte & 0xf);

        int modeByte = data[0x0a6] & 0xff;
        commaDecimal = (modeByte & 0x80) != 0;
        userMode = (modeByte & 0x0f) != 0;
        int angBits = modeByte & 0x70;
        angleMode = (angBits == 0x40)
                ? VoyagerBcd.AngleMode.RAD
                : ((angBits == 0x50) ? VoyagerBcd.AngleMode.GRD : VoyagerBcd.AngleMode.DEG);

        int s0 = data[0x064] & 0xff;
        int s1 = data[0x065] & 0xff;
        prgmMode = (s0 & 0x01) != 0;
        flags[8] = (s0 & 0x08) != 0;
        stackLiftEnabled = (s1 & 0x02) == 0;

        int fByte0 = data[0x139] & 0xff;
        for (int i = 0; i < 8; i++) {
            flags[i] = (fByte0 & (1 << i)) != 0;
        }
        int fByte1 = data[0x13a] & 0xff;
        flags[9] = (fByte1 & 0x02) != 0;
        int resNib = (fByte1 >>> 4) & 0xf;
        resultMatrix = (resNib >= 0xa && resNib <= 0xe) ? (resNib - 0xa) : 0;

        // Real stack & permanent registers
        x = decodeLegacyValue(bb.getLong(0x018));
        y = decodeLegacyValue(bb.getLong(0x068));
        z = decodeLegacyValue(bb.getLong(0x070));
        t = decodeLegacyValue(bb.getLong(0x078));
        lstX = decodeLegacyValue(bb.getLong(0x100));

        r0 = decodeLegacyValue(bb.getLong(0x0e8));
        r1 = decodeLegacyValue(bb.getLong(0x0f0));
        regI = decodeLegacyValue(bb.getLong(0x0f8));

        // RAN# seed (upper 10 BCD nibbles of 0x108)
        long word108 = bb.getLong(0x108);
        long seed = 0L;
        for (int nib = 12; nib >= 3; nib--) {
            int d = (int) ((word108 >>> (nib * 4)) & 0xfL);
            seed = seed * 10L + (d <= 9 ? d : 0);
        }
        ranSeed10 = seed;

        // Pool layout pointers in 0x110..0x116 (b6 = start slot 0xc0 or 0xc5; b5 = end R2..Rn; b4..b0 = A..E ends)
        int imEndSlot = data[0x116] & 0xff;
        if (flags[8] && imEndSlot >= 0xc5) {
            imLstX = VoyagerBcd56Codec.decodeBcd56(bb.getLong(0x5e8));
            imT = VoyagerBcd56Codec.decodeBcd56(bb.getLong(0x5f0));
            imZ = VoyagerBcd56Codec.decodeBcd56(bb.getLong(0x5f8));
            imY = VoyagerBcd56Codec.decodeBcd56(bb.getLong(0x600));
            imX = VoyagerBcd56Codec.decodeBcd56(bb.getLong(0x608));
        }

        int regBaseSlot = Math.max(0xc0, imEndSlot);
        int regEndSlot = Math.max(regBaseSlot, data[0x115] & 0xff);
        maxDataReg = Math.max(1, Math.min(65, 1 + (regEndSlot - regBaseSlot)));
        for (int slot = regBaseSlot, rIdx = 2; slot < regEndSlot && rIdx <= maxDataReg; slot++, rIdx++) {
            int off = 0x5e8 + (slot - 0xc0) * 8;
            poolRegs[rIdx] = decodeLegacyValue(bb.getLong(off));
        }

        // Matrix dimensions in 0x136..0x131 (A,B,C) & 0x13e..0x13b (D,E) and pool slices in 0x114..0x110
        int[] rowDimOff = {0x136, 0x134, 0x132, 0x13e, 0x13c};
        int[] colDimOff = {0x135, 0x133, 0x131, 0x13d, 0x13b};
        int curMatSlot = regEndSlot;
        for (int mIdx = 0; mIdx < 5; mIdx++) {
            int endSlot = Math.max(curMatSlot, data[0x114 - mIdx] & 0xff);
            int rows = data[rowDimOff[mIdx]] & 0xff;
            int cols = data[colDimOff[mIdx]] & 0xff;
            int count = endSlot - curMatSlot;
            MatrixObj mat = matrices[mIdx];
            if (rows > 0 && cols > 0 && rows * cols == count) {
                mat.alloc(rows, cols);
                boolean detectedLu = false;
                int[] diagTags = (rows == cols) ? new int[rows] : null;
                for (int i = 0; i < count; i++) {
                    int off = 0x5e8 + (curMatSlot + i - 0xc0) * 8;
                    long word = bb.getLong(off);
                    int e2 = (int) ((word >>> 8) & 0xfL);
                    if (e2 != 0 && e2 != 9) {
                        detectedLu = true;
                        int tag = (e2 >= 5) ? (9 - e2) : e2;
                        if (diagTags != null && (i % (cols + 1)) == 0) {
                            diagTags[i / (cols + 1)] = tag;
                        }
                        int restoredE2 = (e2 >= 5) ? 9 : 0;
                        word = (word & ~0xf00L) | (((long) restoredE2) << 8);
                    }
                    mat.data[i] = VoyagerBcd56Codec.decodeBcd56(word);
                }
                if (detectedLu) {
                    mat.isLu = true;
                    if (diagTags != null && rows > 0) {
                        mat.luRowPerm = new int[rows];
                        for (int k = 0; k < rows; k++) {
                            mat.luRowPerm[k] = k;
                        }
                        int swaps = 0;
                        for (int k = 0; k < rows - 1; k++) {
                            int target = diagTags[k];
                            if (target > k && target < rows) {
                                int tmp = mat.luRowPerm[k];
                                mat.luRowPerm[k] = mat.luRowPerm[target];
                                mat.luRowPerm[target] = tmp;
                                swaps++;
                            }
                        }
                        mat.luParity = (swaps % 2 == 0) ? 1 : -1;
                    }
                }
            }
            curMatSlot = endSlot;
        }

        // Program bytes from 0x7e0 downward
        int endPtr = bb.getShort(0x118) & 0xffff;
        if (endPtr != 0) {
            int low = endPtr & 0xff;
            int high = (endPtr >>> 8) & 0xff;
            totalProgramBytes = Math.max(0, Math.min(Program15C.MAX_POOL_BYTES, (0xff - low) * 7 + high));
            if (totalProgramBytes > 0) {
                byte[] progBytes = new byte[totalProgramBytes];
                for (int i = 0; i < totalProgramBytes; i++) {
                    int regIdx = i / 7;
                    int byteInReg = i % 7;
                    int off = 0x7e0 - regIdx * 8 + byteInReg;
                    progBytes[i] = data[off];
                }
                int pcPtr = bb.getShort(0x120) & 0xffff;
                int pcBytes = 0;
                if (pcPtr != 0) {
                    int pLow = pcPtr & 0xff;
                    int pHigh = (pcPtr >>> 8) & 0xff;
                    pcBytes = Math.max(0, (0xff - pLow) * 7 + pHigh);
                }
                pc = Program15C.decodeLegacyProgram(progBytes, totalProgramBytes, pcBytes, program);
            }
        }
        updateBlinkFlag();
        return true;
    }
}
