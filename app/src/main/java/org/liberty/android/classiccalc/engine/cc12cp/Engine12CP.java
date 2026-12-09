package org.liberty.android.classiccalc.engine.cc12cp;

import java.util.Arrays;
import org.liberty.android.classiccalc.engine.cc12c.Financial12C;
import org.liberty.android.classiccalc.engine.voyager.AbstractVoyagerEngine;
import org.liberty.android.classiccalc.engine.voyager.CalcErrorException;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd;
import org.liberty.android.classiccalc.engine.voyager.VoyagerDisplay;
import org.liberty.android.classiccalc.engine.voyager.VoyagerKeys;
import org.liberty.android.classiccalc.engine.voyager.VoyagerNumberEntry;
import org.liberty.android.classiccalc.engine.voyager.VoyagerStats2Var;

import static org.liberty.android.classiccalc.engine.voyager.VoyagerKeys.*;

/**
 * 100% pure-Java, ROM-free implementation of the CC 12C Platinum Financial Calculator, supporting
 * RPN and chain-algebraic ({@code ALG}) execution with 13-level parentheses, deferred-commit
 * {@code UNDO} / single-digit backspace, up to 81 dynamic cash flows, and 399-step keystroke
 * programming.
 */
public final class Engine12CP extends AbstractVoyagerEngine {

    // 12C / 12CP named keys mapped onto the standard 40-key Voyager layout (0..39, row-major)
    public static final int KEY_N = 0;
    public static final int KEY_I = 1;
    public static final int KEY_PV = 2;
    public static final int KEY_PMT = 3;
    public static final int KEY_FV = 4;
    public static final int KEY_CHS = 5;

    public static final int KEY_YX = 10;
    public static final int KEY_INV = 11;
    public static final int KEY_PCT_T = 12;
    public static final int KEY_DELTA_PCT = 13;
    public static final int KEY_PCT = 14;
    public static final int KEY_EEX = 15;

    public static final int KEY_RS = 20;
    public static final int KEY_SST = 21;
    public static final int KEY_RDN = 22;
    public static final int KEY_XY = 23;
    public static final int KEY_CLX = 24;

    public static final int KEY_SIGMA_PLUS = 38;

    private final State12CP s = new State12CP();
    private final VoyagerStats2Var stats = new VoyagerStats2Var(1);

