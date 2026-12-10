package org.liberty.android.classiccalc.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.rules.Timeout;
import org.liberty.android.classiccalc.engine.cc12c.Engine12C;
import org.liberty.android.classiccalc.engine.cc12cp.Engine12CP;
import org.liberty.android.classiccalc.engine.cc15c.Engine15C;
import org.liberty.android.classiccalc.engine.cc16c.Engine16C;

/**
 * Integration unit tests covering {@link Engine12C}, {@link Engine12CP}, {@link Engine15C}, and
 * {@link Engine16C} RPN arithmetic, financial/scientific/programmer functions, register
 * storage/recall, shift annunciators, decimal separator swap, hold-to-show previews, and state
 * persistence.
 */
public class VoyagerIntegrationTest {

    // Shared Voyager key codes across 12C / 15C / 16C layouts
    private static final int KEY_N_OR_SQRT = 0;
    private static final int KEY_I_OR_EXP = 1;
    private static final int KEY_PV_OR_10X = 2;
    private static final int KEY_PMT_OR_YX = 3;
    private static final int KEY_FV_OR_INVX = 4;
    private static final int KEY_CHS = 5;
    private static final int KEY_7 = 6;
    private static final int KEY_8 = 7;
    private static final int KEY_9 = 8;
    private static final int KEY_DIV = 9;

    private static final int KEY_SIN = 12;
    private static final int KEY_COS = 13;
    private static final int KEY_TAN = 14;
    private static final int KEY_EEX = 15;
    private static final int KEY_4 = 16;
    private static final int KEY_5 = 17;
    private static final int KEY_6 = 18;
    private static final int KEY_MUL = 19;

    private static final int KEY_SST = 21;
    private static final int KEY_RDN = 22;
    private static final int KEY_XY = 23;
    private static final int KEY_CLX = 24;
    private static final int KEY_ENTER = 25;
    private static final int KEY_1 = 26;
    private static final int KEY_2 = 27;
    private static final int KEY_3 = 28;
    private static final int KEY_SUB = 29;

    private static final int KEY_ON = 30;
    private static final int KEY_F = 31;
    private static final int KEY_G = 32;
    private static final int KEY_STO = 33;
    private static final int KEY_RCL = 34;
    private static final int KEY_RS = 35;
    private static final int KEY_0 = 36;
    private static final int KEY_DOT = 37;
    private static final int KEY_SIGMA = 38;
    private static final int KEY_ADD = 39;

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Rule
    public Timeout globalTimeout = Timeout.seconds(10);

    private final AtomicReference<String> lastLcd12c = new AtomicReference<>("");
    private final AtomicReference<String> lastLcd15c = new AtomicReference<>("");
    private final AtomicReference<String> lastLcd16c = new AtomicReference<>("");
    private VoyagerEngine engine12c;
    private Engine15C engine15c;
    private Engine16C engine16c;
    private File stateFile12c;
    private File stateFile15c;
    private File stateFile16c;

    @Before
    public void setUp() throws Exception {
        stateFile12c = tempFolder.newFile("state12c.dat");
        stateFile15c = tempFolder.newFile("state15c.dat");
        stateFile16c = tempFolder.newFile("state16c.dat");
        stateFile12c.delete();
        stateFile15c.delete();
        stateFile16c.delete();

        VoyagerEngine.Callback callback12c = new VoyagerEngine.Callback() {
            @Override
            public int handleKeybuffer(int command) {
                return 0;
            }

            @Override
            public void updateLcd(String lcdText) {
                lastLcd12c.set(lcdText);
            }
        };

        engine12c = new Engine12C(stateFile12c.getAbsolutePath(), callback12c);
        engine12c.resetCalc();
        engine12c.executeCalc();
    }

    private Engine15C getEngine15c() {
        if (engine15c == null) {
            VoyagerEngine.Callback callback15c = new VoyagerEngine.Callback() {
                @Override
                public int handleKeybuffer(int command) {
                    return 0;
                }

                @Override
                public void updateLcd(String lcdText) {
                    lastLcd15c.set(lcdText);
                }
            };
            engine15c = new Engine15C(stateFile15c.getAbsolutePath(), callback15c);
            engine15c.resetCalc();
            engine15c.executeCalc();
        }
        return engine15c;
    }

