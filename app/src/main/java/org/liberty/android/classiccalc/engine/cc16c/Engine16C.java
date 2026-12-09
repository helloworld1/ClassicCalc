package org.liberty.android.classiccalc.engine.cc16c;

import java.math.BigInteger;
import org.liberty.android.classiccalc.engine.VoyagerEngine;
import org.liberty.android.classiccalc.engine.voyager.AbstractVoyagerEngine;
import org.liberty.android.classiccalc.engine.voyager.CalcErrorException;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd;
import org.liberty.android.classiccalc.engine.voyager.VoyagerDisplay;
import org.liberty.android.classiccalc.engine.voyager.VoyagerKeys;
import org.liberty.android.classiccalc.engine.voyager.VoyagerStack;

/**
 * 100% pure-Java, ROM-free implementation of the 1982 CC 16C Computer Scientist calculator,
 * reproducing hardware-accurate 1..64-bit integer bases, complement modes, shifts/rotates/masks,
 * double-precision multiply/divide, floating-point mode with conversions, 406-nibble shared pool,
 * hold-to-preview status/radix displays, native-speed programming, and legacy {@code calc16}
 * migration.
 */
public final class Engine16C extends AbstractVoyagerEngine {

    // Physical 40-key CC 16C layout indices (row-major 4 x 10)
    public static final int KEY_A = 0;
    public static final int KEY_B = 1;
    public static final int KEY_C = 2;
    public static final int KEY_D = 3;
    public static final int KEY_E = 4;
    public static final int KEY_F_HEX = 5;
    public static final int KEY_7 = VoyagerKeys.KEY_7;
    public static final int KEY_8 = VoyagerKeys.KEY_8;
    public static final int KEY_9 = VoyagerKeys.KEY_9;
    public static final int KEY_DIV = VoyagerKeys.KEY_DIV;

    public static final int KEY_GSB = 10;
    public static final int KEY_GTO = 11;
    public static final int KEY_HEX = 12;
    public static final int KEY_DEC = 13;
    public static final int KEY_OCT = 14;
    public static final int KEY_BIN = 15;
    public static final int KEY_4 = VoyagerKeys.KEY_4;
    public static final int KEY_5 = VoyagerKeys.KEY_5;
    public static final int KEY_6 = VoyagerKeys.KEY_6;
    public static final int KEY_MUL = VoyagerKeys.KEY_MUL;

    public static final int KEY_RS = 20;
    public static final int KEY_SST = 21;
    public static final int KEY_RDN = 22;
    public static final int KEY_XY = 23;
    public static final int KEY_BSP = 24;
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
    public static final int KEY_CHS = 38;
    public static final int KEY_ADD = VoyagerKeys.KEY_ADD;

    private final State16C s = new State16C();

    public Engine16C(VoyagerEngine.Callback callback) {
        this("/data/data/org.liberty.android.classiccalc/calc16", callback);
    }

