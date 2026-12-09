package org.liberty.android.classiccalc.engine.cc15c;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Arrays;
import org.liberty.android.classiccalc.engine.voyager.CalcErrorException;
import org.liberty.android.classiccalc.engine.voyager.VoyagerBcd;

/**
 * Full CC 15C matrix arithmetic engine supporting matrices {@code A..E}, dynamic pool allocation,
 * {@code USER}-mode post-increment, {@code f MATRIX 0..9}, partial-pivoted LU decomposition with
 * {@code --} descriptor tracking, linear system solves {@code B / A}, and {@code Z^P <-> Z~}.
 */
public final class Matrix15C {

    private static final MathContext MC_24 = VoyagerBcd.MC_24;
    private static final BigDecimal ZERO_BD = BigDecimal.ZERO;

    private Matrix15C() {}

    // -------------------------------------------------------------------------
    // Dimensioning & Register Pool Allocation
    // -------------------------------------------------------------------------

    /** {@code f DIM (A..E)}: dimensions {@code A..E} to {@code (INT(Y) x INT(X))}. */
    public static void dimMatrix(State15C state, int matrixIdx) {
        int rows = readNonNegInt(state.y.requireScalar());
        int cols = readNonNegInt(state.x.requireScalar());
        State15C.MatrixObj m = state.matrices[matrixIdx];
        if (rows == 0 || cols == 0) {
            m.clear();
            state.stackLiftEnabled = true;
            return;
        }
        int newCount = rows * cols;
        if (newCount > State15C.MAX_POOL_REGS) {
            throw new CalcErrorException(10);
        }
        int oldCount = m.elementCount();
        state.checkPoolDelta(newCount - oldCount);

        VoyagerBcd[] newData = new VoyagerBcd[newCount];
        Arrays.fill(newData, VoyagerBcd.ZERO);
        if (oldCount > 0 && m.data.length > 0) {
            System.arraycopy(m.data, 0, newData, 0, Math.min(oldCount, newCount));
        }
        m.rows = rows;
        m.cols = cols;
        m.data = newData;
        m.isLu = false;
        m.luRowPerm = new int[0];
        m.luParity = 1;
        state.stackLiftEnabled = true;
    }

    /** {@code f DIM (i)}: sets dynamic data register limit {@code maxDataReg = clamp(INT(|X|), 1, 65)}. */
    public static void dimDataRegisters(State15C state) {
        int n = readNonNegInt(state.x.requireScalar().abs());
        int targetMax = Math.max(1, n);
        if (targetMax > 65) {
            throw new CalcErrorException(10);
        }
        int delta = (targetMax - 1) - Math.max(0, state.maxDataReg - 1);
        state.checkPoolDelta(delta);
        if (targetMax > state.maxDataReg) {
            for (int r = state.maxDataReg + 1; r <= targetMax; r++) {
                state.poolRegs[r] = Value15C.ZERO;
            }
        }
        state.maxDataReg = targetMax;
        state.stackLiftEnabled = true;
    }

    /** {@code RCL f DIM target}: recalls matrix {@code (rows, cols)} or highest data reg to stack. */
    public static void recallDim(State15C state, int target) {
        if (target == Program15C.TARGET_INDIRECT_I) {
            target = state.resolveIndirectRegIndex();
            if (target < Program15C.TARGET_ALPHA_BASE) {
                target = Program15C.TARGET_I;
            }
        }
        if (target == Program15C.TARGET_I) {
            state.pushScalar(VoyagerBcd.fromLong(state.maxDataReg));
            return;
        }
        int matIdx = target - Program15C.TARGET_ALPHA_BASE;
        if (matIdx < 0 || matIdx >= 5) {
            throw new CalcErrorException(3);
        }
        State15C.MatrixObj m = state.matrices[matIdx];
        state.pushScalar(VoyagerBcd.fromLong(m.rows));
        state.pushScalar(VoyagerBcd.fromLong(m.cols));
    }

