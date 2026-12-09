package org.liberty.android.classiccalc.engine.cc15c;

import org.liberty.android.classiccalc.engine.voyager.CalcErrorException;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd;

/**
 * Tagged value stored on the CC 15C real stack or in data/index registers: either a 10-digit
 * {@link VoyagerBcd} scalar or a matrix descriptor ({@code A..E}).
 */
public final class Value15C {

    public static final Value15C ZERO = scalar(VoyagerBcd.ZERO);

    public final VoyagerBcd bcd;
    public final int matrixIdx; // -1 for scalar, 0..4 for matrices A..E

    private Value15C(VoyagerBcd bcd, int matrixIdx) {
        this.bcd = bcd;
        this.matrixIdx = matrixIdx;
    }

    public static Value15C scalar(VoyagerBcd bcd) {
        return new Value15C(bcd == null ? VoyagerBcd.ZERO : bcd, -1);
    }

    public static Value15C matrix(int matrixIdx) {
        if (matrixIdx < 0 || matrixIdx > 4) {
            throw new IllegalArgumentException("Invalid matrix index: " + matrixIdx);
        }
        return new Value15C(VoyagerBcd.ZERO, matrixIdx);
    }

    public boolean isMatrix() {
        return matrixIdx >= 0;
    }

    public boolean isScalar() {
        return matrixIdx < 0;
    }

    /** Returns the scalar value or throws {@code Error 1} if this value is a matrix descriptor. */
    public VoyagerBcd requireScalar() {
        if (isMatrix()) {
            throw new CalcErrorException(1);
        }
        return bcd;
    }

    /** Returns {@code 0..4} ({@code A..E}) or throws {@code Error 1} if this value is a scalar. */
    public int requireMatrix() {
        if (!isMatrix()) {
            throw new CalcErrorException(1);
        }
        return matrixIdx;
    }

    @Override
    public String toString() {
        if (isMatrix()) {
            return "Matrix(" + (char) ('A' + matrixIdx) + ")";
        }
        return bcd.toBigDecimal().toPlainString();
    }
}
