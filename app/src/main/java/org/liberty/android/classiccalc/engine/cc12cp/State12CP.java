package org.liberty.android.classiccalc.engine.cc12cp;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.liberty.android.classiccalc.engine.cc12c.FinancialState12C;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd;
import org.liberty.android.classiccalc.engine.voyager.VoyagerDisplay;
import org.liberty.android.classiccalc.engine.voyager.VoyagerNumberEntry;
import org.liberty.android.classiccalc.engine.voyager.VoyagerStack;
import org.liberty.android.classiccalc.engine.voyager.VoyagerStateCodec;

/**
 * Complete persistent and transient state of the pure-Java CC 12C Platinum engine, including
 * the 20 general storage registers ({@code cfRegs[0..19]}), up to 81 dynamic cash flows,
 * 399-step program memory, algebraic expression state, deferred-commit undo history, and
 * lossless importer for legacy 5,556-byte ({@code 0x31324350}) {@code p} state files.
 */
public final class State12CP implements FinancialState12C {

    public static final int FORMAT_VERSION = 1;
    public static final int MAX_REGS = 20;
    public static final int MAX_CFLOS = 81; // CF0..CF79 in cfRegs + CF80/max in tvmFv
    public static final int BASELINE_STEPS = 8;
    public static final int CFLO_SHARE_THRESHOLD = 239;
    public static final int MAX_STEPS = 399;

    public static final int LEGACY_MAGIC = 0x31324350; // "PC21" LE
    public static final int LEGACY_RWDATA_LEN = 0x15b0;
    public static final int LEGACY_FILE_LEN = 4 + LEGACY_RWDATA_LEN;

    public enum Prefix {
        NONE,
        F,
        G,
        GTO,
        STO,
        STO_DOT,
        STO_OP,
        RCL,
        RCL_DOT,
        RCL_G
    }

    public enum PendingUndoAction {
        NONE,
        CLEAR_REG,
        CLEAR_FIN,
        CLEAR_SIGMA,
        RESET_ALG_OP
    }

    /** Captures one reversible edit/clear operation for {@code g UNDO}. */
    public static final class UndoRecord {
        public final boolean restoreEntry;
        public final VoyagerNumberEntry.Snapshot entrySnap;
        public final VoyagerBcd savedX;
        public final boolean savedStackLiftEnabled;
        public final PendingUndoAction pendingAction;
        public final Algebraic12CP.Snapshot algSnap;

        public UndoRecord(
                boolean restoreEntry,
                VoyagerNumberEntry.Snapshot entrySnap,
                VoyagerBcd savedX,
                boolean savedStackLiftEnabled,
                PendingUndoAction pendingAction,
                Algebraic12CP.Snapshot algSnap) {
            this.restoreEntry = restoreEntry;
            this.entrySnap = entrySnap;
            this.savedX = savedX;
            this.savedStackLiftEnabled = savedStackLiftEnabled;
            this.pendingAction = pendingAction;
            this.algSnap = algSnap;
        }
    }

    public final VoyagerStack stack = new VoyagerStack();
    public final VoyagerNumberEntry entry = new VoyagerNumberEntry();
    public final Algebraic12CP alg = new Algebraic12CP();
    public final List<UndoRecord> undoStack = new ArrayList<>();

    // cfRegs[0..19] hold R0..R9 and R.0..R.9 (and sigma stats in 1..6); cfRegs[20..79] hold CF20..CF79.
    public final VoyagerBcd[] cfRegs = new VoyagerBcd[MAX_CFLOS - 1];
    public final int[] nj = new int[MAX_CFLOS];
    public final int[] program = new int[MAX_STEPS + 1]; // 1..399

    public VoyagerBcd tvmN = VoyagerBcd.ZERO;
    public VoyagerBcd tvmI = VoyagerBcd.ZERO;
    public VoyagerBcd tvmPv = VoyagerBcd.ZERO;
    public VoyagerBcd tvmPmt = VoyagerBcd.ZERO;
    public VoyagerBcd tvmFv = VoyagerBcd.ZERO;

    public int totalSteps = BASELINE_STEPS; // 8..399
    public int pc = 0; // 0..399

    public int fixDigits = 2;
    public boolean sciMode = false;
    public boolean beginMode = false;
    public boolean dmyMode = false;
    public boolean compoundOddPeriodC = false;
    public boolean commaDecimal = false;
    public boolean prgmMode = false;
    public boolean tvmSolveReady = false;
    public boolean rpnMode = true;

