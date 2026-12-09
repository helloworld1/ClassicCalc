package org.liberty.android.classiccalc.engine.voyager;

/**
 * Standard 4-level Voyager RPN stack ({@code X, Y, Z, T}), {@code LSTx}, and stack-lift rules.
 */
public final class VoyagerStack {
    public VoyagerBcd x = VoyagerBcd.ZERO;
    public VoyagerBcd y = VoyagerBcd.ZERO;
    public VoyagerBcd z = VoyagerBcd.ZERO;
    public VoyagerBcd t = VoyagerBcd.ZERO;
    public VoyagerBcd lstX = VoyagerBcd.ZERO;
    public boolean stackLiftEnabled = true;

    public void reset() {
        x = VoyagerBcd.ZERO;
        y = VoyagerBcd.ZERO;
        z = VoyagerBcd.ZERO;
        t = VoyagerBcd.ZERO;
        lstX = VoyagerBcd.ZERO;
        stackLiftEnabled = true;
    }

    /** Pushes a new value onto {@code X}, lifting {@code X -> Y -> Z -> T} only when stack lift is enabled. */
    public void push(VoyagerBcd val) {
        if (stackLiftEnabled) {
            t = z;
            z = y;
            y = x;
        }
        x = val;
        stackLiftEnabled = true;
    }

    /** Unconditionally lifts the stack ({@code X -> Y -> Z -> T}) for multi-output instructions. */
    public void liftUnconditionally() {
        t = z;
        z = y;
        y = x;
    }

    /** Replaces {@code X} in place while saving old {@code X} into {@code LSTx}. */
    public void unaryReplace(VoyagerBcd result) {
        lstX = x;
        x = result;
        stackLiftEnabled = true;
    }

    /** Replaces {@code X} and drops {@code Z -> Y}, {@code T -> Z} while saving old {@code X} into {@code LSTx}. */
    public void binaryDrop(VoyagerBcd result) {
        lstX = x;
        x = result;
        y = z;
        z = t;
        stackLiftEnabled = true;
    }

    /** Replaces {@code X} without dropping {@code Y, Z, T} (used by {@code %}, {@code Δ%}, {@code %T}). */
    public void percentReplace(VoyagerBcd result) {
        lstX = x;
        x = result;
        stackLiftEnabled = true;
    }

    public void enter() {
        t = z;
        z = y;
        y = x;
        stackLiftEnabled = false;
    }

    public void clx() {
        x = VoyagerBcd.ZERO;
        stackLiftEnabled = false;
    }

    public void swapXY() {
        VoyagerBcd tmp = x;
        x = y;
        y = tmp;
        stackLiftEnabled = true;
    }

    public void rollDown() {
        VoyagerBcd oldX = x;
        x = y;
        y = z;
        z = t;
        t = oldX;
        stackLiftEnabled = true;
    }

    public void rollUp() {
        VoyagerBcd oldT = t;
        t = z;
        z = y;
        y = x;
        x = oldT;
        stackLiftEnabled = true;
    }

    public void recallLstX() {
        push(lstX);
    }
}
