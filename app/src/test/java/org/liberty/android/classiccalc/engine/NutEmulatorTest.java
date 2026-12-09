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

/**
 * Comprehensive unit tests for {@link NutEmulator} covering CC 12C and CC 15C
 * ROM execution, RPN arithmetic, financial TVM calculations, scientific functions,
 * register storage/recall, shift annunciators, decimal separator swap, and state persistence.
 */
public class NutEmulatorTest {

    // NutEmulator key codes (shared layout for 12C and 15C)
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
    private VoyagerEngine emulator12c;
    private NutEmulator emulator15c;
    private NutEmulator emulator16c;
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

        NutEmulator.Callback callback12c = new NutEmulator.Callback() {
            @Override
            public int handleKeybuffer(int command) {
                return 0;
            }

            @Override
            public void updateLcd(String lcdText) {
                lastLcd12c.set(lcdText);
            }
        };

        emulator12c = new Engine12C(stateFile12c.getAbsolutePath(), callback12c);
        emulator12c.resetCalc();
        emulator12c.executeCalc();
    }

    private NutEmulator getEmulator15c() {
        if (emulator15c == null) {
            NutEmulator.Callback callback15c = new NutEmulator.Callback() {
                @Override
                public int handleKeybuffer(int command) {
                    return 0;
                }

                @Override
                public void updateLcd(String lcdText) {
                    lastLcd15c.set(lcdText);
                }
            };
            emulator15c = new NutEmulator(
                    NutEmulator.NutModel.CC_15C, stateFile15c.getAbsolutePath(), callback15c);
            emulator15c.resetCalc();
            emulator15c.executeCalc();
        }
        return emulator15c;
    }

    private NutEmulator getEmulator16c() {
        if (emulator16c == null) {
            NutEmulator.Callback callback16c = new NutEmulator.Callback() {
                @Override
                public int handleKeybuffer(int command) {
                    return 0;
                }

                @Override
                public void updateLcd(String lcdText) {
                    lastLcd16c.set(lcdText);
                }
            };
            emulator16c = new NutEmulator(
                    NutEmulator.NutModel.CC_16C, stateFile16c.getAbsolutePath(), callback16c);
            emulator16c.resetCalc();
            emulator16c.executeCalc();
        }
        return emulator16c;
    }

    private String pressKey(VoyagerEngine emu, int keyCode) {
        emu.keyPressed(keyCode, false);
        emu.keyPressed(keyCode, true);
        return emu.executeCalc();
    }

    private String pressKeys(VoyagerEngine emu, int... keyCodes) {
        String res = "";
        for (int keyCode : keyCodes) {
            res = pressKey(emu, keyCode);
        }
        return res;
    }

    private String getRawLcd(VoyagerEngine emu) {
        String raw;
        if (emu == emulator12c) {
            raw = lastLcd12c.get();
        } else if (emu == emulator15c) {
            raw = lastLcd15c.get();
        } else {
            raw = lastLcd16c.get();
        }
        if (raw == null || raw.isEmpty()) {
            raw = emu.executeCalc();
        }
        assertNotNull(raw);
        assertTrue(raw.length() >= 21);
        return raw;
    }

    private String getDisplayDigits(VoyagerEngine emu) {
        String raw = getRawLcd(emu);
        return raw.substring(0, raw.length() - 11).trim();
    }

    private String getIndicators(VoyagerEngine emu) {
        String raw = getRawLcd(emu);
        return raw.substring(raw.length() - 11);
    }

    private double getDisplayDouble(VoyagerEngine emu) {
        String digits = getDisplayDigits(emu).replace(",", "").replace(" ", "");
        double val = Double.parseDouble(digits);
        return getIndicators(emu).charAt(0) == '1' ? -val : val;
    }

    @Test
    public void test12cInitialResetAndDisplay() {
        assertEquals("0.00", getDisplayDigits(emulator12c));
        assertEquals("00000000000", getIndicators(emulator12c));
        assertEquals(22, lastLcd12c.get().length());
    }

    @Test
    public void test12cBasicRpnArithmetic() {
        // 12 + 30 = 42.00
        pressKeys(emulator12c, KEY_1, KEY_2, KEY_ENTER, KEY_3, KEY_0, KEY_ADD);
        assertEquals(42.00, getDisplayDouble(emulator12c), 1e-6);

        // 42 - 15 = 27.00
        pressKeys(emulator12c, KEY_1, KEY_5, KEY_SUB);
        assertEquals(27.00, getDisplayDouble(emulator12c), 1e-6);

        // 27 * 3 = 81.00
        pressKeys(emulator12c, KEY_3, KEY_MUL);
        assertEquals(81.00, getDisplayDouble(emulator12c), 1e-6);

        // 81 / 9 = 9.00
        pressKeys(emulator12c, KEY_9, KEY_DIV);
        assertEquals(9.00, getDisplayDouble(emulator12c), 1e-6);
    }

    @Test
    public void test12cChsEexAndClx() {
        // Enter 1.5 CHS -> -1.5
        pressKeys(emulator12c, KEY_1, KEY_DOT, KEY_5, KEY_CHS, KEY_ENTER);
        assertEquals(-1.50, getDisplayDouble(emulator12c), 1e-6);

        // Enter 2 EEX 3, then CLx -> 0.00, then enter 4 EEX 1 (40) and multiply: -1.5 * 40 = -60.00
        pressKeys(emulator12c, KEY_2, KEY_EEX, KEY_3);
        pressKey(emulator12c, KEY_CLX);
        assertEquals(0.00, getDisplayDouble(emulator12c), 1e-6);

        pressKeys(emulator12c, KEY_4, KEY_EEX, KEY_1, KEY_MUL);
        assertEquals(-60.00, getDisplayDouble(emulator12c), 1e-6);
    }

    @Test
    public void test12cStackSwapAndRollDown() {
        // Push 10, 20; swap X and Y -> 10 in X, 20 in Y; divide -> 20 / 10 = 2.00
        pressKeys(emulator12c, KEY_1, KEY_0, KEY_ENTER, KEY_2, KEY_0, KEY_XY);
        assertEquals(10.00, getDisplayDouble(emulator12c), 1e-6);
        pressKey(emulator12c, KEY_DIV);
        assertEquals(2.00, getDisplayDouble(emulator12c), 1e-6);
    }

    @Test
    public void test12cStoreAndRecall() {
        // Store 123.45 in register 1, clear X, recall register 1
        pressKeys(emulator12c, KEY_1, KEY_2, KEY_3, KEY_DOT, KEY_4, KEY_5, KEY_STO, KEY_1);
        pressKey(emulator12c, KEY_CLX);
        assertEquals(0.00, getDisplayDouble(emulator12c), 1e-6);

        pressKeys(emulator12c, KEY_RCL, KEY_1);
        assertEquals(123.45, getDisplayDouble(emulator12c), 1e-6);
    }

    @Test
    public void test12cShiftAnnunciators() {
        // Pressing f sets the f indicator (index 3 of indicator string on 12C/15C)
        pressKey(emulator12c, KEY_F);
        assertEquals('1', getIndicators(emulator12c).charAt(3));

        // Pressing f 4 sets 4 decimal places and clears f indicator
        pressKey(emulator12c, KEY_4);
        assertEquals('0', getIndicators(emulator12c).charAt(3));
        assertEquals("0.0000", getDisplayDigits(emulator12c));

        // Pressing g sets the g indicator (index 4 of indicator string on 12C/15C)
        pressKey(emulator12c, KEY_G);
        assertEquals('1', getIndicators(emulator12c).charAt(4));

        // Restore 2 decimal places: f 2
        pressKeys(emulator12c, KEY_F, KEY_2);
        assertEquals("0.00", getDisplayDigits(emulator12c));
    }

    @Test
    public void test12cDecimalSeparatorSwap() {
        pressKeys(emulator12c, KEY_1, KEY_2, KEY_3, KEY_4, KEY_DOT, KEY_5, KEY_6, KEY_ENTER);
        assertEquals("1,234.56", getDisplayDigits(emulator12c));

        emulator12c.swapDecimalSep();
        assertEquals("1.234,56", getDisplayDigits(emulator12c));

        emulator12c.swapDecimalSep();
        assertEquals("1,234.56", getDisplayDigits(emulator12c));
    }

    @Test
    public void test12cFinancialTvmCalculation() {
        // Clear FIN registers: f FIN (f + x≷y)
        pressKeys(emulator12c, KEY_F, KEY_XY);

        // Loan: n = 360, i = 0.5% per month, PV = 100000, FV = 0 -> solve PMT = -599.55
        pressKeys(emulator12c, KEY_3, KEY_6, KEY_0, KEY_N_OR_SQRT);
        pressKeys(emulator12c, KEY_DOT, KEY_5, KEY_I_OR_EXP);
        pressKeys(emulator12c, KEY_1, KEY_0, KEY_0, KEY_0, KEY_0, KEY_0, KEY_PV_OR_10X);
        pressKeys(emulator12c, KEY_0, KEY_FV_OR_INVX);
        pressKey(emulator12c, KEY_PMT_OR_YX);

        assertEquals(-599.55, getDisplayDouble(emulator12c), 0.01);
    }

    @Test
    public void test12cSaveAndRestoreState() {
        pressKeys(emulator12c, KEY_7, KEY_7, KEY_7, KEY_ENTER);
        assertEquals(777.00, getDisplayDouble(emulator12c), 1e-6);

        emulator12c.saveCalcData();
        assertTrue(stateFile12c.exists());

        // Reset calculator back to 0.00, then restore from state file
        emulator12c.resetCalc();
        emulator12c.executeCalc();
        assertEquals(0.00, getDisplayDouble(emulator12c), 1e-6);

        emulator12c.restoreCalcData();
        assertEquals(777.00, getDisplayDouble(emulator12c), 1e-6);
    }

    @Test
    public void test15cResetAndScientificFunctions() {
        NutEmulator emu15 = getEmulator15c();
        assertEquals("0.0000", getDisplayDigits(emu15));

        // sqrt(9) = 3.0000
        pressKeys(emu15, KEY_9, KEY_N_OR_SQRT);
        assertEquals(3.0000, getDisplayDouble(emu15), 1e-6);

        // 2^10 = 1024.0000 (enter 2, ENTER, 10, y^x)
        pressKeys(emu15, KEY_2, KEY_ENTER, KEY_1, KEY_0, KEY_PMT_OR_YX);
        assertEquals(1024.0, getDisplayDouble(emu15), 1e-6);

        // 1/4 = 0.2500
        pressKeys(emu15, KEY_4, KEY_FV_OR_INVX);
        assertEquals(0.2500, getDisplayDouble(emu15), 1e-6);

        // Trigonometry in Degrees mode (default on 15C): sin(30) = 0.5000, cos(60) = 0.5000, tan(45) = 1.0000
        pressKeys(emu15, KEY_3, KEY_0, KEY_SIN);
        assertEquals(0.5000, getDisplayDouble(emu15), 1e-4);

        pressKeys(emu15, KEY_6, KEY_0, KEY_COS);
        assertEquals(0.5000, getDisplayDouble(emu15), 1e-4);

        pressKeys(emu15, KEY_4, KEY_5, KEY_TAN);
        assertEquals(1.0000, getDisplayDouble(emu15), 1e-4);
    }

    @Test
    public void test15cDecimalSeparatorSwapAndStatePersistence() {
        NutEmulator emu15 = getEmulator15c();
        pressKeys(emu15, KEY_1, KEY_2, KEY_3, KEY_4, KEY_DOT, KEY_5, KEY_ENTER);
        assertEquals("1,234.5000", getDisplayDigits(emu15));

        emu15.swapDecimalSepCC15c();
        assertEquals("1.234,5000", getDisplayDigits(emu15));

        emu15.swapDecimalSepCC15c();
        assertEquals("1,234.5000", getDisplayDigits(emu15));

        emu15.saveCalcData();
        assertTrue(stateFile15c.exists());

        emu15.resetCalc();
        emu15.executeCalc();
        assertEquals(0.0000, getDisplayDouble(emu15), 1e-6);

        emu15.restoreCalcData();
        assertEquals(1234.5000, getDisplayDouble(emu15), 1e-6);
        assertFalse(lastLcd15c.get().isEmpty());
    }

    @Test
    public void test16cIntegerRadixHexDecOctBinAndBitwiseOps() {
        NutEmulator emu16 = getEmulator16c();
        assertEquals(NutEmulator.NutModel.CC_16C, emu16.getModel());
        // Default reset state on HP-16C is HEX mode, 16-bit 2's complement: "0 h"
        assertEquals("0 h", getDisplayDigits(emu16));

        // Enter A B C D in HEX -> "AbCd h"
        pressKeys(emu16, 0, 1, 2, 3);
        assertEquals("AbCd h", getDisplayDigits(emu16));

        // Convert to DEC (key 13): 0xABCD in 16-bit 2's complement is -21555 ("-21555 d")
        pressKey(emu16, 13);
        assertEquals("-21555 d", getDisplayDigits(emu16));

        // Switch to Unsigned mode: f UNSGN (key 31, key 28 = '3') -> 43981 d (no '-' indicator)
        pressKeys(emu16, KEY_F, KEY_3);
        assertEquals("43981 d", getDisplayDigits(emu16));
        assertEquals('0', getIndicators(emu16).charAt(0));

        // Switch to 8-bit WSIZE: 8 -> f WSIZE (key 31, key 33 = STO), then HEX (key 12)
        // Lower 8 bits of 0xABCD = 0xCD -> "Cd h", and G (Out-of-Range, index 6) is set by truncation/WSIZE or arithmetic
        pressKeys(emu16, KEY_8, KEY_F, KEY_STO, 12);
        assertEquals("Cd h", getDisplayDigits(emu16));

        // Convert 0xCD (205) to OCT (key 14) -> "315 o", then BIN (key 15) -> "11001101 b"
        pressKey(emu16, 14);
        assertEquals("315 o", getDisplayDigits(emu16));
        pressKey(emu16, 15);
        assertEquals("11001101 b", getDisplayDigits(emu16));

        // Bitwise XOR (f ÷ = 31, 9), AND (f × = 31, 19), NOT (f − = 31, 29), SL (f A = 31, 0) in HEX:
        pressKey(emu16, 12); // HEX
        // 0xCD XOR 0xFF = 0x32
        pressKeys(emu16, KEY_ENTER, 5, 5, KEY_F, KEY_DIV);
        assertEquals("32 h", getDisplayDigits(emu16));
        // NOT 0x32 in 8-bit = 0xCD
        pressKeys(emu16, KEY_F, KEY_SUB);
        assertEquals("Cd h", getDisplayDigits(emu16));
        // SL (Shift Left 1 bit) on 0xCD (1100_1101) -> 0x9A (1001_1010) and Carry C (index 9) == '1'
        pressKeys(emu16, KEY_F, 0);
        assertEquals("9A h", getDisplayDigits(emu16));
        assertEquals('1', getIndicators(emu16).charAt(9));

        // Unsigned 8-bit overflow sets Out-of-Range G (index 6): 0xFF + 1 -> "0 h" with C=1 and G=1
        pressKeys(emu16, 5, 5, KEY_ENTER, KEY_1, KEY_ADD);
        assertEquals("0 h", getDisplayDigits(emu16));
        assertEquals('1', getIndicators(emu16).charAt(9));
        assertEquals('1', getIndicators(emu16).charAt(6));

        // Setting Flag 3 (g SF 3) enables leading zeros ("00 h" for 8-bit word size)
        pressKeys(emu16, KEY_G, KEY_4, KEY_3);
        assertEquals("00 h", getDisplayDigits(emu16));
    }

    @Test
    public void test16cFloatModeDecimalSwapAndStatePersistence() {
        NutEmulator emu16 = getEmulator16c();
        // Switch to FLOAT 4: f FLOAT 4 (key 31, key 34 = RCL, key 16 = '4')
        pressKeys(emu16, KEY_F, KEY_RCL, KEY_4);
        assertEquals("0.0000", getDisplayDigits(emu16));

        // Push Y = 99, then enter X = 1234.5 -> 1,234.5000
        pressKeys(emu16, KEY_9, KEY_9, KEY_ENTER);
        pressKeys(emu16, KEY_1, KEY_2, KEY_3, KEY_4, KEY_DOT, KEY_5, KEY_ENTER);
        assertEquals("1,234.5000", getDisplayDigits(emu16));

        // Swap decimal separator on 16C and verify Y (99) was not clobbered when we swap back & x<>y
        pressKeys(emu16, KEY_9, KEY_9, KEY_ENTER, KEY_1, KEY_2, KEY_3, KEY_4, KEY_DOT, KEY_5);
        emu16.swapDecimalSep();
        assertEquals("1.234,5000", getDisplayDigits(emu16));
        emu16.swapDecimalSep();
        assertEquals("1,234.5000", getDisplayDigits(emu16));

        pressKey(emu16, KEY_XY);
        assertEquals("99.0000", getDisplayDigits(emu16));

        // Save and restore state
        emu16.saveCalcData();
        assertTrue(stateFile16c.exists());

        emu16.resetCalc();
        emu16.executeCalc();
        assertEquals("0 h", getDisplayDigits(emu16));

        emu16.restoreCalcData();
        assertEquals("99.0000", getDisplayDigits(emu16));
    }

    @Test
    public void test16cTemporaryDisplaysStatusMemAndShow() {
        final java.util.List<String> frames = new java.util.ArrayList<>();
        NutEmulator emu16 =
                new NutEmulator(
                        NutEmulator.NutModel.CC_16C,
                        stateFile16c.getAbsolutePath(),
                        new NutEmulator.Callback() {
                            @Override
                            public int handleKeybuffer(int command) {
                                return 0;
                            }

                            @Override
                            public void updateLcd(String lcdText) {
                                frames.add(lcdText.substring(0, lcdText.length() - 11).trim());
                            }
                        });
        emu16.setTemporaryDisplayDelayMs(0L);
        emu16.resetCalc();
        emu16.executeCalc();

        // 1. Default f STATUS (key 31, key 37 = '.'): 2's complement, 16-bit WSIZE, flags 0000 -> "2-16-0000"
        frames.clear();
        pressKeys(emu16, KEY_F, KEY_DOT);
        assertTrue("Expected 2-16-0000 in frames: " + frames, frames.contains("2-16-0000"));
        assertEquals("0 h", getDisplayDigits(emu16));

        // 2. Switch to Unsigned (f UNSGN = 31, 28), 8-bit WSIZE, Flag 3 set (g SF 3 = 32, 16, 28),
        //    then check f STATUS -> "0-08-1000" (c=0 Unsigned, ww=08 bits, flags 3..0 = 1000)
        pressKeys(emu16, KEY_F, KEY_3);
        pressKeys(emu16, KEY_8, KEY_F, KEY_STO);
        pressKeys(emu16, KEY_G, KEY_4, KEY_3);
        frames.clear();
        pressKeys(emu16, KEY_F, KEY_DOT);
        assertTrue("Expected 0-08-1000 status in frames: " + frames, frames.contains("0-08-1000"));
        assertEquals("00 h", getDisplayDigits(emu16));

        // 3. f MEM (key 31, key 36 = '0') displays available program/register memory before restoring X
        frames.clear();
        pressKeys(emu16, KEY_F, KEY_0);
        boolean hasMemFrame = false;
        for (String f : frames) {
            if (f.startsWith("P-")) {
                hasMemFrame = true;
                break;
            }
        }
        assertTrue("Expected P-... memory status in frames: " + frames, hasMemFrame);
        assertEquals("00 h", getDisplayDigits(emu16));

        // 4. Enter 0xA5 in HEX, then f SHOW BIN (key 31, key 15) temporarily shows "10100101 b" then restores "A5 h"
        pressKeys(emu16, 0, KEY_5);
        assertEquals("A5 h", getDisplayDigits(emu16));
        frames.clear();
        pressKeys(emu16, KEY_F, 15);
        assertTrue("Expected 10100101 b in SHOW BIN frames: " + frames, frames.contains("10100101 b"));
        assertEquals("A5 h", getDisplayDigits(emu16));
    }

    private void assertNutHoldContinuesUntilRelease(
            final VoyagerEngine emu,
            final AtomicReference<String> lcdRef,
            int holdKey,
            String expectedHeldDisplay,
            String expectedRestoredDisplay)
            throws Exception {
        emu.setTemporaryDisplayDelayMs(20L);
        emu.keyPressed(holdKey, false);
        Thread worker =
                new Thread(
                        new Runnable() {
                            @Override
                            public void run() {
                                emu.executeCalc();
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
        emu.keyPressed(holdKey, true);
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
                emulator12c,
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
        assertEquals("1.23", getDisplayDigits(emulator12c));

        // Hold f + PREFIX (ENTER = 25)
        pressKey(emulator12c, KEY_F);
        assertNutHoldContinuesUntilRelease(
                emulator12c, lastLcd12c, KEY_ENTER, "1234567800", "1.23");

        // Hold g + MEM (9 = key 8)
        pressKey(emulator12c, KEY_G);
        assertNutHoldContinuesUntilRelease(
                emulator12c, lastLcd12c, KEY_9, "P-08  r-20", "1.23");
    }

    @Test
    public void test15cHoldToShowPrefixMemAndImaginary() throws Exception {
        NutEmulator emu15 = getEmulator15c();
        pressKeys(
                emu15,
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
        assertEquals("1.2346", getDisplayDigits(emu15));

        // Hold f + CLEAR PREFIX (BSP = 24)
        pressKey(emu15, KEY_F);
        assertNutHoldContinuesUntilRelease(
                emu15, lastLcd15c, KEY_CLX, "1234567800", "1.2346");

        // Enter Complex 3 + 4i (3 ENTER 4 f I), then hold f + (i) (COS = 13)
        pressKeys(emu15, KEY_3, KEY_ENTER, KEY_4, KEY_F, KEY_TAN);
        assertEquals("3.0000", getDisplayDigits(emu15));
        pressKey(emu15, KEY_F);
        assertNutHoldContinuesUntilRelease(
                emu15, lastLcd15c, KEY_COS, "4.0000", "3.0000");
    }

    @Test
    public void test16cHoldToShowStatusShowAndPrefix() throws Exception {
        NutEmulator emu16 = getEmulator16c();
        pressKeys(emu16, 0, KEY_5);
        assertEquals("A5 h", getDisplayDigits(emu16));

        // Hold f + STATUS (. = 37)
        pressKey(emu16, KEY_F);
        assertNutHoldContinuesUntilRelease(
                emu16, lastLcd16c, KEY_DOT, "2-16-0000", "A5 h");

        // Hold f + SHOW BIN (BIN = 15)
        pressKey(emu16, KEY_F);
        assertNutHoldContinuesUntilRelease(
                emu16, lastLcd16c, 15, "10100101 b", "A5 h");

        // Switch to FLOAT 2, enter 1.2345678, hold f + CLEAR PRFX (BSP = 24)
        pressKeys(
                emu16,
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
        assertEquals("1.23", getDisplayDigits(emu16));
        pressKey(emu16, KEY_F);
        assertNutHoldContinuesUntilRelease(
                emu16, lastLcd16c, KEY_CLX, "1234567800", "1.23");
    }

    @Test
    public void test12cpHoldToShowPrefixAndMem() throws Exception {
        File state12cp = tempFolder.newFile("state12cp.dat");
        state12cp.delete();
        final AtomicReference<String> lastLcd12cp = new AtomicReference<>("");
        CalcEngine engine12cp =
                new CalcEngine(
                        new CalcMemory.Callback() {
                            @Override
                            public int handleKeybuffer(int command) {
                                return -1;
                            }

                            @Override
                            public void updateLcd(String lcdText) {
                                lastLcd12cp.set(lcdText);
                            }
                        },
                        state12cp.getAbsolutePath());
        engine12cp.setTemporaryDisplayDelayMs(20L);
        engine12cp.resetCalc();

        // Enter 1.2345 ENTER on 12CP ('1'=36, '.'=41, '2'=40, '3'=44, '4'=35, '5'=39, ENTER=32)
        int[] setup = {36, 41, 40, 44, 35, 39, 32};
        for (int k : setup) {
            engine12cp.keyPressed(k, (byte) 0);
            engine12cp.keyPressed(k, (byte) 1);
        }

        // Press f (17), then hold PREFIX (ENTER = 32)
        engine12cp.keyPressed(17, (byte) 0);
        engine12cp.keyPressed(17, (byte) 1);
        String downPrefix = engine12cp.keyPressed(32, (byte) 0);
        assertEquals(
                "1234500000",
                downPrefix.substring(0, downPrefix.length() - 11).trim());
        Thread.sleep(280L);
        long tUp = System.currentTimeMillis();
        String upPrefix = engine12cp.keyPressed(32, (byte) 1);
        long releaseMs = System.currentTimeMillis() - tUp;
        assertEquals("1.23", upPrefix.substring(0, upPrefix.length() - 11).trim());
        assertTrue("Expected immediate release after hold, took " + releaseMs + "ms", releaseMs < 150L);

        // Press g (21), then hold MEM ('9' = 42)
        engine12cp.keyPressed(21, (byte) 0);
        engine12cp.keyPressed(21, (byte) 1);
        String downMem = engine12cp.keyPressed(42, (byte) 0);
        assertEquals(
                "P-008 r-20",
                downMem.substring(0, downMem.length() - 11).trim());
        Thread.sleep(280L);
        String upMem = engine12cp.keyPressed(42, (byte) 1);
        assertEquals("1.23", upMem.substring(0, upMem.length() - 11).trim());
    }
}
