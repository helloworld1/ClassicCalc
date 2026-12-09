package org.liberty.android.classiccalc.engine.cc12cp;

import org.liberty.android.classiccalc.engine.voyager.CalcErrorException;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd;

/**
 * Pure-Java chain-algebraic expression evaluator and 13-level parenthesis stack matching the
 * CC 12C Platinum {@code ALG} mode.
 *
 * <p>Operations evaluate strictly left-to-right (no operator precedence) unless grouped by
 * {@code g (} and {@code g )}.
 */
public final class Algebraic12CP {

    public static final int OP_DIV = 0;
    public static final int OP_MUL = 1;
    public static final int OP_SUB = 2;
    public static final int OP_ADD = 3;
    public static final int OP_POW = 4;
    public static final int OP_NONE = 99;

    public static final int STATE_AFTER_CLOSE_PAREN = 0;
    public static final int STATE_RESULT_OR_INITIAL = 1;
    public static final int STATE_AFTER_OP = 2;
    public static final int STATE_OPERAND_READY = 3;

    public static final int MAX_PAREN_DEPTH = 13;

    private static final class ParenFrame {
        VoyagerBcd leftOperand = VoyagerBcd.ZERO;
        int pendingOp = OP_NONE;
        int exprState = STATE_RESULT_OR_INITIAL;

        void set(VoyagerBcd left, int op, int state) {
            this.leftOperand = left;
            this.pendingOp = op;
            this.exprState = state;
        }
    }

    /** Immutable snapshot for {@code g UNDO} restoration. */
    public static final class Snapshot {
        final VoyagerBcd leftOperand;
        final int pendingOp;
        final int exprState;
        final int parenDepth;
        final VoyagerBcd[] frameLefts;
        final int[] frameOps;
        final int[] frameStates;

        Snapshot(Algebraic12CP src) {
            this.leftOperand = src.leftOperand;
            this.pendingOp = src.pendingOp;
            this.exprState = src.exprState;
            this.parenDepth = src.parenDepth;
            this.frameLefts = new VoyagerBcd[src.parenDepth];
            this.frameOps = new int[src.parenDepth];
            this.frameStates = new int[src.parenDepth];
            for (int i = 0; i < src.parenDepth; i++) {
                this.frameLefts[i] = src.parenStack[i].leftOperand;
                this.frameOps[i] = src.parenStack[i].pendingOp;
                this.frameStates[i] = src.parenStack[i].exprState;
            }
        }
    }

    public VoyagerBcd leftOperand = VoyagerBcd.ZERO;
    public int pendingOp = OP_NONE;
    public int exprState = STATE_RESULT_OR_INITIAL;
    public int parenDepth = 0;

    private final ParenFrame[] parenStack = new ParenFrame[MAX_PAREN_DEPTH];

    public Algebraic12CP() {
        for (int i = 0; i < MAX_PAREN_DEPTH; i++) {
            parenStack[i] = new ParenFrame();
        }
    }

    public void reset() {
        leftOperand = VoyagerBcd.ZERO;
        pendingOp = OP_NONE;
        exprState = STATE_RESULT_OR_INITIAL;
        parenDepth = 0;
    }

    public Snapshot captureSnapshot() {
        return new Snapshot(this);
    }

    public void restoreSnapshot(Snapshot snap) {
        if (snap == null) {
            reset();
            return;
        }
        leftOperand = snap.leftOperand;
        pendingOp = snap.pendingOp;
        exprState = snap.exprState;
        parenDepth = snap.parenDepth;
        for (int i = 0; i < parenDepth; i++) {
            parenStack[i].set(snap.frameLefts[i], snap.frameOps[i], snap.frameStates[i]);
        }
    }

    public boolean hasOpenParens() {
        return parenDepth > 0;
    }

    /** Clears empty trailing parenthesis frames after closing {@code )} when an operator arrives. */
    public void discardDuplicateBracketFrames() {
        while (parenDepth > 0) {
            popParen();
            if (pendingOp != OP_NONE) {
                break;
            }
        }
    }

    /** Notifies algebraic state machine that a digit/dot/EEX entry key was pressed. */
    public void onNumberEntryStarted(State12CP s, boolean wasEntryActive) {
        if (wasEntryActive) {
            return;
        }
        if (exprState == STATE_AFTER_OP) {
            leftOperand = s.stack.x;
            s.stack.stackLiftEnabled = false;
            exprState = STATE_OPERAND_READY;
        } else if (exprState == STATE_RESULT_OR_INITIAL) {
            if (parenDepth == 0 && s.stack.stackLiftEnabled) {
                s.stack.lstX = s.stack.x;
            }
        } else if (exprState == STATE_AFTER_CLOSE_PAREN) {
            exprState = STATE_RESULT_OR_INITIAL;
        }
    }

    /** Notifies algebraic state machine that a recalled/computed value replaced {@code X}. */
    public void onValueLoadedIntoX() {
        if (exprState == STATE_AFTER_OP) {
            exprState = STATE_OPERAND_READY;
        }
    }

    /** Handles a binary operator ({@code + - * / y^x}) in {@code ALG} mode. */
    public void applyBinaryOp(State12CP s, int newOp) {
        if (exprState == STATE_OPERAND_READY) {
            evaluatePendingBinary(s);
        } else if (exprState == STATE_AFTER_CLOSE_PAREN) {
            discardDuplicateBracketFrames();
        }
        s.stack.stackLiftEnabled = false;
        leftOperand = s.stack.x;
        pendingOp = newOp;
        exprState = STATE_AFTER_OP;
    }