    private Engine16C getEngine16c() {
        if (engine16c == null) {
            VoyagerEngine.Callback callback16c = new VoyagerEngine.Callback() {
                @Override
                public int handleKeybuffer(int command) {
                    return 0;
                }

                @Override
                public void updateLcd(String lcdText) {
                    lastLcd16c.set(lcdText);
                }
            };
            engine16c = new Engine16C(stateFile16c.getAbsolutePath(), callback16c);
            engine16c.resetCalc();
            engine16c.executeCalc();
        }
        return engine16c;
    }

    private String pressKey(VoyagerEngine engine, int keyCode) {
        engine.keyPressed(keyCode, false);
        engine.keyPressed(keyCode, true);
        return engine.executeCalc();
    }

    private String pressKeys(VoyagerEngine engine, int... keyCodes) {
        String res = "";
        for (int keyCode : keyCodes) {
            res = pressKey(engine, keyCode);
        }
        return res;
    }

    private String getRawLcd(VoyagerEngine engine) {
        String raw;
        if (engine == engine12c) {
            raw = lastLcd12c.get();
        } else if (engine == engine15c) {
            raw = lastLcd15c.get();
        } else {
            raw = lastLcd16c.get();
        }
        if (raw == null || raw.isEmpty()) {
            raw = engine.executeCalc();
        }
        assertNotNull(raw);
        assertTrue(raw.length() >= 21);
        return raw;
    }

    private String getDisplayDigits(VoyagerEngine engine) {
        String raw = getRawLcd(engine);
        return raw.substring(0, raw.length() - 11).trim();
    }

    private String getIndicators(VoyagerEngine engine) {
        String raw = getRawLcd(engine);
        return raw.substring(raw.length() - 11);
    }

    private double getDisplayDouble(VoyagerEngine engine) {
        String digits = getDisplayDigits(engine).replace(",", "").replace(" ", "");
        double val = Double.parseDouble(digits);
        return getIndicators(engine).charAt(0) == '1' ? -val : val;
    }

    @Test
    public void test12cInitialResetAndDisplay() {
        assertEquals("0.00", getDisplayDigits(engine12c));
        assertEquals("00000000000", getIndicators(engine12c));
        assertEquals(22, lastLcd12c.get().length());
    }

    @Test
    public void test12cBasicRpnArithmetic() {
        // 12 + 30 = 42.00
        pressKeys(engine12c, KEY_1, KEY_2, KEY_ENTER, KEY_3, KEY_0, KEY_ADD);
        assertEquals(42.00, getDisplayDouble(engine12c), 1e-6);

        // 42 - 15 = 27.00
        pressKeys(engine12c, KEY_1, KEY_5, KEY_SUB);
        assertEquals(27.00, getDisplayDouble(engine12c), 1e-6);

        // 27 * 3 = 81.00
        pressKeys(engine12c, KEY_3, KEY_MUL);
        assertEquals(81.00, getDisplayDouble(engine12c), 1e-6);

        // 81 / 9 = 9.00
        pressKeys(engine12c, KEY_9, KEY_DIV);
        assertEquals(9.00, getDisplayDouble(engine12c), 1e-6);
    }

    @Test
    public void test12cChsEexAndClx() {
        // Enter 1.5 CHS -> -1.5
        pressKeys(engine12c, KEY_1, KEY_DOT, KEY_5, KEY_CHS, KEY_ENTER);
        assertEquals(-1.50, getDisplayDouble(engine12c), 1e-6);

        // Enter 2 EEX 3, then CLx -> 0.00, then enter 4 EEX 1 (40) and multiply: -1.5 * 40 = -60.00
        pressKeys(engine12c, KEY_2, KEY_EEX, KEY_3);
        pressKey(engine12c, KEY_CLX);
        assertEquals(0.00, getDisplayDouble(engine12c), 1e-6);

        pressKeys(engine12c, KEY_4, KEY_EEX, KEY_1, KEY_MUL);
        assertEquals(-60.00, getDisplayDouble(engine12c), 1e-6);
    }

    @Test
    public void test12cStackSwapAndRollDown() {
        // Push 10, 20; swap X and Y -> 10 in X, 20 in Y; divide -> 20 / 10 = 2.00
        pressKeys(engine12c, KEY_1, KEY_0, KEY_ENTER, KEY_2, KEY_0, KEY_XY);
        assertEquals(10.00, getDisplayDouble(engine12c), 1e-6);
        pressKey(engine12c, KEY_DIV);
        assertEquals(2.00, getDisplayDouble(engine12c), 1e-6);
    }

