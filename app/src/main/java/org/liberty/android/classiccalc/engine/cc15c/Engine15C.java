package org.liberty.android.classiccalc.engine.cc15c;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;
import org.liberty.android.classiccalc.engine.voyager.AbstractVoyagerEngine;
import org.liberty.android.classiccalc.engine.voyager.CalcErrorException;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd;
import org.liberty.android.classiccalc.engine.voyager.VoyagerDisplay;
import org.liberty.android.classiccalc.engine.voyager.VoyagerKeys;
import org.liberty.android.classiccalc.engine.voyager.VoyagerNumberEntry;
import org.liberty.android.classiccalc.engine.voyager.VoyagerStack;
import org.liberty.android.classiccalc.engine.voyager.VoyagerStats2Var;

/**
 * Pure-Java clean-room CC 15C engine built on shared {@code engine.voyager} primitives.
 *
 * <p>Implements the complete CC 15C feature set (RPN stack, Complex mode {@code Flag 8}, Matrix
 * operations {@code A..E}, {@code f SOLVE}, {@code f ∫_y^x}, 2-variable statistics, {@code DSE}/
 * {@code ISG}, {@code USER} mode, Flag 9 overflow blinking, PRGM recording, native-speed {@code R/S}
 * execution, and automatic migration from legacy 2,048-byte {@code calc15} snapshots).
 */
public final class Engine15C extends AbstractVoyagerEngine {

    // Physical Voyager key indices (0..39)
    public static final int KEY_SQRT = 0;
    public static final int KEY_EXP = 1;
    public static final int KEY_10X = 2;
    public static final int KEY_YX = 3;
    public static final int KEY_INV = 4;
    public static final int KEY_CHS = 5;
    public static final int KEY_7 = VoyagerKeys.KEY_7;
    public static final int KEY_8 = VoyagerKeys.KEY_8;
    public static final int KEY_9 = VoyagerKeys.KEY_9;
    public static final int KEY_DIV = VoyagerKeys.KEY_DIV;

    public static final int KEY_SST = 10;
    public static final int KEY_GTO = 11;
    public static final int KEY_SIN = 12;
    public static final int KEY_COS = 13;
    public static final int KEY_TAN = 14;
    public static final int KEY_EEX = 15;
    public static final int KEY_4 = VoyagerKeys.KEY_4;
    public static final int KEY_5 = VoyagerKeys.KEY_5;
    public static final int KEY_6 = VoyagerKeys.KEY_6;
    public static final int KEY_MUL = VoyagerKeys.KEY_MUL;

    public static final int KEY_RS = 20;
    public static final int KEY_GSB = 21;
    public static final int KEY_RDN = 22;
    public static final int KEY_XY = 23;
    public static final int KEY_BACK = 24;
    public static final int KEY_ENTER = VoyagerKeys.KEY_ENTER;
    public static final int KEY_1 = VoyagerKeys.KEY_1;
    public static final int KEY_2 = VoyagerKeys.KEY_2;
    public static final int KEY_3 = VoyagerKeys.KEY_3;
    public static final int KEY_SUB = VoyagerKeys.KEY_SUB;

    public static final int KEY_ON = VoyagerKeys.KEY_ON;
    public static final int KEY_F = VoyagerKeys.KEY_F;
    public static final int KEY_G = VoyagerKeys.KEY_G;
    public static final int KEY_STO = VoyagerKeys.KEY_STO;
    public static final int KEY_RCL = VoyagerKeys.KEY_RCL;
    public static final int KEY_0 = VoyagerKeys.KEY_0;
    public static final int KEY_DOT = VoyagerKeys.KEY_DOT;
    public static final int KEY_SIGMA = 38;
    public static final int KEY_ADD = VoyagerKeys.KEY_ADD;

    private static final long PRNG_MULTIPLIER = 1574352261L;
    private static final long PRNG_ADDEND = 1017980433L;
    private static final long PRNG_MOD = 10_000_000_000L;

    private final State15C s = new State15C();
    private final VoyagerStack tmpStack = new VoyagerStack();
    private final VoyagerStats2Var stats = new VoyagerStats2Var(2);

    // Transient dot pending for STO/RCL arithmetic (.0..9) and recursion guards
    private boolean stoRclOpDotPending = false;
    private boolean inSolve = false;
    private boolean inIntegrate = false;

    public Engine15C(String stateFilePath, Callback callback) {
        super(stateFilePath, callback);
        resetToCleanState();
        currentLcd = renderLcd();
    }

    @Override
    public synchronized String resetCalc() {
        clearKeyQueue();
        resetToCleanState();
        refreshAndEmitLcd();
        return currentLcd;
    }

    @Override
    public synchronized String restoreCalcData() {
        return super.restoreCalcData();
    }

    @Override
    public synchronized int saveCalcData() {
        return super.saveCalcData();
    }

    /** Direct state accessor for tests and serializer integration. */
    public State15C getState() {
        return s;
    }

    @Override
    public boolean isDisplayBlinking() {
        return s.displayBlinking;
    }

    @Override
    public synchronized String swapDecimalSep() {
        s.commaDecimal = !s.commaDecimal;
        refreshAndEmitLcd();
        return currentLcd;
    }

    // -------------------------------------------------------------------------
    // AbstractVoyagerEngine Lifecycle
    // -------------------------------------------------------------------------

    @Override
    protected String renderLcd() {
        return s.formatLcd();
    }

    @Override
    protected void resetToCleanState() {
        s.reset();
        stoRclOpDotPending = false;
        inSolve = false;
        inIntegrate = false;
    }

    @Override
    protected void showCorruptedStateError() {
        s.reset();
        s.errorCode = 9;
        s.updateBlinkFlag();
    }

    @Override
    protected boolean tryImportSerializedState(byte[] data) {
        return s.importBytes(data);
    }

    @Override
    public synchronized byte[] exportStateBytes() {
        commitActiveEntry();
        s.clearTransientState();
        stoRclOpDotPending = false;
        return s.exportBytes();
    }

    @Override
    public synchronized String importStateBytes(byte[] snapshot) {
        clearKeyQueue();
        if (!s.importBytes(snapshot)) {
            s.reset();
            s.errorCode = CalcErrorException.PR_ERROR;
        }
        stoRclOpDotPending = false;
        inSolve = false;
        inIntegrate = false;
        refreshAndEmitLcd();
        return currentLcd;
    }

    // -------------------------------------------------------------------------
    // Top-Level Key Dispatch
    // -------------------------------------------------------------------------

    @Override
    protected synchronized void processKey(int keyCode) {
        if (keyCode < 0 || keyCode >= 40 || keyCode == KEY_ON || keyCode == 35) {
            return;
        }
        if (s.errorCode >= 0) {
            s.errorCode = -1;
            s.prefix = State15C.Prefix.NONE;
            stoRclOpDotPending = false;
            s.updateBlinkFlag();
            refreshAndEmitLcd();
            return;
        }

        try {
            if (s.prgmMode) {
                processKeyPrgmMode(keyCode);
            } else {
                processKeyRunMode(keyCode);
            }
        } catch (CalcErrorException e) {
            s.entry.cancel();
            s.prefix = State15C.Prefix.NONE;
            stoRclOpDotPending = false;
            s.isProgramRunning = false;
            s.errorCode = e.errorCode;
            s.updateBlinkFlag();
        }
        refreshAndEmitLcd();
    }

    // -------------------------------------------------------------------------
    // RUN Mode Dispatch
    // -------------------------------------------------------------------------

    private void processKeyRunMode(int keyCode) {
        State15C.Prefix p = s.prefix;
        if (p == State15C.Prefix.F) {
            handleFPrefixKey(keyCode, false);
            return;
        }
        if (p == State15C.Prefix.G) {
            handleGPrefixKey(keyCode, false);
            return;
        }
        if (p != State15C.Prefix.NONE) {
            handleExtendedPrefixKey(p, keyCode, false);
            return;
        }

        // Unshifted keys in RUN mode
        if (keyCode == KEY_F) {
            s.prefix = State15C.Prefix.F;
            return;
        }
        if (keyCode == KEY_G) {
            s.prefix = State15C.Prefix.G;
            return;
        }
        if (keyCode == KEY_STO) {
            s.prefix = State15C.Prefix.STO;
            return;
        }
        if (keyCode == KEY_RCL) {
            s.prefix = State15C.Prefix.RCL;
            return;
        }
        if (keyCode == KEY_GTO) {
            commitActiveEntry();
            s.prefix = State15C.Prefix.GTO;
            return;
        }
        if (keyCode == KEY_GSB) {
            commitActiveEntry();
            s.prefix = State15C.Prefix.GSB;
            return;
        }

        // USER mode swaps A..E onto unshifted top-left keys 0..4
        if (s.userMode && keyCode >= KEY_SQRT && keyCode <= KEY_INV) {
            commitActiveEntry();
            callSubroutineInteractive(Program15C.TARGET_ALPHA_BASE + keyCode);
            return;
        }

        // Interactive Backspace vs Flag 9 clear vs CLx
        if (keyCode == KEY_BACK) {
            if (s.entry.isActive()) {
                tmpStack.x = s.x.isScalar() ? s.x.bcd : VoyagerBcd.ZERO;
                s.entry.backspace(tmpStack);
                finishEntryKeyStep(false);
                return;
            }
            if (s.flags[9]) {
                s.flags[9] = false;
                s.updateBlinkFlag();
                return;
            }
            s.x = Value15C.ZERO;
            if (s.flags[8]) {
                s.imX = VoyagerBcd.ZERO;
            }
            s.stackLiftEnabled = false;
            return;
        }

        // Interactive digit / dot / EEX / CHS
        if (tryHandleNumberEntryKey(keyCode)) {
            return;
        }

        // SST in RUN mode: preview while held, step and execute on release
        if (keyCode == KEY_SST) {
            commitActiveEntry();
            stepSingleFromUi();
            return;
        }

        // R/S in RUN mode: execute continuous program loop
        if (keyCode == KEY_RS) {
            commitActiveEntry();
            executeProgramLoop();
            return;
        }

        commitActiveEntry();
        executeUnshiftedOp(keyCode);
    }