    public Engine12CP(String stateFilePath, Callback callback) {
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

    @Override
    public synchronized String swapDecimalSep() {
        s.commaDecimal = !s.commaDecimal;
        refreshAndEmitLcd();
        return currentLcd;
    }

    @Override
    public synchronized byte[] exportStateBytes() {
        s.entry.commit(s.stack);
        commitPendingUndoAction();
        return s.exportBytes();
    }

    @Override
    public synchronized String importStateBytes(byte[] snapshot) {
        clearKeyQueue();
        if (!s.importBytes(snapshot)) {
            s.reset();
            s.errorCode = CalcErrorException.PR_ERROR;
        }
        refreshAndEmitLcd();
        return currentLcd;
    }

    @Override
    protected void resetToCleanState() {
        s.reset();
    }

    @Override
    protected void showCorruptedStateError() {
        s.errorCode = CalcErrorException.PR_ERROR;
    }

    @Override
    protected boolean tryImportSerializedState(byte[] data) {
        return s.importBytes(data);
    }

    @Override
    protected String renderLcd() {
        return s.formatLcd();
    }

    @Override
    protected synchronized void processKey(int keyCode) {
        if (keyCode < 0 || keyCode >= 40 || keyCode == KEY_ON || keyCode == 35) {
            return;
        }

        // Any key dismisses an active error display without executing the key itself
        if (s.errorCode >= 0) {
            s.errorCode = -1;
            s.prefix = State12CP.Prefix.NONE;
            s.dateDisplayOverride = null;
            s.prevVoyagerKeyCode = -1;
            refreshAndEmitLcd();
            return;
        }

        if (s.dateDisplayOverride != null) {
            s.dateDisplayOverride = null;
        }

        try {
            if (s.prgmMode) {
                handleKeyInPrgmMode(keyCode);
            } else {
                handleKeyInRunMode(keyCode);
            }
        } catch (CalcErrorException e) {
            s.entry.cancel();
            s.prefix = State12CP.Prefix.NONE;
            s.gtoDigitsEntered = 0;
            s.gtoAccum = 0;
            s.gtoDotPending = false;
            s.errorCode = e.errorCode;
            s.dateDisplayOverride = null;
            s.clearUndo();
            if (!s.rpnMode) {
                s.alg.reset();
            }
        }
        s.prevVoyagerKeyCode = keyCode;
        refreshAndEmitLcd();
    }

    // -------------------------------------------------------------------------
    // Deferred UNDO & Undo History Management
    // -------------------------------------------------------------------------

    private void commitPendingUndoAction() {
        State12CP.PendingUndoAction action = s.pendingUndo;
        s.clearUndo();
        switch (action) {
            case CLEAR_REG:
                Arrays.fill(s.cfRegs, VoyagerBcd.ZERO);
                Arrays.fill(s.nj, 1);
                s.stack.reset();
                s.stack.stackLiftEnabled = false;
                s.alg.reset();
                s.tvmN = VoyagerBcd.ZERO;
                s.tvmI = VoyagerBcd.ZERO;
                s.tvmPv = VoyagerBcd.ZERO;
                s.tvmPmt = VoyagerBcd.ZERO;
                s.tvmFv = VoyagerBcd.ZERO;
                s.tvmSolveReady = false;
                s.pc = 0;
                break;
            case CLEAR_FIN:
                s.tvmN = VoyagerBcd.ZERO;
                s.tvmI = VoyagerBcd.ZERO;
                s.tvmPv = VoyagerBcd.ZERO;
                s.tvmPmt = VoyagerBcd.ZERO;
                s.tvmFv = VoyagerBcd.ZERO;
                Arrays.fill(s.nj, 1);
                s.tvmSolveReady = true;
                break;
            case CLEAR_SIGMA:
                for (int i = 1; i <= 6; i++) {
                    s.cfRegs[i] = VoyagerBcd.ZERO;
                }
                s.stack.reset();
                s.stack.stackLiftEnabled = false;
                s.alg.reset();
                break;
            case RESET_ALG_OP:
                s.alg.reset();
                break;
            case NONE:
            default:
                break;
        }
    }

    private void pushUndoRecord(
            boolean restoreEntry,
            VoyagerNumberEntry.Snapshot entrySnap,
            VoyagerBcd savedX,
            boolean savedLift,
            State12CP.PendingUndoAction pendingAction,
            Algebraic12CP.Snapshot algSnap) {
        if (s.undoStack.size() >= 14) {
            s.undoStack.remove(0);
        }
        s.undoStack.add(new State12CP.UndoRecord(
                restoreEntry, entrySnap, savedX, savedLift, pendingAction, algSnap));
        s.pendingUndo = pendingAction;
        s.undoIndicator = true;
    }

    private void performUndo() {
        if (s.undoStack.isEmpty()) {
            s.clearUndo();
            return;
        }
        State12CP.UndoRecord rec = s.undoStack.remove(s.undoStack.size() - 1);
        s.pendingUndo = State12CP.PendingUndoAction.NONE;
        if (!s.rpnMode && rec.algSnap != null) {
            s.alg.restoreSnapshot(rec.algSnap);
        }
        if (rec.restoreEntry) {
            s.entry.restoreSnapshot(rec.entrySnap, s.stack);
            s.stack.stackLiftEnabled = rec.savedStackLiftEnabled;
        } else {
            s.entry.cancel();
            s.stack.x = rec.savedX;
            s.stack.stackLiftEnabled = rec.savedStackLiftEnabled;
        }
        if (s.undoStack.isEmpty()) {
            s.undoIndicator = false;
        }
    }

    // -------------------------------------------------------------------------
    // Prefix Switching
    // -------------------------------------------------------------------------

    private boolean tryHandlePrefixSwitch(int keyCode) {
        if (keyCode == KEY_F) {
            s.prefix = State12CP.Prefix.F;
            return true;
        }
        if (keyCode == KEY_G) {
            s.prefix = (s.prefix == State12CP.Prefix.RCL)
                    ? State12CP.Prefix.RCL_G
                    : State12CP.Prefix.G;
            return true;
        }
        if (keyCode == KEY_STO) {
            if (s.prefix == State12CP.Prefix.G && !s.rpnMode && !s.prgmMode) {
                return false; // g ( in ALG mode
            }
            if (s.prefix == State12CP.Prefix.G && s.prgmMode) {
                return false; // g 44 in PRGM mode
            }
            s.prefix = State12CP.Prefix.STO;
            return true;
        }
        if (keyCode == KEY_RCL) {
            if (s.prefix == State12CP.Prefix.G && !s.rpnMode && !s.prgmMode) {
                return false; // g ) in ALG mode
            }
            if (s.prefix == State12CP.Prefix.G && s.prgmMode) {
                return false; // g 45 in PRGM mode
            }
            s.prefix = State12CP.Prefix.RCL;
            return true;
        }
        return false;
    }

    // -------------------------------------------------------------------------
    // RUN Mode Dispatch
    // -------------------------------------------------------------------------

    private void handleKeyInRunMode(int keyCode) {
        State12CP.Prefix cur = s.prefix;
        if (cur == State12CP.Prefix.NONE) {
            if (tryHandlePrefixSwitch(keyCode)) {
                return;
            }
            if (keyCode != KEY_CLX) {
                commitPendingUndoAction();
            }
            executeUnshiftedRun(keyCode);
            return;
        }

        if (cur == State12CP.Prefix.GTO) {
            handleRunGtoKey(keyCode);
            return;
        }

        if (tryHandlePrefixSwitch(keyCode)) {
            return;
        }

        if (cur == State12CP.Prefix.F) {
            s.prefix = State12CP.Prefix.NONE;
            executeFShiftedRun(keyCode);
            return;
        }
        if (cur == State12CP.Prefix.G) {
            s.prefix = State12CP.Prefix.NONE;
            executeGShiftedRun(keyCode);
            return;
        }
        if (cur == State12CP.Prefix.STO) {
            executeStoKey(keyCode, false);
            return;
        }
        if (cur == State12CP.Prefix.STO_DOT) {
            s.prefix = State12CP.Prefix.NONE;
            commitPendingUndoAction();
            s.entry.commit(s.stack);
            int d = keyToDigit(keyCode);
            if (d >= 0) {
                storeRegister(10 + d);
                s.tvmSolveReady = false;
            }
            return;
        }
        if (cur == State12CP.Prefix.STO_OP) {
            s.prefix = State12CP.Prefix.NONE;
            commitPendingUndoAction();
            s.entry.commit(s.stack);
            int d = keyToDigit(keyCode);
            if (d >= 0 && d <= 4) {
                applyStorageArith(s.stoArithOp, d);
            } else {
                throw new CalcErrorException(4);
            }
            return;
        }
        if (cur == State12CP.Prefix.RCL) {
            executeRclKey(keyCode, false);
            return;
        }
        if (cur == State12CP.Prefix.RCL_DOT) {
            s.prefix = State12CP.Prefix.NONE;
            commitPendingUndoAction();
            s.entry.commit(s.stack);
            int d = keyToDigit(keyCode);
            if (d >= 0) {
                recallRegister(10 + d);
                s.tvmSolveReady = false;
            }
            return;
        }
        if (cur == State12CP.Prefix.RCL_G) {
            s.prefix = State12CP.Prefix.NONE;
            commitPendingUndoAction();
            executeRclGKey(keyCode);
        }
    }

    private void handleRunGtoKey(int keyCode) {
        if (!s.gtoDotPending && s.gtoDigitsEntered == 0 && keyCode == KEY_DOT) {
            s.gtoDotPending = true;
            return;
        }
        int d = keyToDigit(keyCode);
        if (d < 0) {
            s.prefix = State12CP.Prefix.NONE;
            s.gtoDigitsEntered = 0;
            s.gtoAccum = 0;
            s.gtoDotPending = false;
            return;
        }
        s.gtoAccum = s.gtoAccum * 10 + d;
        s.gtoDigitsEntered++;
        if (s.gtoDigitsEntered >= 3) {
            int target = s.gtoAccum;
            s.prefix = State12CP.Prefix.NONE;
            s.gtoDigitsEntered = 0;
            s.gtoAccum = 0;
            s.gtoDotPending = false;
            if (target > s.totalSteps) {
                throw new CalcErrorException(4);
            }
            s.pc = target;
        }
    }

    private void executeUnshiftedRun(int keyCode) {
        int d = keyToDigit(keyCode);
        if (d >= 0) {
            s.tvmSolveReady = false;
            boolean wasActive = s.entry.isActive();
            if (!s.rpnMode) {
                s.alg.onNumberEntryStarted(s, wasActive);
            }
            s.entry.appendDigit(d, s.stack);
            return;
        }
        if (keyCode == KEY_DOT) {
            s.tvmSolveReady = false;
            boolean wasActive = s.entry.isActive();
            if (!s.rpnMode) {
                s.alg.onNumberEntryStarted(s, wasActive);
            }
            s.entry.appendDot(s.stack);
            return;
        }
        if (keyCode == KEY_EEX) {
            s.tvmSolveReady = false;
            boolean wasActive = s.entry.isActive();
            if (!s.rpnMode) {
                s.alg.onNumberEntryStarted(s, wasActive);
            }
            s.entry.activateEex(s.stack);
            return;
        }
        if (keyCode == KEY_CHS) {
            s.tvmSolveReady = false;
            if (s.entry.isActive()) {
                s.entry.toggleChs(s.stack);
            } else {
                s.stack.x = s.stack.x.negate();
                if (s.rpnMode) {
                    s.stack.stackLiftEnabled = true;
                }
            }
            return;
        }

        if (keyCode == KEY_CLX) {
            handleClxOrNonEntryBackspace();
            return;
        }

        boolean wasEntering = s.entry.commit(s.stack);

        if (keyCode >= KEY_N && keyCode <= KEY_FV) {
            int idx = keyCode - KEY_N;
            if (s.tvmSolveReady) {
                Financial12C.solveTvm(s, idx);
                if (!s.rpnMode) {
                    s.alg.afterUnaryOp(s, false);
                }
            } else {
                storeTvmRegister(idx, s.stack.x);
                s.tvmSolveReady = true;
                s.stack.stackLiftEnabled = false;
                if (!s.rpnMode) {
                    s.alg.onValueLoadedIntoX();
                }
            }
            return;
        }

        s.tvmSolveReady = false;

        switch (keyCode) {
            case KEY_ADD:
                handleBinaryKey(Algebraic12CP.OP_ADD, s.stack.y.add(s.stack.x));
                break;
            case KEY_SUB:
                handleBinaryKey(Algebraic12CP.OP_SUB, s.stack.y.sub(s.stack.x));
                break;
            case KEY_MUL:
                handleBinaryKey(Algebraic12CP.OP_MUL, s.stack.y.mul(s.stack.x));
                break;
            case KEY_DIV:
                handleBinaryKey(Algebraic12CP.OP_DIV, s.stack.y.div(s.stack.x));
                break;
            case KEY_YX:
                if (s.rpnMode) {
                    s.stack.binaryDrop(s.stack.y.pow(s.stack.x));
                } else {
                    s.alg.applyBinaryOp(s, Algebraic12CP.OP_POW);
                }
                break;
            case KEY_INV:
                applyUnaryOp(s.stack.x.reciprocal());
                break;
            case KEY_PCT_T:
                if (!s.rpnMode) {
                    s.alg.evaluateEquals(s);
                }
                if (s.stack.y.isZero()) {
                    throw new CalcErrorException(0);
                }
                s.stack.percentReplace(VoyagerBcd.HUNDRED.mul(s.stack.x).div(s.stack.y));
                if (!s.rpnMode) {
                    s.alg.afterUnaryOp(s, true);
                }
                break;
            case KEY_DELTA_PCT:
                if (!s.rpnMode) {
                    s.alg.evaluateEquals(s);
                }
                if (s.stack.y.isZero()) {
                    throw new CalcErrorException(0);
                }
                s.stack.percentReplace(
                        VoyagerBcd.HUNDRED.mul(s.stack.x.sub(s.stack.y)).div(s.stack.y));
                if (!s.rpnMode) {
                    s.alg.afterUnaryOp(s, true);
                }
                break;
            case KEY_PCT:
                if (s.rpnMode) {
                    s.stack.percentReplace(s.stack.y.mul(s.stack.x).div(VoyagerBcd.HUNDRED));
                } else {
                    s.alg.applyPercent(s);
                }
                break;
            case KEY_ENTER:
                if (s.rpnMode) {
                    s.stack.enter();
                } else {
                    s.stack.lstX = s.stack.x;
                    s.alg.evaluateEquals(s);
                }
                break;
            case KEY_XY:
                s.stack.swapXY();
                if (!s.rpnMode) {
                    s.alg.onValueLoadedIntoX();
                }
                break;
            case KEY_RDN:
                s.stack.rollDown();
                if (!s.rpnMode) {
                    s.alg.onValueLoadedIntoX();
                }
                break;
            case KEY_SIGMA_PLUS:
                if (!s.rpnMode && s.prevVoyagerKeyCode == KEY_ENTER) {
                    s.stack.liftUnconditionally();
                }
                stats.accumulate(s.stack, s.cfRegs, 1);
                if (!s.rpnMode) {
                    s.alg.resetAfterSpecialOp(s);
                }
                break;
            case KEY_RS:
                executeProgramLoop();
                break;
            case KEY_SST: {
                int nextStep = (s.pc >= s.totalSteps) ? 0 : (s.pc + 1);
                if (nextStep == 0) {
                    nextStep = 1;
                }
                int op = s.program[nextStep];
                String preview = Program12CP.formatPrgmStep(nextStep, op, s.commaDecimal)
                        + VoyagerDisplay.buildIndicators12CP(
                                false, false, s.rpnMode, !s.rpnMode,
                                !s.rpnMode && s.alg.hasOpenParens(),
                                false, false, s.beginMode, s.dmyMode,
                                s.compoundOddPeriodC, false);
                showHoldPreview(preview);
                if (s.totalSteps >= 1) {
                    s.pc = nextStep;
                    if (Program12CP.decodeGtoTarget(op) >= 0) {
                        executeSingleProgramStep();
                    } else if ((op & 0xff) == 114 || (op & 0xff) == 115) {
                        executeSingleProgramStep();
                    } else if ((op & 0xff) == Program12CP.LOW_PSE) {
                        s.entry.commit(s.stack);
                        s.tvmSolveReady = false;
                        pauseInterruptibly(s.formatLcd());
                    } else if ((op & 0xff) != Program12CP.LOW_R_S) {
                        executeStandardProgramOpcode(op);
                    }
                }
                break;
            }
            default:
                if (wasEntering) {
                    s.stack.stackLiftEnabled = true;
                }
                break;
        }
    }

    private void handleBinaryKey(int algOp, VoyagerBcd rpnResult) {
        if (s.rpnMode) {
            s.stack.binaryDrop(rpnResult);
        } else {
            s.alg.applyBinaryOp(s, algOp);
        }
    }

    private void applyUnaryOp(VoyagerBcd result) {
        if (s.rpnMode) {
            s.stack.unaryReplace(result);
        } else {
            s.stack.x = result;
            s.alg.afterUnaryOp(s, false);
        }
    }

    private void handleClxOrNonEntryBackspace() {
        boolean wasActive = s.entry.isActive();
        if (wasActive) {
            VoyagerNumberEntry.Snapshot entrySnap = s.entry.captureSnapshot();
            boolean prevLift = s.stack.stackLiftEnabled;
            Algebraic12CP.Snapshot algSnap = s.alg.captureSnapshot();
            s.entry.cancel();
            s.stack.x = VoyagerBcd.ZERO;
            s.stack.stackLiftEnabled = false;
            pushUndoRecord(true, entrySnap, VoyagerBcd.ZERO, prevLift,
                    State12CP.PendingUndoAction.NONE, algSnap);
            return;
        }
        VoyagerBcd savedX = s.stack.x;
        boolean prevLift = s.stack.stackLiftEnabled;
        Algebraic12CP.Snapshot algSnap = s.alg.captureSnapshot();
        boolean needsUndo = !savedX.isZero()
                || (!s.rpnMode && (s.alg.exprState == Algebraic12CP.STATE_AFTER_OP
                        || s.alg.hasOpenParens()));
        if (s.undoStack.isEmpty() && needsUndo) {
            State12CP.PendingUndoAction action = (!s.rpnMode
                    && (s.alg.exprState == Algebraic12CP.STATE_AFTER_OP || s.alg.hasOpenParens()))
                    ? State12CP.PendingUndoAction.RESET_ALG_OP
                    : State12CP.PendingUndoAction.NONE;
            pushUndoRecord(false, null, savedX, prevLift, action, algSnap);
        } else {
            commitPendingUndoAction();
        }
        s.stack.clx();
    }

    private void executeFShiftedRun(int keyCode) {
        if (keyCode == KEY_ENTER) { // f PREFIX (hold preview)
            commitPendingUndoAction();
            s.entry.commit(s.stack);
            String rawMantissa = s.stack.x.toMantissaString10();
            showHoldPreview(rawMantissa + s.getStatusIndicators());
            return;
        }

        // Deferred UNDO clear commands
        if (keyCode == KEY_CLX) { // f CLEAR REG
            if (s.prevVoyagerKeyCode == KEY_CLX && s.pendingUndo == State12CP.PendingUndoAction.CLEAR_REG) {
                return;
            }
            commitPendingUndoAction();
            s.entry.commit(s.stack);
            VoyagerBcd savedX = s.stack.x;
            boolean savedLift = s.stack.stackLiftEnabled;
            Algebraic12CP.Snapshot algSnap = s.alg.captureSnapshot();
            s.stack.x = VoyagerBcd.ZERO;
            s.stack.stackLiftEnabled = false;
            s.alg.parenDepth = 0; // visually clear paren indicator while undo is armed
            pushUndoRecord(false, null, savedX, savedLift,
                    State12CP.PendingUndoAction.CLEAR_REG, algSnap);
            s.tvmSolveReady = false;
            return;
        }
        if (keyCode == KEY_XY) { // f CLEAR FIN
            if (s.prevVoyagerKeyCode == KEY_XY && s.pendingUndo == State12CP.PendingUndoAction.CLEAR_FIN) {
                return;
            }
            commitPendingUndoAction();
            s.entry.commit(s.stack);
            VoyagerBcd savedX = s.stack.x;
            boolean savedLift = s.stack.stackLiftEnabled;
            Algebraic12CP.Snapshot algSnap = s.alg.captureSnapshot();
            pushUndoRecord(false, null, savedX, savedLift,
                    State12CP.PendingUndoAction.CLEAR_FIN, algSnap);
            s.tvmSolveReady = false;
            return;
        }
        if (keyCode == KEY_SST) { // f CLEAR Σ
            if (s.prevVoyagerKeyCode == KEY_SST && s.pendingUndo == State12CP.PendingUndoAction.CLEAR_SIGMA) {
                return;
            }
            commitPendingUndoAction();
            s.entry.commit(s.stack);
            VoyagerBcd savedX = s.stack.x;
            boolean savedLift = s.stack.stackLiftEnabled;
            Algebraic12CP.Snapshot algSnap = s.alg.captureSnapshot();
            s.stack.x = VoyagerBcd.ZERO;
            s.stack.stackLiftEnabled = false;
            s.alg.parenDepth = 0;
            pushUndoRecord(false, null, savedX, savedLift,
                    State12CP.PendingUndoAction.CLEAR_SIGMA, algSnap);
            s.tvmSolveReady = false;
            return;
        }

        commitPendingUndoAction();

        int d = keyToDigit(keyCode);
        if (d >= 0) {
            s.entry.commit(s.stack);
            s.sciMode = false;
            s.fixDigits = d;
            s.tvmSolveReady = false;
            return;
        }
        if (keyCode == KEY_DOT) {
            s.entry.commit(s.stack);
            s.sciMode = true;
            s.tvmSolveReady = false;
            return;
        }
        if (keyCode == KEY_RDN) { // f CLEAR PRGM in RUN mode -> resets PC = 000
            s.entry.commit(s.stack);
            s.pc = 0;
            return;
        }
        if (keyCode == KEY_RS) { // f P/R
            s.entry.commit(s.stack);
            s.prgmMode = true;
            return;
        }
        if (keyCode == KEY_CHS) { // f RPN
            s.entry.commit(s.stack);
            s.rpnMode = true;
            s.alg.reset();
            s.stack.stackLiftEnabled = true;
            s.stack.lstX = VoyagerBcd.ZERO;
            s.tvmSolveReady = false;
            return;
        }
        if (keyCode == KEY_EEX) { // f ALG
            s.entry.commit(s.stack);
            s.rpnMode = false;
            s.alg.reset();
            s.stack.stackLiftEnabled = true;
            s.stack.lstX = VoyagerBcd.ZERO;
            s.tvmSolveReady = false;
            return;
        }

        s.entry.commit(s.stack);
        switch (keyCode) {
            case KEY_N:
                Financial12C.amortize(s);
                if (!s.rpnMode) s.alg.resetAfterSpecialOp(s);
                return;
            case KEY_I:
                Financial12C.computeSimpleInterest(s);
                if (!s.rpnMode) s.alg.resetAfterSpecialOp(s);
                break;
            case KEY_PV:
                Financial12C.solveNpv(s);
                if (!s.rpnMode) s.alg.resetAfterSpecialOp(s);
                break;
            case KEY_PMT:
                s.stack.x = s.stack.x.roundToDisplay(s.sciMode, s.fixDigits, true);
                s.stack.stackLiftEnabled = true;
                if (!s.rpnMode) s.alg.afterUnaryOp(s, true);
                break;
            case KEY_FV:
                Financial12C.solveIrr(s, false);
                if (!s.rpnMode) s.alg.resetAfterSpecialOp(s);
                break;
            case KEY_YX:
                Financial12C.bondPrice(s);
                if (!s.rpnMode) s.alg.resetAfterSpecialOp(s);
                break;
            case KEY_INV:
                Financial12C.bondYtm(s);
                if (!s.rpnMode) s.alg.resetAfterSpecialOp(s);
                break;
            case KEY_PCT_T:
                Financial12C.depreciation(s, 0);
                if (!s.rpnMode) s.alg.resetAfterSpecialOp(s);
                break;
            case KEY_DELTA_PCT:
                Financial12C.depreciation(s, 1);
                if (!s.rpnMode) s.alg.resetAfterSpecialOp(s);
                break;
            case KEY_PCT:
                Financial12C.depreciation(s, 2);
                if (!s.rpnMode) s.alg.resetAfterSpecialOp(s);
                break;
            default:
                break;
        }
        s.tvmSolveReady = false;
    }

    private void executeGShiftedRun(int keyCode) {
        if (keyCode == KEY_DIV) { // g UNDO
            performUndo();
            return;
        }
        if (keyCode == KEY_SUB) { // g <- backspace
            if (s.pendingUndo != State12CP.PendingUndoAction.NONE) {
                commitPendingUndoAction();
            }
            if (s.entry.isActive()) {
                VoyagerNumberEntry.Snapshot snap = s.entry.captureSnapshot();
                boolean prevLift = s.stack.stackLiftEnabled;
                Algebraic12CP.Snapshot algSnap = s.alg.captureSnapshot();
                s.entry.backspace12CP(s.stack);
                pushUndoRecord(true, snap, VoyagerBcd.ZERO, prevLift,
                        State12CP.PendingUndoAction.NONE, algSnap);
            } else {
                handleClxOrNonEntryBackspace();
            }
            return;
        }

        commitPendingUndoAction();

        if (keyCode == KEY_9) { // g MEM (hold preview)
            s.entry.commit(s.stack);
            String mem = VoyagerDisplay.formatMemoryStatus12CP(
                    s.totalSteps, s.getAvailableRegisters());
            showHoldPreview(mem + s.getStatusIndicators());
            return;
        }
        if (keyCode == KEY_SST) { // g BST in RUN mode
            s.entry.commit(s.stack);
            int target = s.pc;
            if (target > 0) {
                s.pc = target - 1;
            }
            int op = target > 0 ? s.program[target] : Program12CP.OPCODE_GTO_000;
            String preview = Program12CP.formatPrgmStep(target, op, s.commaDecimal)
                    + VoyagerDisplay.buildIndicators12CP(
                            false, false, s.rpnMode, !s.rpnMode,
                            !s.rpnMode && s.alg.hasOpenParens(),
                            false, false, s.beginMode, s.dmyMode,
                            s.compoundOddPeriodC, false);
            showHoldPreview(preview);
            return;
        }
        if (keyCode == KEY_RDN) { // g GTO
            s.entry.commit(s.stack);
            s.prefix = State12CP.Prefix.GTO;
            s.gtoDigitsEntered = 0;
            s.gtoAccum = 0;
            s.gtoDotPending = false;
            return;
        }

        s.entry.commit(s.stack);
        switch (keyCode) {
            case KEY_N: // g 12x
                s.stack.unaryReplace(s.stack.x.mul(VoyagerBcd.fromLong(12L)));
                s.tvmN = s.stack.x;
                s.stack.stackLiftEnabled = false;
                s.tvmSolveReady = true;
                return;
            case KEY_I: // g 12/
                s.stack.unaryReplace(s.stack.x.div(VoyagerBcd.fromLong(12L)));
                s.tvmI = s.stack.x;
                s.stack.stackLiftEnabled = false;
                s.tvmSolveReady = true;
                return;
            case KEY_PV:
                Financial12C.storeCf0(s);
                break;
            case KEY_PMT:
                Financial12C.storeCfj(s);
                break;
            case KEY_FV:
                Financial12C.storeNj(s);
                break;
            case KEY_CHS:
                Financial12C.addDaysToDate(s);
                if (!s.rpnMode) s.alg.resetAfterSpecialOp(s);
                break;
            case KEY_7:
                s.beginMode = true;
                s.tvmSolveReady = true;
                return;
            case KEY_8:
                s.beginMode = false;
                s.tvmSolveReady = true;
                return;
            case KEY_MUL: // g x^2
                applyUnaryOp(s.stack.x.square());
                break;
            case KEY_YX:
                applyUnaryOp(s.stack.x.sqrt());
                break;
            case KEY_INV:
                applyUnaryOp(s.stack.x.exp());
                break;
            case KEY_PCT_T:
                applyUnaryOp(s.stack.x.ln());
                break;
            case KEY_DELTA_PCT:
                applyUnaryOp(s.stack.x.frac());
                break;
            case KEY_PCT:
                applyUnaryOp(s.stack.x.intg());
                break;
            case KEY_EEX:
                Financial12C.deltaDays(s);
                if (!s.rpnMode) s.alg.resetAfterSpecialOp(s);
                break;
            case KEY_4:
                s.dmyMode = true;
                return;
            case KEY_5:
                s.dmyMode = false;
                return;
            case KEY_6:
                stats.computeWeightedMean(s.stack, s.cfRegs);
                if (!s.rpnMode) s.alg.resetAfterSpecialOp(s);
                break;
            case KEY_RS:
                pauseInterruptibly(s.formatLcd());
                break;
            case KEY_ENTER:
                if (s.rpnMode) {
                    s.stack.enter();
                } else {
                    s.alg.evaluateEquals(s);
                }
                break;
            case KEY_ADD: // g LSTx
                s.stack.recallLstX();
                if (!s.rpnMode) {
                    s.alg.onValueLoadedIntoX();
                }
                break;
            case KEY_STO: // g ( in ALG, plain STO in RPN
                if (!s.rpnMode) {
                    s.alg.openParen(s);
                } else {
                    s.prefix = State12CP.Prefix.STO;
                }
                return;
            case KEY_RCL: // g ) in ALG, plain RCL in RPN
                if (!s.rpnMode) {
                    s.alg.closeParen(s);
                } else {
                    s.prefix = State12CP.Prefix.RCL;
                }
                return;
            case KEY_1:
                stats.computeRegressionEstimate(s.stack, s.cfRegs, false);
                if (!s.rpnMode) s.alg.resetAfterSpecialOp(s);
                break;
            case KEY_2:
                stats.computeRegressionEstimate(s.stack, s.cfRegs, true);
                if (!s.rpnMode) s.alg.resetAfterSpecialOp(s);
                break;
            case KEY_3:
                applyUnaryOp(s.stack.x.factorial());
                break;
            case KEY_0:
                stats.computeMean(s.stack, s.cfRegs);
                if (!s.rpnMode) s.alg.resetAfterSpecialOp(s);
                break;
            case KEY_DOT:
                stats.computeStdDev(s.stack, s.cfRegs);
                if (!s.rpnMode) s.alg.resetAfterSpecialOp(s);
                break;
            case KEY_SIGMA_PLUS:
                stats.accumulate(s.stack, s.cfRegs, -1);
                if (!s.rpnMode) s.alg.resetAfterSpecialOp(s);
                break;
            default:
                break;
        }
        s.tvmSolveReady = false;
    }

    private void executeStoKey(int keyCode, boolean inPrgm) {
        if (keyCode == KEY_DOT) {
            s.prefix = State12CP.Prefix.STO_DOT;
            return;
        }
        if (keyCode == KEY_ADD || keyCode == KEY_SUB || keyCode == KEY_MUL || keyCode == KEY_DIV) {
            s.stoArithOp = (keyCode == KEY_ADD) ? 0 : (keyCode == KEY_SUB ? 1 : (keyCode == KEY_MUL ? 2 : 3));
            s.prefix = State12CP.Prefix.STO_OP;
            return;
        }
        s.prefix = State12CP.Prefix.NONE;
        if (keyCode == KEY_EEX) {
            if (!inPrgm) {
                commitPendingUndoAction();
            }
            s.entry.commit(s.stack);
            s.compoundOddPeriodC = !s.compoundOddPeriodC;
            if (!inPrgm) {
                s.tvmSolveReady = false;
            }
            return;
        }
        if (inPrgm) {
            recordStoDirectPrgm(keyCode);
            return;
        }
        commitPendingUndoAction();
        s.entry.commit(s.stack);
        if (keyCode >= KEY_N && keyCode <= KEY_FV) {
            storeTvmRegister(keyCode - KEY_N, s.stack.x);
            s.tvmSolveReady = true;
            return;
        }
        int d = keyToDigit(keyCode);
        if (d >= 0) {
            storeRegister(d);
            s.tvmSolveReady = false;
        }
    }

    private void executeRclKey(int keyCode, boolean inPrgm) {
        if (keyCode == KEY_DOT) {
            s.prefix = State12CP.Prefix.RCL_DOT;
            return;
        }
        if (keyCode == KEY_G) {
            s.prefix = State12CP.Prefix.RCL_G;
            return;
        }
        s.prefix = State12CP.Prefix.NONE;
        if (inPrgm) {
            recordRclDirectPrgm(keyCode);
            return;
        }
        commitPendingUndoAction();
        s.entry.commit(s.stack);
        s.tvmSolveReady = false;
        if (keyCode >= KEY_N && keyCode <= KEY_FV) {
            s.stack.push(getTvmRegister(keyCode - KEY_N));
            if (!s.rpnMode) s.alg.onValueLoadedIntoX();
            return;
        }
        int d = keyToDigit(keyCode);
        if (d >= 0) {
            recallRegister(d);
        }
    }

    private void executeRclGKey(int keyCode) {
        s.entry.commit(s.stack);
        s.tvmSolveReady = false;
        switch (keyCode) {
            case KEY_N:
                s.stack.push(s.tvmN.div(VoyagerBcd.fromLong(12L)));
                break;
            case KEY_I:
                s.stack.push(s.tvmI.mul(VoyagerBcd.fromLong(12L)));
                break;
            case KEY_PMT:
                Financial12C.recallCfj(s);
                break;
            case KEY_FV:
                Financial12C.recallNj(s);
                break;
            case KEY_RS:
                Financial12C.solveIrr(s, true);
                break;
            default:
                return;
        }
        if (!s.rpnMode) {
            s.alg.onValueLoadedIntoX();
        }
    }

    private void storeRegister(int regIdx) {
        if (regIdx < 0 || regIdx >= State12CP.MAX_REGS) {
            throw new CalcErrorException(6);
        }
        s.cfRegs[regIdx] = s.stack.x;
        s.stack.stackLiftEnabled = true;
    }

    private void recallRegister(int regIdx) {
        if (regIdx < 0 || regIdx >= State12CP.MAX_REGS) {
            throw new CalcErrorException(6);
        }
        s.stack.push(s.cfRegs[regIdx]);
        if (!s.rpnMode) {
            s.alg.onValueLoadedIntoX();
        }
    }

    private void applyStorageArith(int op, int regIdx) {
        if (regIdx < 0 || regIdx > 4) {
            throw new CalcErrorException(4);
        }
        s.entry.commit(s.stack);
        s.tvmSolveReady = false;
        s.cfRegs[regIdx] = Financial12C.applyRegisterArithmetic(s.cfRegs[regIdx], op, s.stack.x);
        s.stack.stackLiftEnabled = true;
    }

    private void storeTvmRegister(int idx, VoyagerBcd val) {
        switch (idx) {
            case 0: s.tvmN = val; break;
            case 1: s.tvmI = val; break;
            case 2: s.tvmPv = val; break;
            case 3: s.tvmPmt = val; break;
            case 4: s.tvmFv = val; break;
            default: break;
        }
    }

    private VoyagerBcd getTvmRegister(int idx) {
        switch (idx) {
            case 0: return s.tvmN;
            case 1: return s.tvmI;
            case 2: return s.tvmPv;
            case 3: return s.tvmPmt;
            case 4: return s.tvmFv;
            default: return VoyagerBcd.ZERO;
        }
    }

    // -------------------------------------------------------------------------
    // PRGM Mode Recording & Editing
    // -------------------------------------------------------------------------

    private void handleKeyInPrgmMode(int keyCode) {
        State12CP.Prefix cur = s.prefix;

        if (cur == State12CP.Prefix.GTO) {
            if (!s.gtoDotPending && s.gtoDigitsEntered == 0 && keyCode == KEY_DOT) {
                s.gtoDotPending = true;
                return;
            }
            int d = keyToDigit(keyCode);
            if (d < 0) {
                s.prefix = State12CP.Prefix.NONE;
                s.gtoDigitsEntered = 0;
                s.gtoAccum = 0;
                s.gtoDotPending = false;
                return;
            }
            s.gtoAccum = s.gtoAccum * 10 + d;
            s.gtoDigitsEntered++;
            if (s.gtoDigitsEntered >= 3) {
                int target = s.gtoAccum;
                boolean isDot = s.gtoDotPending;
                s.prefix = State12CP.Prefix.NONE;
                s.gtoDigitsEntered = 0;
                s.gtoAccum = 0;
                s.gtoDotPending = false;
                if (isDot) {
                    if (target > s.totalSteps) {
                        throw new CalcErrorException(4);
                    }
                    s.pc = target;
                } else {
                    if (target >= 400) {
                        throw new CalcErrorException(4);
                    }
                    recordStep(Program12CP.encodeGto(target));
                }
            }
            return;
        }

        if (tryHandlePrefixSwitch(keyCode)) {
            return;
        }

        if (cur == State12CP.Prefix.F) {
            s.prefix = State12CP.Prefix.NONE;
            handleFPrgm(keyCode);
            return;
        }
        if (cur == State12CP.Prefix.G) {
            s.prefix = State12CP.Prefix.NONE;
            handleGPrgm(keyCode);
            return;
        }
        if (cur == State12CP.Prefix.STO) {
            executeStoKey(keyCode, true);
            return;
        }
        if (cur == State12CP.Prefix.STO_DOT) {
            s.prefix = State12CP.Prefix.NONE;
            int d = keyToDigit(keyCode);
            if (d >= 0) {
                recordStep(Program12CP.encodeDirectReg(true, 10 + d));
            }
            return;
        }
        if (cur == State12CP.Prefix.STO_OP) {
            s.prefix = State12CP.Prefix.NONE;
            int d = keyToDigit(keyCode);
            if (d >= 0 && d <= 4) {
                recordStep(Program12CP.encodeStoArith(s.stoArithOp, d));
            } else {
                throw new CalcErrorException(4);
            }
            return;
        }
        if (cur == State12CP.Prefix.RCL) {
            executeRclKey(keyCode, true);
            return;
        }
        if (cur == State12CP.Prefix.RCL_DOT) {
            s.prefix = State12CP.Prefix.NONE;
            int d = keyToDigit(keyCode);
            if (d >= 0) {
                recordStep(Program12CP.encodeDirectReg(false, 10 + d));
            }
            return;
        }
        if (cur == State12CP.Prefix.RCL_G) {
            s.prefix = State12CP.Prefix.NONE;
            switch (keyCode) {
                case KEY_N: recordStep(Program12CP.encodeRclG(Program12CP.REG_OP_G_12X)); break;
                case KEY_I: recordStep(Program12CP.encodeRclG(Program12CP.REG_OP_G_12DIV)); break;
                case KEY_PMT: recordStep(Program12CP.encodeRclG(Program12CP.REG_OP_G_CFJ)); break;
                case KEY_FV: recordStep(Program12CP.encodeRclG(Program12CP.REG_OP_G_NJ)); break;
                case KEY_RS: recordStep(Program12CP.encodeRclG(Program12CP.REG_OP_G_RS)); break;
                default: break;
            }
            return;
        }

        if (keyCode == KEY_SST) {
            s.pc = (s.pc >= s.totalSteps) ? 0 : (s.pc + 1);
            return;
        }
        int voyCode = toVoyagerRowColCode(keyCode);
        if (voyCode >= 0) {
            recordStep(Program12CP.encodeUnshifted(voyCode));
        }
    }

    private void handleFPrgm(int keyCode) {
        if (keyCode == KEY_RS) { // exit PRGM
            s.prgmMode = false;
            s.pc = 0;
            return;
        }
        if (keyCode == KEY_RDN) { // f CLEAR PRGM
            s.clearProgramMemory();
            return;
        }
        if (keyCode == KEY_ENTER) { // f PREFIX not programmable
            return;
        }
        int d = keyToDigit(keyCode);
        if (d >= 0) {
            recordStep(Program12CP.encodeFDigit(d));
            return;
        }
        if (keyCode == KEY_DOT) {
            recordStep(Program12CP.encodeFDot());
            return;
        }
        int voyCode = toVoyagerRowColCode(keyCode);
        if (voyCode >= 11 && voyCode <= 35) {
            recordStep(Program12CP.encodeFCode(voyCode));
        }
    }

    private void handleGPrgm(int keyCode) {
        switch (keyCode) {
            case KEY_9: { // g MEM preview in PRGM mode
                String mem = VoyagerDisplay.formatMemoryStatus12CP(
                        s.totalSteps, s.getAvailableRegisters());
                showHoldPreview(mem + s.getStatusIndicators());
                return;
            }
            case KEY_SST: // g BST
                s.pc = (s.pc > 0) ? (s.pc - 1) : s.totalSteps;
                return;
            case KEY_RDN: // g GTO
                s.prefix = State12CP.Prefix.GTO;
                s.gtoDigitsEntered = 0;
                s.gtoAccum = 0;
                s.gtoDotPending = false;
                return;
            case KEY_DIV: // g UNDO
            case KEY_SUB: // g <-
                return;
            case KEY_4: // g D.MY executes immediately
                s.dmyMode = true;
                return;
            case KEY_5: // g M.DY executes immediately
                s.dmyMode = false;
                return;
            default:
                break;
        }
        int voyCode = toVoyagerRowColCode(keyCode);
        if (voyCode >= 0) {
            recordStep(Program12CP.encodeGCode(voyCode));
        }
    }

    private void recordStoDirectPrgm(int keyCode) {
        int d = keyToDigit(keyCode);
        if (d >= 0) {
            recordStep(Program12CP.encodeDirectReg(true, d));
            return;
        }
        if (keyCode >= KEY_N && keyCode <= KEY_FV) {
            recordStep(Program12CP.encodeTvmReg(true, keyCode - KEY_N));
        }
    }

    private void recordRclDirectPrgm(int keyCode) {
        int d = keyToDigit(keyCode);
        if (d >= 0) {
            recordStep(Program12CP.encodeDirectReg(false, d));
            return;
        }
        if (keyCode >= KEY_N && keyCode <= KEY_FV) {
            recordStep(Program12CP.encodeTvmReg(false, keyCode - KEY_N));
        }
    }

    private void recordStep(int opcode) {
        if (s.pc >= State12CP.MAX_STEPS) {
            s.pc = 0;
            throw new CalcErrorException(4);
        }
        int nextStep = s.pc + 1;
        s.ensureProgramStepAllocated(nextStep);
        s.program[nextStep] = opcode & 0xffff;
        s.pc = nextStep;
    }

    // -------------------------------------------------------------------------
    // R/S Program Execution Loop
    // -------------------------------------------------------------------------

    private void executeProgramLoop() {
        if (s.pc == 0) {
            s.pc = 1;
        }
        long startNs = System.nanoTime();
        boolean runningBannerShown = false;

        while (true) {
            if (hasPendingKey()) {
                dequeueKey();
                s.entry.commit(s.stack);
                break;
            }
            if (!executeSingleProgramStep()) {
                break;
            }
            if (!runningBannerShown
                    && (System.nanoTime() - startNs) >= RUNNING_DISPLAY_THRESHOLD_MS * 1_000_000L) {
                emitLcd(VoyagerDisplay.formatRunning() + "00000000000");
                runningBannerShown = true;
            }
        }
    }

    private boolean executeSingleProgramStep() {
        int maxSteps = s.totalSteps;
        int op = s.program[s.pc];

        int gto = Program12CP.decodeGtoTarget(op);
        if (gto >= 0) {
            s.entry.commit(s.stack);
            if (gto == 0) {
                s.pc = 0;
                return false;
            }
            if (gto > maxSteps) {
                throw new CalcErrorException(4);
            }
            s.pc = gto;
            return true;
        }

        int low = op & 0xff;
        if (low == 114 || low == 115) { // g x<=y (80+34), g x=0 (80+35)
            s.entry.commit(s.stack);
            s.tvmSolveReady = false;
            boolean cond = (low == 115)
                    ? s.stack.x.isZero()
                    : (s.stack.x.compareTo(s.stack.y) <= 0);
            return advancePcOrWrap(maxSteps, cond ? 1 : 2);
        }
        if (low == Program12CP.LOW_R_S) {
            s.entry.commit(s.stack);
            s.tvmSolveReady = false;
            advancePcOrWrap(maxSteps, 1);
            return false;
        }
        if (low == Program12CP.LOW_PSE) {
            s.entry.commit(s.stack);
            s.tvmSolveReady = false;
            boolean cont = advancePcOrWrap(maxSteps, 1);
            pauseInterruptibly(s.formatLcd());
            return cont;
        }

        executeStandardProgramOpcode(op);
        return advancePcOrWrap(maxSteps, 1);
    }

    private boolean advancePcOrWrap(int maxSteps, int delta) {
        int next = s.pc + delta;
        if (next > maxSteps) {
            s.pc = 0;
            return false;
        }
        s.pc = next;
        return true;
    }

    private void executeStandardProgramOpcode(int op) {
        int low = op & 0xff;
        int high = (op >>> 8) & 0xff;

        if (low == Program12CP.LOW_STO || low == Program12CP.LOW_RCL) {
            boolean isSto = (low == Program12CP.LOW_STO);
            if (high < 20) {
                s.entry.commit(s.stack);
                s.tvmSolveReady = false;
                if (isSto) {
                    storeRegister(high);
                } else {
                    recallRegister(high);
                }
                return;
            }
            if (high >= 21 && high <= 25) {
                s.entry.commit(s.stack);
                int idx = high - 21;
                if (isSto) {
                    storeTvmRegister(idx, s.stack.x);
                    s.tvmSolveReady = true;
                } else {
                    s.tvmSolveReady = false;
                    s.stack.push(getTvmRegister(idx));
                    if (!s.rpnMode) s.alg.onValueLoadedIntoX();
                }
                return;
            }
            if (isSto && high >= 110 && high <= 149) {
                int tens = ((high - 100) / 10) * 10;
                int regIdx = (high - 100) % 10;
                int arithOp = (40 - tens) / 10;
                applyStorageArith(arithOp, regIdx);
                return;
            }
            if (!isSto && high >= 91) {
                switch (high) {
                    case Program12CP.REG_OP_G_12X: executeRclGKey(KEY_N); break;
                    case Program12CP.REG_OP_G_12DIV: executeRclGKey(KEY_I); break;
                    case Program12CP.REG_OP_G_CFJ: executeRclGKey(KEY_PMT); break;
                    case Program12CP.REG_OP_G_NJ: executeRclGKey(KEY_FV); break;
                    case Program12CP.REG_OP_G_RS: executeRclGKey(KEY_RS); break;
                    default: break;
                }
                return;
            }
            return;
        }

        if (low < 50) {
            int keyIdx = fromVoyagerRowColCode(low);
            if (keyIdx >= 0) {
                executeUnshiftedRun(keyIdx);
            }
            return;
        }
        if (low < 80) {
            int voyCode = Program12CP.decodeFLowToVoyagerCode(low);
            int keyIdx = fromVoyagerRowColCode(voyCode);
            if (keyIdx >= 0) {
                executeFShiftedRun(keyIdx);
            }
            return;
        }
        int keyIdx = fromVoyagerRowColCode((low - 80) & 0xff);
        if (keyIdx >= 0) {
            executeGShiftedRun(keyIdx);
        }
    }
}