    // Transient UI/prefix/undo state
    public Prefix prefix = Prefix.NONE;
    public int stoArithOp = 0; // 0:+, 1:-, 2:*, 3:/
    public int gtoDigitsEntered = 0;
    public int gtoAccum = 0;
    public boolean gtoDotPending = false;
    public int errorCode = -1; // -1 = none, 0..9, 10 = Pr Error
    public String dateDisplayOverride = null;
    public boolean undoIndicator = false;
    public PendingUndoAction pendingUndo = PendingUndoAction.NONE;
    public int prevVoyagerKeyCode = -1;

    public State12CP() {
        reset();
    }

    public void reset() {
        stack.reset();
        stack.stackLiftEnabled = false;
        entry.cancel();
        alg.reset();
        undoStack.clear();

        Arrays.fill(cfRegs, VoyagerBcd.ZERO);
        Arrays.fill(nj, 1);
        Arrays.fill(program, Program12CP.OPCODE_GTO_000);

        tvmN = VoyagerBcd.ZERO;
        tvmI = VoyagerBcd.ZERO;
        tvmPv = VoyagerBcd.ZERO;
        tvmPmt = VoyagerBcd.ZERO;
        tvmFv = VoyagerBcd.ZERO;

        totalSteps = BASELINE_STEPS;
        pc = 0;
        fixDigits = 2;
        sciMode = false;
        beginMode = false;
        dmyMode = false;
        compoundOddPeriodC = false;
        commaDecimal = false;
        prgmMode = false;
        tvmSolveReady = false;
        rpnMode = true;

        clearTransientState();
    }

    public void clearTransientState() {
        prefix = Prefix.NONE;
        stoArithOp = 0;
        gtoDigitsEntered = 0;
        gtoAccum = 0;
        gtoDotPending = false;
        errorCode = -1;
        dateDisplayOverride = null;
        undoIndicator = false;
        pendingUndo = PendingUndoAction.NONE;
        undoStack.clear();
        prevVoyagerKeyCode = -1;
    }

    public void clearUndo() {
        undoStack.clear();
        undoIndicator = false;
        pendingUndo = PendingUndoAction.NONE;
    }

    public void clearProgramMemory() {
        Arrays.fill(program, Program12CP.OPCODE_GTO_000);
        totalSteps = BASELINE_STEPS;
        pc = 0;
    }

    public void ensureProgramStepAllocated(int step1Based) {
        if (step1Based <= totalSteps || step1Based > MAX_STEPS) {
            return;
        }
        int newTotal = totalSteps;
        while (newTotal < step1Based && newTotal < MAX_STEPS) {
            int start = newTotal + 1;
            newTotal = Math.min(MAX_STEPS, newTotal + 7);
            for (int i = start; i <= newTotal; i++) {
                program[i] = Program12CP.OPCODE_GTO_000;
            }
        }
        totalSteps = newTotal;
    }

    /** Returns how many cash flows are currently addressable (81 down to 58 as steps exceed 239). */
    public int getAvailableCashFlowCount() {
        if (totalSteps <= CFLO_SHARE_THRESHOLD) {
            return MAX_CFLOS;
        }
        int excessGroups = (totalSteps - CFLO_SHARE_THRESHOLD + 6) / 7;
        return Math.max(0, MAX_CFLOS - excessGroups);
    }

    // -------------------------------------------------------------------------
    // FinancialState12C implementation
    // -------------------------------------------------------------------------

    @Override
    public VoyagerStack getStack() {
        return stack;
    }

    @Override
    public VoyagerBcd getTvmN() {
        return tvmN;
    }

    @Override
    public void setTvmN(VoyagerBcd val) {
        tvmN = val;
    }

    @Override
    public VoyagerBcd getTvmI() {
        return tvmI;
    }

    @Override
    public void setTvmI(VoyagerBcd val) {
        tvmI = val;
    }

    @Override
    public VoyagerBcd getTvmPv() {
        return tvmPv;
    }

    @Override
    public void setTvmPv(VoyagerBcd val) {
        tvmPv = val;
    }

    @Override
    public VoyagerBcd getTvmPmt() {
        return tvmPmt;
    }

    @Override
    public void setTvmPmt(VoyagerBcd val) {
        tvmPmt = val;
    }

    @Override
    public VoyagerBcd getTvmFv() {
        return tvmFv;
    }

    @Override
    public void setTvmFv(VoyagerBcd val) {
        tvmFv = val;
    }

    @Override
    public boolean isBeginMode() {
        return beginMode;
    }