    // -------------------------------------------------------------------------
    // PRGM Mode Dispatch
    // -------------------------------------------------------------------------

    private void processKeyPrgmMode(int keyCode) {
        State15C.Prefix p = s.prefix;
        if (p == State15C.Prefix.F) {
            if (keyCode == KEY_RDN) { // f CLEAR PRGM
                s.prefix = State15C.Prefix.NONE;
                s.program.clear();
                s.totalProgramBytes = 0;
                s.pc = 0;
                s.returnDepth = 0;
                return;
            }
            if (keyCode == KEY_BACK) { // f CLEAR PREFIX
                s.prefix = State15C.Prefix.NONE;
                return;
            }
            if (keyCode == KEY_STO) {
                s.prefix = State15C.Prefix.NONE;
                insertInstruction(Program15C.makeFKey(KEY_STO));
                return;
            }
            handleFPrefixKey(keyCode, true);
            return;
        }
        if (p == State15C.Prefix.G) {
            if (keyCode == KEY_RS) { // g P/R -> exit PRGM mode
                s.prefix = State15C.Prefix.NONE;
                s.prgmMode = false;
                s.updateBlinkFlag();
                return;
            }
            if (keyCode == KEY_SST) { // g BST in PRGM mode (hold preview + decrement PC)
                s.prefix = State15C.Prefix.NONE;
                s.pc = (s.pc > 0) ? (s.pc - 1) : s.program.size();
                return;
            }
            handleGPrefixKey(keyCode, true);
            return;
        }
        if (p != State15C.Prefix.NONE) {
            handleExtendedPrefixKey(p, keyCode, true);
            return;
        }

        // Unshifted keys in PRGM mode
        if (keyCode == KEY_F) {
            s.prefix = State15C.Prefix.F;
            return;
        }
        if (keyCode == KEY_G) {
            s.prefix = State15C.Prefix.G;
            return;
        }
        if (keyCode == KEY_STO) {
            s.prefix = State15C.Prefix.STO;
            return;
        }
        if (keyCode == KEY_RCL) {
            s.prefix = State15C.Prefix.RCL;
            return;
        }
        if (keyCode == KEY_GTO) {
            s.prefix = State15C.Prefix.GTO;
            return;
        }
        if (keyCode == KEY_GSB) {
            s.prefix = State15C.Prefix.GSB;
            return;
        }
        if (keyCode == KEY_SST) {
            s.pc = (s.pc >= s.program.size()) ? 0 : (s.pc + 1);
            return;
        }
        if (keyCode == KEY_BACK) {
            if (s.pc > 0 && s.pc <= s.program.size()) {
                Program15C.Instruction removed = s.program.remove(s.pc - 1);
                s.totalProgramBytes -= removed.byteCost;
                s.pc--;
            }
            return;
        }

        if (keyCode == KEY_CHS && s.prefix == State15C.Prefix.NONE) {
            insertInstruction(Program15C.makeUnshiftedKey(KEY_CHS));
            return;
        }
        if (s.userMode && keyCode >= KEY_SQRT && keyCode <= KEY_INV) {
            insertInstruction(Program15C.makeJump(true, Program15C.TARGET_ALPHA_BASE + keyCode));
            return;
        }
        insertInstruction(Program15C.makeUnshiftedKey(keyCode));
    }

    // -------------------------------------------------------------------------
    // Prefix Resolution (Shared by RUN and PRGM modes)
    // -------------------------------------------------------------------------

    private void handleFPrefixKey(int keyCode, boolean recordMode) {
        s.prefix = State15C.Prefix.NONE;
        if (!recordMode && keyCode == KEY_BACK) { // f CLEAR PREFIX (hold mantissa preview)
            commitActiveEntry();
            String preview = s.x.isScalar()
                    ? s.x.bcd.toMantissaString10()
                    : s.formatLcd().substring(0, 10);
            showHoldPreview(preview + s.getStatusIndicators());
            return;
        }
        if (!recordMode && keyCode == KEY_COS) { // f (i) hold preview
            commitActiveEntry();
            String digits = VoyagerDisplay.formatNumber15C(
                    s.imX, s.notation, s.displayDigits, s.commaDecimal);
            showHoldPreview(digits + s.getStatusIndicators());
            return;
        }
        if (!recordMode && keyCode == KEY_RDN) { // f CLEAR PRGM in RUN mode -> PC = 000
            commitActiveEntry();
            s.pc = 0;
            return;
        }
        if (!recordMode && keyCode == KEY_RCL) { // f USER toggle (non-programmable)
            commitActiveEntry();
            s.userMode = !s.userMode;
            return;
        }

        // Prefix openers
        switch (keyCode) {
            case KEY_CHS: s.prefix = State15C.Prefix.F_MATRIX; return;
            case KEY_7: s.prefix = State15C.Prefix.F_FIX; return;
            case KEY_8: s.prefix = State15C.Prefix.F_SCI; return;
            case KEY_9: s.prefix = State15C.Prefix.F_ENG; return;
            case KEY_DIV: s.prefix = State15C.Prefix.F_SOLVE; return;
            case KEY_SST: s.prefix = State15C.Prefix.F_LBL; return;
            case KEY_GTO: s.prefix = State15C.Prefix.F_HYP; return;
            case KEY_SIN: s.prefix = State15C.Prefix.F_DIM; return;
            case KEY_EEX: s.prefix = State15C.Prefix.F_RESULT; return;
            case KEY_4: s.prefix = State15C.Prefix.F_XEXCH; return;
            case KEY_5: s.prefix = State15C.Prefix.F_DSE; return;
            case KEY_6: s.prefix = State15C.Prefix.F_ISG; return;
            case KEY_MUL: s.prefix = State15C.Prefix.F_INTG; return;
            default: break;
        }

        // A..E labels on f + (0..4) act as GSB A..E
        if (keyCode >= KEY_SQRT && keyCode <= KEY_INV) {
            Program15C.Instruction inst = Program15C.makeJump(
                    true, Program15C.TARGET_ALPHA_BASE + keyCode);
            if (recordMode) {
                insertInstruction(inst);
            } else {
                commitActiveEntry();
                callSubroutineInteractive(inst.arg);
            }
            return;
        }

        if (recordMode) {
            if (keyCode == KEY_STO || keyCode == KEY_0 || keyCode == KEY_DOT
                    || keyCode == KEY_1 || keyCode == KEY_2 || keyCode == KEY_3
                    || keyCode == KEY_TAN || keyCode == KEY_SUB || keyCode == KEY_RS
                    || keyCode == KEY_GSB || keyCode == KEY_XY || keyCode == KEY_ENTER
                    || keyCode == KEY_SIGMA || keyCode == KEY_ADD) {
                insertInstruction(Program15C.makeFKey(keyCode));
            }
            return;
        }

        commitActiveEntry();
        executeFKeyOp(keyCode);
    }

    private void handleGPrefixKey(int keyCode, boolean recordMode) {
        s.prefix = State15C.Prefix.NONE;
        if (!recordMode && keyCode == KEY_RS) { // g P/R
            commitActiveEntry();
            s.prgmMode = true;
            s.updateBlinkFlag();
            return;
        }
        if (!recordMode && keyCode == KEY_RCL) { // g MEM (hold preview)
            commitActiveEntry();
            String mem = VoyagerDisplay.formatMemoryStatus15C(
                    s.maxDataReg,
                    s.getFreePoolRegisters(),
                    s.getProgramRegisters(),
                    s.getFreeBytesInLastProgReg());
            showHoldPreview(mem + s.getStatusIndicators());
            return;
        }
        if (!recordMode && keyCode == KEY_SST) { // g BST in RUN mode (decrement PC & preview)
            commitActiveEntry();
            int showStep = s.pc;
            if (s.pc > 0) {
                s.pc--;
            }
            Program15C.Instruction inst = (showStep > 0 && showStep <= s.program.size())
                    ? s.program.get(showStep - 1) : null;
            showHoldPreview(Program15C.formatPrgmStep(showStep, inst) + s.getStatusIndicators());
            return;
        }

        // Prefix openers under g
        switch (keyCode) {
            case KEY_GTO: s.prefix = State15C.Prefix.G_HYP_INV; return;
            case KEY_4: s.prefix = State15C.Prefix.G_SF; return;
            case KEY_5: s.prefix = State15C.Prefix.G_CF; return;
            case KEY_6: s.prefix = State15C.Prefix.G_F_QUERY; return;
            case KEY_SUB: s.prefix = State15C.Prefix.G_TEST; return;
            default: break;
        }

        if (recordMode) {
            if (keyCode != KEY_ON && keyCode != KEY_F && keyCode != KEY_G
                    && keyCode != KEY_RCL && keyCode != 35) {
                insertInstruction(Program15C.makeGKey(keyCode));
            }
            return;
        }

        commitActiveEntry();
        executeGKeyOp(keyCode);
    }