    @Test
    public void test12cStoreAndRecall() {
        // Store 123.45 in register 1, clear X, recall register 1
        pressKeys(engine12c, KEY_1, KEY_2, KEY_3, KEY_DOT, KEY_4, KEY_5, KEY_STO, KEY_1);
        pressKey(engine12c, KEY_CLX);
        assertEquals(0.00, getDisplayDouble(engine12c), 1e-6);

        pressKeys(engine12c, KEY_RCL, KEY_1);
        assertEquals(123.45, getDisplayDouble(engine12c), 1e-6);
    }

    @Test
    public void test12cShiftAnnunciators() {
        // Pressing f sets the f indicator (index 3 of indicator string on 12C/15C)
        pressKey(engine12c, KEY_F);
        assertEquals('1', getIndicators(engine12c).charAt(3));

        // Pressing f 4 sets 4 decimal places and clears f indicator
        pressKey(engine12c, KEY_4);
        assertEquals('0', getIndicators(engine12c).charAt(3));
        assertEquals("0.0000", getDisplayDigits(engine12c));

        // Pressing g sets the g indicator (index 4 of indicator string on 12C/15C)
        pressKey(engine12c, KEY_G);
        assertEquals('1', getIndicators(engine12c).charAt(4));

        // Restore 2 decimal places: f 2
        pressKeys(engine12c, KEY_F, KEY_2);
        assertEquals("0.00", getDisplayDigits(engine12c));
    }

    @Test
    public void test12cDecimalSeparatorSwap() {
        pressKeys(engine12c, KEY_1, KEY_2, KEY_3, KEY_4, KEY_DOT, KEY_5, KEY_6, KEY_ENTER);
        assertEquals("1,234.56", getDisplayDigits(engine12c));

        engine12c.swapDecimalSep();
        assertEquals("1.234,56", getDisplayDigits(engine12c));

        engine12c.swapDecimalSep();
        assertEquals("1,234.56", getDisplayDigits(engine12c));
    }

    @Test
    public void test12cFinancialTvmCalculation() {
        // Clear FIN registers: f FIN (f + x≷y)
        pressKeys(engine12c, KEY_F, KEY_XY);

        // Loan: n = 360, i = 0.5% per month, PV = 100000, FV = 0 -> solve PMT = -599.55
        pressKeys(engine12c, KEY_3, KEY_6, KEY_0, KEY_N_OR_SQRT);
        pressKeys(engine12c, KEY_DOT, KEY_5, KEY_I_OR_EXP);
        pressKeys(engine12c, KEY_1, KEY_0, KEY_0, KEY_0, KEY_0, KEY_0, KEY_PV_OR_10X);
        pressKeys(engine12c, KEY_0, KEY_FV_OR_INVX);
        pressKey(engine12c, KEY_PMT_OR_YX);

        assertEquals(-599.55, getDisplayDouble(engine12c), 0.01);
    }

    @Test
    public void test12cSaveAndRestoreState() {
        pressKeys(engine12c, KEY_7, KEY_7, KEY_7, KEY_ENTER);
        assertEquals(777.00, getDisplayDouble(engine12c), 1e-6);

        engine12c.saveCalcData();
        assertTrue(stateFile12c.exists());

        // Reset calculator back to 0.00, then restore from state file
        engine12c.resetCalc();
        engine12c.executeCalc();
        assertEquals(0.00, getDisplayDouble(engine12c), 1e-6);

        engine12c.restoreCalcData();
        assertEquals(777.00, getDisplayDouble(engine12c), 1e-6);
    }

