package org.liberty.android.classiccalc.engine.voyager;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import org.liberty.android.classiccalc.engine.VoyagerEngine;

/**
 * Shared keystroke concurrency, hold-to-preview, {@code PSE}, running-program interrupt, and
 * continuous-memory file persistence runtime for pure-Java Voyager calculator engines.
 */
public abstract class AbstractVoyagerEngine implements VoyagerEngine {

    protected static final long KEY_HOLD_IMMEDIATE_RELEASE_MS = 250L;
    protected static final long KEY_TAP_PREVIEW_MS = 1000L;
    protected static final long RUNNING_DISPLAY_THRESHOLD_MS = 100L;

    protected final String stateFilePath;
    protected final Callback callback;

    private final Object keyLock = new Object();
    private final int[] keyQueue = new int[16];
    private int queueHead = 0;
    private int queueTail = 0;
    private volatile long pressedKeysMask = 0L;

    protected long temporaryDisplayDelayMs = 1000L;
    protected String currentLcd = "";
    private volatile String statusIndicators = "00000000000";

    protected AbstractVoyagerEngine(String stateFilePath, Callback callback) {
        this.stateFilePath = stateFilePath;
        this.callback = callback;
    }

    @Override
    public void setTemporaryDisplayDelayMs(long delayMs) {
        this.temporaryDisplayDelayMs = Math.max(0L, delayMs);
    }

    @Override
    public String getStatusIndicators() {
        return this.statusIndicators;
    }

    @Override
    public void keyPressed(int keyCode, boolean isKeyUp) {
        long bit = (keyCode >= 0 && keyCode < 40) ? (1L << keyCode) : 0L;
        synchronized (keyLock) {
            if (isKeyUp) {
                pressedKeysMask &= ~bit;
                keyLock.notifyAll();
                return;
            }
            pressedKeysMask |= bit;
            int nextTail = (queueTail == 15) ? 0 : (queueTail + 1);
            if (nextTail != queueHead) {
                keyQueue[queueTail] = keyCode;
                queueTail = nextTail;
            }
            keyLock.notifyAll();
        }
    }

    @Override
    public String executeCalc() {
        while (true) {
            int key = dequeueKey();
            if (key < 0) {
                break;
            }
            notifyCallbackKeyDequeue();
            processKey(key);
        }
        return currentLcd;
    }

    @Override
    public String restoreCalcData() {
        clearKeyQueue();
        if (stateFilePath != null) {
            File file = new File(stateFilePath);
            if (file.exists() && file.isFile()) {
                try {
                    byte[] bytes = readAllBytes(file);
                    if (tryImportSerializedState(bytes)) {
                        refreshAndEmitLcd();
                        return currentLcd;
                    }
                    resetToCleanState();
                    showCorruptedStateError();
                    refreshAndEmitLcd();
                    return currentLcd;
                } catch (IOException ignored) {
                }
            }
        }
        resetToCleanState();
        refreshAndEmitLcd();
        return currentLcd;
    }

    @Override
    public int saveCalcData() {
        if (stateFilePath == null) {
            return 0;
        }
        byte[] data = exportStateBytes();
        File file = new File(stateFilePath);
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(data);
            fos.getFD().sync();
        } catch (IOException ignored) {
            tmp.delete();
            return -1;
        }
        if (!tmp.renameTo(file)) {
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(data);
            } catch (IOException ignored) {
                return -1;
            } finally {
                tmp.delete();
            }
        }
        return 0;
    }

    /** Processes a single key press event (may trigger hold-to-preview or program execution). */
    protected abstract void processKey(int keyCode);

    /** Populates {@link #currentLcd} from current engine state without emitting callback. */
    protected abstract String renderLcd();

    /** Resets model state to factory clean state without modifying key queue. */
    protected abstract void resetToCleanState();

    /** Sets the model's corrupted-memory error state ({@code Pr Error}). */
    protected abstract void showCorruptedStateError();

    /** Attempts to load binary bytes into model state, returning {@code false} if corrupt/invalid. */
    protected abstract boolean tryImportSerializedState(byte[] data);

    protected void refreshAndEmitLcd() {
        String lcd = renderLcd();
        emitLcd(lcd);
    }

    protected void emitLcd(String lcd) {
        currentLcd = lcd;
        if (lcd != null && lcd.length() >= 11) {
            statusIndicators = lcd.substring(lcd.length() - 11);
        }
        if (callback != null) {
            callback.updateLcd(lcd);
        }
    }

    protected void clearKeyQueue() {
        synchronized (keyLock) {
            queueHead = 0;
            queueTail = 0;
            pressedKeysMask = 0L;
        }
    }

    protected boolean hasPendingKey() {
        synchronized (keyLock) {
            return queueHead != queueTail;
        }
    }

    protected int dequeueKey() {
        synchronized (keyLock) {
            if (queueHead == queueTail) {
                return -1;
            }
            int key = keyQueue[queueHead];
            queueHead = (queueHead == 15) ? 0 : (queueHead + 1);
            return key;
        }
    }

    protected void notifyCallbackKeyDequeue() {
        if (callback != null) {
            callback.handleKeybuffer(1);
        }
    }

    protected boolean isAnyKeyPressed() {
        synchronized (keyLock) {
            return pressedKeysMask != 0L;
        }
    }

    /**
     * Shows a temporary hold-to-preview display immediately, keeps it visible while the key is
     * held down, and reverts immediately upon release after {@code >= 250 ms} (or after a short
     * tap preview window when released earlier).
     */
    protected void showHoldPreview(String previewLcd) {
        emitLcd(previewLcd);
        long startMs = System.currentTimeMillis();
        synchronized (keyLock) {
            while (pressedKeysMask != 0L && queueHead == queueTail) {
                try {
                    keyLock.wait(25L);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        long heldMs = Math.max(0L, System.currentTimeMillis() - startMs);
        long remaining = (heldMs >= KEY_HOLD_IMMEDIATE_RELEASE_MS)
                ? 0L
                : Math.min(temporaryDisplayDelayMs, Math.max(0L, KEY_TAP_PREVIEW_MS - heldMs));
        waitInterruptibly(remaining);
    }

    /** Pauses {@link #temporaryDisplayDelayMs} (default 1s) unless interrupted by a key press. */
    protected void pauseInterruptibly(String pauseLcd) {
        emitLcd(pauseLcd);
        waitInterruptibly(temporaryDisplayDelayMs);
    }

    private void waitInterruptibly(long durationMs) {
        if (durationMs <= 0L) {
            return;
        }
        long deadline = System.currentTimeMillis() + durationMs;
        synchronized (keyLock) {
            while (queueHead == queueTail) {
                long left = deadline - System.currentTimeMillis();
                if (left <= 0L) {
                    break;
                }
                try {
                    keyLock.wait(Math.min(25L, left));
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    private static byte[] readAllBytes(File file) throws IOException {
        long len = file.length();
        if (len < 0 || len > 1024 * 1024) {
            throw new IOException("Invalid state file length: " + len);
        }
        byte[] data = new byte[(int) len];
        try (FileInputStream fis = new FileInputStream(file)) {
            int offset = 0;
            while (offset < data.length) {
                int read = fis.read(data, offset, data.length - offset);
                if (read <= 0) {
                    break;
                }
                offset += read;
            }
        }
        return data;
    }
}