    private void handleExtendedPrefixKey(State15C.Prefix p, int keyCode, boolean recordMode) {
        switch (p) {
            case GTO:
                if (keyCode == KEY_CHS) {
                    s.prefix = State15C.Prefix.GTO_CHS;
                    s.gtoChsDigits = 0;
                    s.gtoChsAccum = 0;
                    return;
                }
                if (keyCode == KEY_DOT) {
                    s.prefix = State15C.Prefix.GTO_DOT;
                    return;
                }
                finishTargetOrCancel(keyCode, true, true, true, false,
                        t -> finishJump(false, t, recordMode));
                return;
            case GTO_DOT:
                finishDigitOnly(keyCode, d -> finishJump(false, Program15C.TARGET_DOT_BASE + d, recordMode));
                return;
            case GTO_CHS:
                handleGtoChsDigit(keyCode);
                return;
            case GSB:
                if (keyCode == KEY_DOT) {
                    s.prefix = State15C.Prefix.GSB_DOT;
                    return;
                }
                finishTargetOrCancel(keyCode, true, true, true, false,
                        t -> finishJump(true, t, recordMode));
                return;
            case GSB_DOT:
                finishDigitOnly(keyCode, d -> finishJump(true, Program15C.TARGET_DOT_BASE + d, recordMode));
                return;
            case F_LBL:
                if (keyCode == KEY_DOT) {
                    s.prefix = State15C.Prefix.F_LBL_DOT;
                    return;
                }
                finishTargetOrCancel(keyCode, true, true, false, false,
                        t -> emitOrExecute(Program15C.makeLbl(t), recordMode));
                return;
            case F_LBL_DOT:
                finishDigitOnly(keyCode, d -> emitOrExecute(
                        Program15C.makeLbl(Program15C.TARGET_DOT_BASE + d), recordMode));
                return;
            case F_SOLVE:
                if (keyCode == KEY_DOT) {
                    s.prefix = State15C.Prefix.F_SOLVE_DOT;
                    return;
                }
                finishTargetOrCancel(keyCode, true, true, false, false,
                        t -> emitOrExecute(Program15C.makeSolveOrIntg(false, t), recordMode));
                return;
            case F_SOLVE_DOT:
                finishDigitOnly(keyCode, d -> emitOrExecute(
                        Program15C.makeSolveOrIntg(false, Program15C.TARGET_DOT_BASE + d), recordMode));
                return;
            case F_INTG:
                if (keyCode == KEY_DOT) {
                    s.prefix = State15C.Prefix.F_INTG_DOT;
                    return;
                }
                finishTargetOrCancel(keyCode, true, true, false, false,
                        t -> emitOrExecute(Program15C.makeSolveOrIntg(true, t), recordMode));
                return;
            case F_INTG_DOT:
                finishDigitOnly(keyCode, d -> emitOrExecute(
                        Program15C.makeSolveOrIntg(true, Program15C.TARGET_DOT_BASE + d), recordMode));
                return;
            case STO:
                handleStoSecondKey(keyCode, recordMode);
                return;
            case RCL:
                handleRclSecondKey(keyCode, recordMode);
                return;
            case STO_DOT:
                finishDigitOnly(keyCode, d -> emitOrExecute(
                        Program15C.makeStoOrRcl(true, Program15C.TARGET_DOT_BASE + d), recordMode));
                return;
            case RCL_DOT:
                finishDigitOnly(keyCode, d -> emitOrExecute(
                        Program15C.makeStoOrRcl(false, Program15C.TARGET_DOT_BASE + d), recordMode));
                return;
            case STO_OP:
            case RCL_OP:
                handleStoRclOpTarget(p == State15C.Prefix.STO_OP, keyCode, recordMode);
                return;
            case STO_G:
            case RCL_G:
                finishTargetOrCancel(keyCode, false, true, false, true,
                        t -> emitOrExecute(Program15C.makeStoOrRclG(
                                p == State15C.Prefix.STO_G, t), recordMode));
                return;
            case STO_MATRIX:
            case RCL_MATRIX:
                finishMatrixOnly(keyCode, m -> emitOrExecute(
                        Program15C.makeStoOrRclMatrix(p == State15C.Prefix.STO_MATRIX, m), recordMode));
                return;
            case RCL_DIM:
                finishTargetOrCancel(keyCode, false, true, true, true,
                        t -> emitOrExecute(Program15C.makeRclDim(t), recordMode));
                return;
            case F_DIM:
                finishTargetOrCancel(keyCode, false, true, true, true,
                        t -> emitOrExecute(Program15C.makeDim(t), recordMode));
                return;
            case F_RESULT:
                finishMatrixOnly(keyCode, m -> emitOrExecute(
                        Program15C.makeResult(m), recordMode));
                return;
            case F_MATRIX:
                finishDigitOnly(keyCode, d -> emitOrExecute(
                        Program15C.makeFMatrix(d), recordMode));
                return;
            case F_FIX:
                finishDigitOrI(keyCode, t -> emitOrExecute(
                        Program15C.makeFormat(Program15C.Kind.FIX, t), recordMode));
                return;
            case F_SCI:
                finishDigitOrI(keyCode, t -> emitOrExecute(
                        Program15C.makeFormat(Program15C.Kind.SCI, t), recordMode));
                return;
            case F_ENG:
                finishDigitOrI(keyCode, t -> emitOrExecute(
                        Program15C.makeFormat(Program15C.Kind.ENG, t), recordMode));
                return;
            case F_XEXCH:
                if (keyCode == KEY_DOT) {
                    s.prefix = State15C.Prefix.F_XEXCH_DOT;
                    return;
                }
                finishTargetOrCancel(keyCode, true, true, true, true,
                        t -> emitOrExecute(Program15C.makeLoopOrExch(Program15C.Kind.X_EXCH, t), recordMode));
                return;
            case F_XEXCH_DOT:
                finishDigitOnly(keyCode, d -> emitOrExecute(
                        Program15C.makeLoopOrExch(Program15C.Kind.X_EXCH, Program15C.TARGET_DOT_BASE + d),
                        recordMode));
                return;
            case F_DSE:
                if (keyCode == KEY_DOT) {
                    s.prefix = State15C.Prefix.F_DSE_DOT;
                    return;
                }
                finishTargetOrCancel(keyCode, true, true, true, true,
                        t -> emitOrExecute(Program15C.makeLoopOrExch(Program15C.Kind.DSE, t), recordMode));
                return;
            case F_DSE_DOT:
                finishDigitOnly(keyCode, d -> emitOrExecute(
                        Program15C.makeLoopOrExch(Program15C.Kind.DSE, Program15C.TARGET_DOT_BASE + d),
                        recordMode));
                return;
            case F_ISG:
                if (keyCode == KEY_DOT) {
                    s.prefix = State15C.Prefix.F_ISG_DOT;
                    return;
                }
                finishTargetOrCancel(keyCode, true, true, true, true,
                        t -> emitOrExecute(Program15C.makeLoopOrExch(Program15C.Kind.ISG, t), recordMode));
                return;
            case F_ISG_DOT:
                finishDigitOnly(keyCode, d -> emitOrExecute(
                        Program15C.makeLoopOrExch(Program15C.Kind.ISG, Program15C.TARGET_DOT_BASE + d),
                        recordMode));
                return;
            case G_SF:
                finishDigitOrI(keyCode, t -> emitOrExecute(
                        Program15C.makeFlagOp(Program15C.Kind.SF, t), recordMode));
                return;
            case G_CF:
                finishDigitOrI(keyCode, t -> emitOrExecute(
                        Program15C.makeFlagOp(Program15C.Kind.CF, t), recordMode));
                return;
            case G_F_QUERY:
                finishDigitOrI(keyCode, t -> emitOrExecute(
                        Program15C.makeFlagOp(Program15C.Kind.F_QUERY, t), recordMode));
                return;
            case G_TEST:
                finishDigitOnly(keyCode, d -> emitOrExecute(Program15C.makeTest(d), recordMode));
                return;
            case F_HYP:
            case G_HYP_INV:
                s.prefix = State15C.Prefix.NONE;
                if (keyCode == KEY_SIN || keyCode == KEY_COS || keyCode == KEY_TAN) {
                    emitOrExecute(Program15C.makeHyp(p == State15C.Prefix.G_HYP_INV, keyCode), recordMode);
                }
                return;
            default:
                s.prefix = State15C.Prefix.NONE;
                break;
        }
    }

    private void handleStoSecondKey(int keyCode, boolean recordMode) {
        if (keyCode == KEY_DOT) {
            s.prefix = State15C.Prefix.STO_DOT;
            return;
        }
        int arith = arithCode(keyCode);
        if (arith >= 0) {
            s.stoRclOp = arith;
            s.prefix = State15C.Prefix.STO_OP;
            stoRclOpDotPending = false;
            return;
        }
        if (keyCode == KEY_G) {
            s.prefix = State15C.Prefix.STO_G;
            return;
        }
        if (keyCode == KEY_CHS) { // STO MATRIX
            s.prefix = State15C.Prefix.STO_MATRIX;
            return;
        }
        s.prefix = State15C.Prefix.NONE;
        if (keyCode == KEY_EEX) {
            emitOrExecute(Program15C.makeStoOrRclResult(true), recordMode);
            return;
        }
        if (keyCode == KEY_ENTER) {
            emitOrExecute(Program15C.makeStoOrRclRan(true), recordMode);
            return;
        }
        int t = resolveTarget(keyCode, true, true, true, true);
        if (t >= 0) {
            emitOrExecute(Program15C.makeStoOrRcl(true, t), recordMode);
        }
    }

