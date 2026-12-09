package org.liberty.android.classiccalc.engine.cc12c;

import org.liberty.android.classiccalc.engine.voyager.AbstractVoyagerEngine;
import org.liberty.android.classiccalc.engine.voyager.CalcErrorException;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd;
import org.liberty.android.classiccalc.engine.voyager.VoyagerDisplay;
import org.liberty.android.classiccalc.engine.voyager.VoyagerStats2Var;

/**
 * 100% pure-Java, ROM-free implementation of the 1981 CC 12C Financial Calculator,
 * reproducing original 10-digit BCD arithmetic, financial solvers, stack lift, dynamic
 * register/program memory sharing, hold-to-preview keys, and keystroke programming.
 */
public final class Engine12C extends AbstractVoyagerEngine {

    // 40-key Voyager layout indices (row-major 4 x 10)
    public static final int KEY_N = 0;
    public static final int KEY_I = 1;
    public static final int KEY_PV = 2;
    public static final int KEY_PMT = 3;
    public static final int KEY_FV = 4;
    public static final int KEY_CHS = 5;
    public static final int KEY_7 = 6;
    public static final int KEY_8 = 7;
    public static final int KEY_9 = 8;
    public static final int KEY_DIV = 9;

    public static final int KEY_YX = 10;
    public static final int KEY_INV = 11;
    public static final int KEY_PCT_T = 12;
    public static final int KEY_DELTA_PCT = 13;
    public static final int KEY_PCT = 14;
    public static final int KEY_EEX = 15;
    public static final int KEY_4 = 16;
    public static final int KEY_5 = 17;
    public static final int KEY_6 = 18;
    public static final int KEY_MUL = 19;

    public static final int KEY_RS = 20;
    public static final int KEY_SST = 21;
    public static final int KEY_RDN = 22;
    public static final int KEY_XY = 23;
    public static final int KEY_CLX = 24;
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
    public static final int KEY_SIGMA_PLUS = 38;
    public static final int KEY_ADD = 39;

    private final State12C s = new State12C();
    private final VoyagerStats2Var stats = new VoyagerStats2Var(1);

    public Engine12C(String stateFilePath, Callback callback) {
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
            s.prefix = State12C.Prefix.NONE;
            s.dateDisplayOverride = null;
            refreshAndEmitLcd();
            return;
        }