    /** Opens a parenthesis level {@code g (} in {@code ALG} mode. */
    public void openParen(State12CP s) {
        if (exprState == STATE_OPERAND_READY) {
            return;
        }
        if (exprState == STATE_AFTER_OP) {
            leftOperand = s.stack.x;
            pushParen(STATE_AFTER_OP);
        } else if (exprState == STATE_RESULT_OR_INITIAL) {
            if (s.entry.isActive() || parenDepth > 0) {
                return;
            }
            if (s.stack.stackLiftEnabled) {
                s.stack.stackLiftEnabled = false;
                s.stack.push(s.stack.x);
            }
            pushParen(STATE_RESULT_OR_INITIAL);
        } else { // STATE_AFTER_CLOSE_PAREN
            pushParen(STATE_AFTER_CLOSE_PAREN);
        }
        s.stack.stackLiftEnabled = false;
        exprState = STATE_RESULT_OR_INITIAL;
        pendingOp = OP_NONE;
    }

    /** Closes one parenthesis level {@code g )}, evaluating its interior if pending. */
    public void closeParen(State12CP s) {
        if (exprState == STATE_AFTER_OP || parenDepth <= 0) {
            return;
        }
        if (exprState == STATE_OPERAND_READY && pendingOp != OP_NONE) {
            evaluatePendingBinary(s);
        }
        pendingOp = OP_NONE;
        popParen();
        if (exprState == STATE_RESULT_OR_INITIAL) {
            exprState = STATE_AFTER_CLOSE_PAREN;
        } else if (exprState == STATE_AFTER_OP || exprState == STATE_OPERAND_READY) {
            exprState = STATE_OPERAND_READY;
        }
    }

    /** Evaluates all pending operators and open parentheses on {@code =} ({@code ENTER}). */
    public void evaluateEquals(State12CP s) {
        while (true) {
            if ((exprState == STATE_OPERAND_READY || exprState == STATE_AFTER_CLOSE_PAREN)
                    && pendingOp != OP_NONE) {
                evaluatePendingBinary(s);
            }
            pendingOp = OP_NONE;
            if (parenDepth <= 0) {
                break;
            }
            popParen();
        }
        exprState = STATE_RESULT_OR_INITIAL;
        s.stack.stackLiftEnabled = true;
    }

    /** Executes algebraic {@code %} without altering pending {@code +} or {@code -} operator state. */
    public void applyPercent(State12CP s) {
        if (exprState == STATE_AFTER_CLOSE_PAREN || exprState == STATE_RESULT_OR_INITIAL || exprState == STATE_AFTER_OP) {
            if (exprState == STATE_AFTER_CLOSE_PAREN) {
                discardDuplicateBracketFrames();
            }
            pendingOp = OP_NONE;
            if (parenDepth == 0) {
                s.stack.stackLiftEnabled = true;
            }
            exprState = STATE_RESULT_OR_INITIAL;
            s.stack.x = divideBy100(s.stack.x);
            return;
        }
        if (pendingOp == OP_ADD || pendingOp == OP_SUB) {
            VoyagerBcd pct = s.stack.x.mulWithOverflow(leftOperand).value;
            s.stack.x = divideBy100(pct);
        } else {
            s.stack.x = divideBy100(s.stack.x);
        }
    }

    /** Adjusts algebraic expression state after a unary function or {@code f RND}. */
    public void afterUnaryOp(State12CP s, boolean isRndOrPctDelta) {
        if (exprState == STATE_RESULT_OR_INITIAL || exprState == STATE_AFTER_OP) {
            if (parenDepth == 0) {
                pendingOp = OP_NONE;
                s.stack.stackLiftEnabled = true;
                exprState = STATE_RESULT_OR_INITIAL;
            } else {
                pendingOp = OP_NONE;
                exprState = STATE_RESULT_OR_INITIAL;
            }
        } else if (exprState == STATE_AFTER_CLOSE_PAREN) {
            if (isRndOrPctDelta) {
                discardDuplicateBracketFrames();
                pendingOp = OP_NONE;
                if (parenDepth == 0) {
                    s.stack.stackLiftEnabled = true;
                }
                exprState = STATE_RESULT_OR_INITIAL;
            }
        }
    }

    /** Adjusts algebraic state after {@code g %T}, {@code g Δ%}, {@code f AMORT}, etc. */
    public void resetAfterSpecialOp(State12CP s) {
        pendingOp = OP_NONE;
        parenDepth = 0;
        exprState = STATE_RESULT_OR_INITIAL;
        s.stack.stackLiftEnabled = true;
    }

    private void pushParen(int savedExprState) {
        if (parenDepth >= MAX_PAREN_DEPTH) {
            throw new CalcErrorException(4);
        }
        parenStack[parenDepth].set(leftOperand, pendingOp, savedExprState);
        parenDepth++;
    }

    private void popParen() {
        if (parenDepth <= 0) {
            return;
        }
        parenDepth--;
        ParenFrame f = parenStack[parenDepth];
        leftOperand = f.leftOperand;
        pendingOp = f.pendingOp;
        exprState = f.exprState;
    }

    private void evaluatePendingBinary(State12CP s) {
        if (pendingOp == OP_NONE) {
            return;
        }
        try {
            VoyagerBcd a = leftOperand;
            VoyagerBcd b = s.stack.x;
            VoyagerBcd res;
            switch (pendingOp) {
                case OP_DIV:
                    res = a.div(b);
                    break;
                case OP_MUL:
                    res = a.mul(b);
                    break;
                case OP_SUB:
                    res = a.sub(b);
                    break;
                case OP_ADD:
                    res = a.add(b);
                    break;
                case OP_POW:
                    res = a.pow(b);
                    break;
                default:
                    return;
            }
            s.stack.x = res;
        } catch (CalcErrorException e) {
            reset();
            throw e;
        }
    }

    private static VoyagerBcd divideBy100(VoyagerBcd val) {
        return val.div(VoyagerBcd.HUNDRED);
    }
}
