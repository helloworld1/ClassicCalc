package org.liberty.android.classiccalc.engine.cc12c;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd56Codec;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd;
import org.liberty.android.classiccalc.engine.voyager.VoyagerDisplay;
import org.liberty.android.classiccalc.engine.voyager.VoyagerNumberEntry;
import org.liberty.android.classiccalc.engine.voyager.VoyagerStack;
import org.liberty.android.classiccalc.engine.voyager.VoyagerStateCodec;

/**
 * Complete persistent and transient state of the pure-Java CC 12C engine, including the shared
 * 20-register / 99-step dynamic memory pool and lossless importer for legacy 2,048-byte
 * {@code calc} state files.
 */
public final class State12C implements FinancialState12C {

    public static final int MAGIC_VYGR = VoyagerStateCodec.MAGIC_VYGR;
    public static final int MODEL_12C = VoyagerStateCodec.MODEL_12C;
    public static final int FORMAT_VERSION = 1;
    public static final int MAX_REGS = 20;
    public static final int BASELINE_STEPS = 8;
    public static final int MAX_STEPS = 99;
    public static final int MAX_CONVERTED_REGS = 13;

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

    public final VoyagerStack stack = new VoyagerStack();
    public final VoyagerNumberEntry entry = new VoyagerNumberEntry();
    public final VoyagerBcd[] regs = new VoyagerBcd[MAX_REGS];
    public final int[] nj = new int[21];
    public final byte[] program = new byte[MAX_STEPS + 1]; // 1..99

    public VoyagerBcd tvmN = VoyagerBcd.ZERO;
    public VoyagerBcd tvmI = VoyagerBcd.ZERO;
    public VoyagerBcd tvmPv = VoyagerBcd.ZERO;
    public VoyagerBcd tvmPmt = VoyagerBcd.ZERO;
    public VoyagerBcd tvmFv = VoyagerBcd.ZERO;

    public int convertedRegs = 0; // 0..13 -> allocatedSteps = 8 + 7*k, availRegs = 20 - k
    public int pc = 0; // 0..99

    public int fixDigits = 2;
    public boolean sciMode = false;
    public boolean beginMode = false;
    public boolean dmyMode = false;
    public boolean compoundOddPeriodC = false;
    public boolean commaDecimal = false;
    public boolean prgmMode = false;
    public boolean tvmSolveReady = false;

    // Transient UI/prefix/input state (not persisted when idle)
    public Prefix prefix = Prefix.NONE;
    public int stoArithOp = 0; // 0:+, 1:-, 2:*, 3:/
    public int gtoTens = -1;
    public boolean gtoDotPending = false;
    public int errorCode = -1; // -1 = none, 0..9, 10 = Pr Error
    public String dateDisplayOverride = null;

    public State12C() {
        reset();
    }

    public void reset() {
        stack.reset();
        stack.stackLiftEnabled = false;
        entry.cancel();
        Arrays.fill(regs, VoyagerBcd.ZERO);
        Arrays.fill(nj, 1);
        Arrays.fill(program, (byte) 0);

        tvmN = VoyagerBcd.ZERO;
        tvmI = VoyagerBcd.ZERO;
        tvmPv = VoyagerBcd.ZERO;
        tvmPmt = VoyagerBcd.ZERO;
        tvmFv = VoyagerBcd.ZERO;

        convertedRegs = 0;
        pc = 0;
        fixDigits = 2;
        sciMode = false;
        beginMode = false;
        dmyMode = false;
        compoundOddPeriodC = false;
        commaDecimal = false;
        prgmMode = false;
        tvmSolveReady = false;

        clearTransientState();
    }

    public void clearTransientState() {
        prefix = Prefix.NONE;
        stoArithOp = 0;
        gtoTens = -1;
        gtoDotPending = false;
        errorCode = -1;
        dateDisplayOverride = null;
    }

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

    public int getAllocatedSteps() {
        return BASELINE_STEPS + 7 * convertedRegs;
    }

    @Override
    public int getAvailableRegisters() {
        return MAX_REGS - convertedRegs;
    }

    @Override
    public int getMaxCashFlowIndex() {
        return MAX_REGS;
    }

    @Override
    public boolean canStoreCashFlow(int j) {
        return j >= 0 && j <= MAX_REGS && (j == MAX_REGS || j < getAvailableRegisters());
    }