    // -------------------------------------------------------------------------
    // Element Access & Matrix Copying
    // -------------------------------------------------------------------------

    /** {@code STO (mat)} / {@code RCL (mat)} using {@code (R0, R1)} with optional USER advance. */
    public static boolean accessViaR0R1(
            State15C state, int matIdx, boolean isStore, boolean inProgramRun) {
        State15C.MatrixObj m = state.matrices[matIdx];
        int r = toIndex1Based(state.r0.requireScalar());
        int c = toIndex1Based(state.r1.requireScalar());
        if (r < 1 || r > m.rows || c < 1 || c > m.cols) {
            throw new CalcErrorException(3);
        }
        int offset = (r - 1) * m.cols + (c - 1);
        if (isStore) {
            VoyagerBcd val = state.x.requireScalar();
            m.data[offset] = val;
            m.isLu = false;
            state.stackLiftEnabled = true;
        } else {
            state.pushScalar(m.data[offset]);
        }

        boolean wrapped = false;
        if (state.userMode) {
            c++;
            if (c > m.cols) {
                c = 1;
                r++;
                if (r > m.rows) {
                    r = 1;
                    wrapped = true;
                }
            }
            state.r0 = Value15C.scalar(VoyagerBcd.fromLong(r));
            state.r1 = Value15C.scalar(VoyagerBcd.fromLong(c));
        }
        return wrapped && inProgramRun;
    }

    /** {@code STO g (mat)}: stores {@code Z} into {@code mat[INT(Y), INT(X)]}, leaving {@code Z} in {@code X} and dropping {@code Y, Z}. */
    public static void storeExplicitElement(State15C state, int matIdx) {
        State15C.MatrixObj m = state.matrices[matIdx];
        VoyagerBcd val = state.z.requireScalar();
        int r = toIndex1Based(state.y.requireScalar());
        int c = toIndex1Based(state.x.requireScalar());
        if (r < 1 || r > m.rows || c < 1 || c > m.cols) {
            throw new CalcErrorException(3);
        }
        m.data[(r - 1) * m.cols + (c - 1)] = val;
        m.isLu = false;
        state.lstX = state.x;
        if (state.flags[8]) {
            state.imLstX = state.imX;
        }
        state.x = Value15C.scalar(val);
        state.y = state.t;
        state.z = state.t;
        if (state.flags[8]) {
            state.imX = VoyagerBcd.ZERO;
            state.imY = state.imT;
            state.imZ = state.imT;
        }
        state.stackLiftEnabled = true;
    }

    /** {@code RCL g (mat)}: recalls {@code mat[INT(Y), INT(X)]} into {@code X}, dropping {@code Y}. */
    public static void recallExplicitElement(State15C state, int matIdx) {
        State15C.MatrixObj m = state.matrices[matIdx];
        int r = toIndex1Based(state.y.requireScalar());
        int c = toIndex1Based(state.x.requireScalar());
        if (r < 1 || r > m.rows || c < 1 || c > m.cols) {
            throw new CalcErrorException(3);
        }
        VoyagerBcd val = m.data[(r - 1) * m.cols + (c - 1)];
        state.binaryDropScalar(val, VoyagerBcd.ZERO);
    }

    /** {@code STO MATRIX (mat)}: scalar fill or matrix copy depending on {@code X}. */
    public static void storeMatrix(State15C state, int matIdx) {
        State15C.MatrixObj dst = state.matrices[matIdx];
        if (state.x.isScalar()) {
            Arrays.fill(dst.data, state.x.bcd);
            dst.isLu = false;
            state.stackLiftEnabled = true;
            return;
        }
        int srcIdx = state.x.matrixIdx;
        if (srcIdx == matIdx) {
            state.stackLiftEnabled = true;
            return;
        }
        State15C.MatrixObj src = state.matrices[srcIdx];
        copyMatrix(state, src, dst);
        state.stackLiftEnabled = true;
    }