    private void handleRclSecondKey(int keyCode, boolean recordMode) {
        if (keyCode == KEY_DOT) {
            s.prefix = State15C.Prefix.RCL_DOT;
            return;
        }
        int arith = arithCode(keyCode);
        if (arith >= 0) {
            s.stoRclOp = arith;
            s.prefix = State15C.Prefix.RCL_OP;
            stoRclOpDotPending = false;
            return;
        }
        if (keyCode == KEY_G) {
            s.prefix = State15C.Prefix.RCL_G;
            return;
        }
        if (keyCode == KEY_CHS) { // RCL MATRIX
            s.prefix = State15C.Prefix.RCL_MATRIX;
            return;
        }
        if (keyCode == KEY_SIN) { // RCL DIM
            s.prefix = State15C.Prefix.RCL_DIM;
            return;
        }
        s.prefix = State15C.Prefix.NONE;
        if (keyCode == KEY_EEX) {
            emitOrExecute(Program15C.makeStoOrRclResult(false), recordMode);
            return;
        }
        if (keyCode == KEY_ENTER) {
            emitOrExecute(Program15C.makeStoOrRclRan(false), recordMode);
            return;
        }
        if (keyCode == KEY_SIGMA) {
            emitOrExecute(Program15C.makeRclSigma(), recordMode);
            return;
        }
        int t = resolveTarget(keyCode, true, true, true, true);
        if (t >= 0) {
            emitOrExecute(Program15C.makeStoOrRcl(false, t), recordMode);
        }
    }

    private void handleStoRclOpTarget(boolean isSto, int keyCode, boolean recordMode) {
        if (!stoRclOpDotPending && keyCode == KEY_DOT) {
            stoRclOpDotPending = true;
            return;
        }
        s.prefix = State15C.Prefix.NONE;
        if (stoRclOpDotPending) {
            stoRclOpDotPending = false;
            int d = VoyagerKeys.keyToDigit(keyCode);
            if (d >= 0) {
                emitOrExecute(Program15C.makeStoOrRclArith(
                        isSto, s.stoRclOp, Program15C.TARGET_DOT_BASE + d), recordMode);
            }
            return;
        }
        int t = resolveTarget(keyCode, true, false, true, true);
        if (t >= 0) {
            emitOrExecute(Program15C.makeStoOrRclArith(isSto, s.stoRclOp, t), recordMode);
        }
    }

    private void handleGtoChsDigit(int keyCode) {
        int d = VoyagerKeys.keyToDigit(keyCode);
        if (d < 0) {
            s.prefix = State15C.Prefix.NONE;
            return;
        }
        s.gtoChsAccum = s.gtoChsAccum * 10 + d;
        s.gtoChsDigits++;
        if (s.gtoChsDigits >= 3) {
            int line = s.gtoChsAccum;
            s.prefix = State15C.Prefix.NONE;
            s.gtoChsDigits = 0;
            s.gtoChsAccum = 0;
            if (line > s.program.size()) {
                throw new CalcErrorException(4);
            }
            s.pc = line;
        }
    }

    private interface IntConsumer {
        void accept(int val);
    }

    private void finishDigitOnly(int keyCode, IntConsumer consumer) {
        s.prefix = State15C.Prefix.NONE;
        int d = VoyagerKeys.keyToDigit(keyCode);
        if (d >= 0) {
            consumer.accept(d);
        }
    }

    private void finishMatrixOnly(int keyCode, IntConsumer consumer) {
        s.prefix = State15C.Prefix.NONE;
        if (keyCode >= KEY_SQRT && keyCode <= KEY_INV) {
            consumer.accept(keyCode);
        }
    }

    private void finishDigitOrI(int keyCode, IntConsumer consumer) {
        s.prefix = State15C.Prefix.NONE;
        if (keyCode == KEY_TAN) {
            consumer.accept(Program15C.TARGET_I);
            return;
        }
        int d = VoyagerKeys.keyToDigit(keyCode);
        if (d >= 0) {
            consumer.accept(d);
        }
    }

    private void finishTargetOrCancel(
            int keyCode,
            boolean allowDigits,
            boolean allowAlpha,
            boolean allowI,
            boolean allowIndirectI,
            IntConsumer consumer) {
        s.prefix = State15C.Prefix.NONE;
        int t = resolveTarget(keyCode, allowDigits, allowAlpha, allowI, allowIndirectI);
        if (t >= 0) {
            consumer.accept(t);
        }
    }

    private int resolveTarget(
            int keyCode,
            boolean allowDigits,
            boolean allowAlpha,
            boolean allowI,
            boolean allowIndirectI) {
        if (allowDigits) {
            int d = VoyagerKeys.keyToDigit(keyCode);
            if (d >= 0) return d;
        }
        if (allowAlpha && keyCode >= KEY_SQRT && keyCode <= KEY_INV) {
            return Program15C.TARGET_ALPHA_BASE + keyCode;
        }
        if (allowI && keyCode == KEY_TAN) {
            return Program15C.TARGET_I;
        }
        if (allowIndirectI && keyCode == KEY_COS) {
            return Program15C.TARGET_INDIRECT_I;
        }
        return -1;
    }

    private static int arithCode(int keyCode) {
        if (keyCode == KEY_ADD) return 0;
        if (keyCode == KEY_SUB) return 1;
        if (keyCode == KEY_MUL) return 2;
        if (keyCode == KEY_DIV) return 3;
        return -1;
    }

    private void emitOrExecute(Program15C.Instruction inst, boolean recordMode) {
        if (recordMode) {
            insertInstruction(inst);
        } else {
            commitActiveEntry();
            executeInstructionInteractive(inst);
        }
    }

    private void finishJump(boolean isGsb, int target, boolean recordMode) {
        Program15C.Instruction inst = Program15C.makeJump(isGsb, target);
        if (recordMode) {
            insertInstruction(inst);
            return;
        }
        commitActiveEntry();
        if (isGsb) {
            callSubroutineInteractive(target);
        } else {
            s.pc = resolveJumpPc(target);
        }
    }

    // -------------------------------------------------------------------------
    // Number Entry Helpers
    // -------------------------------------------------------------------------

    private boolean tryHandleNumberEntryKey(int keyCode) {
        int d = VoyagerKeys.keyToDigit(keyCode);
        if (d >= 0) {
            beginEntryIfNeeded();
            s.entry.appendDigit(d, tmpStack);
            finishEntryKeyStep(true);
            return true;
        }
        if (keyCode == KEY_DOT) {
            beginEntryIfNeeded();
            s.entry.appendDot(tmpStack);
            finishEntryKeyStep(true);
            return true;
        }
        if (keyCode == KEY_EEX) {
            beginEntryIfNeeded();
            s.entry.activateEex(tmpStack);
            finishEntryKeyStep(true);
            return true;
        }
        if (keyCode == KEY_CHS) {
            if (s.entry.isActive()) {
                tmpStack.x = s.x.isScalar() ? s.x.bcd : VoyagerBcd.ZERO;
                s.entry.toggleChs(tmpStack);
                finishEntryKeyStep(false);
                return true;
            }
            if (s.x.isMatrix()) {
                Matrix15C.negateMatrixInPlace(s);
                return true;
            }
            if (s.flags[8]) {
                Complex15C.chs(s);
            } else {
                s.x = Value15C.scalar(s.x.bcd.negate());
                s.stackLiftEnabled = true;
            }
            return true;
        }
        return false;
    }

    private void beginEntryIfNeeded() {
        if (!s.entry.isActive()) {
            if (s.stackLiftEnabled) {
                s.liftStack();
            }
            tmpStack.x = VoyagerBcd.ZERO;
            tmpStack.stackLiftEnabled = false;
        } else {
            tmpStack.x = s.x.isScalar() ? s.x.bcd : VoyagerBcd.ZERO;
        }
    }

    private void finishEntryKeyStep(boolean zeroIm) {
        s.x = Value15C.scalar(tmpStack.x);
        if (s.flags[8] && zeroIm) {
            s.imX = VoyagerBcd.ZERO;
        }
        s.stackLiftEnabled = tmpStack.stackLiftEnabled;
    }

    private void commitActiveEntry() {
        if (!s.entry.isActive()) {
            return;
        }
        VoyagerBcd committed = s.entry.toVoyagerBcd();
        s.entry.cancel();
        s.x = Value15C.scalar(committed);
        if (s.flags[8]) {
            s.imX = VoyagerBcd.ZERO;
        }
        s.stackLiftEnabled = true;
    }

    // -------------------------------------------------------------------------
    // Unshifted, f-Shifted, and g-Shifted Core Operations
    // -------------------------------------------------------------------------