    @Test
    public void test15cResetAndScientificFunctions() {
        Engine15C engine15 = getEngine15c();
        assertEquals("0.0000", getDisplayDigits(engine15));
        assertFalse(engine15.isDisplayBlinking());

        // sqrt(9) = 3.0000
        pressKeys(engine15, KEY_9, KEY_N_OR_SQRT);
        assertEquals(3.0000, getDisplayDouble(engine15), 1e-6);

        // 2^10 = 1024.0000 (enter 2, ENTER, 10, y^x)
        pressKeys(engine15, KEY_2, KEY_ENTER, KEY_1, KEY_0, KEY_PMT_OR_YX);
        assertEquals(1024.0, getDisplayDouble(engine15), 1e-6);

        // 1/4 = 0.2500
        pressKeys(engine15, KEY_4, KEY_FV_OR_INVX);
        assertEquals(0.2500, getDisplayDouble(engine15), 1e-6);

        // Trigonometry in Degrees mode (default on 15C): sin(30) = 0.5000, cos(60) = 0.5000, tan(45) = 1.0000
        pressKeys(engine15, KEY_3, KEY_0, KEY_SIN);
        assertEquals(0.5000, getDisplayDouble(engine15), 1e-4);

        pressKeys(engine15, KEY_6, KEY_0, KEY_COS);
        assertEquals(0.5000, getDisplayDouble(engine15), 1e-4);

        pressKeys(engine15, KEY_4, KEY_5, KEY_TAN);
        assertEquals(1.0000, getDisplayDouble(engine15), 1e-4);

        // Overflow (tan 90 deg) triggers Flag 9 blinking; single <- stops blink, second <- clears X
        pressKeys(engine15, KEY_9, KEY_0, KEY_TAN);
        assertEquals("9.999999 99", getDisplayDigits(engine15));
        assertTrue(engine15.isDisplayBlinking());
        pressKey(engine15, KEY_CLX);
        assertFalse(engine15.isDisplayBlinking());
        assertEquals("9.999999 99", getDisplayDigits(engine15));
        pressKey(engine15, KEY_CLX);
        assertFalse(engine15.isDisplayBlinking());
        assertEquals("0.0000", getDisplayDigits(engine15));
    }

    @Test
    public void test15cDecimalSeparatorSwapAndStatePersistence() {
        Engine15C engine15 = getEngine15c();
        pressKeys(engine15, KEY_1, KEY_2, KEY_3, KEY_4, KEY_DOT, KEY_5, KEY_ENTER);
        assertEquals("1,234.5000", getDisplayDigits(engine15));

        engine15.swapDecimalSep();
        assertEquals("1.234,5000", getDisplayDigits(engine15));

        engine15.swapDecimalSep();
        assertEquals("1,234.5000", getDisplayDigits(engine15));

        engine15.saveCalcData();
        assertTrue(stateFile15c.exists());

        engine15.resetCalc();
        engine15.executeCalc();
        assertEquals(0.0000, getDisplayDouble(engine15), 1e-6);

        engine15.restoreCalcData();
        assertEquals(1234.5000, getDisplayDouble(engine15), 1e-6);
        assertFalse(lastLcd15c.get().isEmpty());
    }

    @Test
    public void test16cIntegerRadixHexDecOctBinAndBitwiseOps() {
        Engine16C engine16 = getEngine16c();
        // Default reset state on CC 16C is HEX mode, 16-bit 2's complement: "0 h"
        assertEquals("0 h", getDisplayDigits(engine16));

        // Enter A B C D in HEX -> "AbCd h"
        pressKeys(engine16, 0, 1, 2, 3);
        assertEquals("AbCd h", getDisplayDigits(engine16));

        // Convert to DEC (key 13): 0xABCD in 16-bit 2's complement is -21555 ("-21555 d")
        pressKey(engine16, 13);
        assertEquals("-21555 d", getDisplayDigits(engine16));

        // Switch to Unsigned mode: f UNSGN (key 31, key 28 = '3') -> 43981 d (no '-' indicator)
        pressKeys(engine16, KEY_F, KEY_3);
        assertEquals("43981 d", getDisplayDigits(engine16));
        assertEquals('0', getIndicators(engine16).charAt(0));

        // Switch to 8-bit WSIZE: 8 -> f WSIZE (key 31, key 33 = STO), then HEX (key 12)
        // Lower 8 bits of 0xABCD = 0xCD -> "Cd h", and G (Out-of-Range, index 6) is set by truncation/WSIZE or arithmetic
        pressKeys(engine16, KEY_8, KEY_F, KEY_STO, 12);
        assertEquals("Cd h", getDisplayDigits(engine16));

        // Convert 0xCD (205) to OCT (key 14) -> "315 o", then BIN (key 15) -> "11001101 b"
        pressKey(engine16, 14);
        assertEquals("315 o", getDisplayDigits(engine16));
        pressKey(engine16, 15);
        assertEquals("11001101 b", getDisplayDigits(engine16));

        // Bitwise XOR (f ÷ = 31, 9), AND (f × = 31, 19), NOT (f − = 31, 29), SL (f A = 31, 0) in HEX:
        pressKey(engine16, 12); // HEX
        // 0xCD XOR 0xFF = 0x32
        pressKeys(engine16, KEY_ENTER, 5, 5, KEY_F, KEY_DIV);
        assertEquals("32 h", getDisplayDigits(engine16));
        // NOT 0x32 in 8-bit = 0xCD
        pressKeys(engine16, KEY_F, KEY_SUB);
        assertEquals("Cd h", getDisplayDigits(engine16));
        // SL (Shift Left 1 bit) on 0xCD (1100_1101) -> 0x9A (1001_1010) and Carry C (index 9) == '1'
        pressKeys(engine16, KEY_F, 0);
        assertEquals("9A h", getDisplayDigits(engine16));
        assertEquals('1', getIndicators(engine16).charAt(9));

        // Unsigned 8-bit overflow sets Out-of-Range G (index 6): 0xFF + 1 -> "0 h" with C=1 and G=1
        pressKeys(engine16, 5, 5, KEY_ENTER, KEY_1, KEY_ADD);
        assertEquals("0 h", getDisplayDigits(engine16));
        assertEquals('1', getIndicators(engine16).charAt(9));
        assertEquals('1', getIndicators(engine16).charAt(6));

        // Setting Flag 3 (g SF 3) enables leading zeros ("00 h" for 8-bit word size)
        pressKeys(engine16, KEY_G, KEY_4, KEY_3);
        assertEquals("00 h", getDisplayDigits(engine16));
    }

