package org.liberty.android.classiccalc.engine;

/**
 * Public entry point for the 12C Platinum calculator engine.
 */
public final class CalcEngine extends KeyHandlerEngine {
    public CalcEngine(Callback callback, String stateFilePath) {
        initMemory(callback, stateFilePath);
    }

    public void setTemporaryDisplayDelayMs(long delayMs) {
        this.temporaryDisplayDelayMs = Math.max(0L, delayMs);
    }

    public synchronized String keyPressed(int key, byte isDown) {
        sysMainLoop((long) key, (isDown != 0) ? 1L : 0L);
        return getResultPlusStatus();
    }

    public synchronized String testKeyPressed() {
        return "";
    }

    public synchronized String resetCalc() {
        putI64(g_StatusIndicators, 0x3030303030303030L);
        putI32(g_StatusIndicators + 8L, 0x00303030L);
        sysInit();
        sysMainLoop(0x1cL, 0L);
        return getResultPlusStatus();
    }

    public synchronized String swapDecimalSep() {
        putU32(g_com_decimal_mode, (getU32(g_com_decimal_mode) == 0L) ? 1L : 0L);
        int savedSp = sp;
        long framePtr = allocFrame(32);
        try {
            CC_Real x = Stack_GetX();
            putCCReal(framePtr, x);
            Basic_PrintResult(framePtr);
        } finally {
            sp = savedSp;
        }
        return getResultPlusStatus();
    }

    public synchronized String restoreCalcData() {
        if (!isFileRead && getU32(g_once) == 0L) {
            putI32(g_StatusIndicators + 8L, 0x00303030L);
            putI64(g_StatusIndicators, 0x3030303030303030L);
            putU32(g_once, 1L);
            sysInit();
            sysMainLoop(0x1cL, 0L);
        }
        return getResultPlusStatus();
    }

    public synchronized int saveCalcData() {
        return writeStateFile();
    }

    public synchronized boolean isCommaDecimalSep() {
        return getU32(g_com_decimal_mode) != 0L;
    }

    public synchronized byte[] exportStateBytes() {
        return java.util.Arrays.copyOfRange(
                memBytes, (int) ADDR_RWDATA, (int) ADDR_RWDATA + 0x15b0);
    }

    public synchronized String importStateBytes(byte[] snapshot) {
        if (snapshot == null || snapshot.length < 0x15b0) {
            throw new IllegalArgumentException("Invalid CalcEngine state snapshot");
        }
        System.arraycopy(snapshot, 0, memBytes, (int) ADDR_RWDATA, 0x15b0);
        initInternalPointers();
        isFileRead = true;
        return getResultPlusStatus();
    }

    public synchronized String reloadCalcData() {
        isFileRead = false;
        initMemory(this.callback, this.stateFilePath);
        return restoreCalcData();
    }

}