    private void executeUnshiftedOp(int keyCode) {
        switch (keyCode) {
            case KEY_ENTER:
                s.liftStack();
                s.stackLiftEnabled = false;
                break;
            case KEY_RDN:
                s.rollDown();
                break;
            case KEY_XY:
                s.swapXY();
                break;
            case KEY_SQRT:
                if (s.flags[8]) {
                    Complex15C.sqrt(s);
                } else {
                    s.unaryReplaceScalar(s.x.requireScalar().sqrt(), VoyagerBcd.ZERO, false);
                }
                break;
            case KEY_EXP:
                if (s.flags[8]) {
                    Complex15C.exp(s);
                } else {
                    applyUnaryResult(s.x.requireScalar().expWithOverflow());
                }
                break;
            case KEY_10X:
                if (s.flags[8]) {
                    Complex15C.exp10(s);
                } else {
                    applyUnaryResult(s.x.requireScalar().exp10WithOverflow());
                }
                break;
            case KEY_YX:
                if (s.flags[8]) {
                    Complex15C.pow(s);
                } else {
                    VoyagerBcd x = s.x.requireScalar();
                    VoyagerBcd y = s.y.requireScalar();
                    applyBinaryResult(y.powWithOverflow(x));
                }
                break;
            case KEY_INV:
                if (s.x.isMatrix()) {
                    Matrix15C.invert(s);
                } else if (s.flags[8]) {
                    Complex15C.reciprocal(s);
                } else {
                    applyUnaryResult(s.x.requireScalar().reciprocalWithOverflow());
                }
                break;
            case KEY_ADD:
                if (s.x.isMatrix() || s.y.isMatrix()) {
                    Matrix15C.addOrSub(s, false);
                } else if (s.flags[8]) {
                    Complex15C.add(s);
                } else {
                    applyBinaryResult(s.y.requireScalar().addWithOverflow(s.x.requireScalar()));
                }
                break;
            case KEY_SUB:
                if (s.x.isMatrix() || s.y.isMatrix()) {
                    Matrix15C.addOrSub(s, true);
                } else if (s.flags[8]) {
                    Complex15C.sub(s);
                } else {
                    applyBinaryResult(s.y.requireScalar().subWithOverflow(s.x.requireScalar()));
                }
                break;
            case KEY_MUL:
                if (s.x.isMatrix() || s.y.isMatrix()) {
                    Matrix15C.mul(s);
                } else if (s.flags[8]) {
                    Complex15C.mul(s);
                } else {
                    applyBinaryResult(s.y.requireScalar().mulWithOverflow(s.x.requireScalar()));
                }
                break;
            case KEY_DIV:
                if (s.x.isMatrix() || s.y.isMatrix()) {
                    Matrix15C.div(s);
                } else if (s.flags[8]) {
                    Complex15C.div(s);
                } else {
                    applyBinaryResult(s.y.requireScalar().divWithOverflow(s.x.requireScalar()));
                }
                break;
            case KEY_SIN:
                if (s.flags[8]) {
                    Complex15C.sin(s);
                } else {
                    s.unaryReplaceScalar(s.x.requireScalar().sin(s.angleMode), VoyagerBcd.ZERO, false);
                }
                break;
            case KEY_COS:
                if (s.flags[8]) {
                    Complex15C.cos(s);
                } else {
                    s.unaryReplaceScalar(s.x.requireScalar().cos(s.angleMode), VoyagerBcd.ZERO, false);
                }
                break;
            case KEY_TAN:
                if (s.flags[8]) {
                    Complex15C.tan(s);
                } else {
                    applyUnaryResult(s.x.requireScalar().tanWithOverflow(s.angleMode));
                }
                break;
            case KEY_SIGMA: {
                VoyagerBcd[] regs = s.snapshotStatsRegsR0ToR7();
                s.syncScalarStackOut(tmpStack);
                stats.accumulate(tmpStack, regs, 1);
                s.applyStatsRegsR2ToR7(regs);
                s.syncScalarStackIn(tmpStack, false);
                break;
            }
            default:
                break;
        }
    }

    private void executeFKeyOp(int keyCode) {
        switch (keyCode) {
            case KEY_TAN: // f I
                Complex15C.enterImaginary(s);
                break;
            case KEY_SUB: // f Re<>Im
                Complex15C.swapRealImaginary(s);
                break;
            case KEY_STO: // f FRAC
                s.unaryReplaceScalar(s.x.requireScalar().frac(), VoyagerBcd.ZERO, true);
                break;
            case KEY_0: // f x!
                applyUnaryResult(s.x.requireScalar().gammaFactorialWithOverflow());
                break;
            case KEY_1: { // f ->R
                if (s.flags[8]) {
                    Complex15C.toRect(s);
                } else {
                    VoyagerBcd r = s.x.requireScalar();
                    VoyagerBcd theta = s.y.requireScalar();
                    VoyagerBcd.RectResult rr = VoyagerBcd.toRectWithOverflow(r, theta, s.angleMode);
                    s.lstX = s.x;
                    s.x = Value15C.scalar(rr.x);
                    s.y = Value15C.scalar(rr.y);
                    s.stackLiftEnabled = true;
                    setFlag9If(rr.overflowed);
                }
                break;
            }
            case KEY_2: // f ->H.MS
                s.unaryReplaceScalar(s.x.requireScalar().toHms(), VoyagerBcd.ZERO, false);
                break;
            case KEY_3: // f ->RAD
                applyUnaryResult(s.x.requireScalar().toRadWithOverflow());
                break;
            case KEY_DOT: { // f ŷ,r
                VoyagerBcd[] regs = s.snapshotStatsRegsR0ToR7();
                s.syncScalarStackOut(tmpStack);
                stats.computeRegressionEstimate(tmpStack, regs, true);
                s.syncScalarStackIn(tmpStack, true);
                break;
            }
            case KEY_SIGMA: { // f L.R.
                VoyagerBcd[] regs = s.snapshotStatsRegsR0ToR7();
                s.syncScalarStackOut(tmpStack);
                stats.computeLinearRegression(tmpStack, regs);
                s.syncScalarStackIn(tmpStack, true);
                break;
            }
            case KEY_ADD: { // f Py,x
                VoyagerBcd x = s.x.requireScalar();
                VoyagerBcd y = s.y.requireScalar();
                applyBinaryResult(VoyagerBcd.permutationsWithOverflow(y, x));
                break;
            }
            case KEY_GSB: { // f CLEAR Σ
                VoyagerBcd[] regs = s.snapshotStatsRegsR0ToR7();
                stats.clear(tmpStack, regs);
                s.applyStatsRegsR2ToR7(regs);
                s.x = Value15C.ZERO;
                s.y = Value15C.ZERO;
                s.z = Value15C.ZERO;
                s.t = Value15C.ZERO;
                if (s.flags[8]) {
                    s.imX = VoyagerBcd.ZERO;
                    s.imY = VoyagerBcd.ZERO;
                    s.imZ = VoyagerBcd.ZERO;
                    s.imT = VoyagerBcd.ZERO;
                }
                s.stackLiftEnabled = false;
                break;
            }
            case KEY_XY: // f CLEAR REG
                s.r0 = Value15C.ZERO;
                s.r1 = Value15C.ZERO;
                s.regI = Value15C.ZERO;
                for (int i = 2; i <= s.maxDataReg; i++) {
                    s.poolRegs[i] = Value15C.ZERO;
                }
                break;
            case KEY_ENTER: // f RAN#
                s.ranSeed10 = (PRNG_MULTIPLIER * s.ranSeed10 + PRNG_ADDEND) % PRNG_MOD;
                s.pushScalar(prngSeedToBcd(s.ranSeed10));
                break;
            case KEY_RS: // f PSE
                if (!s.isProgramRunning) {
                    pauseInterruptibly(s.formatLcd());
                }
                break;
            default:
                break;
        }
    }