    @Test
    public void test16cFloatModeDecimalSwapAndStatePersistence() {
        Engine16C engine16 = getEngine16c();
        // Switch to FLOAT 4: f FLOAT 4 (key 31, key 34 = RCL, key 16 = '4')
        pressKeys(engine16, KEY_F, KEY_RCL, KEY_4);
        assertEquals("0.0000", getDisplayDigits(engine16));

        // Push Y = 99, then enter X = 1234.5 -> 1,234.5000
        pressKeys(engine16, KEY_9, KEY_9, KEY_ENTER);
        pressKeys(engine16, KEY_1, KEY_2, KEY_3, KEY_4, KEY_DOT, KEY_5, KEY_ENTER);
        assertEquals("1,234.5000", getDisplayDigits(engine16));

        // Swap decimal separator on 16C and verify Y (99) was not clobbered when we swap back & x<>y
        pressKeys(engine16, KEY_9, KEY_9, KEY_ENTER, KEY_1, KEY_2, KEY_3, KEY_4, KEY_DOT, KEY_5);
        engine16.swapDecimalSep();
        assertEquals("1.234,5000", getDisplayDigits(engine16));
        engine16.swapDecimalSep();
        assertEquals("1,234.5000", getDisplayDigits(engine16));

        pressKey(engine16, KEY_XY);
        assertEquals("99.0000", getDisplayDigits(engine16));

        // Save and restore state
        engine16.saveCalcData();
        assertTrue(stateFile16c.exists());

        engine16.resetCalc();
        engine16.executeCalc();
        assertEquals("0 h", getDisplayDigits(engine16));

        engine16.restoreCalcData();
        assertEquals("99.0000", getDisplayDigits(engine16));
    }