    /** {@code RCL MATRIX (mat)}: pushes matrix descriptor {@code A..E} onto X. */
    public static void recallMatrix(State15C state, int matIdx) {
        state.pushValue(Value15C.matrix(matIdx), VoyagerBcd.ZERO);
    }

    /** {@code CHS} when {@code X} is a matrix descriptor: negates every element in-place. */
    public static void negateMatrixInPlace(State15C state) {
        State15C.MatrixObj m = state.matrices[state.x.requireMatrix()];
        for (int i = 0; i < m.data.length; i++) {
            m.data[i] = m.data[i].negate();
        }
        state.stackLiftEnabled = true;
    }

    // -------------------------------------------------------------------------
    // Standard Arithmetic Operators Involving Matrix Descriptors
    // -------------------------------------------------------------------------

    public static void addOrSub(State15C state, boolean isSub) {
        boolean xMat = state.x.isMatrix();
        boolean yMat = state.y.isMatrix();
        State15C.MatrixObj res = state.matrices[state.resultMatrix];

        if (xMat && yMat) {
            State15C.MatrixObj mY = state.matrices[state.y.matrixIdx];
            State15C.MatrixObj mX = state.matrices[state.x.matrixIdx];
            if (mY.rows != mX.rows || mY.cols != mX.cols || mY.rows == 0) {
                throw new CalcErrorException(11);
            }
            ensureResultDim(state, res, mY.rows, mY.cols);
            boolean ov = false;
            for (int i = 0; i < mY.data.length; i++) {
                VoyagerBcd.Result r = isSub
                        ? mY.data[i].subWithOverflow(mX.data[i])
                        : mY.data[i].addWithOverflow(mX.data[i]);
                res.data[i] = r.value;
                ov |= r.overflowed;
            }
            finishBinaryMatrix(state, ov);
        } else if (xMat) {
            VoyagerBcd s = state.y.requireScalar();
            State15C.MatrixObj m = state.matrices[state.x.matrixIdx];
            if (m.rows == 0 || m.cols == 0) {
                throw new CalcErrorException(11);
            }
            ensureResultDim(state, res, m.rows, m.cols);
            boolean ov = false;
            for (int i = 0; i < m.data.length; i++) {
                VoyagerBcd.Result r = isSub
                        ? s.subWithOverflow(m.data[i])
                        : s.addWithOverflow(m.data[i]);
                res.data[i] = r.value;
                ov |= r.overflowed;
            }
            finishBinaryMatrix(state, ov);
        } else {
            State15C.MatrixObj m = state.matrices[state.y.matrixIdx];
            VoyagerBcd s = state.x.requireScalar();
            if (m.rows == 0 || m.cols == 0) {
                throw new CalcErrorException(11);
            }
            ensureResultDim(state, res, m.rows, m.cols);
            boolean ov = false;
            for (int i = 0; i < m.data.length; i++) {
                VoyagerBcd.Result r = isSub
                        ? m.data[i].subWithOverflow(s)
                        : m.data[i].addWithOverflow(s);
                res.data[i] = r.value;
                ov |= r.overflowed;
            }
            finishBinaryMatrix(state, ov);
        }
    }