    @Override
    public boolean isDmyMode() {
        return dmyMode;
    }

    @Override
    public boolean isCompoundOddPeriodC() {
        return compoundOddPeriodC;
    }

    @Override
    public boolean isCommaDecimal() {
        return commaDecimal;
    }

    @Override
    public boolean isSciMode() {
        return sciMode;
    }

    @Override
    public int getFixDigits() {
        return fixDigits;
    }

    @Override
    public void setTvmSolveReady(boolean ready) {
        tvmSolveReady = ready;
    }

    @Override
    public void setDateDisplayOverride(String displayOverride) {
        dateDisplayOverride = displayOverride;
    }

    @Override
    public int getAvailableRegisters() {
        return MAX_REGS;
    }

    @Override
    public int getMaxCashFlowIndex() {
        return getAvailableCashFlowCount() - 1;
    }

    @Override
    public boolean canStoreCashFlow(int j) {
        return j >= 0 && j <= getMaxCashFlowIndex();
    }

    @Override
    public boolean canSolveCashFlows(int n) {
        return n >= 0 && n <= getMaxCashFlowIndex();
    }

    @Override
    public VoyagerBcd getCashFlow(int j) {
        if (j == getMaxCashFlowIndex()) {
            return tvmFv;
        }
        return cfRegs[j];
    }

    @Override
    public void setCashFlow(int j, VoyagerBcd val) {
        if (j == getMaxCashFlowIndex()) {
            tvmFv = val;
        } else {
            cfRegs[j] = val;
        }
    }

    @Override
    public int getNj(int j) {
        return nj[j];
    }

    @Override
    public void setNj(int j, int count) {
        nj[j] = count;
    }

    // -------------------------------------------------------------------------
    // LCD formatting
    // -------------------------------------------------------------------------

    public String getStatusIndicators() {
        boolean minus = false;
        if (errorCode < 0 && dateDisplayOverride == null && !prgmMode) {
            if (entry.isActive()) {
                minus = entry.isNegativeDisplay();
            } else {
                minus = stack.x.isNegative();
            }
        }
        boolean fInd = (prefix == Prefix.F);
        boolean gInd = (prefix == Prefix.G || prefix == Prefix.RCL_G);
        boolean parenInd = !rpnMode && alg.hasOpenParens();
        return VoyagerDisplay.buildIndicators12CP(
                minus,
                undoIndicator,
                rpnMode,
                !rpnMode,
                parenInd,
                fInd,
                gInd,
                beginMode,
                dmyMode,
                compoundOddPeriodC,
                prgmMode);
    }

    public String formatLcd() {
        String digits;
        if (errorCode >= 0) {
            digits = VoyagerDisplay.formatError(errorCode);
        } else if (prgmMode) {
            int opcode = pc > 0 ? program[pc] : Program12CP.OPCODE_GTO_000;
            digits = Program12CP.formatPrgmStep(pc, opcode, commaDecimal);
        } else if (dateDisplayOverride != null) {
            digits = dateDisplayOverride;
        } else if (entry.isActive()) {
            digits = entry.formatDisplay(commaDecimal);
        } else {
            digits = VoyagerDisplay.formatNumber(stack.x, sciMode, fixDigits, commaDecimal, true);
        }
        return digits + getStatusIndicators();
    }

    // -------------------------------------------------------------------------
    // Versioned "VYGR" serialization + Legacy 12CP ("PC21") Importer
    // -------------------------------------------------------------------------

    public byte[] exportBytes() {
        ByteBuffer payload = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);
        VoyagerStateCodec.writeBcd(payload, stack.x);
        VoyagerStateCodec.writeBcd(payload, stack.y);
        VoyagerStateCodec.writeBcd(payload, stack.z);
        VoyagerStateCodec.writeBcd(payload, stack.t);
        VoyagerStateCodec.writeBcd(payload, stack.lstX);

        VoyagerStateCodec.writeBcd(payload, tvmN);
        VoyagerStateCodec.writeBcd(payload, tvmI);
        VoyagerStateCodec.writeBcd(payload, tvmPv);
        VoyagerStateCodec.writeBcd(payload, tvmPmt);
        VoyagerStateCodec.writeBcd(payload, tvmFv);

        for (int i = 0; i < cfRegs.length; i++) {
            VoyagerStateCodec.writeBcd(payload, cfRegs[i]);
        }
        for (int i = 0; i < nj.length; i++) {
            payload.put((byte) nj[i]);
        }
        payload.putShort((short) totalSteps);
        payload.putShort((short) pc);
        for (int s = 1; s <= MAX_STEPS; s++) {
            payload.putShort((short) program[s]);
        }