    public Engine16C(String stateFilePath, VoyagerEngine.Callback callback) {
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
    public synchronized String swapDecimalSep() {
        commitActiveEntry();
        s.commaDecimal = !s.commaDecimal;
        refreshAndEmitLcd();
        return currentLcd;
    }

    @Override
    public synchronized byte[] exportStateBytes() {
        return s.exportBytes();
    }

    @Override
    public synchronized String importStateBytes(byte[] snapshot) {
        clearKeyQueue();
        if (!tryImportSerializedState(snapshot)) {
            resetToCleanState();
            showCorruptedStateError();
        }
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
    }

    @Override
    protected void showCorruptedStateError() {
        s.errorCode = CalcErrorException.PR_ERROR;
    }

    @Override
    protected boolean tryImportSerializedState(byte[] data) {
        return s.importBytes(data);
    }

    // -------------------------------------------------------------------------
    // Top-Level Keystroke Dispatch
    // -------------------------------------------------------------------------

    @Override
    protected synchronized void processKey(int keyCode) {
        if (keyCode == 35) {
            keyCode = KEY_ENTER;
        }
        if (keyCode < 0 || keyCode >= 40 || keyCode == KEY_ON) {
            return;
        }
        if (s.errorCode >= 0) {
            s.errorCode = -1;
            s.prefix = State16C.Prefix.NONE;
            s.gtoDotCount = 0;
            s.gtoDotAccum = 0;
            refreshAndEmitLcd();
            return;
        }

        try {
            if (s.prgmMode) {
                processPrgmKey(keyCode);
            } else {
                processRunKey(keyCode);
            }
        } catch (CalcErrorException e) {
            cancelPendingEntryAndPrefixes();
            s.returnDepth = 0;
            s.errorCode = e.errorCode;
        }
        refreshAndEmitLcd();
    }

    private void cancelPendingEntryAndPrefixes() {
        s.intEntryActive = false;
        s.floatEntry.cancel();
        s.prefix = State16C.Prefix.NONE;
        s.gtoDotCount = 0;
        s.gtoDotAccum = 0;
    }

    // -------------------------------------------------------------------------
    // RUN Mode Dispatch
    // -------------------------------------------------------------------------

    private void processRunKey(int keyCode) {
        State16C.Prefix p = s.prefix;
        if (p == State16C.Prefix.F) {
            handleRunFKey(keyCode);
            return;
        }
        if (p == State16C.Prefix.G) {
            handleRunGKey(keyCode);
            return;
        }
        if (p != State16C.Prefix.NONE) {
            handleRunMultiKey(p, keyCode);
            return;
        }

        if (keyCode == KEY_F) {
            s.prefix = State16C.Prefix.F;
            return;
        }
        if (keyCode == KEY_G) {
            s.prefix = State16C.Prefix.G;
            return;
        }
        if (keyCode == KEY_GTO) {
            s.prefix = State16C.Prefix.GTO;
            return;
        }
        if (keyCode == KEY_GSB) {
            s.prefix = State16C.Prefix.GSB;
            return;
        }
        if (keyCode == KEY_STO) {
            s.prefix = State16C.Prefix.STO;
            return;
        }
        if (keyCode == KEY_RCL) {
            s.prefix = State16C.Prefix.RCL;
            return;
        }
        if (keyCode == KEY_BSP) {
            handleBackspaceRun();
            return;
        }
        if (keyCode == KEY_SST) {
            handleRunSst();
            return;
        }
        if (keyCode == KEY_RS) {
            runProgramFrom(s.pc, false);
            return;
        }

        int opcode = Program16C.encodeUnshifted(keyCode);
        if (opcode != Program16C.OP_INVALID) {
            executeProgramStep(opcode, false);
        }
    }

    private void handleRunFKey(int keyCode) {
        s.prefix = State16C.Prefix.NONE;
        if (keyCode == KEY_F || keyCode == KEY_G) {
            s.prefix = (keyCode == KEY_F) ? State16C.Prefix.F : State16C.Prefix.G;
            return;
        }
        if (keyCode == KEY_RCL) { // f FLOAT
            s.prefix = State16C.Prefix.F_FLOAT;
            return;
        }
        if (keyCode == KEY_ENTER) { // f WINDOW
            if (!s.floatMode) {
                s.prefix = State16C.Prefix.F_WINDOW;
            }
            return;
        }
        if (keyCode == KEY_0) { // f MEM
            commitActiveEntry();
            showHoldPreview(s.formatMemPreview());
            return;
        }
        if (keyCode == KEY_DOT) { // f STATUS
            commitActiveEntry();
            showHoldPreview(s.formatStatusPreview());
            return;
        }
        if (keyCode == KEY_BSP) { // f CLEAR PREFIX
            if (s.floatMode) {
                String mantPreview = s.formatClearPrefixFloatMantissa();
                commitActiveEntry();
                showHoldPreview(mantPreview);
            }
            return;
        }
        if (keyCode == KEY_RDN) { // f CLEAR PRGM (ignored in RUN mode)
            return;
        }
        if (keyCode >= KEY_HEX && keyCode <= KEY_BIN) { // f SHOW HEX/DEC/OCT/BIN
            if (s.floatMode) {
                return;
            }
            commitActiveEntry();
            State16C.Base previewBase = keyToBase(keyCode - KEY_HEX);
            showHoldPreview(s.formatShowBasePreview(previewBase));
            return;
        }
        int opcode = Program16C.encodeFKey(keyCode);
        if (opcode != Program16C.OP_INVALID) {
            executeProgramStep(opcode, false);
        }
    }

    private void handleRunGKey(int keyCode) {
        s.prefix = State16C.Prefix.NONE;
        if (keyCode == KEY_F || keyCode == KEY_G) {
            s.prefix = (keyCode == KEY_F) ? State16C.Prefix.F : State16C.Prefix.G;
            return;
        }
        if (keyCode == KEY_GTO) { // g LBL (ignored in RUN mode)
            s.prefix = State16C.Prefix.G_LBL;
            return;
        }
        if (keyCode == KEY_4) {
            s.prefix = State16C.Prefix.G_SF;
            return;
        }
        if (keyCode == KEY_5) {
            s.prefix = State16C.Prefix.G_CF;
            return;
        }
        if (keyCode == KEY_6) {
            s.prefix = State16C.Prefix.G_FQ;
            return;
        }
        if (keyCode == KEY_RS) { // g P/R
            commitActiveEntry();
            s.prgmMode = true;
            return;
        }
        if (keyCode == KEY_SST) { // g BST
            commitActiveEntry();
            if (!s.program.isEmpty()) {
                s.pc = (s.pc > 0) ? (s.pc - 1) : s.program.size();
                int op = (s.pc > 0) ? (s.program.get(s.pc - 1) & 0xff) : 0;
                showHoldPreview(Program16C.formatPrgmStep(s.pc, op) + s.getStatusIndicators());
            } else {
                showHoldPreview(Program16C.formatPrgmStep(0, 0) + s.getStatusIndicators());
            }
            return;
        }
        int opcode = Program16C.encodeGKey(keyCode);
        if (opcode != Program16C.OP_INVALID) {
            executeProgramStep(opcode, false);
        }
    }

    private void handleRunMultiKey(State16C.Prefix p, int keyCode) {
        if (p == State16C.Prefix.GTO_DOT) {
            int d = VoyagerKeys.keyToDigit(keyCode);
            if (d < 0) {
                s.prefix = State16C.Prefix.NONE;
                s.gtoDotCount = 0;
                s.gtoDotAccum = 0;
                return;
            }
            s.gtoDotAccum = s.gtoDotAccum * 10 + d;
            s.gtoDotCount++;
            if (s.gtoDotCount == 3) {
                int targetStep = s.gtoDotAccum;
                s.prefix = State16C.Prefix.NONE;
                s.gtoDotCount = 0;
                s.gtoDotAccum = 0;
                if (targetStep > s.program.size()) {
                    throw new CalcErrorException(4);
                }
                s.pc = targetStep;
            }
            return;
        }

        if (p == State16C.Prefix.GTO && keyCode == KEY_DOT) {
            s.prefix = State16C.Prefix.GTO_DOT;
            s.gtoDotCount = 0;
            s.gtoDotAccum = 0;
            return;
        }
        if ((p == State16C.Prefix.STO || p == State16C.Prefix.RCL) && keyCode == KEY_DOT) {
            s.prefix = (p == State16C.Prefix.STO) ? State16C.Prefix.STO_DOT : State16C.Prefix.RCL_DOT;
            return;
        }

        s.prefix = State16C.Prefix.NONE;
        int hexArg = keyToHex0To15(keyCode);
        switch (p) {
            case GTO:
                if (keyCode == KEY_SST) { // GTO I
                    executeProgramStep(0xb7, false);
                } else if (hexArg >= 0) {
                    executeProgramStep(Program16C.encodeGto(hexArg), false);
                }
                return;
            case GSB:
                if (keyCode == KEY_SST) { // GSB I
                    executeProgramStep(0xc7, false);
                } else if (hexArg >= 0) {
                    executeProgramStep(Program16C.encodeGsb(hexArg), false);
                }
                return;
            case STO:
                if (keyCode == KEY_RS) { // STO (i)
                    executeProgramStep(0xd5, false);
                } else if (keyCode == KEY_SST) { // STO I
                    executeProgramStep(0xd6, false);
                } else if (hexArg >= 0) {
                    executeProgramStep(Program16C.encodeSto(hexArg), false);
                }
                return;
            case STO_DOT:
                if (hexArg >= 0) {
                    executeProgramStep(Program16C.encodeSto(16 + hexArg), false);
                }
                return;
            case RCL:
                if (keyCode == KEY_RS) { // RCL (i)
                    executeProgramStep(0xb5, false);
                } else if (keyCode == KEY_SST) { // RCL I
                    executeProgramStep(0xb6, false);
                } else if (hexArg >= 0) {
                    executeProgramStep(Program16C.encodeRcl(hexArg), false);
                }
                return;
            case RCL_DOT:
                if (hexArg >= 0) {
                    executeProgramStep(Program16C.encodeRcl(16 + hexArg), false);
                }
                return;
            case G_LBL:
                // Labels ignored when typed directly in RUN mode
                return;
            case G_SF: {
                int op = Program16C.encodeSf(keyToHex0To15(keyCode));
                if (op != Program16C.OP_INVALID) {
                    executeProgramStep(op, false);
                } else if (VoyagerKeys.keyToDigit(keyCode) >= 6 || (hexArg >= 6 && hexArg <= 15)) {
                    throw new CalcErrorException(1);
                }
                return;
            }
            case G_CF: {
                int op = Program16C.encodeCf(keyToHex0To15(keyCode));
                if (op != Program16C.OP_INVALID) {
                    executeProgramStep(op, false);
                } else if (hexArg >= 6) {
                    throw new CalcErrorException(1);
                }
                return;
            }
            case G_FQ: {
                int op = Program16C.encodeFQuery(keyToHex0To15(keyCode));
                if (op != Program16C.OP_INVALID) {
                    executeProgramStep(op, false);
                } else if (hexArg >= 6) {
                    throw new CalcErrorException(1);
                }
                return;
            }
            case F_WINDOW: {
                int d = VoyagerKeys.keyToDigit(keyCode);
                int op = Program16C.encodeWindow(d);
                if (op != Program16C.OP_INVALID) {
                    executeProgramStep(op, false);
                } else if (d >= 8 || keyCode == KEY_CHS || (hexArg >= 8 && hexArg <= 15)) {
                    throw new CalcErrorException(1);
                }
                return;
            }
            case F_FLOAT:
                if (keyCode == KEY_DOT) {
                    executeProgramStep(0x3a, false);
                } else {
                    int d = VoyagerKeys.keyToDigit(keyCode);
                    int op = Program16C.encodeFloat(d);
                    if (op != Program16C.OP_INVALID) {
                        executeProgramStep(op, false);
                    }
                }
                return;
            default:
                return;
        }
    }

    // -------------------------------------------------------------------------
    // PRGM Mode Dispatch
    // -------------------------------------------------------------------------

    private void processPrgmKey(int keyCode) {
        State16C.Prefix p = s.prefix;
        if (p == State16C.Prefix.F) {
            handlePrgmFKey(keyCode);
            return;
        }
        if (p == State16C.Prefix.G) {
            handlePrgmGKey(keyCode);
            return;
        }
        if (p != State16C.Prefix.NONE) {
            handlePrgmMultiKey(p, keyCode);
            return;
        }

        if (keyCode == KEY_F) {
            s.prefix = State16C.Prefix.F;
            return;
        }
        if (keyCode == KEY_G) {
            s.prefix = State16C.Prefix.G;
            return;
        }
        if (keyCode == KEY_GTO) {
            s.prefix = State16C.Prefix.GTO;
            return;
        }
        if (keyCode == KEY_GSB) {
            s.prefix = State16C.Prefix.GSB;
            return;
        }
        if (keyCode == KEY_STO) {
            s.prefix = State16C.Prefix.STO;
            return;
        }
        if (keyCode == KEY_RCL) {
            s.prefix = State16C.Prefix.RCL;
            return;
        }
        if (keyCode == KEY_SST) {
            if (!s.program.isEmpty()) {
                s.pc = (s.pc >= s.program.size()) ? 0 : (s.pc + 1);
            }
            return;
        }
        if (keyCode == KEY_BSP) {
            s.deleteCurrentProgramStep();
            return;
        }

        int opcode = Program16C.encodeUnshifted(keyCode);
        if (opcode != Program16C.OP_INVALID) {
            s.appendProgramByte((byte) opcode);
        }
    }

    private void handlePrgmFKey(int keyCode) {
        s.prefix = State16C.Prefix.NONE;
        if (keyCode == KEY_F || keyCode == KEY_G) {
            s.prefix = (keyCode == KEY_F) ? State16C.Prefix.F : State16C.Prefix.G;
            return;
        }
        if (keyCode == KEY_RDN) { // f CLEAR PRGM
            s.clearProgram();
            return;
        }
        if (keyCode == KEY_RCL) {
            s.prefix = State16C.Prefix.F_FLOAT;
            return;
        }
        if (keyCode == KEY_ENTER) {
            s.prefix = State16C.Prefix.F_WINDOW;
            return;
        }
        int opcode = Program16C.encodeFKey(keyCode);
        if (opcode != Program16C.OP_INVALID) {
            s.appendProgramByte((byte) opcode);
        }
    }

    private void handlePrgmGKey(int keyCode) {
        s.prefix = State16C.Prefix.NONE;
        if (keyCode == KEY_F || keyCode == KEY_G) {
            s.prefix = (keyCode == KEY_F) ? State16C.Prefix.F : State16C.Prefix.G;
            return;
        }
        if (keyCode == KEY_RS) { // g P/R
            s.prgmMode = false;
            return;
        }
        if (keyCode == KEY_SST) { // g BST
            if (!s.program.isEmpty()) {
                s.pc = (s.pc > 0) ? (s.pc - 1) : s.program.size();
            }
            return;
        }
        if (keyCode == KEY_GTO) {
            s.prefix = State16C.Prefix.G_LBL;
            return;
        }
        if (keyCode == KEY_4) {
            s.prefix = State16C.Prefix.G_SF;
            return;
        }
        if (keyCode == KEY_5) {
            s.prefix = State16C.Prefix.G_CF;
            return;
        }
        if (keyCode == KEY_6) {
            s.prefix = State16C.Prefix.G_FQ;
            return;
        }
        int opcode = Program16C.encodeGKey(keyCode);
        if (opcode != Program16C.OP_INVALID) {
            s.appendProgramByte((byte) opcode);
        }
    }

    private void handlePrgmMultiKey(State16C.Prefix p, int keyCode) {
        if ((p == State16C.Prefix.STO || p == State16C.Prefix.RCL) && keyCode == KEY_DOT) {
            s.prefix = (p == State16C.Prefix.STO) ? State16C.Prefix.STO_DOT : State16C.Prefix.RCL_DOT;
            return;
        }
        s.prefix = State16C.Prefix.NONE;
        int hexArg = keyToHex0To15(keyCode);
        int opcode = Program16C.OP_INVALID;
        switch (p) {
            case GTO:
                opcode = (keyCode == KEY_SST) ? 0xb7 : Program16C.encodeGto(hexArg);
                break;
            case GSB:
                opcode = (keyCode == KEY_SST) ? 0xc7 : Program16C.encodeGsb(hexArg);
                break;
            case STO:
                opcode = (keyCode == KEY_RS)
                        ? 0xd5
                        : ((keyCode == KEY_SST) ? 0xd6 : Program16C.encodeSto(hexArg));
                break;
            case STO_DOT:
                if (hexArg >= 0) {
                    opcode = Program16C.encodeSto(16 + hexArg);
                }
                break;
            case RCL:
                opcode = (keyCode == KEY_RS)
                        ? 0xb5
                        : ((keyCode == KEY_SST) ? 0xb6 : Program16C.encodeRcl(hexArg));
                break;
            case RCL_DOT:
                if (hexArg >= 0) {
                    opcode = Program16C.encodeRcl(16 + hexArg);
                }
                break;
            case G_LBL:
                opcode = Program16C.encodeLbl(hexArg);
                break;
            case G_SF:
                opcode = Program16C.encodeSf(keyToHex0To15(keyCode));
                if (opcode == Program16C.OP_INVALID && hexArg >= 6) {
                    throw new CalcErrorException(1);
                }
                break;
            case G_CF:
                opcode = Program16C.encodeCf(keyToHex0To15(keyCode));
                if (opcode == Program16C.OP_INVALID && hexArg >= 6) {
                    throw new CalcErrorException(1);
                }
                break;
            case G_FQ:
                opcode = Program16C.encodeFQuery(keyToHex0To15(keyCode));
                if (opcode == Program16C.OP_INVALID && hexArg >= 6) {
                    throw new CalcErrorException(1);
                }
                break;
            case F_WINDOW: {
                int d = VoyagerKeys.keyToDigit(keyCode);
                opcode = Program16C.encodeWindow(d);
                if (opcode == Program16C.OP_INVALID
                        && (d >= 8 || keyCode == KEY_CHS || hexArg >= 8)) {
                    throw new CalcErrorException(1);
                }
                break;
            }
            case F_FLOAT:
                if (keyCode == KEY_DOT) {
                    opcode = 0x3a;
                } else {
                    int d = VoyagerKeys.keyToDigit(keyCode);
                    opcode = Program16C.encodeFloat(d);
                    if (opcode == Program16C.OP_INVALID && hexArg >= 10) {
                        throw new CalcErrorException(1);
                    }
                }
                break;
            default:
                break;
        }
        if (opcode != Program16C.OP_INVALID) {
            s.appendProgramByte((byte) opcode);
        }
    }

    // -------------------------------------------------------------------------
    // Unified Instruction Execution (RUN + PRGM)
    // -------------------------------------------------------------------------

    private void executeProgramStep(int opcode, boolean inProgram) {
        Program16C.DecodedOp op = Program16C.decode(opcode);
        switch (op.kind) {
            case DIGIT_OR_HEX:
                handleDigitInput(op.arg);
                return;
            case DOT:
                if (s.floatMode) {
                    VoyagerStack fs = s.borrowFloatStack();
                    s.floatEntry.appendDot(fs);
                    s.commitFloatStack(fs);
                }
                return;
            case EEX:
                if (s.floatMode) {
                    VoyagerStack fs = s.borrowFloatStack();
                    s.floatEntry.activateEex(fs);
                    s.commitFloatStack(fs);
                }
                return;
            case CHS:
                if (s.floatMode) {
                    Float16C.chs(s);
                } else {
                    s.intEntryActive = false;
                    IntegerAlu16C.chs(s);
                }
                return;
            case ENTER:
                commitActiveEntry();
                if (s.floatMode) {
                    VoyagerStack fs = s.borrowFloatStack();
                    fs.enter();
                    s.commitFloatStack(fs);
                } else {
                    s.enterInt();
                }
                return;
            case CLX:
                if (s.floatMode) {
                    VoyagerStack fs = s.borrowFloatStack();
                    fs.clx();
                    s.commitFloatStack(fs);
                    s.floatEntry.cancel();
                } else {
                    s.clxInt();
                }
                return;
            case SWAP_XY:
                commitActiveEntry();
                if (s.floatMode) {
                    VoyagerStack fs = s.borrowFloatStack();
                    fs.swapXY();
                    s.commitFloatStack(fs);
                } else {
                    s.swapXYInt();
                }
                return;
            case ROLL_DOWN:
                commitActiveEntry();
                if (s.floatMode) {
                    VoyagerStack fs = s.borrowFloatStack();
                    fs.rollDown();
                    s.commitFloatStack(fs);
                } else {
                    s.rollDownInt();
                }
                return;
            case ROLL_UP:
                commitActiveEntry();
                if (s.floatMode) {
                    VoyagerStack fs = s.borrowFloatStack();
                    fs.rollUp();
                    s.commitFloatStack(fs);
                } else {
                    s.rollUpInt();
                }
                return;
            case LSTX:
                commitActiveEntry();
                if (s.floatMode) {
                    VoyagerStack fs = s.borrowFloatStack();
                    fs.recallLstX();
                    s.commitFloatStack(fs);
                } else {
                    s.pushInt(s.intLstX);
                }
                return;
            case ADD:
                commitActiveEntry();
                if (s.floatMode) Float16C.add(s); else IntegerAlu16C.add(s);
                return;
            case SUB:
                commitActiveEntry();
                if (s.floatMode) Float16C.sub(s); else IntegerAlu16C.sub(s);
                return;
            case MUL:
                commitActiveEntry();
                if (s.floatMode) Float16C.mul(s); else IntegerAlu16C.mul(s);
                return;
            case DIV:
                commitActiveEntry();
                if (s.floatMode) Float16C.div(s); else IntegerAlu16C.div(s);
                return;
            case SQRT:
                commitActiveEntry();
                if (s.floatMode) Float16C.sqrt(s); else IntegerAlu16C.sqrt(s);
                return;
            case ABS:
                commitActiveEntry();
                if (s.floatMode) Float16C.abs(s); else IntegerAlu16C.abs(s);
                return;
            case INV:
                if (s.floatMode) {
                    commitActiveEntry();
                    Float16C.reciprocal(s);
                }
                return;
            case SET_BASE:
                handleSetBase(keyToBase(op.arg));
                return;
            case FLOAT_FIX:
                handleSetFloat(op.arg, false);
                return;
            case FLOAT_SCI:
                handleSetFloat(4, true);
                return;
            case SHOW_BASE:
                // Only reached interactively via RUN f prefix or ignored in program
                return;
            case WINDOW:
                if (!s.floatMode) {
                    commitActiveEntry();
                    s.windowScroll = op.arg * 8;
                }
                return;
            case SCROLL_LEFT:
                if (!s.floatMode) {
                    commitActiveEntry();
                    if (s.windowScroll > 0) {
                        s.windowScroll--;
                    }
                }
                return;
            case SCROLL_RIGHT:
                if (!s.floatMode) {
                    commitActiveEntry();
                    if (s.windowScroll < 63) {
                        s.windowScroll++;
                    }
                }
                return;
            case SET_COMPL:
                if (!s.floatMode) {
                    commitActiveEntry();
                    s.complement = op.arg;
                    s.windowScroll = 0;
                }
                return;
            case WSIZE:
                if (!s.floatMode) {
                    commitActiveEntry();
                    long mag = State16C.magnitudeOf(s.intX, s.wsize, s.complement);
                    if (Long.compareUnsigned(mag, 64L) > 0) {
                        throw new CalcErrorException(2);
                    }
                    int newW = (mag == 0L) ? 64 : (int) mag;
                    s.wsize = newW;
                    s.intLstX = s.intX;
                    s.intX = s.intY & s.mask();
                    s.intY = s.intZ & s.mask();
                    s.intZ = s.intT & s.mask();
                    s.intT = s.intT & s.mask();
                    s.windowScroll = 0;
                    s.stackLiftEnabled = true;
                }
                return;
            case CLEAR_REG:
                commitActiveEntry();
                s.clearRegisters();
                return;
            case STO:
                commitActiveEntry();
                storeRegister(op.arg);
                return;
            case RCL:
                commitActiveEntry();
                recallRegister(op.arg);
                return;
            case STO_I:
                commitActiveEntry();
                if (s.floatMode) {
                    s.fltI = s.fltX;
                } else {
                    s.writeIntI(s.intX, s.wsize, s.complement);
                }
                s.windowScroll = 0;
                return;
            case RCL_I:
                commitActiveEntry();
                if (s.floatMode) {
                    VoyagerStack fs = s.borrowFloatStack();
                    fs.push(s.fltI);
                    s.commitFloatStack(fs);
                } else {
                    s.pushInt(s.intILow);
                }
                return;
            case STO_IND_I:
                commitActiveEntry();
                storeRegister(s.resolveIndirectRegIndex());
                return;
            case RCL_IND_I:
                commitActiveEntry();
                recallRegister(s.resolveIndirectRegIndex());
                return;
            case SWAP_X_I:
                commitActiveEntry();
                if (s.floatMode) {
                    VoyagerBcd tmp = s.fltX;
                    s.fltX = s.fltI;
                    s.fltI = tmp;
                    s.stackLiftEnabled = true;
                } else {
                    long oldX = s.intX;
                    s.intX = s.intILow & s.mask();
                    s.writeIntI(oldX, s.wsize, s.complement);
                    s.stackLiftEnabled = true;
                    s.windowScroll = 0;
                }
                return;
            case SWAP_X_IND_I:
                commitActiveEntry();
                swapWithRegister(s.resolveIndirectRegIndex());
                return;
            case SF:
                commitActiveEntry();
                s.flags[op.arg] = true;
                s.windowScroll = 0;
                return;
            case CF:
                commitActiveEntry();
                s.flags[op.arg] = false;
                s.windowScroll = 0;
                return;
            case F_QUERY:
                commitActiveEntry();
                handleConditionalResult(s.flags[op.arg], inProgram);
                return;
            case DSZ:
                commitActiveEntry();
                handleConditionalResult(
                        s.floatMode
                                ? Float16C.stepIndexCounter(s, false)
                                : IntegerAlu16C.stepIndexCounter(s, false),
                        inProgram);
                return;
            case ISZ:
                commitActiveEntry();
                handleConditionalResult(
                        s.floatMode
                                ? Float16C.stepIndexCounter(s, true)
                                : IntegerAlu16C.stepIndexCounter(s, true),
                        inProgram);
                return;
            case COND_TEST:
                commitActiveEntry();
                boolean passed = s.floatMode
                        ? Float16C.testCondition(s, op.arg)
                        : IntegerAlu16C.testCondition(s, op.arg);
                handleConditionalResult(passed, inProgram);
                return;
            case BIT_TEST:
                if (!s.floatMode) {
                    commitActiveEntry();
                    handleConditionalResult(IntegerAlu16C.testBit(s), inProgram);
                }
                return;
            case RMD:
            case DBL_MUL:
            case DBL_DIV:
            case DBL_REM:
            case AND:
            case OR:
            case XOR:
            case NOT:
            case SL:
            case SR:
            case ASR:
            case LJ:
            case RL:
            case RR:
            case RLC:
            case RRC:
            case RLN:
            case RRN:
            case RLCN:
            case RRCN:
            case MASKL:
            case MASKR:
            case SB:
            case CB:
            case POP_COUNT:
                if (!s.floatMode) {
                    commitActiveEntry();
                    executeIntegerOnlyOp(op.kind);
                }
                return;
            case LBL:
                return;
            case GTO:
                commitActiveEntry();
                s.pc = findLabelStep(op.arg);
                return;
            case GTO_I:
                commitActiveEntry();
                s.pc = resolveIndirectJumpTarget();
                return;
            case GSB:
                commitActiveEntry();
                if (inProgram) {
                    pushReturnAddress(s.pc);
                    s.pc = findLabelStep(op.arg);
                } else {
                    int target = findLabelStep(op.arg);
                    s.returnDepth = 0;
                    pushReturnAddress(s.pc);
                    runProgramFrom(target, true);
                }
                return;
            case GSB_I: {
                commitActiveEntry();
                int target = resolveIndirectJumpTarget();
                if (inProgram) {
                    pushReturnAddress(s.pc);
                    s.pc = target;
                } else {
                    s.returnDepth = 0;
                    pushReturnAddress(s.pc);
                    runProgramFrom(target, true);
                }
                return;
            }
            case RTN:
                commitActiveEntry();
                if (inProgram && s.returnDepth > 0) {
                    s.pc = s.returnStack[--s.returnDepth];
                } else {
                    s.pc = 0;
                }
                return;
            case PSE:
                commitActiveEntry();
                if (inProgram) {
                    pauseInterruptibly(renderLcd());
                }
                return;
            case RS:
            default:
                return;
        }
    }

    private void executeIntegerOnlyOp(Program16C.OpKind kind) {
        switch (kind) {
            case RMD: IntegerAlu16C.rmd(s); return;
            case DBL_MUL: IntegerAlu16C.dblMul(s); return;
            case DBL_DIV: IntegerAlu16C.dblDiv(s, false); return;
            case DBL_REM: IntegerAlu16C.dblDiv(s, true); return;
            case AND: IntegerAlu16C.and(s); return;
            case OR: IntegerAlu16C.or(s); return;
            case XOR: IntegerAlu16C.xor(s); return;
            case NOT: IntegerAlu16C.not(s); return;
            case SL: IntegerAlu16C.shiftLeft1(s); return;
            case SR: IntegerAlu16C.shiftRight1(s); return;
            case ASR: IntegerAlu16C.arithShiftRight1(s); return;
            case LJ: IntegerAlu16C.leftJustify(s); return;
            case RL: IntegerAlu16C.rotateLeft1(s, false); return;
            case RR: IntegerAlu16C.rotateRight1(s, false); return;
            case RLC: IntegerAlu16C.rotateLeft1(s, true); return;
            case RRC: IntegerAlu16C.rotateRight1(s, true); return;
            case RLN: IntegerAlu16C.rotateN(s, true, false); return;
            case RRN: IntegerAlu16C.rotateN(s, false, false); return;
            case RLCN: IntegerAlu16C.rotateN(s, true, true); return;
            case RRCN: IntegerAlu16C.rotateN(s, false, true); return;
            case MASKL: IntegerAlu16C.mask(s, true); return;
            case MASKR: IntegerAlu16C.mask(s, false); return;
            case SB: IntegerAlu16C.setOrClearBit(s, true); return;
            case CB: IntegerAlu16C.setOrClearBit(s, false); return;
            case POP_COUNT: IntegerAlu16C.popCount(s); return;
            default:
        }
    }

    // -------------------------------------------------------------------------
    // Input Handling, Mode Transitions, Registers & Program Flow
    // -------------------------------------------------------------------------

    private void handleDigitInput(int digitVal) {
        if (s.floatMode) {
            if (digitVal > 9) {
                return;
            }
            VoyagerStack fs = s.borrowFloatStack();
            s.floatEntry.appendDigit(digitVal, fs);
            s.commitFloatStack(fs);
            return;
        }
        if (digitVal >= s.base.radix) {
            return;
        }
        if (!s.intEntryActive) {
            s.pushInt(digitVal);
            s.intEntryActive = true;
            s.intEntryDigits = 1;
            return;
        }
        int radix = s.base.radix;
        BigInteger next = State16C.toUnsignedBigInt(s.intX)
                .multiply(BigInteger.valueOf(radix))
                .add(BigInteger.valueOf(digitVal));
        if (next.compareTo(BigInteger.ONE.shiftLeft(s.wsize)) >= 0) {
            return;
        }
        s.intX = next.longValue() & s.mask();
        s.intEntryDigits++;
        s.stackLiftEnabled = true;
        s.windowScroll = 0;
    }

    private void handleBackspaceRun() {
        if (s.floatMode) {
            if (s.floatEntry.isActive()) {
                VoyagerStack fs = s.borrowFloatStack();
                s.floatEntry.backspace(fs);
                s.commitFloatStack(fs);
            } else {
                VoyagerStack fs = s.borrowFloatStack();
                fs.clx();
                s.commitFloatStack(fs);
            }
            return;
        }
        if (s.intEntryActive) {
            long q = Long.divideUnsigned(s.intX & s.mask(), s.base.radix);
            s.intX = q;
            s.windowScroll = 0;
            if (s.intEntryDigits > 1) {
                s.intEntryDigits--;
            } else {
                s.intEntryDigits = 0;
                s.intEntryActive = false;
                s.stackLiftEnabled = false;
            }
        } else {
            s.clxInt();
        }
    }

    private void commitActiveEntry() {
        if (s.floatMode) {
            if (s.floatEntry.isActive()) {
                VoyagerStack fs = s.borrowFloatStack();
                s.floatEntry.commit(fs);
                s.commitFloatStack(fs);
            }
        } else {
            if (s.intEntryActive) {
                s.intEntryActive = false;
                s.intEntryDigits = 0;
                s.stackLiftEnabled = true;
            }
        }
    }

    private void handleSetBase(State16C.Base target) {
        commitActiveEntry();
        if (s.floatMode) {
            Float16C.convertFloatToInt(s, target);
        } else {
            s.base = target;
            s.windowScroll = 0;
        }
    }

    private void handleSetFloat(int digits, boolean sci) {
        commitActiveEntry();
        if (s.floatMode) {
            s.floatDigits = digits;
            s.floatSciMode = sci;
        } else {
            Float16C.convertIntToFloat(s, digits, sci);
        }
    }

    private void storeRegister(int regIdx) {
        if (s.floatMode) {
            s.writeFloatReg(regIdx, s.fltX);
        } else {
            s.writeIntReg(regIdx, s.intX);
        }
    }

    private void recallRegister(int regIdx) {
        if (s.floatMode) {
            VoyagerStack fs = s.borrowFloatStack();
            fs.push(s.readFloatReg(regIdx));
            s.commitFloatStack(fs);
        } else {
            s.pushInt(s.readIntReg(regIdx));
        }
    }

    private void swapWithRegister(int regIdx) {
        if (s.floatMode) {
            VoyagerBcd regVal = s.readFloatReg(regIdx);
            s.writeFloatReg(regIdx, s.fltX);
            s.fltX = regVal;
            s.stackLiftEnabled = true;
        } else {
            long regVal = s.readIntReg(regIdx);
            s.writeIntReg(regIdx, s.intX);
            s.intX = regVal & s.mask();
            s.stackLiftEnabled = true;
            s.windowScroll = 0;
        }
    }

    private void handleConditionalResult(boolean conditionTrue, boolean inProgram) {
        if (!conditionTrue && inProgram) {
            advancePcByOne();
        }
    }

    private void advancePcByOne() {
        if (s.program.isEmpty()) {
            s.pc = 0;
        } else if (s.pc >= s.program.size()) {
            s.pc = 0;
        } else {
            s.pc++;
        }
    }

    private int findLabelStep(int label0To15) {
        int n = s.program.size();
        if (n == 0) {
            throw new CalcErrorException(4);
        }
        int start = Math.max(0, Math.min(n - 1, s.pc));
        for (int pass = 0; pass < n; pass++) {
            int idx = (start + pass) % n;
            int op = s.program.get(idx) & 0xff;
            if (op == label0To15) { // LBL 0..15 == 0x00..0x0f
                return idx + 1;
            }
        }
        throw new CalcErrorException(4);
    }

    private int resolveIndirectJumpTarget() {
        if (s.floatMode) {
            if (s.fltI.exponent >= 4) {
                throw new CalcErrorException(4);
            }
            int idx = s.fltI.intg().toBigDecimal().intValue();
            if (idx < 0) {
                int step = -idx;
                if (step > s.program.size()) {
                    throw new CalcErrorException(4);
                }
                return step;
            }
            if (idx >= 16) {
                throw new CalcErrorException(4);
            }
            return findLabelStep(idx);
        }
        BigInteger val = s.getIntIAsBigInt();
        if (val.signum() < 0) {
            BigInteger line = val.negate();
            if (line.compareTo(BigInteger.valueOf(s.program.size())) > 0) {
                throw new CalcErrorException(4);
            }
            return line.intValue();
        }
        if (val.compareTo(BigInteger.valueOf(16)) >= 0) {
            throw new CalcErrorException(4);
        }
        return findLabelStep(val.intValue());
    }

    private void pushReturnAddress(int returnStep) {
        if (s.returnDepth >= State16C.RETURN_STACK_DEPTH) {
            throw new CalcErrorException(5);
        }
        s.returnStack[s.returnDepth++] = returnStep;
    }

    private void handleRunSst() {
        commitActiveEntry();
        if (s.program.isEmpty()) {
            showHoldPreview(Program16C.formatPrgmStep(0, 0) + s.getStatusIndicators());
            return;
        }
        int step = (s.pc >= s.program.size()) ? 1 : (s.pc + 1);
        int op = s.program.get(step - 1) & 0xff;
        showHoldPreview(Program16C.formatPrgmStep(step, op) + s.getStatusIndicators());
        s.pc = step;
        if (op == 0xc8) { // R/S
            return;
        }
        if (op == Program16C.OP_RTN) {
            s.pc = (s.returnDepth > 0) ? s.returnStack[--s.returnDepth] : 0;
            return;
        }
        executeProgramStep(op, true);
    }

    private void runProgramFrom(int startStep, boolean startedFromGsb) {
        commitActiveEntry();
        if (s.program.isEmpty()) {
            return;
        }
        if (startedFromGsb) {
            s.pc = startStep;
        }

        long startMs = System.currentTimeMillis();
        boolean runningShown = false;
        while (!hasPendingKey() && !isAnyKeyPressed()) {
            if (!runningShown && (System.currentTimeMillis() - startMs) >= RUNNING_DISPLAY_THRESHOLD_MS) {
                runningShown = true;
                emitLcd(VoyagerDisplay.formatRunning() + s.getStatusIndicators());
            }
            if (s.pc >= s.program.size()) {
                s.pc = 0;
                if (!startedFromGsb && s.returnDepth == 0) {
                    break;
                }
                if (s.program.isEmpty()) {
                    break;
                }
            }
            int op = s.program.get(s.pc) & 0xff;
            s.pc++;
            if (op == 0xc8) { // R/S
                break;
            }
            if (op == Program16C.OP_RTN) {
                if (s.returnDepth > 0) {
                    int retPc = s.returnStack[--s.returnDepth];
                    s.pc = retPc;
                    if (startedFromGsb && s.returnDepth == 0) {
                        break;
                    }
                } else {
                    s.pc = 0;
                    break;
                }
                continue;
            }
            executeProgramStep(op, true);
        }
    }

    private static State16C.Base keyToBase(int baseId) {
        switch (baseId) {
            case Program16C.BASE_DEC: return State16C.Base.DEC;
            case Program16C.BASE_OCT: return State16C.Base.OCT;
            case Program16C.BASE_BIN: return State16C.Base.BIN;
            case Program16C.BASE_HEX:
            default:
                return State16C.Base.HEX;
        }
    }

    private static int keyToHex0To15(int keyCode) {
        int d = VoyagerKeys.keyToDigit(keyCode);
        if (d >= 0) {
            return d;
        }
        if (keyCode >= KEY_A && keyCode <= KEY_F_HEX) {
            return 10 + keyCode;
        }
        return -1;
    }
}