    public static void mul(State15C state) {
        boolean xMat = state.x.isMatrix();
        boolean yMat = state.y.isMatrix();
        State15C.MatrixObj res = state.matrices[state.resultMatrix];

        if (xMat && yMat) {
            int yIdx = state.y.matrixIdx;
            int xIdx = state.x.matrixIdx;
            if (state.resultMatrix == yIdx || state.resultMatrix == xIdx) {
                throw new CalcErrorException(11);
            }
            State15C.MatrixObj mY = state.matrices[yIdx];
            State15C.MatrixObj mX = state.matrices[xIdx];
            if (mY.rows == 0 || mY.cols == 0 || mX.rows == 0 || mX.cols == 0 || mY.cols != mX.rows) {
                throw new CalcErrorException(11);
            }
            ensureResultDim(state, res, mY.rows, mX.cols);
            boolean ov = multiplyRaw(mY, false, mX, res, false);
            finishBinaryMatrix(state, ov);
        } else {
            State15C.MatrixObj m = xMat ? state.matrices[state.x.matrixIdx] : state.matrices[state.y.matrixIdx];
            VoyagerBcd s = xMat ? state.y.requireScalar() : state.x.requireScalar();
            if (m.rows == 0 || m.cols == 0) {
                throw new CalcErrorException(11);
            }
            ensureResultDim(state, res, m.rows, m.cols);
            boolean ov = false;
            for (int i = 0; i < m.data.length; i++) {
                VoyagerBcd.Result r = m.data[i].mulWithOverflow(s);
                res.data[i] = r.value;
                ov |= r.overflowed;
            }
            finishBinaryMatrix(state, ov);
        }
    }

    public static void div(State15C state) {
        boolean xMat = state.x.isMatrix();
        boolean yMat = state.y.isMatrix();
        State15C.MatrixObj res = state.matrices[state.resultMatrix];

        if (!xMat) {
            State15C.MatrixObj m = state.matrices[state.y.matrixIdx];
            VoyagerBcd s = state.x.requireScalar();
            if (s.isZero()) {
                throw new CalcErrorException(0);
            }
            if (m.rows == 0 || m.cols == 0) {
                throw new CalcErrorException(11);
            }
            ensureResultDim(state, res, m.rows, m.cols);
            boolean ov = false;
            for (int i = 0; i < m.data.length; i++) {
                VoyagerBcd.Result r = m.data[i].divWithOverflow(s);
                res.data[i] = r.value;
                ov |= r.overflowed;
            }
            finishBinaryMatrix(state, ov);
            return;
        }

        int aIdx = state.x.matrixIdx;
        State15C.MatrixObj a = state.matrices[aIdx];
        if (a.rows == 0 || a.rows != a.cols) {
            throw new CalcErrorException(11);
        }

        if (!yMat) {
            if (state.resultMatrix == aIdx) {
                throw new CalcErrorException(11);
            }
            VoyagerBcd s = state.y.requireScalar();
            ensureLuDecompositionInPlace(a);
            ensureResultDim(state, res, a.rows, a.cols);
            boolean ov = invertFromLu(a, res, s.toBigDecimal());
            finishBinaryMatrix(state, ov);
            return;
        }

        int bIdx = state.y.matrixIdx;
        if (state.resultMatrix == aIdx || state.resultMatrix == bIdx) {
            throw new CalcErrorException(11);
        }
        State15C.MatrixObj b = state.matrices[bIdx];
        if (b.rows != a.rows || b.cols == 0) {
            throw new CalcErrorException(11);
        }
        ensureLuDecompositionInPlace(a);
        ensureResultDim(state, res, a.rows, b.cols);
        boolean ov = solveFromLu(a, b, res);
        finishBinaryMatrix(state, ov);
    }

    public static void invert(State15C state) {
        int aIdx = state.x.requireMatrix();
        if (state.resultMatrix == aIdx) {
            throw new CalcErrorException(11);
        }
        State15C.MatrixObj a = state.matrices[aIdx];
        if (a.rows == 0 || a.rows != a.cols) {
            throw new CalcErrorException(11);
        }
        ensureLuDecompositionInPlace(a);
        State15C.MatrixObj res = state.matrices[state.resultMatrix];
        ensureResultDim(state, res, a.rows, a.cols);
        boolean ov = invertFromLu(a, res, BigDecimal.ONE);
        state.lstX = state.x;
        if (state.flags[8]) {
            state.imLstX = state.imX;
            state.imX = VoyagerBcd.ZERO;
        }
        state.x = Value15C.matrix(state.resultMatrix);
        state.stackLiftEnabled = true;
        if (ov) {
            state.flags[9] = true;
            state.updateBlinkFlag();
        }
    }