        int flags = 0;
        if (sciMode) flags |= 1;
        if (beginMode) flags |= 2;
        if (dmyMode) flags |= 4;
        if (compoundOddPeriodC) flags |= 8;
        if (commaDecimal) flags |= 16;
        if (prgmMode) flags |= 32;
        if (stack.stackLiftEnabled) flags |= 64;
        if (tvmSolveReady) flags |= 128;
        if (rpnMode) flags |= 256;

        payload.put((byte) fixDigits);
        payload.putInt(flags);

        byte[] payloadBytes = Arrays.copyOf(payload.array(), payload.position());
        return VoyagerStateCodec.encode(VoyagerStateCodec.MODEL_12CP, FORMAT_VERSION, payloadBytes);
    }

    public boolean importBytes(byte[] data) {
        if (data == null) {
            return false;
        }
        if (VoyagerStateCodec.isVygrState(data)) {
            return importVygrBytes(data);
        }
        if (isLegacy12CPState(data)) {
            return importLegacy12CPBytes(data);
        }
        return false;
    }

    public static boolean isLegacy12CPState(byte[] data) {
        if (data == null) {
            return false;
        }
        if (data.length == LEGACY_RWDATA_LEN) {
            return true;
        }
        if (data.length == LEGACY_FILE_LEN) {
            int magic = ByteBuffer.wrap(data, 0, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
            return magic == LEGACY_MAGIC;
        }
        return false;
    }

    private boolean importVygrBytes(byte[] data) {
        byte[] payloadBytes = VoyagerStateCodec.decodePayload(
                data, VoyagerStateCodec.MODEL_12CP, FORMAT_VERSION);
        if (payloadBytes == null) {
            return false;
        }

        reset();
        ByteBuffer p = ByteBuffer.wrap(payloadBytes).order(ByteOrder.LITTLE_ENDIAN);
        stack.x = VoyagerStateCodec.readBcd(p);
        stack.y = VoyagerStateCodec.readBcd(p);
        stack.z = VoyagerStateCodec.readBcd(p);
        stack.t = VoyagerStateCodec.readBcd(p);
        stack.lstX = VoyagerStateCodec.readBcd(p);

        tvmN = VoyagerStateCodec.readBcd(p);
        tvmI = VoyagerStateCodec.readBcd(p);
        tvmPv = VoyagerStateCodec.readBcd(p);
        tvmPmt = VoyagerStateCodec.readBcd(p);
        tvmFv = VoyagerStateCodec.readBcd(p);

        for (int i = 0; i < cfRegs.length; i++) {
            cfRegs[i] = VoyagerStateCodec.readBcd(p);
        }
        for (int i = 0; i < nj.length; i++) {
            nj[i] = p.get() & 0xff;
        }
        totalSteps = Math.max(BASELINE_STEPS, Math.min(MAX_STEPS, p.getShort() & 0xffff));
        pc = Math.max(0, Math.min(totalSteps, p.getShort() & 0xffff));
        for (int s = 1; s <= MAX_STEPS; s++) {
            program[s] = p.getShort() & 0xffff;
        }
        fixDigits = Math.max(0, Math.min(9, p.get() & 0xff));
        int flags = p.getInt();
        sciMode = (flags & 1) != 0;
        beginMode = (flags & 2) != 0;
        dmyMode = (flags & 4) != 0;
        compoundOddPeriodC = (flags & 8) != 0;
        commaDecimal = (flags & 16) != 0;
        prgmMode = (flags & 32) != 0;
        stack.stackLiftEnabled = (flags & 64) != 0;
        tvmSolveReady = (flags & 128) != 0;
        rpnMode = (flags & 256) != 0;
        return true;
    }

    /**
     * Imports stack, TVM, storage/CF registers, {@code Nj}, flags, mode, PC, and 399-step program
     * from legacy 5,556-byte ({@code 0x31324350} + {@code 0x15b0}) or raw 5,552-byte {@code p}
     * state dumps.
     */
    private boolean importLegacy12CPBytes(byte[] data) {
        int base = (data.length == LEGACY_FILE_LEN) ? 4 : 0;
        if (data.length - base < LEGACY_RWDATA_LEN) {
            return false;
        }
        ByteBuffer bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        reset();

        // Mode & formatting flags
        prgmMode = bb.getInt(base + 0x08c) != 0;
        rpnMode = bb.getInt(base + 0x094) != 0;
        dmyMode = bb.getInt(base + 0x098) == 1;

        fixDigits = bb.get(base + 0x0a1) & 0xff;
        sciMode = bb.get(base + 0x0a2) != 0;
        if (sciMode || fixDigits > 9) {
            fixDigits = Math.min(9, fixDigits);
        }
        commaDecimal = bb.getInt(base + 0x0a4) != 0;

        // Stack X, Y, Z, T (4 x 16B at 0x0e8), LSTx (g_basic_lastx at 0x430)
        stack.x = decodeLegacyReal(bb, base + 0x0e8);
        stack.y = decodeLegacyReal(bb, base + 0x0f8);
        stack.z = decodeLegacyReal(bb, base + 0x108);
        stack.t = decodeLegacyReal(bb, base + 0x118);
        stack.lstX = decodeLegacyReal(bb, base + 0x430);
        stack.stackLiftEnabled = bb.getInt(base + 0x164) == 0;

        // TVM & flags
        tvmN = decodeLegacyReal(bb, base + 0x590);
        tvmI = decodeLegacyReal(bb, base + 0x5a0);
        tvmPv = decodeLegacyReal(bb, base + 0x5d0);
        tvmPmt = decodeLegacyReal(bb, base + 0x5e0);
        tvmFv = decodeLegacyReal(bb, base + 0x5f0);
        beginMode = bb.get(base + 0x610) != 0;
        compoundOddPeriodC = bb.get(base + 0x648) != 0;

        // Program memory & PC
        int shareGap = bb.get(base + 0x0c5) & 0xff;
        int maxStep = bb.getShort(base + 0x6a6) & 0xffff;
        if (maxStep == 0 || maxStep > 400) {
            maxStep = 400;
        }
        int rawTotalSteps = bb.getShort(base + 0x6b2) & 0xffff;
        totalSteps = Math.max(BASELINE_STEPS, Math.min(MAX_STEPS, rawTotalSteps));
        int rawPc = bb.getShort(base + 0x6a4) & 0xffff;
        pc = Math.max(0, Math.min(totalSteps, rawPc));

        for (int step = 1; step <= totalSteps; step++) {
            int slotIdx = maxStep - 1 - step + shareGap;
            int offset = base + 0x6b4 + slotIdx * 2;
            if (offset >= base && offset + 2 <= data.length) {
                program[step] = bb.getShort(offset) & 0xffff;
            }
        }

        // Storage registers & Cash flows (g_fin_cflodata: 80 x 24B at 0xc90)
        for (int j = 0; j < cfRegs.length; j++) {
            int entryOff = base + 0xc90 + j * 24;
            int count = bb.getShort(entryOff) & 0xffff;
            nj[j] = Math.max(0, Math.min(99, count));
            cfRegs[j] = decodeLegacyReal(bb, entryOff + 8);
        }
        int lastCfloIdx = getMaxCashFlowIndex();
        if (lastCfloIdx >= 0 && lastCfloIdx < nj.length) {
            int lastCount = bb.getShort(base + 0x0c6) & 0xffff;
            nj[lastCfloIdx] = Math.max(0, Math.min(99, lastCount));
        }
        return true;
    }

    /** Decodes a 16-byte LE {@code CC_Real} ({@code int32 s, int32 e, uint64 m}) into {@link VoyagerBcd}. */
    static VoyagerBcd decodeLegacyReal(ByteBuffer bb, int offset) {
        int s = bb.getInt(offset);
        int e = bb.getInt(offset + 4);
        long m = bb.getLong(offset + 8);
        if (m == 0L) {
            return VoyagerBcd.ZERO;
        }
        if (e < -120) {
            return VoyagerBcd.ZERO;
        }
        if (e > 120) {
            return s < 0 ? VoyagerBcd.MAX_POS.negate() : VoyagerBcd.MAX_POS;
        }

        long unscaled = 0L;
        for (int nibble = 15; nibble >= 0; nibble--) {
            int d = (int) ((m >>> (nibble * 4)) & 0xfL);
            if (d > 9) {
                return VoyagerBcd.ZERO;
            }
            unscaled = unscaled * 10L + d;
        }
        if (unscaled == 0L) {
            return VoyagerBcd.ZERO;
        }
        if (s < 0) {
            unscaled = -unscaled;
        }
        BigDecimal bd = BigDecimal.valueOf(unscaled, 14 - e);
        return VoyagerBcd.fromBigDecimal(bd);
    }
}