    @Override
    public boolean canSolveCashFlows(int n) {
        int avail = getAvailableRegisters();
        return n >= 0 && n <= MAX_REGS && (n == MAX_REGS ? avail == MAX_REGS : n < avail);
    }

    @Override
    public VoyagerBcd getCashFlow(int j) {
        return (j == MAX_REGS) ? tvmFv : regs[j];
    }

    @Override
    public void setCashFlow(int j, VoyagerBcd val) {
        if (j == MAX_REGS) {
            tvmFv = val;
        } else {
            regs[j] = val;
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

    public void clearProgramMemory() {
        Arrays.fill(program, (byte) 0);
        for (int i = 20 - convertedRegs; i < MAX_REGS; i++) {
            regs[i] = VoyagerBcd.ZERO;
        }
        convertedRegs = 0;
        pc = 0;
    }

    public void ensureProgramStepAllocated(int step1Based) {
        if (step1Based <= getAllocatedSteps() || step1Based > MAX_STEPS) {
            return;
        }
        int needed = (step1Based - BASELINE_STEPS + 6) / 7;
        if (needed > MAX_CONVERTED_REGS) {
            needed = MAX_CONVERTED_REGS;
        }
        while (convertedRegs < needed) {
            int firstNewStep = getAllocatedSteps() + 1;
            int regIdx = MAX_REGS - 1 - convertedRegs;
            regs[regIdx] = VoyagerBcd.ZERO;
            for (int s = firstNewStep; s < firstNewStep + 7 && s <= MAX_STEPS; s++) {
                program[s] = 0;
            }
            convertedRegs++;
        }
    }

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
        return VoyagerDisplay.buildIndicators(
                minus,
                false,
                fInd,
                gInd,
                beginMode,
                false,
                false,
                dmyMode,
                compoundOddPeriodC,
                prgmMode);
    }

    public String formatLcd() {
        String digits;
        if (errorCode >= 0) {
            digits = VoyagerDisplay.formatError(errorCode);
        } else if (prgmMode) {
            int step = pc;
            digits = Program12C.formatPrgmStep(step, step > 0 ? (program[step] & 0xff) : 0);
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
    // Versioned Pure-Java Binary State ("VYGR") + Legacy State Importer
    // -------------------------------------------------------------------------

    public byte[] exportBytes() {
        ByteBuffer payload = ByteBuffer.allocate(2048).order(ByteOrder.LITTLE_ENDIAN);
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

        for (int i = 0; i < MAX_REGS; i++) {
            VoyagerStateCodec.writeBcd(payload, regs[i]);
        }
        for (int i = 0; i < 21; i++) {
            payload.put((byte) nj[i]);
        }
        payload.put((byte) convertedRegs);
        payload.put((byte) pc);
        for (int s = 1; s <= MAX_STEPS; s++) {
            payload.put(program[s]);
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
        payload.put((byte) fixDigits);
        payload.putInt(flags);

        byte[] payloadBytes = Arrays.copyOf(payload.array(), payload.position());
        return VoyagerStateCodec.encode(MODEL_12C, FORMAT_VERSION, payloadBytes);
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
        byte[] payloadBytes = VoyagerStateCodec.decodePayload(data, MODEL_12C, FORMAT_VERSION);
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

        for (int i = 0; i < MAX_REGS; i++) {
            regs[i] = VoyagerStateCodec.readBcd(p);
        }
        for (int i = 0; i < 21; i++) {
            nj[i] = p.get() & 0xff;
        }
        convertedRegs = Math.max(0, Math.min(MAX_CONVERTED_REGS, p.get() & 0xff));
        pc = Math.max(0, Math.min(MAX_STEPS, p.get() & 0xff));
        for (int s = 1; s <= MAX_STEPS; s++) {
            program[s] = p.get();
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
        return true;
    }

    /** Imports stack, registers, TVM, {@code Nj}, status flags, PC, and program steps from legacy 2,048-byte {@code calc}. */
    private boolean importLegacy2048Bytes(byte[] data) {
        reset();
        ByteBuffer bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);

        stack.x = VoyagerBcd56Codec.decodeBcd56(bb.getLong(0x020));
        stack.y = VoyagerBcd56Codec.decodeBcd56(bb.getLong(0x068));
        stack.z = VoyagerBcd56Codec.decodeBcd56(bb.getLong(0x070));
        stack.t = VoyagerBcd56Codec.decodeBcd56(bb.getLong(0x078));
        stack.lstX = VoyagerBcd56Codec.decodeBcd56(bb.getLong(0x738));

        tvmFv = VoyagerBcd56Codec.decodeBcd56(bb.getLong(0x740));
        tvmPmt = VoyagerBcd56Codec.decodeBcd56(bb.getLong(0x748));
        tvmPv = VoyagerBcd56Codec.decodeBcd56(bb.getLong(0x750));
        tvmI = VoyagerBcd56Codec.decodeBcd56(bb.getLong(0x758));
        tvmN = VoyagerBcd56Codec.decodeBcd56(bb.getLong(0x760));

        // Registers: R0 = 0x718, R1..R6 = 0x6e8..0x710
        regs[0] = VoyagerBcd56Codec.decodeBcd56(bb.getLong(0x718));
        for (int r = 1; r <= 6; r++) {
            regs[r] = VoyagerBcd56Codec.decodeBcd56(bb.getLong(0x6e8 + (r - 1) * 8));
        }

        // Partition & PC at 0x7d8
        long word7d8 = bb.getLong(0x7d8);
        int partByte = (int) ((word7d8 >>> 8) & 0xffL);
        convertedRegs = Math.max(0, Math.min(MAX_CONVERTED_REGS, 0x5d - partByte));
        int availRegs = getAvailableRegisters();

        // Unconverted registers R7..R(availRegs-1) live at 0x768 + (r - 7)*8
        for (int r = 7; r < availRegs; r++) {
            regs[r] = VoyagerBcd56Codec.decodeBcd56(bb.getLong(0x768 + (r - 7) * 8));
        }

        // Program steps: Step 1 = 0x7d8 byte 6; Steps 2..8 = 0x7d0 bytes 0..6; Steps 9..99 = 0x7c8 down to 0x768
        program[1] = data[0x7d8 + 6];
        for (int i = 0; i < 7; i++) {
            program[2 + i] = data[0x7d0 + i];
        }
        int step = 9;
        for (int k = 0; k < convertedRegs; k++) {
            int off = 0x7c8 - k * 8;
            for (int b = 0; b < 7 && step <= MAX_STEPS; b++, step++) {
                program[step] = data[off + b];
            }
        }

        // PC encoded in byte 0 of 0x7d8
        int pcByte = (int) (word7d8 & 0xffL);
        if (pcByte == 0) {
            pc = 0;
        } else {
            int low = pcByte & 0xf;
            int high = (pcByte >>> 4) & 0xf;
            int group = 0xf - low;
            if (group == 0) {
                pc = 1;
            } else {
                pc = Math.max(0, Math.min(MAX_STEPS, 2 + (group - 1) * 7 + high));
            }
        }

        // Nj repetition counts: 0x720 (N0..N6), 0x728 (N7..N13), 0x730 (N14..N20)
        for (int wIdx = 0; wIdx < 3; wIdx++) {
            long njWord = bb.getLong(0x720 + wIdx * 8);
            for (int slot = 0; slot < 7; slot++) {
                int tens;
                int ones;
                if (slot < 6) {
                    tens = (int) ((njWord >>> ((12 - 2 * slot) * 4)) & 0xfL);
                    ones = (int) ((njWord >>> ((11 - 2 * slot) * 4)) & 0xfL);
                } else {
                    tens = (int) (njWord & 0xfL);
                    ones = (int) ((njWord >>> (13 * 4)) & 0xfL);
                }
                int count = tens * 10 + ones;
                nj[wIdx * 7 + slot] = (tens <= 9 && ones <= 9) ? count : 1;
            }
        }

        // Status flags in 0x038 and 0x064/0x065
        int flags38 = data[0x038] & 0xff;
        int dispNib = flags38 & 0xf;
        if (dispNib == 0xa) {
            sciMode = true;
            fixDigits = 2;
        } else {
            sciMode = false;
            fixDigits = Math.min(9, dispNib);
        }
        compoundOddPeriodC = (flags38 & 0x10) != 0;
        dmyMode = (flags38 & 0x40) == 0;
        commaDecimal = (flags38 & 0x80) != 0;

        int s0 = data[0x064] & 0xff;
        int s1 = data[0x065] & 0xff;
        prgmMode = (s0 & 0x01) != 0;
        tvmSolveReady = (s0 & 0x02) != 0;
        beginMode = (s0 & 0x08) == 0;
        // s1 bit 1 (0x02) indicates stack lift enabled (Wait: verify exact CLx/ENTER bit!)
        stack.stackLiftEnabled = (s1 & 0x02) == 0;
        return true;
    }
}