    // -------------------------------------------------------------------------
    // f MATRIX 0..9 Operations
    // -------------------------------------------------------------------------

    public static void executeMatrixOp(State15C state, int op) {
        switch (op) {
            case 0:
                for (State15C.MatrixObj m : state.matrices) {
                    m.clear();
                }
                break;
            case 1:
                state.r0 = Value15C.scalar(VoyagerBcd.ONE);
                state.r1 = Value15C.scalar(VoyagerBcd.ONE);
                break;
            case 2:
                transformPartitionedComplex(state, false); // Z~ -> Z^P
                break;
            case 3:
                transformPartitionedComplex(state, true);  // Z^P -> Z~
                break;
            case 4:
                transposeInPlace(state);
                break;
            case 5: {
                int yIdx = state.y.requireMatrix();
                int xIdx = state.x.requireMatrix();
                if (state.resultMatrix == yIdx || state.resultMatrix == xIdx) {
                    throw new CalcErrorException(11);
                }
                State15C.MatrixObj mY = state.matrices[yIdx];
                State15C.MatrixObj mX = state.matrices[xIdx];
                if (mY.rows == 0 || mY.cols == 0 || mX.rows == 0 || mX.cols == 0 || mY.rows != mX.rows) {
                    throw new CalcErrorException(11);
                }
                State15C.MatrixObj res = state.matrices[state.resultMatrix];
                ensureResultDim(state, res, mY.cols, mX.cols);
                boolean ov = multiplyRaw(mY, true, mX, res, false);
                finishBinaryMatrix(state, ov);
                break;
            }
            case 6: {
                int yIdx = state.y.requireMatrix();
                int xIdx = state.x.requireMatrix();
                if (state.resultMatrix == yIdx || state.resultMatrix == xIdx) {
                    throw new CalcErrorException(11);
                }
                State15C.MatrixObj mY = state.matrices[yIdx];
                State15C.MatrixObj mX = state.matrices[xIdx];
                State15C.MatrixObj res = state.matrices[state.resultMatrix];
                if (mY.rows == 0 || mY.cols == 0 || mX.rows == 0 || mX.cols == 0
                        || mY.cols != mX.rows || res.rows != mY.rows || res.cols != mX.cols) {
                    throw new CalcErrorException(11);
                }
                boolean ov = multiplyRaw(mY, false, mX, res, true);
                finishBinaryMatrix(state, ov);
                break;
            }
            case 7:
                computeRowNorm(state);
                break;
            case 8:
                computeFrobeniusNorm(state);
                break;
            case 9:
                computeDeterminant(state);
                break;
            default:
                throw new CalcErrorException(11);
        }
    }

    /** {@code f MATRIX 2} ({@code Z~ -> Z^P}) and {@code f MATRIX 3} ({@code Z^P -> Z~}). */
    private static void transformPartitionedComplex(State15C state, boolean toTilde) {
        int idx = state.x.requireMatrix();
        State15C.MatrixObj m = state.matrices[idx];
        if (m.rows == 0 || m.cols == 0 || (m.rows & 1) != 0) {
            throw new CalcErrorException(11);
        }
        if (toTilde) {
            if ((m.cols & 1) != 0) {
                throw new CalcErrorException(11);
            }
            int c = m.cols / 2;
            VoyagerBcd[] out = new VoyagerBcd[m.rows * c];
            for (int i = 0; i < m.rows; i++) {
                System.arraycopy(m.data, i * m.cols, out, i * c, c);
            }
            m.cols = c;
            m.data = out;
            m.isLu = false;
        } else {
            int newCols = m.cols * 2;
            int newCount = m.rows * newCols;
            state.checkPoolDelta(newCount - m.elementCount());
            int r = m.rows / 2;
            int c = m.cols;
            VoyagerBcd[] out = new VoyagerBcd[newCount];
            for (int i = 0; i < r; i++) {
                for (int j = 0; j < c; j++) {
                    VoyagerBcd xVal = m.data[i * c + j];
                    VoyagerBcd yVal = m.data[(r + i) * c + j];
                    out[i * newCols + j] = xVal;
                    out[i * newCols + (c + j)] = yVal.negate();
                    out[(r + i) * newCols + j] = yVal;
                    out[(r + i) * newCols + (c + j)] = xVal;
                }
            }
            m.cols = newCols;
            m.data = out;
            m.isLu = false;
        }
        state.stackLiftEnabled = true;
    }