        // One-shot g DATE formatted display clears before the next operation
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
            s.prefix = State12C.Prefix.NONE;
            s.errorCode = e.errorCode;
            s.dateDisplayOverride = null;
        }
        refreshAndEmitLcd();
    }

    // -------------------------------------------------------------------------
    // Prefix Handling (Shared Prefix Switching & Operand Collection)
    // -------------------------------------------------------------------------

    private boolean tryHandlePrefixSwitch(int keyCode) {
        if (keyCode == KEY_F) {
            s.prefix = State12C.Prefix.F;
            return true;
        }
        if (keyCode == KEY_G) {
            if (s.prefix == State12C.Prefix.RCL) {
                s.prefix = State12C.Prefix.RCL_G;
            } else {
                s.prefix = State12C.Prefix.G;
            }
            return true;
        }
        if (keyCode == KEY_STO) {
            s.prefix = State12C.Prefix.STO;
            return true;
        }
        if (keyCode == KEY_RCL) {
            s.prefix = State12C.Prefix.RCL;
            return true;
        }
        return false;
    }

    private static int keyToDigit(int keyCode) {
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

    // -------------------------------------------------------------------------
    // RUN Mode Key Dispatch
    // -------------------------------------------------------------------------

    private void handleKeyInRunMode(int keyCode) {
        State12C.Prefix cur = s.prefix;
        if (cur == State12C.Prefix.NONE) {
            if (tryHandlePrefixSwitch(keyCode)) {
                return;
            }
            executeUnshiftedRun(keyCode);
            return;
        }

        // Inside GTO expecting digit 1 or digit 2 (or '.')
        if (cur == State12C.Prefix.GTO) {
            handleRunGtoKey(keyCode);
            return;
        }

        // Prefix switching (note RCL -> g becomes RCL_G)
        if (tryHandlePrefixSwitch(keyCode)) {
            return;
        }

        if (cur == State12C.Prefix.F) {
            s.prefix = State12C.Prefix.NONE;
            executeFShiftedRun(keyCode);
            return;
        }
        if (cur == State12C.Prefix.G) {
            s.prefix = State12C.Prefix.NONE;
            executeGShiftedRun(keyCode);
            return;
        }
        if (cur == State12C.Prefix.STO) {
            executeStoKey(keyCode, false);
            return;
        }
        if (cur == State12C.Prefix.STO_DOT) {
            s.prefix = State12C.Prefix.NONE;
            s.entry.commit(s.stack);
            int d = keyToDigit(keyCode);
            if (d >= 0) {
                storeRegister(10 + d);
                s.tvmSolveReady = false;
            }
            return;
        }
        if (cur == State12C.Prefix.STO_OP) {
            s.prefix = State12C.Prefix.NONE;
            s.entry.commit(s.stack);
            int d = keyToDigit(keyCode);
            if (d >= 0 && d <= 4) {
                applyStorageArith(s.stoArithOp, d);
            } else {
                throw new CalcErrorException(4);
            }
            return;
        }
        if (cur == State12C.Prefix.RCL) {
            executeRclKey(keyCode, false);
            return;
        }
        if (cur == State12C.Prefix.RCL_DOT) {
            s.prefix = State12C.Prefix.NONE;
            s.entry.commit(s.stack);
            int d = keyToDigit(keyCode);
            if (d >= 0) {
                recallRegister(10 + d);
                s.tvmSolveReady = false;
            }
            return;
        }
        if (cur == State12C.Prefix.RCL_G) {
            s.prefix = State12C.Prefix.NONE;
            executeRclGKey(keyCode);
        }
    }

    private void handleRunGtoKey(int keyCode) {
        if (!s.gtoDotPending && keyCode == KEY_DOT) {
            s.gtoDotPending = true;
            return;
        }
        int d = keyToDigit(keyCode);
        if (d < 0) {
            s.prefix = State12C.Prefix.NONE;
            s.gtoTens = -1;
            s.gtoDotPending = false;
            return;
        }
        if (s.gtoTens < 0) {
            s.gtoTens = d;
            return;
        }
        int target = s.gtoTens * 10 + d;
        s.prefix = State12C.Prefix.NONE;
        s.gtoTens = -1;
        s.gtoDotPending = false;
        if (target > s.getAllocatedSteps()) {
            throw new CalcErrorException(4);
        }
        s.pc = target;
    }

    private void executeUnshiftedRun(int keyCode) {
        int d = keyToDigit(keyCode);
        if (d >= 0) {
            s.tvmSolveReady = false;
            s.entry.appendDigit(d, s.stack);
            return;
        }
        if (keyCode == KEY_DOT) {
            s.tvmSolveReady = false;
            s.entry.appendDot(s.stack);
            return;
        }
        if (keyCode == KEY_EEX) {
            s.tvmSolveReady = false;
            s.entry.activateEex(s.stack);
            return;
        }
        if (keyCode == KEY_CHS) {
            s.tvmSolveReady = false;
            if (s.entry.isActive()) {
                s.entry.toggleChs(s.stack);
            } else {
                s.stack.x = s.stack.x.negate();
                s.stack.stackLiftEnabled = true;
            }
            return;
        }

        boolean wasEntering = s.entry.commit(s.stack);

        if (keyCode >= KEY_N && keyCode <= KEY_FV) {
            int idx = keyCode - KEY_N;
            if (s.tvmSolveReady) {
                Financial12C.solveTvm(s, idx);
            } else {
                storeTvmRegister(idx, s.stack.x);
                s.tvmSolveReady = true;
                s.stack.stackLiftEnabled = false;
            }
            return;
        }

        // Any non-TVM action exits TVM solve readiness unless overridden below
        s.tvmSolveReady = false;

        switch (keyCode) {
            case KEY_ADD:
                s.stack.binaryDrop(s.stack.y.add(s.stack.x));
                break;
            case KEY_SUB:
                s.stack.binaryDrop(s.stack.y.sub(s.stack.x));
                break;
            case KEY_MUL:
                s.stack.binaryDrop(s.stack.y.mul(s.stack.x));
                break;
            case KEY_DIV:
                s.stack.binaryDrop(s.stack.y.div(s.stack.x));
                break;
            case KEY_YX:
                s.stack.binaryDrop(s.stack.y.pow(s.stack.x));
                break;
            case KEY_INV:
                s.stack.unaryReplace(s.stack.x.reciprocal());
                break;
            case KEY_PCT_T:
                if (s.stack.y.isZero()) {
                    throw new CalcErrorException(0);
                }
                s.stack.percentReplace(VoyagerBcd.HUNDRED.mul(s.stack.x).div(s.stack.y));
                break;
            case KEY_DELTA_PCT:
                if (s.stack.y.isZero()) {
                    throw new CalcErrorException(0);
                }
                s.stack.percentReplace(
                        VoyagerBcd.HUNDRED.mul(s.stack.x.sub(s.stack.y)).div(s.stack.y));
                break;
            case KEY_PCT:
                s.stack.percentReplace(s.stack.y.mul(s.stack.x).div(VoyagerBcd.HUNDRED));
                break;
            case KEY_ENTER:
                s.stack.enter();
                break;
            case KEY_CLX:
                s.entry.cancel();
                s.stack.clx();
                break;
            case KEY_XY:
                s.stack.swapXY();
                break;
            case KEY_RDN:
                s.stack.rollDown();
                break;
            case KEY_SIGMA_PLUS:
                stats.accumulate(s.stack, s.regs, 1);
                break;
            case KEY_RS:
                executeProgramLoop();
                break;
            case KEY_SST: {
                int nextStep = (s.pc >= s.getAllocatedSteps()) ? 0 : (s.pc + 1);
                if (nextStep == 0) {
                    nextStep = 1;
                }
                String preview = Program12C.formatPrgmStep(nextStep, s.program[nextStep] & 0xff)
                        + VoyagerDisplay.buildIndicators(
                                false, false, false, false,
                                s.beginMode, false, false,
                                s.dmyMode, s.compoundOddPeriodC, false);
                showHoldPreview(preview);
                if (s.getAllocatedSteps() >= 1) {
                    s.pc = nextStep;
                    int op = s.program[nextStep] & 0xff;
                    if (op < 0xa0 && (op & 0xf) <= 9) {
                        executeSingleProgramStep();
                    } else if (op == 0xc4 || op == 0xc5) {
                        executeSingleProgramStep();
                    } else if (op == 0xc3) {
                        s.entry.commit(s.stack);
                        s.tvmSolveReady = false;
                        pauseInterruptibly(s.formatLcd());
                    } else if (op != 0xa3) {
                        executeStandardProgramOpcode(op);
                    }
                }
                break;
            }
            default:
                break;
        }
    }

    private void executeFShiftedRun(int keyCode) {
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
        if (keyCode == KEY_ENTER) { // f CLEAR PREFIX (hold preview)
            s.entry.commit(s.stack);
            String rawMantissa = s.stack.x.toMantissaString10();
            showHoldPreview(rawMantissa + s.getStatusIndicators());
            return;
        }
        if (keyCode == KEY_RDN) { // f CLEAR PRGM in RUN mode -> resets PC = 00 without erasing!
            s.entry.commit(s.stack);
            s.pc = 0;
            return;
        }
        if (keyCode == KEY_RS) { // f P/R
            s.entry.commit(s.stack);
            s.prgmMode = true;
            return;
        }

        s.entry.commit(s.stack);
        switch (keyCode) {
            case KEY_N: // f AMORT
                Financial12C.amortize(s);
                return;
            case KEY_I: // f INT
                Financial12C.computeSimpleInterest(s);
                break;
            case KEY_PV: // f NPV
                Financial12C.solveNpv(s);
                break;
            case KEY_PMT: // f RND
                s.stack.x = s.stack.x.roundToDisplay(s.sciMode, s.fixDigits, true);
                s.stack.stackLiftEnabled = true;
                break;
            case KEY_FV: // f IRR
                Financial12C.solveIrr(s, false);
                break;
            case KEY_YX: // f PRICE
                Financial12C.bondPrice(s);
                break;
            case KEY_INV: // f YTM
                Financial12C.bondYtm(s);
                break;
            case KEY_PCT_T: // f SL
                Financial12C.depreciation(s, 0);
                break;
            case KEY_DELTA_PCT: // f SOYD
                Financial12C.depreciation(s, 1);
                break;
            case KEY_PCT: // f DB
                Financial12C.depreciation(s, 2);
                break;
            case KEY_SST: // f CLEAR Σ
                stats.clear(s.stack, s.regs);
                break;
            case KEY_XY: // f CLEAR FIN
                s.tvmN = VoyagerBcd.ZERO;
                s.tvmI = VoyagerBcd.ZERO;
                s.tvmPv = VoyagerBcd.ZERO;
                s.tvmPmt = VoyagerBcd.ZERO;
                s.tvmFv = VoyagerBcd.ZERO;
                java.util.Arrays.fill(s.nj, 1);
                s.tvmSolveReady = true;
                return;
            case KEY_CLX: // f CLEAR REG
                s.stack.reset();
                s.stack.stackLiftEnabled = false;
                java.util.Arrays.fill(s.regs, VoyagerBcd.ZERO);
                s.tvmN = VoyagerBcd.ZERO;
                s.tvmI = VoyagerBcd.ZERO;
                s.tvmPv = VoyagerBcd.ZERO;
                s.tvmPmt = VoyagerBcd.ZERO;
                s.tvmFv = VoyagerBcd.ZERO;
                java.util.Arrays.fill(s.nj, 1);
                break;
            default:
                break;
        }
        s.tvmSolveReady = false;
    }

    private void executeGShiftedRun(int keyCode) {
        if (keyCode == KEY_9) { // g MEM (hold preview)
            s.entry.commit(s.stack);
            String mem = VoyagerDisplay.formatMemoryStatus(
                    s.getAllocatedSteps(), s.getAvailableRegisters());
            showHoldPreview(mem + s.getStatusIndicators());
            return;
        }
        if (keyCode == KEY_SST) { // g BST in RUN mode (hold preview, decrements PC, no execute)
            s.entry.commit(s.stack);
            int target = s.pc;
            if (target > 0) {
                s.pc = target - 1;
            }
            String preview = Program12C.formatPrgmStep(target, target > 0 ? (s.program[target] & 0xff) : 0)
                    + VoyagerDisplay.buildIndicators(
                            false, false, false, false,
                            s.beginMode, false, false,
                            s.dmyMode, s.compoundOddPeriodC, false);
            showHoldPreview(preview);
            return;
        }
        if (keyCode == KEY_RDN) { // g GTO
            s.entry.commit(s.stack);
            s.prefix = State12C.Prefix.GTO;
            s.gtoTens = -1;
            s.gtoDotPending = false;
            return;
        }

        s.entry.commit(s.stack);
        switch (keyCode) {
            case KEY_N: // g 12×
                s.stack.unaryReplace(s.stack.x.mul(VoyagerBcd.fromLong(12L)));
                s.tvmN = s.stack.x;
                s.stack.stackLiftEnabled = false;
                s.tvmSolveReady = true;
                return;
            case KEY_I: // g 12÷
                s.stack.unaryReplace(s.stack.x.div(VoyagerBcd.fromLong(12L)));
                s.tvmI = s.stack.x;
                s.stack.stackLiftEnabled = false;
                s.tvmSolveReady = true;
                return;
            case KEY_PV: // g CF0
                Financial12C.storeCf0(s);
                break;
            case KEY_PMT: // g CFj
                Financial12C.storeCfj(s);
                break;
            case KEY_FV: // g Nj
                Financial12C.storeNj(s);
                break;
            case KEY_CHS: // g DATE
                Financial12C.addDaysToDate(s);
                break;
            case KEY_7: // g BEG
                s.beginMode = true;
                s.tvmSolveReady = true;
                return;
            case KEY_8: // g END
                s.beginMode = false;
                s.tvmSolveReady = true;
                return;
            case KEY_YX: // g √x
                s.stack.unaryReplace(s.stack.x.sqrt());
                break;
            case KEY_INV: // g e^x
                s.stack.unaryReplace(s.stack.x.exp());
                break;
            case KEY_PCT_T: // g LN
                s.stack.unaryReplace(s.stack.x.ln());
                break;
            case KEY_DELTA_PCT: // g FRAC
                s.stack.unaryReplace(s.stack.x.frac());
                break;
            case KEY_PCT: // g INTG
                s.stack.unaryReplace(s.stack.x.intg());
                break;
            case KEY_EEX: // g ΔDYS
                Financial12C.deltaDays(s);
                break;
            case KEY_4: // g D.MY
                s.dmyMode = true;
                return;
            case KEY_5: // g M.DY
                s.dmyMode = false;
                return;
            case KEY_6: // g x̄w
                stats.computeWeightedMean(s.stack, s.regs);
                break;
            case KEY_RS: // g PSE (interactively acts like a brief pause/no-op)
                pauseInterruptibly(s.formatLcd());
                break;
            case KEY_ENTER: // g LSTx
                s.stack.recallLstX();
                break;
            case KEY_1: // g x̂,r
                stats.computeRegressionEstimate(s.stack, s.regs, false);
                break;
            case KEY_2: // g ŷ,r
                stats.computeRegressionEstimate(s.stack, s.regs, true);
                break;
            case KEY_3: // g n!
                s.stack.unaryReplace(s.stack.x.factorial());
                break;
            case KEY_0: // g x̄
                stats.computeMean(s.stack, s.regs);
                break;
            case KEY_DOT: // g s
                stats.computeStdDev(s.stack, s.regs);
                break;
            case KEY_SIGMA_PLUS: // g Σ-
                stats.accumulate(s.stack, s.regs, -1);
                break;
            default:
                break;
        }
        s.tvmSolveReady = false;
    }

    private void executeStoKey(int keyCode, boolean inPrgm) {
        if (keyCode == KEY_DOT) {
            s.prefix = State12C.Prefix.STO_DOT;
            return;
        }
        if (keyCode == KEY_ADD || keyCode == KEY_SUB || keyCode == KEY_MUL || keyCode == KEY_DIV) {
            s.stoArithOp = (keyCode == KEY_ADD) ? 0 : (keyCode == KEY_SUB ? 1 : (keyCode == KEY_MUL ? 2 : 3));
            s.prefix = State12C.Prefix.STO_OP;
            return;
        }
        s.prefix = State12C.Prefix.NONE;
        if (keyCode == KEY_EEX) { // STO EEX toggles Compound Odd-Period C flag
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
            s.prefix = State12C.Prefix.RCL_DOT;
            return;
        }
        if (keyCode == KEY_G) {
            s.prefix = State12C.Prefix.RCL_G;
            return;
        }
        s.prefix = State12C.Prefix.NONE;
        if (inPrgm) {
            recordRclDirectPrgm(keyCode);
            return;
        }
        s.entry.commit(s.stack);
        s.tvmSolveReady = false;
        if (keyCode >= KEY_N && keyCode <= KEY_FV) {
            s.stack.push(getTvmRegister(keyCode - KEY_N));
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
                break;
        }
    }

    private void storeRegister(int regIdx) {
        if (regIdx < 0 || regIdx >= s.getAvailableRegisters()) {
            throw new CalcErrorException(6);
        }
        s.regs[regIdx] = s.stack.x;
        s.stack.stackLiftEnabled = true;
    }

    private void recallRegister(int regIdx) {
        if (regIdx < 0 || regIdx >= s.getAvailableRegisters()) {
            throw new CalcErrorException(6);
        }
        s.stack.push(s.regs[regIdx]);
    }

    private void applyStorageArith(int op, int regIdx) {
        if (regIdx < 0 || regIdx > 4 || regIdx >= s.getAvailableRegisters()) {
            throw new CalcErrorException(4);
        }
        s.entry.commit(s.stack);
        s.tvmSolveReady = false;
        VoyagerBcd.Result res;
        switch (op) {
            case 0:
                res = s.regs[regIdx].addWithOverflow(s.stack.x);
                break;
            case 1:
                res = s.regs[regIdx].subWithOverflow(s.stack.x);
                break;
            case 2:
                res = s.regs[regIdx].mulWithOverflow(s.stack.x);
                break;
            case 3:
                res = s.regs[regIdx].divWithOverflow(s.stack.x);
                break;
            default:
                return;
        }
        if (res.overflowed) {
            throw new CalcErrorException(1);
        }
        s.regs[regIdx] = res.value;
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
        s.stack.stackLiftEnabled = false;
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
    // PRGM Mode Key Recording
    // -------------------------------------------------------------------------

    private void handleKeyInPrgmMode(int keyCode) {
        State12C.Prefix cur = s.prefix;
        if (cur == State12C.Prefix.GTO) {
            if (!s.gtoDotPending && keyCode == KEY_DOT) {
                s.gtoDotPending = true;
                return;
            }
            int d = keyToDigit(keyCode);
            if (d < 0) {
                s.prefix = State12C.Prefix.NONE;
                s.gtoTens = -1;
                s.gtoDotPending = false;
                return;
            }
            if (s.gtoTens < 0) {
                s.gtoTens = d;
                return;
            }
            int target = s.gtoTens * 10 + d;
            boolean isDot = s.gtoDotPending;
            s.prefix = State12C.Prefix.NONE;
            s.gtoTens = -1;
            s.gtoDotPending = false;
            if (isDot) {
                if (target > s.getAllocatedSteps()) {
                    throw new CalcErrorException(4);
                }
                s.pc = target;
            } else {
                recordStep(Program12C.encodeGto(target));
            }
            return;
        }

        if (tryHandlePrefixSwitch(keyCode)) {
            return;
        }

        if (cur == State12C.Prefix.F) {
            s.prefix = State12C.Prefix.NONE;
            handleFPrgm(keyCode);
            return;
        }
        if (cur == State12C.Prefix.G) {
            s.prefix = State12C.Prefix.NONE;
            handleGPrgm(keyCode);
            return;
        }
        if (cur == State12C.Prefix.STO) {
            executeStoKey(keyCode, true);
            return;
        }
        if (cur == State12C.Prefix.STO_DOT) {
            s.prefix = State12C.Prefix.NONE;
            int d = keyToDigit(keyCode);
            if (d >= 0) {
                recordStep(Program12C.encodeSto(10 + d));
            }
            return;
        }
        if (cur == State12C.Prefix.STO_OP) {
            s.prefix = State12C.Prefix.NONE;
            int d = keyToDigit(keyCode);
            if (d >= 0 && d <= 4) {
                recordStep(Program12C.encodeStoArith(s.stoArithOp, d));
            } else {
                throw new CalcErrorException(4);
            }
            return;
        }
        if (cur == State12C.Prefix.RCL) {
            executeRclKey(keyCode, true);
            return;
        }
        if (cur == State12C.Prefix.RCL_DOT) {
            s.prefix = State12C.Prefix.NONE;
            int d = keyToDigit(keyCode);
            if (d >= 0) {
                recordStep(Program12C.encodeRcl(10 + d));
            }
            return;
        }
        if (cur == State12C.Prefix.RCL_G) {
            s.prefix = State12C.Prefix.NONE;
            switch (keyCode) {
                case KEY_N: recordStep(0xdf); break;
                case KEY_I: recordStep(0xd9); break;
                case KEY_PMT: recordStep(0xda); break;
                case KEY_FV: recordStep(0xde); break;
                case KEY_RS: recordStep(0xdb); break;
                default: break;
            }
            return;
        }

        // Unshifted keys in PRGM mode
        if (keyCode == KEY_SST) {
            int max = s.getAllocatedSteps();
            s.pc = (s.pc >= max) ? 0 : (s.pc + 1);
            return;
        }
        int d = keyToDigit(keyCode);
        if (d >= 0) {
            recordStep(Program12C.encodeDigit(d));
            return;
        }
        switch (keyCode) {
            case KEY_DOT: recordStep(0xa0); break;
            case KEY_EEX: recordStep(0xa1); break;
            case KEY_CHS: recordStep(0xa2); break;
            case KEY_RS: recordStep(0xa3); break;
            case KEY_CLX: recordStep(0xa4); break;
            case KEY_XY: recordStep(0xa5); break;
            case KEY_N: recordStep(0xa6); break;
            case KEY_I: recordStep(0xa7); break;
            case KEY_PV: recordStep(0xa8); break;
            case KEY_PMT: recordStep(0xa9); break;
            case KEY_FV: recordStep(0xaa); break;
            case KEY_YX: recordStep(0xab); break;
            case KEY_INV: recordStep(0xac); break;
            case KEY_PCT_T: recordStep(0xad); break;
            case KEY_DELTA_PCT: recordStep(0xae); break;
            case KEY_PCT: recordStep(0xaf); break;
            case KEY_MUL: recordStep(0xb1); break;
            case KEY_SUB: recordStep(0xb2); break;
            case KEY_DIV: recordStep(0xb3); break;
            case KEY_ADD: recordStep(0xb4); break;
            case KEY_ENTER: recordStep(0xd4); break;
            case KEY_RDN: recordStep(0xdc); break;
            case KEY_SIGMA_PLUS: recordStep(0xe1); break;
            default: break;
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
        int d = keyToDigit(keyCode);
        if (d >= 0) {
            recordStep(Program12C.encodeFDigit(d));
            return;
        }
        switch (keyCode) {
            case KEY_DOT: recordStep(0xb0); break;
            case KEY_XY: recordStep(0xb5); break;
            case KEY_N: recordStep(0xb6); break;
            case KEY_I: recordStep(0xb7); break;
            case KEY_PV: recordStep(0xb8); break;
            case KEY_PMT: recordStep(0xb9); break;
            case KEY_FV: recordStep(0xba); break;
            case KEY_YX: recordStep(0xbb); break;
            case KEY_INV: recordStep(0xbc); break;
            case KEY_PCT_T: recordStep(0xbd); break;
            case KEY_DELTA_PCT: recordStep(0xbe); break;
            case KEY_PCT: recordStep(0xbf); break;
            case KEY_SST: recordStep(0xdd); break;
            default: break;
        }
    }

    private void handleGPrgm(int keyCode) {
        switch (keyCode) {
            case KEY_9: { // g MEM preview in PRGM mode
                String mem = VoyagerDisplay.formatMemoryStatus(
                        s.getAllocatedSteps(), s.getAvailableRegisters());
                showHoldPreview(mem + s.getStatusIndicators());
                return;
            }
            case KEY_SST: // g BST
                if (s.pc > 0) {
                    s.pc--;
                } else {
                    s.pc = s.getAllocatedSteps();
                }
                return;
            case KEY_RDN: // g GTO
                s.prefix = State12C.Prefix.GTO;
                s.gtoTens = -1;
                s.gtoDotPending = false;
                return;
            case KEY_DOT: recordStep(0xc0); break;
            case KEY_EEX: recordStep(0xc1); break;
            case KEY_CHS: recordStep(0xc2); break;
            case KEY_RS: recordStep(0xc3); break;
            case KEY_CLX: recordStep(0xc4); break;
            case KEY_XY: recordStep(0xc5); break;
            case KEY_N: recordStep(0xc6); break;
            case KEY_I: recordStep(0xc7); break;
            case KEY_PV: recordStep(0xc8); break;
            case KEY_PMT: recordStep(0xc9); break;
            case KEY_FV: recordStep(0xca); break;
            case KEY_YX: recordStep(0xcb); break;
            case KEY_INV: recordStep(0xcc); break;
            case KEY_PCT_T: recordStep(0xcd); break;
            case KEY_DELTA_PCT: recordStep(0xce); break;
            case KEY_PCT: recordStep(0xcf); break;
            case KEY_0: recordStep(0xd0); break;
            case KEY_1: recordStep(0xd1); break;
            case KEY_2: recordStep(0xd2); break;
            case KEY_3: recordStep(0xd3); break;
            case KEY_ENTER: recordStep(0xd5); break;
            case KEY_6: recordStep(0xd6); break;
            case KEY_7: recordStep(0xd7); break;
            case KEY_8: recordStep(0xd8); break;
            case KEY_SIGMA_PLUS: recordStep(0xe0); break;
            default: break;
        }
    }

    private void recordStoDirectPrgm(int keyCode) {
        int d = keyToDigit(keyCode);
        if (d >= 0) {
            recordStep(Program12C.encodeSto(d));
            return;
        }
        if (keyCode >= KEY_N && keyCode <= KEY_FV) {
            recordStep(0xe7 + (keyCode - KEY_N));
        }
    }

    private void recordRclDirectPrgm(int keyCode) {
        int d = keyToDigit(keyCode);
        if (d >= 0) {
            recordStep(Program12C.encodeRcl(d));
            return;
        }
        if (keyCode >= KEY_N && keyCode <= KEY_FV) {
            recordStep(0xe2 + (keyCode - KEY_N));
        }
    }

    private void recordStep(int opcode) {
        if (s.pc >= State12C.MAX_STEPS) {
            return;
        }
        int nextStep = s.pc + 1;
        s.ensureProgramStepAllocated(nextStep);
        s.program[nextStep] = (byte) (opcode & 0xff);
        s.pc = nextStep;
    }

    // -------------------------------------------------------------------------
    // RUN Program Loop Execution (Native Speed + >100ms "running" + PSE)
    // -------------------------------------------------------------------------

    private void executeProgramLoop() {
        if (s.getAllocatedSteps() == 0) {
            return;
        }
        if (s.pc == 0) {
            s.pc = 1;
        }
        long startNs = System.nanoTime();
        boolean runningBannerShown = false;

        while (true) {
            int maxSteps = s.getAllocatedSteps();
            if (s.pc <= 0 || s.pc > maxSteps) {
                s.pc = 0;
                break;
            }
            boolean keepGoing = executeSingleProgramStep();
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
    }

    /** Executes instruction at {@code s.pc}, updates {@code s.pc}, returns {@code true} to continue loop. */
    private boolean executeSingleProgramStep() {
        int maxSteps = s.getAllocatedSteps();
        int op = s.program[s.pc] & 0xff;

        // 0x00..0x99 with low nibble 0..9 -> g GTO nn
        if (op < 0xa0 && (op & 0xf) <= 9) {
            s.entry.commit(s.stack);
            int target = ((op >>> 4) * 10) + (op & 0xf);
            if (target == 0) {
                s.pc = 0;
                return false;
            }
            if (target > maxSteps) {
                throw new CalcErrorException(4);
            }
            s.pc = target;
            return true;
        }

        // Conditionals (g x=0, g x<=y)
        if (op == 0xc4 || op == 0xc5) {
            s.entry.commit(s.stack);
            s.tvmSolveReady = false;
            boolean cond = (op == 0xc4)
                    ? s.stack.x.isZero()
                    : (s.stack.x.compareTo(s.stack.y) <= 0);
            if (cond) {
                return advancePcOrWrap(maxSteps, 1);
            } else {
                return advancePcOrWrap(maxSteps, 2);
            }
        }

        // R/S
        if (op == 0xa3) {
            s.entry.commit(s.stack);
            s.tvmSolveReady = false;
            advancePcOrWrap(maxSteps, 1);
            return false;
        }

        // g PSE
        if (op == 0xc3) {
            s.entry.commit(s.stack);
            s.tvmSolveReady = false;
            boolean cont = advancePcOrWrap(maxSteps, 1);
            pauseInterruptibly(s.formatLcd());
            return cont;
        }

        // Execute standard programmable opcode by translating to keystrokes or direct actions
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
        if (op < 0xa0) {
            int high = (op >>> 4) & 0xf;
            int low = op & 0xf;
            switch (low) {
                case 0xa: // STO .d
                    s.entry.commit(s.stack);
                    s.tvmSolveReady = false;
                    storeRegister(10 + high);
                    break;
                case 0xb: // RCL .d
                    s.entry.commit(s.stack);
                    s.tvmSolveReady = false;
                    recallRegister(10 + high);
                    break;
                case 0xc: // STO d
                    s.entry.commit(s.stack);
                    s.tvmSolveReady = false;
                    storeRegister(high);
                    break;
                case 0xd: // RCL d
                    s.entry.commit(s.stack);
                    s.tvmSolveReady = false;
                    recallRegister(high);
                    break;
                case 0xe: // f d (FIX d)
                    s.entry.commit(s.stack);
                    s.sciMode = false;
                    s.fixDigits = high;
                    s.tvmSolveReady = false;
                    break;
                case 0xf: // digit d
                    s.tvmSolveReady = false;
                    s.entry.appendDigit(high, s.stack);
                    break;
                default:
                    break;
            }
            return;
        }

        if (op >= 0xec) { // STO + - * / 0..4
            int offset = op - 0xec;
            applyStorageArith(offset / 5, offset % 5);
            return;
        }
        if (op >= 0xe7 && op <= 0xeb) { // STO n..FV
            s.entry.commit(s.stack);
            storeTvmRegister(op - 0xe7, s.stack.x);
            s.tvmSolveReady = true;
            return;
        }
        if (op >= 0xe2 && op <= 0xe6) { // RCL n..FV
            s.entry.commit(s.stack);
            s.tvmSolveReady = false;
            s.stack.push(getTvmRegister(op - 0xe2));
            return;
        }

        switch (op) {
            case 0xa0: executeUnshiftedRun(KEY_DOT); break;
            case 0xa1: executeUnshiftedRun(KEY_EEX); break;
            case 0xa2: executeUnshiftedRun(KEY_CHS); break;
            case 0xa4: executeUnshiftedRun(KEY_CLX); break;
            case 0xa5: executeUnshiftedRun(KEY_XY); break;
            case 0xa6: executeUnshiftedRun(KEY_N); break;
            case 0xa7: executeUnshiftedRun(KEY_I); break;
            case 0xa8: executeUnshiftedRun(KEY_PV); break;
            case 0xa9: executeUnshiftedRun(KEY_PMT); break;
            case 0xaa: executeUnshiftedRun(KEY_FV); break;
            case 0xab: executeUnshiftedRun(KEY_YX); break;
            case 0xac: executeUnshiftedRun(KEY_INV); break;
            case 0xad: executeUnshiftedRun(KEY_PCT_T); break;
            case 0xae: executeUnshiftedRun(KEY_DELTA_PCT); break;
            case 0xaf: executeUnshiftedRun(KEY_PCT); break;

            case 0xb0: executeFShiftedRun(KEY_DOT); break;
            case 0xb1: executeUnshiftedRun(KEY_MUL); break;
            case 0xb2: executeUnshiftedRun(KEY_SUB); break;
            case 0xb3: executeUnshiftedRun(KEY_DIV); break;
            case 0xb4: executeUnshiftedRun(KEY_ADD); break;
            case 0xb5: executeFShiftedRun(KEY_XY); break;
            case 0xb6: executeFShiftedRun(KEY_N); break;
            case 0xb7: executeFShiftedRun(KEY_I); break;
            case 0xb8: executeFShiftedRun(KEY_PV); break;
            case 0xb9: executeFShiftedRun(KEY_PMT); break;
            case 0xba: executeFShiftedRun(KEY_FV); break;
            case 0xbb: executeFShiftedRun(KEY_YX); break;
            case 0xbc: executeFShiftedRun(KEY_INV); break;
            case 0xbd: executeFShiftedRun(KEY_PCT_T); break;
            case 0xbe: executeFShiftedRun(KEY_DELTA_PCT); break;
            case 0xbf: executeFShiftedRun(KEY_PCT); break;

            case 0xc0: executeGShiftedRun(KEY_DOT); break;
            case 0xc1: executeGShiftedRun(KEY_EEX); break;
            case 0xc2: executeGShiftedRun(KEY_CHS); break;
            case 0xc6: executeGShiftedRun(KEY_N); break;
            case 0xc7: executeGShiftedRun(KEY_I); break;
            case 0xc8: executeGShiftedRun(KEY_PV); break;
            case 0xc9: executeGShiftedRun(KEY_PMT); break;
            case 0xca: executeGShiftedRun(KEY_FV); break;
            case 0xcb: executeGShiftedRun(KEY_YX); break;
            case 0xcc: executeGShiftedRun(KEY_INV); break;
            case 0xcd: executeGShiftedRun(KEY_PCT_T); break;
            case 0xce: executeGShiftedRun(KEY_DELTA_PCT); break;
            case 0xcf: executeGShiftedRun(KEY_PCT); break;

            case 0xd0: executeGShiftedRun(KEY_0); break;
            case 0xd1: executeGShiftedRun(KEY_1); break;
            case 0xd2: executeGShiftedRun(KEY_2); break;
            case 0xd3: executeGShiftedRun(KEY_3); break;
            case 0xd4: executeUnshiftedRun(KEY_ENTER); break;
            case 0xd5: executeGShiftedRun(KEY_ENTER); break;
            case 0xd6: executeGShiftedRun(KEY_6); break;
            case 0xd7: executeGShiftedRun(KEY_7); break;
            case 0xd8: executeGShiftedRun(KEY_8); break;
            case 0xd9: executeRclGKey(KEY_I); break;
            case 0xda: executeRclGKey(KEY_PMT); break;
            case 0xdb: executeRclGKey(KEY_RS); break;
            case 0xdc: executeUnshiftedRun(KEY_RDN); break;
            case 0xdd: executeFShiftedRun(KEY_SST); break;
            case 0xde: executeRclGKey(KEY_FV); break;
            case 0xdf: executeRclGKey(KEY_N); break;

            case 0xe0: executeGShiftedRun(KEY_SIGMA_PLUS); break;
            case 0xe1: executeUnshiftedRun(KEY_SIGMA_PLUS); break;
            default: break;
        }
    }
}