    @Test
    public void test16cTemporaryDisplaysStatusMemAndShow() {
        final java.util.List<String> frames = new java.util.ArrayList<>();
        Engine16C engine16 =
                new Engine16C(
                        stateFile16c.getAbsolutePath(),
                        new VoyagerEngine.Callback() {
                            @Override
                            public int handleKeybuffer(int command) {
                                return 0;
                            }

                            @Override
                            public void updateLcd(String lcdText) {
                                frames.add(lcdText.substring(0, lcdText.length() - 11).trim());
                            }
                        });
        engine16.setTemporaryDisplayDelayMs(0L);
        engine16.resetCalc();
        engine16.executeCalc();

        // 1. Default f STATUS (key 31, key 37 = '.'): 2's complement, 16-bit WSIZE, flags 0000 -> "2-16-0000"
        frames.clear();
        pressKeys(engine16, KEY_F, KEY_DOT);
        assertTrue("Expected 2-16-0000 in frames: " + frames, frames.contains("2-16-0000"));
        assertEquals("0 h", getDisplayDigits(engine16));

        // 2. Switch to Unsigned (f UNSGN = 31, 28), 8-bit WSIZE, Flag 3 set (g SF 3 = 32, 16, 28),
        //    then check f STATUS -> "0-08-1000" (c=0 Unsigned, ww=08 bits, flags 3..0 = 1000)
        pressKeys(engine16, KEY_F, KEY_3);
        pressKeys(engine16, KEY_8, KEY_F, KEY_STO);
        pressKeys(engine16, KEY_G, KEY_4, KEY_3);
        frames.clear();
        pressKeys(engine16, KEY_F, KEY_DOT);
        assertTrue("Expected 0-08-1000 status in frames: " + frames, frames.contains("0-08-1000"));
        assertEquals("00 h", getDisplayDigits(engine16));

        // 3. f MEM (key 31, key 36 = '0') displays available program/register memory before restoring X
        frames.clear();
        pressKeys(engine16, KEY_F, KEY_0);
        boolean hasMemFrame = false;
        for (String f : frames) {
            if (f.startsWith("P-")) {
                hasMemFrame = true;
                break;
            }
        }
        assertTrue("Expected P-... memory status in frames: " + frames, hasMemFrame);
        assertEquals("00 h", getDisplayDigits(engine16));

        // 4. Enter 0xA5 in HEX, then f SHOW BIN (key 31, key 15) temporarily shows "10100101 b" then restores "A5 h"
        pressKeys(engine16, 0, KEY_5);
        assertEquals("A5 h", getDisplayDigits(engine16));
        frames.clear();
        pressKeys(engine16, KEY_F, 15);
        assertTrue("Expected 10100101 b in SHOW BIN frames: " + frames, frames.contains("10100101 b"));
        assertEquals("A5 h", getDisplayDigits(engine16));
    }

    private void assertHoldContinuesUntilRelease(
            final VoyagerEngine engine,
            final AtomicReference<String> lcdRef,
            int holdKey,
            String expectedHeldDisplay,
            String expectedRestoredDisplay)
            throws Exception {
        engine.setTemporaryDisplayDelayMs(20L);
        engine.keyPressed(holdKey, false);
        Thread worker =
                new Thread(
                        new Runnable() {
                            @Override
                            public void run() {
                                engine.executeCalc();
                            }
                        });
        worker.start();

        // Wait until the held preview frame appears
        long deadline = System.currentTimeMillis() + 500L;
        String current = "";
        while (System.currentTimeMillis() < deadline) {
            String raw = lcdRef.get();
            if (raw != null && raw.length() >= 11) {
                current = raw.substring(0, raw.length() - 11).trim();
                if (expectedHeldDisplay.equals(current)) {
                    break;
                }
            }
            Thread.sleep(10L);
        }
        assertEquals(expectedHeldDisplay, current);

        // Hold well beyond temporaryDisplayDelayMs (20ms) and KEY_HOLD_IMMEDIATE_RELEASE_MS (250ms)
        Thread.sleep(320L);
        assertTrue("Expected executeCalc() to keep holding while key is down", worker.isAlive());
        String rawWhileHeld = lcdRef.get();
        assertEquals(
                expectedHeldDisplay,
                rawWhileHeld.substring(0, rawWhileHeld.length() - 11).trim());

        // Release key and verify immediate revert to normal display
        engine.keyPressed(holdKey, true);
        worker.join(500L);
        assertFalse("Expected executeCalc() to finish promptly on key release", worker.isAlive());
        String rawAfterRelease = lcdRef.get();
        assertEquals(
                expectedRestoredDisplay,
                rawAfterRelease.substring(0, rawAfterRelease.length() - 11).trim());
    }

    @Test
    public void test12cHoldToShowPrefixAndMem() throws Exception {
        pressKeys(
                engine12c,
                KEY_1,
                KEY_DOT,
                KEY_2,
                KEY_3,
                KEY_4,
                KEY_5,
                KEY_6,
                KEY_7,
                KEY_8,
                KEY_ENTER);
        assertEquals("1.23", getDisplayDigits(engine12c));

        // Hold f + PREFIX (ENTER = 25)
        pressKey(engine12c, KEY_F);
        assertHoldContinuesUntilRelease(
                engine12c, lastLcd12c, KEY_ENTER, "1234567800", "1.23");

        // Hold g + MEM (9 = key 8)
        pressKey(engine12c, KEY_G);
        assertHoldContinuesUntilRelease(
                engine12c, lastLcd12c, KEY_9, "P-08  r-20", "1.23");
    }