    private static void transposeInPlace(State15C state) {
        State15C.MatrixObj m = state.matrices[state.x.requireMatrix()];
        if (m.rows == 0 || m.cols == 0) {
            return;
        }
        VoyagerBcd[] out = new VoyagerBcd[m.data.length];
        for (int i = 0; i < m.rows; i++) {
            for (int j = 0; j < m.cols; j++) {
                out[j * m.rows + i] = m.data[i * m.cols + j];
            }
        }
        int oldRows = m.rows;
        m.rows = m.cols;
        m.cols = oldRows;
        m.data = out;
        m.isLu = false;
        state.stackLiftEnabled = true;
    }

    private static void computeRowNorm(State15C state) {
        State15C.MatrixObj m = state.matrices[state.x.requireMatrix()];
        if (m.rows == 0 || m.cols == 0) {
            throw new CalcErrorException(11);
        }
        BigDecimal maxRow = ZERO_BD;
        for (int i = 0; i < m.rows; i++) {
            BigDecimal rowSum = ZERO_BD;
            for (int j = 0; j < m.cols; j++) {
                rowSum = rowSum.add(m.data[i * m.cols + j].toBigDecimal().abs(), MC_24);
            }
            if (rowSum.compareTo(maxRow) > 0) {
                maxRow = rowSum;
            }
        }
        finishNormOrDet(state, maxRow);
    }

    private static void computeFrobeniusNorm(State15C state) {
        State15C.MatrixObj m = state.matrices[state.x.requireMatrix()];
        if (m.rows == 0 || m.cols == 0) {
            throw new CalcErrorException(11);
        }
        BigDecimal sumSq = ZERO_BD;
        for (VoyagerBcd v : m.data) {
            BigDecimal bd = v.toBigDecimal();
            sumSq = sumSq.add(bd.multiply(bd, MC_24), MC_24);
        }
        BigDecimal norm = (sumSq.signum() == 0) ? ZERO_BD : VoyagerBcd.sqrtBig(sumSq);
        finishNormOrDet(state, norm);
    }

    private static void computeDeterminant(State15C state) {
        int mIdx = state.x.requireMatrix();
        State15C.MatrixObj m = state.matrices[mIdx];
        if (m.rows == 0 || m.rows != m.cols) {
            throw new CalcErrorException(11);
        }
        State15C.MatrixObj target = state.matrices[state.resultMatrix];
        if (target != m) {
            copyMatrix(state, m, target);
        }
        ensureLuDecompositionInPlace(target);
        BigDecimal det = BigDecimal.valueOf(target.luParity);
        for (int i = 0; i < target.rows; i++) {
            det = det.multiply(target.data[i * target.cols + i].toBigDecimal(), MC_24);
        }
        finishNormOrDet(state, det);
    }

    // -------------------------------------------------------------------------
    // Partial-Pivoted LU Decomposition, Inversion & Linear Solve
    // -------------------------------------------------------------------------

    private static void ensureLuDecompositionInPlace(State15C.MatrixObj m) {
        if (m.isLu) {
            return;
        }
        int n = m.rows;
        BigDecimal[][] a = new BigDecimal[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                a[i][j] = m.data[i * n + j].toBigDecimal();
            }
        }
        int[] perm = new int[n];
        for (int i = 0; i < n; i++) {
            perm[i] = i;
        }
        int parity = 1;

