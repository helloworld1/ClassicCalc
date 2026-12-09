package org.liberty.android.classiccalc.engine;

/**
 * Unified contract for 40-key Voyager calculator engines ({@link Engine12C}, {@link Engine12CP},
 * {@link Engine15C}, and {@link Engine16C}).
 */
public interface VoyagerEngine {

    /** Callback interface for keyboard buffer coordination and asynchronous LCD updates. */
    interface Callback {
        int handleKeybuffer(int command);

        void updateLcd(String lcdText);
    }

    /** Records a key press ({@code isKeyUp == false}) or release ({@code isKeyUp == true}). */
    void keyPressed(int keyCode, boolean isKeyUp);

    /** Executes pending queued keystrokes and returns the formatted LCD + status string. */
    String executeCalc();

    /** Returns the current 11-character Voyager LCD annunciator string. */
    String getStatusIndicators();

    /** Resets calculator memory to its factory power-on state and returns the LCD string. */
    String resetCalc();

    /** Restores calculator memory from {@code stateFilePath} (or resets if unavailable). */
    String restoreCalcData();

    /** Persists calculator memory to {@code stateFilePath}. */
    int saveCalcData();

    /** Toggles between period and comma decimal separators and returns the updated LCD string. */
    String swapDecimalSep();

    /** Exports a serializable snapshot of the complete engine state. */
    byte[] exportStateBytes();

    /** Restores engine state from a previously exported snapshot and returns the LCD string. */
    String importStateBytes(byte[] snapshot);

    /** Sets the temporary display duration in milliseconds (used by tests for fast previews/pauses). */
    void setTemporaryDisplayDelayMs(long delayMs);

    /** Returns {@code true} when the model's hardware blink flag (e.g. CC 15C Flag 9) is blinking the LCD. */
    default boolean isDisplayBlinking() {
        return false;
    }
}