    private void executeGKeyOp(int keyCode) {
        switch (keyCode) {
            case KEY_SQRT: // g x^2
                if (s.flags[8]) {
                    Complex15C.square(s);
                } else {
                    applyUnaryResult(s.x.requireScalar().squareWithOverflow());
                }
                break;
            case KEY_EXP: // g LN
                if (s.flags[8]) {
                    Complex15C.ln(s);
                } else {
                    s.unaryReplaceScalar(s.x.requireScalar().ln(), VoyagerBcd.ZERO, false);
                }
                break;
            case KEY_10X: // g LOG
                if (s.flags[8]) {
                    Complex15C.log10(s);
                } else {
                    s.unaryReplaceScalar(s.x.requireScalar().log10(), VoyagerBcd.ZERO, false);
                }
                break;
            case KEY_YX: { // g %
                VoyagerBcd x = s.x.requireScalar();
                VoyagerBcd y = s.y.requireScalar();
                VoyagerBcd.Result res = y.mulWithOverflow(x);
                VoyagerBcd pct = res.value.div(VoyagerBcd.HUNDRED);
                s.unaryReplaceScalar(pct, VoyagerBcd.ZERO, false);
                setFlag9If(res.overflowed && y.abs().compareTo(VoyagerBcd.HUNDRED) >= 0);
                break;
            }
            case KEY_INV: { // g Δ%
                VoyagerBcd x = s.x.requireScalar();
                VoyagerBcd y = s.y.requireScalar();
                if (y.isZero()) {
                    throw new CalcErrorException(0);
                }
                VoyagerBcd diff = x.sub(y);
                VoyagerBcd.Result res = VoyagerBcd.HUNDRED.mulWithOverflow(diff);
                VoyagerBcd pct = res.value.div(y);
                s.unaryReplaceScalar(pct, VoyagerBcd.ZERO, false);
                break;
            }
            case KEY_CHS: // g ABS
                if (s.flags[8]) {
                    Complex15C.abs(s);
                } else {
                    s.unaryReplaceScalar(s.x.requireScalar().abs(), VoyagerBcd.ZERO, false);
                }
                break;
            case KEY_7: s.angleMode = VoyagerBcd.AngleMode.DEG; break;
            case KEY_8: s.angleMode = VoyagerBcd.AngleMode.RAD; break;
            case KEY_9: s.angleMode = VoyagerBcd.AngleMode.GRD; break;
            case KEY_SIN: // g SIN-1
                if (s.flags[8]) {
                    Complex15C.asin(s);
                } else {
                    s.unaryReplaceScalar(s.x.requireScalar().asin(s.angleMode), VoyagerBcd.ZERO, false);
                }
                break;
            case KEY_COS: // g COS-1
                if (s.flags[8]) {
                    Complex15C.acos(s);
                } else {
                    s.unaryReplaceScalar(s.x.requireScalar().acos(s.angleMode), VoyagerBcd.ZERO, false);
                }
                break;
            case KEY_TAN: // g TAN-1
                if (s.flags[8]) {
                    Complex15C.atan(s);
                } else {
                    s.unaryReplaceScalar(s.x.requireScalar().atan(s.angleMode), VoyagerBcd.ZERO, false);
                }
                break;
            case KEY_EEX: // g π
                s.pushScalar(VoyagerBcd.PI);
                break;
            case KEY_RDN: // g R↑
                s.rollUp();
                break;
            case KEY_XY: // g RND
                if (s.flags[8]) {
                    Complex15C.roundComplex(s);
                } else {
                    VoyagerBcd rounded = VoyagerDisplay.roundToDisplay15C(
                            s.x.requireScalar(), s.notation, s.displayDigits);
                    s.unaryReplaceScalar(rounded, VoyagerBcd.ZERO, false);
                }
                break;
            case KEY_BACK: // g CLx
                s.x = Value15C.ZERO;
                if (s.flags[8]) {
                    s.imX = VoyagerBcd.ZERO;
                }
                s.stackLiftEnabled = false;
                break;
            case KEY_ENTER: // g LSTx
                s.pushValue(s.lstX, s.imLstX);
                break;
            case KEY_1: { // g ->P
                if (s.flags[8]) {
                    Complex15C.toPolar(s);
                } else {
                    VoyagerBcd x = s.x.requireScalar();
                    VoyagerBcd y = s.y.requireScalar();
                    VoyagerBcd.PolarResult pr = VoyagerBcd.toPolarWithOverflow(x, y, s.angleMode);
                    s.lstX = s.x;
                    s.x = Value15C.scalar(pr.r);
                    s.y = Value15C.scalar(pr.theta);
                    s.stackLiftEnabled = true;
                    setFlag9If(pr.overflowed);
                }
                break;
            }
            case KEY_2: // g ->H
                s.unaryReplaceScalar(s.x.requireScalar().fromHms(), VoyagerBcd.ZERO, false);
                break;
            case KEY_3: // g ->DEG
                applyUnaryResult(s.x.requireScalar().toDegWithOverflow());
                break;
            case KEY_STO: // g INT
                s.unaryReplaceScalar(s.x.requireScalar().intg(), VoyagerBcd.ZERO, true);
                break;
            case KEY_0: { // g x̄
                VoyagerBcd[] regs = s.snapshotStatsRegsR0ToR7();
                s.syncScalarStackOut(tmpStack);
                stats.computeMean(tmpStack, regs);
                s.syncScalarStackIn(tmpStack, true);
                break;
            }
            case KEY_DOT: { // g s
                VoyagerBcd[] regs = s.snapshotStatsRegsR0ToR7();
                s.syncScalarStackOut(tmpStack);
                stats.computeStdDev(tmpStack, regs);
                s.syncScalarStackIn(tmpStack, true);
                break;
            }
            case KEY_SIGMA: { // g Σ-
                VoyagerBcd[] regs = s.snapshotStatsRegsR0ToR7();
                s.syncScalarStackOut(tmpStack);
                stats.accumulate(tmpStack, regs, -1);
                s.applyStatsRegsR2ToR7(regs);
                s.syncScalarStackIn(tmpStack, false);
                break;
            }
            case KEY_ADD: { // g Cy,x
                VoyagerBcd x = s.x.requireScalar();
                VoyagerBcd y = s.y.requireScalar();
                applyBinaryResult(VoyagerBcd.combinationsWithOverflow(y, x));
                break;
            }
            case KEY_DIV: // g x<=y (interactive does nothing; conditional handled in PRGM)
            case KEY_MUL: // g x=0
            case KEY_GSB: // g RTN
                if (keyCode == KEY_GSB && !s.isProgramRunning) {
                    s.pc = 0;
                    s.returnDepth = 0;
                }
                break;
            default:
                break;
        }
    }

    // -------------------------------------------------------------------------
    // Instruction Execution (Both Interactive & Program)
    // -------------------------------------------------------------------------

    private void executeInstructionInteractive(Program15C.Instruction inst) {
        switch (inst.kind) {
            case GTO:
                s.pc = resolveJumpPc(inst.arg);
                return;
            case GSB:
                callSubroutineInteractive(inst.arg);
                return;
            case SOLVE:
                runSolve(inst.arg, false);
                return;
            case INTG:
                runIntegrate(inst.arg);
                return;
            default:
                executeNonJumpInstruction(inst, false);
                return;
        }
    }

    /** Executes non-control instruction; returns {@code true} if next instruction should be skipped. */
    private boolean executeNonJumpInstruction(Program15C.Instruction inst, boolean inProgramRun) {
        switch (inst.kind) {
            case UNSHIFTED_KEY:
                if (!tryHandleNumberEntryKey(inst.arg)) {
                    executeUnshiftedOp(inst.arg);
                }
                return false;
            case F_KEY:
                executeFKeyOp(inst.arg);
                return false;
            case G_KEY:
                executeGKeyOp(inst.arg);
                return false;
            case HYP:
            case AHYP:
                executeHyperbolic(inst.kind == Program15C.Kind.AHYP, inst.arg);
                return false;
            case LBL:
                return false;
            case STO:
                return executeSto(inst.arg, inProgramRun);
            case RCL:
                return executeRcl(inst.arg, inProgramRun);
            case STO_OP:
                executeStoArith(inst.subOp, inst.arg);
                return false;
            case RCL_OP:
                executeRclArith(inst.subOp, inst.arg);
                return false;
            case STO_G: {
                int m = resolveMatrixArg(inst.arg);
                Matrix15C.storeExplicitElement(s, m);
                return false;
            }
            case RCL_G: {
                int m = resolveMatrixArg(inst.arg);
                Matrix15C.recallExplicitElement(s, m);
                return false;
            }
            case STO_MATRIX:
                Matrix15C.storeMatrix(s, inst.arg);
                return false;
            case RCL_MATRIX:
                Matrix15C.recallMatrix(s, inst.arg);
                return false;
            case STO_RESULT:
                s.resultMatrix = s.x.requireMatrix();
                s.stackLiftEnabled = true;
                return false;
            case RCL_RESULT:
                s.pushValue(Value15C.matrix(s.resultMatrix), VoyagerBcd.ZERO);
                return false;
            case STO_RAN: {
                VoyagerBcd v = s.x.requireScalar().abs().frac();
                s.ranSeed10 = v.toBigDecimal().movePointRight(10).longValue() % PRNG_MOD;
                s.stackLiftEnabled = true;
                return false;
            }
            case RCL_RAN:
                s.pushScalar(prngSeedToBcd(s.ranSeed10));
                return false;
            case RCL_SIGMA: {
                VoyagerBcd[] regs = s.snapshotStatsRegsR0ToR7();
                s.syncScalarStackOut(tmpStack);
                stats.recallSums(tmpStack, regs);
                s.syncScalarStackIn(tmpStack, true);
                return false;
            }
            case RCL_DIM:
                Matrix15C.recallDim(s, inst.arg);
                return false;
            case F_MATRIX:
                Matrix15C.executeMatrixOp(s, inst.arg);
                return false;
            case FIX:
            case SCI:
            case ENG: {
                int d = (inst.arg == Program15C.TARGET_I) ? resolveRegIRoundingDigit() : inst.arg;
                s.notation = (inst.kind == Program15C.Kind.FIX)
                        ? VoyagerDisplay.Notation.FIX
                        : (inst.kind == Program15C.Kind.SCI
                                ? VoyagerDisplay.Notation.SCI
                                : VoyagerDisplay.Notation.ENG);
                s.displayDigits = Math.max(0, Math.min(9, d));
                return false;
            }
            case DIM:
                if (inst.arg == Program15C.TARGET_I || inst.arg == Program15C.TARGET_INDIRECT_I) {
                    int target = (inst.arg == Program15C.TARGET_INDIRECT_I)
                            ? s.resolveIndirectRegIndex() : Program15C.TARGET_I;
                    if (target >= Program15C.TARGET_ALPHA_BASE && target < Program15C.TARGET_I) {
                        Matrix15C.dimMatrix(s, target - Program15C.TARGET_ALPHA_BASE);
                    } else {
                        Matrix15C.dimDataRegisters(s);
                    }
                } else {
                    Matrix15C.dimMatrix(s, inst.arg - Program15C.TARGET_ALPHA_BASE);
                }
                return false;
            case RESULT:
                s.resultMatrix = inst.arg;
                return false;
            case X_EXCH:
                executeExchange(inst.arg);
                return false;
            case DSE:
                return !executeLoopCounter(inst.arg, false);
            case ISG:
                return !executeLoopCounter(inst.arg, true);
            case SF:
                setFlag(inst.arg, true);
                return false;
            case CF:
                setFlag(inst.arg, false);
                return false;
            case F_QUERY:
                return !queryFlag(inst.arg);
            case TEST:
                return !evaluateTest(inst.arg);
            default:
                return false;
        }
    }

    private void executeHyperbolic(boolean inverse, int trigKey) {
        if (s.flags[8]) {
            switch (trigKey) {
                case KEY_SIN:
                    if (inverse) Complex15C.asinh(s); else Complex15C.sinh(s);
                    break;
                case KEY_COS:
                    if (inverse) Complex15C.acosh(s); else Complex15C.cosh(s);
                    break;
                case KEY_TAN:
                    if (inverse) Complex15C.atanh(s); else Complex15C.tanh(s);
                    break;
                default: break;
            }
            return;
        }
        VoyagerBcd x = s.x.requireScalar();
        switch (trigKey) {
            case KEY_SIN:
                if (inverse) {
                    s.unaryReplaceScalar(x.asinh(), VoyagerBcd.ZERO, false);
                } else {
                    applyUnaryResult(x.sinhWithOverflow());
                }
                break;
            case KEY_COS:
                if (inverse) {
                    s.unaryReplaceScalar(x.acosh(), VoyagerBcd.ZERO, false);
                } else {
                    applyUnaryResult(x.coshWithOverflow());
                }
                break;
            case KEY_TAN:
                if (inverse) {
                    s.unaryReplaceScalar(x.atanh(), VoyagerBcd.ZERO, false);
                } else {
                    s.unaryReplaceScalar(x.tanh(), VoyagerBcd.ZERO, false);
                }
                break;
            default:
                break;
        }
    }