        for (int k = 0; k < n; k++) {
            int pivot = k;
            BigDecimal maxVal = a[k][k].abs();
            for (int i = k + 1; i < n; i++) {
                BigDecimal cand = a[i][k].abs();
                if (cand.compareTo(maxVal) > 0) {
                    maxVal = cand;
                    pivot = i;
                }
            }
            if (maxVal.signum() == 0) {
                throw new CalcErrorException(11);
            }
            if (pivot != k) {
                BigDecimal[] tmpRow = a[k];
                a[k] = a[pivot];
                a[pivot] = tmpRow;
                int tmpP = perm[k];
                perm[k] = perm[pivot];
                perm[pivot] = tmpP;
                parity = -parity;
            }
            BigDecimal diag = a[k][k];
            for (int i = k + 1; i < n; i++) {
                BigDecimal l = a[i][k].divide(diag, MC_24);
                a[i][k] = l;
                for (int j = k + 1; j < n; j++) {
                    a[i][j] = a[i][j].subtract(l.multiply(a[k][j], MC_24), MC_24);
                }
            }
        }

        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                m.data[i * n + j] = VoyagerBcd.fromBigDecimal(a[i][j]);
            }
        }
        m.isLu = true;
        m.luRowPerm = perm;
        m.luParity = parity;
    }

    private static boolean solveFromLu(
            State15C.MatrixObj lu, State15C.MatrixObj b, State15C.MatrixObj res) {
        int n = lu.rows;
        int cols = b.cols;
        boolean overflow = false;
        BigDecimal[][] y = new BigDecimal[n][cols];
        for (int i = 0; i < n; i++) {
            int srcRow = (i < lu.luRowPerm.length) ? lu.luRowPerm[i] : i;
            for (int c = 0; c < cols; c++) {
                BigDecimal sum = b.data[srcRow * cols + c].toBigDecimal();
                for (int j = 0; j < i; j++) {
                    sum = sum.subtract(lu.data[i * n + j].toBigDecimal().multiply(y[j][c], MC_24), MC_24);
                }
                y[i][c] = sum;
            }
        }
        for (int i = n - 1; i >= 0; i--) {
            BigDecimal diag = lu.data[i * n + i].toBigDecimal();
            if (diag.signum() == 0) {
                throw new CalcErrorException(11);
            }
            for (int c = 0; c < cols; c++) {
                BigDecimal sum = y[i][c];
                for (int j = i + 1; j < n; j++) {
                    sum = sum.subtract(lu.data[i * n + j].toBigDecimal().multiply(y[j][c], MC_24), MC_24);
                }
                y[i][c] = sum.divide(diag, MC_24);
                VoyagerBcd.Result r = VoyagerBcd.fromBigDecimalResult(y[i][c]);
                res.data[i * cols + c] = r.value;
                overflow |= r.overflowed;
            }
        }
        res.isLu = false;
        return overflow;
    }

    private static boolean invertFromLu(
            State15C.MatrixObj lu, State15C.MatrixObj res, BigDecimal scalarMul) {
        int n = lu.rows;
        boolean overflow = false;
        for (int col = 0; col < n; col++) {
            BigDecimal[] y = new BigDecimal[n];
            for (int i = 0; i < n; i++) {
                int srcRow = (i < lu.luRowPerm.length) ? lu.luRowPerm[i] : i;
                BigDecimal sum = (srcRow == col) ? scalarMul : ZERO_BD;
                for (int j = 0; j < i; j++) {
                    sum = sum.subtract(lu.data[i * n + j].toBigDecimal().multiply(y[j], MC_24), MC_24);
                }
                y[i] = sum;
            }
            for (int i = n - 1; i >= 0; i--) {
                BigDecimal diag = lu.data[i * n + i].toBigDecimal();
                if (diag.signum() == 0) {
                    throw new CalcErrorException(11);
                }
                BigDecimal sum = y[i];
                for (int j = i + 1; j < n; j++) {
                    sum = sum.subtract(lu.data[i * n + j].toBigDecimal().multiply(y[j], MC_24), MC_24);
                }
                y[i] = sum.divide(diag, MC_24);
                VoyagerBcd.Result r = VoyagerBcd.fromBigDecimalResult(y[i]);
                res.data[i * n + col] = r.value;
                overflow |= r.overflowed;
            }
        }
        res.isLu = false;
        return overflow;
    }

    private static boolean multiplyRaw(
            State15C.MatrixObj mY, boolean transposeY,
            State15C.MatrixObj mX, State15C.MatrixObj res,
            boolean subtractFromRes) {
        int rOut = transposeY ? mY.cols : mY.rows;
        int inner = transposeY ? mY.rows : mY.cols;
        int cOut = mX.cols;
        boolean overflow = false;
        for (int i = 0; i < rOut; i++) {
            for (int j = 0; j < cOut; j++) {
                BigDecimal sum = ZERO_BD;
                for (int k = 0; k < inner; k++) {
                    VoyagerBcd aVal = transposeY
                            ? mY.data[k * mY.cols + i]
                            : mY.data[i * mY.cols + k];
                    VoyagerBcd bVal = mX.data[k * mX.cols + j];
                    sum = sum.add(aVal.toBigDecimal().multiply(bVal.toBigDecimal(), MC_24), MC_24);
                }
                BigDecimal finalVal = subtractFromRes
                        ? res.data[i * cOut + j].toBigDecimal().subtract(sum, MC_24)
                        : sum;
                VoyagerBcd.Result r = VoyagerBcd.fromBigDecimalResult(finalVal);
                res.data[i * cOut + j] = r.value;
                overflow |= r.overflowed;
            }
        }
        res.isLu = false;
        return overflow;
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private static void copyMatrix(
            State15C state, State15C.MatrixObj src, State15C.MatrixObj dst) {
        int needed = src.elementCount();
        state.checkPoolDelta(needed - dst.elementCount());
        dst.rows = src.rows;
        dst.cols = src.cols;
        dst.data = src.data.clone();
        dst.isLu = src.isLu;
        dst.luRowPerm = src.luRowPerm.clone();
        dst.luParity = src.luParity;
    }

    private static void ensureResultDim(
            State15C state, State15C.MatrixObj res, int rows, int cols) {
        int needed = rows * cols;
        if (res.rows != rows || res.cols != cols) {
            state.checkPoolDelta(needed - res.elementCount());
            res.alloc(rows, cols);
        }
        res.isLu = false;
    }

    private static void finishBinaryMatrix(State15C state, boolean overflowed) {
        state.lstX = state.x;
        if (state.flags[8]) {
            state.imLstX = state.imX;
            state.imX = VoyagerBcd.ZERO;
            state.imY = state.imZ;
            state.imZ = state.imT;
        }
        state.x = Value15C.matrix(state.resultMatrix);
        state.y = state.z;
        state.z = state.t;
        state.stackLiftEnabled = true;
        if (overflowed) {
            state.flags[9] = true;
            state.updateBlinkFlag();
        }
    }

    private static void finishNormOrDet(State15C state, BigDecimal val) {
        VoyagerBcd.Result r = VoyagerBcd.fromBigDecimalResult(val);
        state.unaryReplaceScalar(r.value, VoyagerBcd.ZERO, false);
        if (r.overflowed) {
            state.flags[9] = true;
            state.updateBlinkFlag();
        }
    }

    private static int readNonNegInt(VoyagerBcd v) {
        if (v.isNegative()) {
            throw new CalcErrorException(10);
        }
        VoyagerBcd intPart = v.intg();
        if (intPart.exponent >= 3) {
            throw new CalcErrorException(10);
        }
        return intPart.toBigDecimal().intValue();
    }

    private static int toIndex1Based(VoyagerBcd v) {
        if (v.isNegative() || v.exponent >= 3) {
            throw new CalcErrorException(3);
        }
        return v.intg().toBigDecimal().intValue();
    }
}