    @Test
    public void test15cHoldToShowPrefixMemAndImaginary() throws Exception {
        Engine15C engine15 = getEngine15c();
        pressKeys(
                engine15,
                KEY_1,
                KEY_DOT,
                KEY_2,
                KEY_3,
                KEY_4,
                KEY_5,
                KEY_6,
                KEY_7,
                KEY_8,
                KEY_ENTER);
        assertEquals("1.2346", getDisplayDigits(engine15));

        // Hold f + CLEAR PREFIX (BSP = 24)
        pressKey(engine15, KEY_F);
        assertHoldContinuesUntilRelease(
                engine15, lastLcd15c, KEY_CLX, "1234567800", "1.2346");

        // Enter Complex 3 + 4i (3 ENTER 4 f I), then hold f + (i) (COS = 13)
        pressKeys(engine15, KEY_3, KEY_ENTER, KEY_4, KEY_F, KEY_TAN);
        assertEquals("3.0000", getDisplayDigits(engine15));
        pressKey(engine15, KEY_F);
        assertHoldContinuesUntilRelease(
                engine15, lastLcd15c, KEY_COS, "4.0000", "3.0000");
    }

    @Test
    public void test16cHoldToShowStatusShowAndPrefix() throws Exception {
        Engine16C engine16 = getEngine16c();
        pressKeys(engine16, 0, KEY_5);
        assertEquals("A5 h", getDisplayDigits(engine16));

        // Hold f + STATUS (. = 37)
        pressKey(engine16, KEY_F);
        assertHoldContinuesUntilRelease(
                engine16, lastLcd16c, KEY_DOT, "2-16-0000", "A5 h");

        // Hold f + SHOW BIN (BIN = 15)
        pressKey(engine16, KEY_F);
        assertHoldContinuesUntilRelease(
                engine16, lastLcd16c, 15, "10100101 b", "A5 h");

        // Switch to FLOAT 2, enter 1.2345678, hold f + CLEAR PRFX (BSP = 24)
        pressKeys(
                engine16,
                KEY_F,
                KEY_RCL,
                KEY_2,
                KEY_1,
                KEY_DOT,
                KEY_2,
                KEY_3,
                KEY_4,
                KEY_5,
                KEY_6,
                KEY_7,
                KEY_8,
                KEY_ENTER);
        assertEquals("1.23", getDisplayDigits(engine16));
        pressKey(engine16, KEY_F);
        assertHoldContinuesUntilRelease(
                engine16, lastLcd16c, KEY_CLX, "1234567800", "1.23");
    }

    @Test
    public void test12cpHoldToShowPrefixAndMem() throws Exception {
        File state12cp = tempFolder.newFile("state12cp.dat");
        state12cp.delete();
        final AtomicReference<String> lastLcd12cp = new AtomicReference<>("");
        Engine12CP engine12cp =
                new Engine12CP(
                        state12cp.getAbsolutePath(),
                        new VoyagerEngine.Callback() {
                            @Override
                            public int handleKeybuffer(int command) {
                                return -1;
                            }

                            @Override
                            public void updateLcd(String lcdText) {
                                lastLcd12cp.set(lcdText);
                            }
                        });
        engine12cp.resetCalc();
        engine12cp.executeCalc();

        pressKeys(
                engine12cp,
                KEY_1,
                KEY_DOT,
                KEY_2,
                KEY_3,
                KEY_4,
                KEY_5,
                KEY_ENTER);
        assertEquals("1.23", getDisplayDigits(engine12cp));

        // Hold f + PREFIX (ENTER = 25)
        pressKey(engine12cp, KEY_F);
        assertHoldContinuesUntilRelease(
                engine12cp, lastLcd12cp, KEY_ENTER, "1234500000", "1.23");

        // Hold g + MEM (9 = key 8)
        pressKey(engine12cp, KEY_G);
        assertHoldContinuesUntilRelease(
                engine12cp, lastLcd12cp, KEY_9, "P-008 r-20", "1.23");
    }
}