    private boolean executeSto(int target, boolean inProgramRun) {
        int resolved = (target == Program15C.TARGET_INDIRECT_I)
                ? s.resolveIndirectRegIndex() : target;
        if (resolved >= Program15C.TARGET_ALPHA_BASE && resolved < Program15C.TARGET_I) {
            return Matrix15C.accessViaR0R1(
                    s, resolved - Program15C.TARGET_ALPHA_BASE, true, inProgramRun);
        }
        s.writeRegister(resolved, s.x);
        s.stackLiftEnabled = true;
        return false;
    }

    private boolean executeRcl(int target, boolean inProgramRun) {
        int resolved = (target == Program15C.TARGET_INDIRECT_I)
                ? s.resolveIndirectRegIndex() : target;
        if (resolved >= Program15C.TARGET_ALPHA_BASE && resolved < Program15C.TARGET_I) {
            return Matrix15C.accessViaR0R1(
                    s, resolved - Program15C.TARGET_ALPHA_BASE, false, inProgramRun);
        }
        s.pushValue(s.readRegister(resolved), VoyagerBcd.ZERO);
        return false;
    }

    private void executeStoArith(int op, int target) {
        int resolved = (target == Program15C.TARGET_INDIRECT_I)
                ? s.resolveIndirectRegIndex() : target;
        if (resolved >= Program15C.TARGET_ALPHA_BASE && resolved < Program15C.TARGET_I) {
            throw new CalcErrorException(1);
        }
        VoyagerBcd xVal = s.x.requireScalar();
        VoyagerBcd cur = s.readRegister(resolved).requireScalar();
        VoyagerBcd.Result res = applyArithOp(cur, xVal, op);
        s.writeRegister(resolved, Value15C.scalar(res.value));
        s.stackLiftEnabled = true;
        setFlag9If(res.overflowed);
    }

    private void executeRclArith(int op, int target) {
        int resolved = (target == Program15C.TARGET_INDIRECT_I)
                ? s.resolveIndirectRegIndex() : target;
        if (resolved >= Program15C.TARGET_ALPHA_BASE && resolved < Program15C.TARGET_I) {
            throw new CalcErrorException(1);
        }
        VoyagerBcd xVal = s.x.requireScalar();
        VoyagerBcd cur = s.readRegister(resolved).requireScalar();
        VoyagerBcd.Result res = applyArithOp(xVal, cur, op);
        s.unaryReplaceScalar(res.value, s.imX, true);
        setFlag9If(res.overflowed);
    }

    private static VoyagerBcd.Result applyArithOp(VoyagerBcd lhs, VoyagerBcd rhs, int op) {
        switch (op) {
            case 0: return lhs.addWithOverflow(rhs);
            case 1: return lhs.subWithOverflow(rhs);
            case 2: return lhs.mulWithOverflow(rhs);
            case 3: return lhs.divWithOverflow(rhs);
            default: return new VoyagerBcd.Result(lhs, false);
        }
    }

    private void executeExchange(int target) {
        int resolved = (target == Program15C.TARGET_INDIRECT_I)
                ? s.resolveIndirectRegIndex() : target;
        if (resolved >= Program15C.TARGET_ALPHA_BASE && resolved < Program15C.TARGET_I) {
            int mIdx = resolved - Program15C.TARGET_ALPHA_BASE;
            State15C.MatrixObj m = s.matrices[mIdx];
            int r = read1BasedMatrixIndex(s.r0.requireScalar());
            int c = read1BasedMatrixIndex(s.r1.requireScalar());
            if (r < 1 || r > m.rows || c < 1 || c > m.cols) {
                throw new CalcErrorException(3);
            }
            int off = (r - 1) * m.cols + (c - 1);
            VoyagerBcd oldX = s.x.requireScalar();
            s.x = Value15C.scalar(m.data[off]);
            m.data[off] = oldX;
            m.isLu = false;
            if (s.flags[8]) {
                s.imX = VoyagerBcd.ZERO;
            }
            s.stackLiftEnabled = true;
            return;
        }
        Value15C curReg = s.readRegister(resolved);
        Value15C oldX = s.x;
        s.writeRegister(resolved, oldX);
        s.x = curReg;
        if (s.flags[8]) {
            s.imX = VoyagerBcd.ZERO;
        }
        s.stackLiftEnabled = true;
    }

    /** Executes DSE/ISG on {@code nnnnn.xxxyy}; returns {@code true} if next step runs, {@code false} to skip. */
    private boolean executeLoopCounter(int target, boolean isIsg) {
        int resolved = (target == Program15C.TARGET_INDIRECT_I)
                ? s.resolveIndirectRegIndex() : target;
        if (resolved >= Program15C.TARGET_ALPHA_BASE && resolved < Program15C.TARGET_I) {
            throw new CalcErrorException(1);
        }
        VoyagerBcd regVal = s.readRegister(resolved).requireScalar();
        long counter = regVal.intg().toBigDecimal().longValue();
        BigDecimal absFrac = regVal.abs().frac().toBigDecimal();
        int packed5 = absFrac.movePointRight(5).intValue();
        int limit = packed5 / 100;
        int step = packed5 % 100;
        if (step == 0) {
            step = 1;
        }
        long nextCounter = isIsg ? (counter + step) : (counter - step);
        BigDecimal nextValBd = BigDecimal.valueOf(nextCounter)
                .add((nextCounter < 0) ? absFrac.negate() : absFrac);
        s.writeRegister(resolved, Value15C.scalar(VoyagerBcd.fromBigDecimalResult(nextValBd).value));
        return isIsg ? (nextCounter <= limit) : (nextCounter > limit);
    }

    private void setFlag(int arg, boolean value) {
        int flag = (arg == Program15C.TARGET_I) ? resolveFlagIFromRegI() : arg;
        if (flag == 8) {
            if (value) {
                Complex15C.ensureComplexMode(s);
            } else {
                Complex15C.clearComplexMode(s);
            }
            return;
        }
        s.flags[flag] = value;
        if (flag == 9) {
            s.updateBlinkFlag();
        }
    }

    private boolean queryFlag(int arg) {
        int flag = (arg == Program15C.TARGET_I) ? resolveFlagIFromRegI() : arg;
        return s.flags[flag];
    }

    private boolean evaluateTest(int testCode) {
        switch (testCode) {
            case 0: // x != 0
                if (s.x.isMatrix()) return true;
                return !s.x.bcd.isZero() || (s.flags[8] && !s.imX.isZero());
            case 1: // x > 0
                return !s.x.isMatrix() && !s.x.bcd.isNegative() && !s.x.bcd.isZero();
            case 2: // x < 0
                return !s.x.isMatrix() && s.x.bcd.isNegative();
            case 3: // x >= 0
                return !s.x.isMatrix() && !s.x.bcd.isNegative();
            case 4: // x <= 0
                return !s.x.isMatrix() && (s.x.bcd.isNegative() || s.x.bcd.isZero());
            case 5: // x = y
                return valuesEqual(s.x, s.imX, s.y, s.imY);
            case 6: // x != y
                return !valuesEqual(s.x, s.imX, s.y, s.imY);
            case 7: // x > y
                return s.x.requireScalar().compareTo(s.y.requireScalar()) > 0;
            case 8: // x < y
                return s.x.requireScalar().compareTo(s.y.requireScalar()) < 0;
            case 9: // x >= y
                return s.x.requireScalar().compareTo(s.y.requireScalar()) >= 0;
            default:
                return false;
        }
    }

    private boolean valuesEqual(Value15C a, VoyagerBcd imA, Value15C b, VoyagerBcd imB) {
        if (a.isMatrix() || b.isMatrix()) {
            return a.isMatrix() && b.isMatrix() && a.matrixIdx == b.matrixIdx;
        }
        if (a.bcd.compareTo(b.bcd) != 0) {
            return false;
        }
        return !s.flags[8] || imA.compareTo(imB) == 0;
    }

    // -------------------------------------------------------------------------
    // SOLVE, Integrate, Program Execution & Subroutines
    // -------------------------------------------------------------------------

    private boolean runSolve(int labelTarget, boolean inProgramRun) {
        if (inSolve) {
            throw new CalcErrorException(7);
        }
        inSolve = true;
        try {
            int subPc = resolveJumpPc(labelTarget);
            boolean found = SolverIntegrator15C.solve(s, xVal -> evaluateUserSubroutine(subPc, xVal));
            if (!found && !inProgramRun) {
                throw new CalcErrorException(8);
            }
            return !found;
        } finally {
            inSolve = false;
        }
    }

    private void runIntegrate(int labelTarget) {
        if (inIntegrate) {
            throw new CalcErrorException(7);
        }
        inIntegrate = true;
        try {
            int subPc = resolveJumpPc(labelTarget);
            SolverIntegrator15C.integrate(s, xVal -> evaluateUserSubroutine(subPc, xVal));
        } finally {
            inIntegrate = false;
        }
    }

    private VoyagerBcd evaluateUserSubroutine(int startStep, VoyagerBcd xVal) {
        int savedPc = s.pc;
        int savedDepth = s.returnDepth;
        s.x = Value15C.scalar(xVal);
        s.y = s.x;
        s.z = s.x;
        s.t = s.x;
        if (s.flags[8]) {
            s.imX = VoyagerBcd.ZERO;
            s.imY = VoyagerBcd.ZERO;
            s.imZ = VoyagerBcd.ZERO;
            s.imT = VoyagerBcd.ZERO;
        }
        s.stackLiftEnabled = true;

        s.pc = startStep;
        int targetDepth = savedDepth;
        int safety = 0;
        try {
            while (safety++ < 500_000) {
                if (hasPendingKey()) {
                    dequeueKey();
                    notifyCallbackKeyDequeue();
                    return null;
                }
                if (s.pc <= 0 || s.pc > s.program.size()) {
                    break;
                }
                Program15C.Instruction inst = s.program.get(s.pc - 1);
                if (inst.kind == Program15C.Kind.G_KEY && inst.arg == KEY_GSB) { // RTN
                    if (s.returnDepth <= targetDepth) {
                        break;
                    }
                    s.pc = s.returnStack[--s.returnDepth];
                    continue;
                }
                if (inst.kind == Program15C.Kind.UNSHIFTED_KEY && inst.arg == KEY_RS) {
                    break;
                }
                boolean keepRunning = stepInstructionInProgram(inst, true);
                if (!keepRunning) {
                    break;
                }
            }
        } finally {
            s.pc = savedPc;
            s.returnDepth = savedDepth;
        }
        return s.x.requireScalar();
    }

    private void callSubroutineInteractive(int target) {
        int dest = resolveJumpPc(target);
        s.returnDepth = 0;
        s.pc = dest;
        executeProgramLoop();
    }

    private void stepSingleFromUi() {
        int size = s.program.size();
        if (size == 0) {
            showHoldPreview("000-      " + s.getStatusIndicators());
            return;
        }
        int nextStep = (s.pc >= size) ? 1 : (s.pc + 1);
        Program15C.Instruction inst = s.program.get(nextStep - 1);
        showHoldPreview(Program15C.formatPrgmStep(nextStep, inst) + s.getStatusIndicators());

        s.pc = nextStep;
        s.isProgramRunning = true;
        try {
            stepInstructionInProgram(inst, false);
        } finally {
            s.isProgramRunning = false;
            s.updateBlinkFlag();
        }
    }

    private void executeProgramLoop() {
        int size = s.program.size();
        if (size == 0) {
            return;
        }
        if (s.pc <= 0 || s.pc > size) {
            s.pc = 1;
        }
        s.isProgramRunning = true;
        s.updateBlinkFlag();
        long startNs = System.nanoTime();
        boolean runningBannerShown = false;

        try {
            while (true) {
                if (s.pc <= 0 || s.pc > s.program.size()) {
                    s.pc = 0;
                    break;
                }
                Program15C.Instruction inst = s.program.get(s.pc - 1);
                boolean keepGoing = stepInstructionInProgram(inst, false);
                if (!keepGoing) {
                    break;
                }
                if (hasPendingKey()) {
                    dequeueKey();
                    notifyCallbackKeyDequeue();
                    break;
                }
                if (!runningBannerShown
                        && (System.nanoTime() - startNs) >= RUNNING_DISPLAY_THRESHOLD_MS * 1_000_000L) {
                    emitLcd(VoyagerDisplay.formatRunning() + "00000000000");
                    runningBannerShown = true;
                }
            }
        } finally {
            s.isProgramRunning = false;
            s.updateBlinkFlag();
        }
    }

    private boolean stepInstructionInProgram(Program15C.Instruction inst, boolean insideSubEval) {
        if (inst.kind != Program15C.Kind.UNSHIFTED_KEY
                || (VoyagerKeys.keyToDigit(inst.arg) < 0
                        && inst.arg != KEY_DOT
                        && inst.arg != KEY_EEX
                        && !(inst.arg == KEY_CHS && s.entry.isActive()))) {
            commitActiveEntry();
        }

        switch (inst.kind) {
            case GTO:
                s.pc = resolveJumpPc(inst.arg);
                return s.pc != 0;
            case GSB:
                if (s.returnDepth >= State15C.RETURN_STACK_DEPTH) {
                    throw new CalcErrorException(5);
                }
                s.returnStack[s.returnDepth++] = (s.pc < s.program.size()) ? (s.pc + 1) : 0;
                s.pc = resolveJumpPc(inst.arg);
                return s.pc != 0;
            case SOLVE: {
                boolean skipNext = runSolve(inst.arg, true);
                return advancePcInProgram(skipNext ? 2 : 1);
            }
            case INTG:
                runIntegrate(inst.arg);
                return advancePcInProgram(1);
            case UNSHIFTED_KEY:
                if (inst.arg == KEY_RS) {
                    advancePcInProgram(1);
                    return false;
                }
                break;
            case F_KEY:
                if (inst.arg == KEY_RS) { // f PSE
                    boolean cont = advancePcInProgram(1);
                    if (!insideSubEval) {
                        pauseInterruptibly(s.formatLcd());
                    }
                    return cont;
                }
                break;
            case G_KEY:
                if (inst.arg == KEY_GSB) { // g RTN
                    if (s.returnDepth > 0) {
                        s.pc = s.returnStack[--s.returnDepth];
                        return s.pc != 0;
                    }
                    s.pc = 0;
                    return false;
                }
                if (inst.arg == KEY_DIV || inst.arg == KEY_MUL) { // g x<=y or g x=0
                    boolean cond = (inst.arg == KEY_MUL)
                            ? (!s.x.isMatrix() && s.x.bcd.isZero() && (!s.flags[8] || s.imX.isZero()))
                            : (s.x.requireScalar().compareTo(s.y.requireScalar()) <= 0);
                    return advancePcInProgram(cond ? 1 : 2);
                }
                break;
            default:
                break;
        }

        boolean skipNext = executeNonJumpInstruction(inst, true);
        return advancePcInProgram(skipNext ? 2 : 1);
    }

    private boolean advancePcInProgram(int steps) {
        int next = s.pc + steps;
        if (next > s.program.size()) {
            s.pc = 0;
            return false;
        }
        s.pc = next;
        return true;
    }

    private int resolveJumpPc(int target) {
        int labelToFind = target;
        if (target == Program15C.TARGET_I) {
            VoyagerBcd intI = s.regI.requireScalar().intg();
            if (intI.exponent >= 4) {
                throw new CalcErrorException(4);
            }
            int iVal = intI.toBigDecimal().intValue();
            if (iVal < 0) {
                int line = -iVal;
                if (line > s.program.size()) {
                    throw new CalcErrorException(4);
                }
                return line;
            }
            if (iVal > 24) {
                throw new CalcErrorException(4);
            }
            labelToFind = iVal;
        }
        List<Program15C.Instruction> list = s.program;
        int size = list.size();
        if (size == 0) {
            throw new CalcErrorException(4);
        }
        int start = Math.max(0, Math.min(s.pc, size));
        for (int offset = 0; offset < size; offset++) {
            int idx = (start + offset) % size;
            Program15C.Instruction inst = list.get(idx);
            if (inst.kind == Program15C.Kind.LBL && inst.arg == labelToFind) {
                return idx + 1;
            }
        }
        throw new CalcErrorException(4);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private void insertInstruction(Program15C.Instruction inst) {
        int byteDelta = s.getProgramRegisters() == 0
                ? 1
                : ((s.totalProgramBytes + inst.byteCost + 6) / 7) - s.getProgramRegisters();
        s.checkPoolDelta(byteDelta);
        s.program.add(s.pc, inst);
        s.totalProgramBytes += inst.byteCost;
        s.pc++;
    }

    private int resolveRegIRoundingDigit() {
        int idx = Math.abs(s.regI.requireScalar().intg().toBigDecimal().intValue());
        if (idx > 9) {
            throw new CalcErrorException(1);
        }
        return idx;
    }

    private int resolveFlagIFromRegI() {
        int idx = Math.abs(s.regI.requireScalar().intg().toBigDecimal().intValue());
        if (idx > 9) {
            throw new CalcErrorException(3);
        }
        return idx;
    }

    private int resolveMatrixArg(int arg) {
        int resolved = (arg == Program15C.TARGET_INDIRECT_I)
                ? s.resolveIndirectRegIndex() : arg;
        int m = resolved - Program15C.TARGET_ALPHA_BASE;
        if (m < 0 || m >= 5) {
            throw new CalcErrorException(11);
        }
        return m;
    }

    private int read1BasedMatrixIndex(VoyagerBcd v) {
        if (v.isNegative() || v.exponent >= 3) {
            throw new CalcErrorException(3);
        }
        return v.intg().toBigDecimal().intValue();
    }

    private void applyUnaryResult(VoyagerBcd.Result res) {
        s.unaryReplaceScalar(res.value, VoyagerBcd.ZERO, false);
        setFlag9If(res.overflowed);
    }

    private void applyBinaryResult(VoyagerBcd.Result res) {
        s.binaryDropScalar(res.value, VoyagerBcd.ZERO);
        setFlag9If(res.overflowed);
    }

    private void setFlag9If(boolean cond) {
        if (cond) {
            s.flags[9] = true;
            s.updateBlinkFlag();
        }
    }

    private static VoyagerBcd prngSeedToBcd(long seed10) {
        if (seed10 <= 0L) {
            return VoyagerBcd.ZERO;
        }
        return VoyagerBcd.fromBigDecimalResult(
                BigDecimal.valueOf(seed10).movePointLeft(10)).value;
    }
}
