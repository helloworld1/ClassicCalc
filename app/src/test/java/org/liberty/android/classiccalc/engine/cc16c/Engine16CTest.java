package org.liberty.android.classiccalc.engine.cc16c;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.Timeout;
import org.liberty.android.classiccalc.engine.VoyagerEngine;

import static org.junit.Assert.*;
import static org.liberty.android.classiccalc.engine.cc16c.Engine16C.*;

/**
 * Comprehensive pure-Java unit test suite for {@link Engine16C} covering 1..64-bit bases,
 * {@code 1'S}/{@code 2'S}/{@code UNSGN} complements, windowing, full integer and double-precision
 * ALU, bitwise/shift/rotate/mask/bit ops, shared 406-nibble pool re-slicing, {@code FLOAT} mode
 * and {@code Integer <-> FLOAT} conversions, hold previews, native-speed {@code R/S} with
 * {@code " RUNNIN9  "} / interruptible {@code g PSE}, and {@code "VYGR"} persistence.
 */
public class Engine16CTest {

    @Rule
    public Timeout globalTimeout = Timeout.seconds(10);

    private final AtomicReference<String> lastLcd = new AtomicReference<>("");
    private final CopyOnWriteArrayList<String> frames = new CopyOnWriteArrayList<>();
    private Engine16C engine;

    @Before
    public void setUp() {
        frames.clear();
        engine = new Engine16C(
                null,
                new VoyagerEngine.Callback() {
                    @Override
                    public int handleKeybuffer(int command) {
                        return 0;
                    }

                    @Override
                    public void updateLcd(String lcdText) {
                        lastLcd.set(lcdText);
                        frames.add(lcdText);
                    }
                });
        engine.setTemporaryDisplayDelayMs(0L);
        engine.resetCalc();
        engine.executeCalc();
    }

    private String tap(int... keys) {
        return tap(engine, keys);
    }

    private static String tap(Engine16C target, int... keys) {
        String out = "";
        for (int k : keys) {
            target.keyPressed(k, false);
            target.keyPressed(k, true);
            out = target.executeCalc();
        }
        return out;
    }

    private static String digits(String lcd) {
        return lcd.substring(0, lcd.length() - 11);
    }

    private static String inds(String lcd) {
        return lcd.substring(lcd.length() - 11);
    }

    private static boolean indMinus(String lcd) {
        return inds(lcd).charAt(0) == '1';
    }

    private static boolean indG(String lcd) {
        return inds(lcd).charAt(6) == '1';
    }

    private static boolean indC(String lcd) {
        return inds(lcd).charAt(9) == '1';
    }

    @Test
    public void testBasesComplementsLeadingZerosAndEntryBackspace() {
        // Default 16-bit HEX 2'S: enter 0xBEEF -> DEC/OCT/BIN + WINDOW 1/0
        tap(KEY_B, KEY_E, KEY_E, KEY_F_HEX, KEY_ENTER);
        assertEquals("  -16657 d", digits(tap(KEY_DEC)));
        assertEquals("  137357 o", digits(tap(KEY_OCT)));
        assertEquals("11101111 .b", digits(tap(KEY_BIN)));
        assertEquals("10111110 b.", digits(tap(KEY_F, KEY_ENTER, KEY_1)));
        assertEquals("11101111 .b", digits(tap(KEY_F, KEY_ENTER, KEY_0)));
        assertEquals("    bEEF h", digits(tap(KEY_HEX)));

        // Flag 3: pads HEX, OCT, BIN; does NOT pad DEC
        tap(KEY_G, KEY_4, KEY_3); // SF 3
        assertEquals("    002A h", digits(tap(KEY_2, KEY_A, KEY_ENTER)));
        assertEquals("  000052 o", digits(tap(KEY_OCT)));
        assertEquals("      42 d", digits(tap(KEY_DEC)));
        tap(KEY_G, KEY_5, KEY_3); // CF 3

        // 8-bit 2'S live entry zero-padding on negative DEC wrap (-006 on 250 -> -6 on ENTER)
        tap(KEY_HEX, KEY_8, KEY_F, KEY_STO); // WSIZE 8
        tap(KEY_DEC, KEY_2, KEY_5, KEY_0);
        assertEquals("    -006 d", digits(lastLcd.get()));
        assertEquals("      -6 d", digits(tap(KEY_ENTER)));
        assertEquals("      -6 d", digits(tap(KEY_HEX, KEY_F_HEX, KEY_A, KEY_ENTER, KEY_DEC)));

        // Leading-zero entry padding & BSP decrements
        assertEquals("     005 d", digits(tap(KEY_0, KEY_0, KEY_5)));
        assertEquals("      00 d", digits(tap(KEY_BSP)));
        assertEquals("       0 d", digits(tap(KEY_BSP)));
        assertEquals("       0 d", digits(tap(KEY_BSP)));
        // Stack lift disabled after final BSP -> next digit overwrites X cleanly without lifting Y
        tap(KEY_9, KEY_ENTER, KEY_5, KEY_BSP, KEY_2);
        assertEquals("       2 d", digits(lastLcd.get()));
        assertEquals("       9 d", digits(tap(KEY_RDN)));

        // 1'S complement -0 == FF in 8-bit
        tap(KEY_HEX, KEY_F, KEY_1); // 1'S
        assertEquals("      FF h", digits(tap(KEY_0, KEY_CHS)));
        assertEquals("      -0 d", digits(tap(KEY_DEC)));
        assertFalse(indMinus(lastLcd.get()));
    }

    @Test
    public void testWsizeErrorsAndDecNegativeWindowing() {
        // WSIZE 0 sets 64-bit; WSIZE 65 -> Error 2
        tap(KEY_0, KEY_F, KEY_STO);
        frames.clear();
        tap(KEY_F, KEY_DOT);
        assertTrue(frames.stream().anyMatch(f -> f.contains(" 2-64-")));
        tap(KEY_4, KEY_1, KEY_F, KEY_STO); // 0x41 = 65 -> Error 2
        assertEquals(" Error 2  ", digits(lastLcd.get()));
        tap(KEY_BSP);

        // 1-bit 2'S range: 1 -> -1
        tap(KEY_1, KEY_F, KEY_STO);
        assertEquals("      -1 d", digits(tap(KEY_DEC, KEY_1, KEY_ENTER)));

        // Invalid WINDOW 8 -> Error 1
        tap(KEY_F, KEY_ENTER, KEY_8);
        assertEquals(" Error 1  ", digits(lastLcd.get()));
        tap(KEY_BSP);

        // Negative 32-bit DEC scrolling: first expand from 1-bit -> 64-bit via 0 f WSIZE, then set WSIZE 32
        tap(KEY_0, KEY_F, KEY_STO);
        tap(KEY_DEC, KEY_3, KEY_2, KEY_F, KEY_STO); // WSIZE 32
        tap(KEY_1, KEY_2, KEY_3, KEY_4, KEY_5, KEY_6, KEY_7, KEY_8, KEY_9, KEY_CHS);
        assertEquals("23456789 .d", digits(lastLcd.get()));
        assertTrue(indMinus(lastLcd.get()));

        assertEquals("      -1 d.", digits(tap(KEY_F, KEY_ENTER, KEY_1)));
        assertFalse(indMinus(lastLcd.get()));

        assertEquals("       - d.", digits(tap(KEY_F, KEY_ENTER, KEY_2)));
        assertFalse(indMinus(lastLcd.get()));

        tap(KEY_F, KEY_ENTER, KEY_0);
        assertEquals("12345678 d.", digits(tap(KEY_G, KEY_RCL))); // g >
        assertTrue(indMinus(lastLcd.get()));
        assertEquals("-1234567 d.", digits(tap(KEY_G, KEY_RCL)));
        assertFalse(indMinus(lastLcd.get()));
        assertEquals("12345678 d.", digits(tap(KEY_G, KEY_STO))); // g <
        assertTrue(indMinus(lastLcd.get()));
    }

    @Test
    public void testIntegerAluSignedOverflowOnesSubAndDblOps() {
        tap(KEY_HEX, KEY_8, KEY_F, KEY_STO, KEY_F, KEY_2); // 8-bit 2'S HEX

        // Signed multiplication overflow rule: 0x80 * (-1) -> 0x00, G=1; 0x80 * 2 -> 0x80, G=1
        String m1 = tap(KEY_8, KEY_0, KEY_ENTER, KEY_1, KEY_CHS, KEY_MUL);
        assertEquals("       0 h", digits(m1));
        assertTrue(indG(m1));

        String m2 = tap(KEY_8, KEY_0, KEY_ENTER, KEY_2, KEY_MUL);
        assertEquals("      80 h", digits(m2));
        assertTrue(indG(m2));

        // 1'S subtraction edge cases: 5 - 5 = +0 (C=0), 5 - (-0) = 5 (C=1), (-0) - 0 = -0 (C=0)
        tap(KEY_F, KEY_1); // 1'S
        String s55 = tap(KEY_5, KEY_ENTER, KEY_5, KEY_SUB);
        assertEquals("       0 h", digits(s55));
        assertFalse(indC(s55));

        String s5nz = tap(KEY_5, KEY_ENTER, KEY_0, KEY_CHS, KEY_SUB);
        assertEquals("       5 h", digits(s5nz));
        assertTrue(indC(s5nz));

        String snz0 = tap(KEY_0, KEY_CHS, KEY_ENTER, KEY_0, KEY_SUB);
        assertEquals("      FF h", digits(snz0));
        assertFalse(indC(snz0));

        // 8-bit 2'S DBL* 0xFF * 0xFE = +2 -> Y=2, X=0; DBL/ 0x0245 / 0x10 -> Q=0x24, C=1
        tap(KEY_F, KEY_2);
        String dm = tap(KEY_F_HEX, KEY_F_HEX, KEY_ENTER, KEY_F_HEX, KEY_E, KEY_G, KEY_MUL);
        assertEquals("       0 h", digits(dm));
        assertEquals("       2 h", digits(tap(KEY_XY)));

        String dd = tap(KEY_4, KEY_5, KEY_ENTER, KEY_2, KEY_ENTER, KEY_1, KEY_0, KEY_G, KEY_DIV);
        assertEquals("      24 h", digits(dd));
        assertTrue(indC(dd));

        String dr = tap(KEY_4, KEY_5, KEY_ENTER, KEY_2, KEY_ENTER, KEY_1, KEY_0, KEY_G, KEY_9); // DBLR
        assertEquals("       5 h", digits(dr));

        // Divide by 0 -> Error 0
        tap(KEY_5, KEY_ENTER, KEY_0, KEY_DIV);
        assertEquals(" Error 0  ", digits(lastLcd.get()));
        tap(KEY_BSP);
    }

    @Test
    public void testBitwiseShiftsRotatesMasksBitsAndPool() {
        tap(KEY_HEX, KEY_8, KEY_F, KEY_STO, KEY_F, KEY_3); // 8-bit UNSGN HEX

        assertEquals("      AA h", digits(tap(KEY_F_HEX, KEY_0, KEY_ENTER, KEY_5, KEY_A, KEY_F, KEY_DIV))); // XOR
        assertEquals("      FA h", digits(tap(KEY_F_HEX, KEY_0, KEY_ENTER, KEY_5, KEY_A, KEY_F, KEY_ADD))); // OR
        assertEquals("      50 h", digits(tap(KEY_F_HEX, KEY_0, KEY_ENTER, KEY_5, KEY_A, KEY_F, KEY_MUL))); // AND
        assertEquals("      FA h", digits(tap(KEY_0, KEY_5, KEY_F, KEY_SUB))); // NOT

        String sl = tap(KEY_8, KEY_1, KEY_F, KEY_A); // SL(0x81) -> 0x02, C=1
        assertEquals("       2 h", digits(sl));
        assertTrue(indC(sl));

        tap(KEY_8, KEY_1);
        assertEquals("      40 h", digits(tap(KEY_G, KEY_B))); // UNSGN ASR(0x81) -> 0x40
        tap(KEY_F, KEY_2, KEY_8, KEY_1);
        String asr = tap(KEY_G, KEY_B); // 2'S ASR(0x81) -> 0xC0, C=1
        assertEquals("      C0 h", digits(asr));
        assertTrue(indC(asr));

        tap(KEY_1, KEY_G, KEY_D); // RRC(1) with C=1 -> bit7=1, low bit0->C=1 => 0x80
        assertEquals("      80 h", digits(lastLcd.get()));
        assertTrue(indC(lastLcd.get()));

        // MASKL, MASKR, SB, CB, #B
        assertEquals("      F0 h", digits(tap(KEY_4, KEY_F, KEY_7))); // MASKL 4
        assertEquals("      1F h", digits(tap(KEY_5, KEY_F, KEY_8))); // MASKR 5
        assertEquals("      9F h", digits(tap(KEY_7, KEY_F, KEY_4))); // SB 7
        assertEquals("      1F h", digits(tap(KEY_7, KEY_F, KEY_5))); // CB 7
        assertEquals("       5 h", digits(tap(KEY_G, KEY_7)));        // g #B (KEY_7) -> 5

        // RCL I truncates to WSIZE without changing G; 1-bit WSIZE yields r-406
        tap(KEY_2, KEY_0, KEY_F, KEY_STO, KEY_1, KEY_2, KEY_3, KEY_4, KEY_5, KEY_6, KEY_7, KEY_8, KEY_STO, KEY_SST);
        tap(KEY_8, KEY_F, KEY_STO);
        String rcli = tap(KEY_RCL, KEY_SST); // 8-bit RCL I -> 0x78, G=0
        assertEquals("      78 h", digits(rcli));
        assertFalse(indG(rcli));

        tap(KEY_1, KEY_F, KEY_STO);
        frames.clear();
        tap(KEY_F, KEY_0);
        assertTrue(frames.stream().anyMatch(f -> f.contains("P-0  r-406")));
    }

    @Test
    public void testFloatModeAndConversions() {
        // FLOAT 2 arithmetic & EEX + BSP preserving negative sign
        tap(KEY_F, KEY_RCL, KEY_2); // FLOAT 2
        assertEquals("4.75", digits(tap(KEY_3, KEY_DOT, KEY_2, KEY_5, KEY_ENTER, KEY_1, KEY_DOT, KEY_5, KEY_ADD)).trim());

        // Enter 1 2 f EEX CHS 1 2 -> BSP -> "12     -01", BSP -> "12     -00", BSP -> "12      00", BSP -> "12        "
        assertEquals("12     -01", digits(tap(KEY_1, KEY_2, KEY_F, KEY_CHS, KEY_CHS, KEY_1, KEY_2, KEY_BSP)));
        assertEquals("12     -00", digits(tap(KEY_BSP)));
        assertEquals("12      00", digits(tap(KEY_BSP)));
        assertEquals("12        ", digits(tap(KEY_BSP)));
        assertEquals("12.00      ", digits(tap(KEY_ENTER)));

        // FLOAT -> Integer (switches to wsize=56, 2'S) -> X = -28 (exp), Y = C8000000 (mantissa)
        tap(KEY_1, KEY_2, KEY_DOT, KEY_5, KEY_ENTER, KEY_DEC);
        assertEquals("     -28 d", digits(lastLcd.get()));
        frames.clear();
        tap(KEY_F, KEY_DOT);
        assertTrue(frames.stream().anyMatch(f -> f.contains(" 2-56-")));

        // Integer -> FLOAT -> 12.5000 (FLOAT 4)
        tap(KEY_F, KEY_RCL, KEY_4);
        assertEquals("12.5000    ", digits(lastLcd.get()));
    }

    @Test
    public void testHoldPreviewsOnWorkerThread() throws Exception {
        Engine16C live = new Engine16C(
                null,
                new VoyagerEngine.Callback() {
                    @Override
                    public int handleKeybuffer(int command) {
                        return 0;
                    }

                    @Override
                    public void updateLcd(String lcdText) {
                        lastLcd.set(lcdText);
                        frames.add(lcdText);
                    }
                });
        live.setTemporaryDisplayDelayMs(10L);
        live.resetCalc();
        live.executeCalc();
        tap(live, KEY_2, KEY_A, KEY_ENTER);

        // Hold f STATUS while key is pressed -> emits " 2-16-0000", release restores "2A h"
        live.keyPressed(KEY_F, false);
        live.keyPressed(KEY_F, true);
        live.keyPressed(KEY_DOT, false); // keep held
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<String> finalOut = new AtomicReference<>();
        Thread worker = new Thread(() -> {
            finalOut.set(live.executeCalc());
            done.countDown();
        });
        frames.clear();
        worker.start();
        long deadline = System.currentTimeMillis() + 2000L;
        while (!frames.stream().anyMatch(f -> f.contains(" 2-16-0000"))
                && System.currentTimeMillis() < deadline) {
            Thread.sleep(5L);
        }
        assertTrue("Expected hold preview for f STATUS",
                frames.stream().anyMatch(f -> f.contains(" 2-16-0000")));
        live.keyPressed(KEY_DOT, true);
        assertTrue(done.await(2, TimeUnit.SECONDS));
        assertEquals("      2A h", digits(finalOut.get()));

        // Verify f MEM, f SHOW BIN, and f CLEAR PREFIX float mantissa
        live.setTemporaryDisplayDelayMs(0L);
        frames.clear();
        tap(live, KEY_F, KEY_0);
        assertTrue(frames.stream().anyMatch(f -> f.contains("P-0  r-101")));
        frames.clear();
        tap(live, KEY_F, KEY_BIN);
        assertTrue(frames.stream().anyMatch(f -> f.contains("  101010 b")));

        tap(live, KEY_F, KEY_RCL, KEY_2, KEY_1, KEY_DOT, KEY_2, KEY_3, KEY_4, KEY_5, KEY_6, KEY_7, KEY_8, KEY_9, KEY_ENTER);
        frames.clear();
        tap(live, KEY_F, KEY_BSP); // f CLEAR PREFIX
        assertTrue(frames.stream().anyMatch(f -> f.contains("1234567890")));
    }

    @Test
    public void testProgramExecutionRunningDisplayPseAndKeyAbort() throws Exception {
        // Infinite loop: LBL 0, GTO 0 -> press R/S on worker -> waits for " RUNNIN9  " -> abort on keypress
        tap(KEY_G, KEY_RS); // PRGM
        tap(KEY_G, KEY_GTO, KEY_0);
        tap(KEY_GTO, KEY_0);
        tap(KEY_G, KEY_RS, KEY_G, KEY_GSB); // RUN, g RTN -> PC=0

        CountDownLatch finished = new CountDownLatch(1);
        frames.clear();
        Thread runner = new Thread(() -> {
            engine.keyPressed(KEY_RS, false);
            engine.keyPressed(KEY_RS, true);
            engine.executeCalc();
            finished.countDown();
        });
        runner.start();
        long deadline = System.currentTimeMillis() + 2000L;
        while (!frames.stream().anyMatch(f -> f.contains(" RUNNIN9"))
                && System.currentTimeMillis() < deadline) {
            Thread.sleep(5L);
        }
        assertTrue("Expected RUNNIN9 indicator during >100ms loop",
                frames.stream().anyMatch(f -> f.contains(" RUNNIN9")));
        engine.keyPressed(KEY_XY, false);
        engine.keyPressed(KEY_XY, true);
        assertTrue(finished.await(3, TimeUnit.SECONDS));
        engine.executeCalc();

        // Interruptible g PSE (KEY_G, KEY_XY): abort well before 1s
        tap(KEY_G, KEY_RS, KEY_F, KEY_RDN); // PRGM, f CLEAR PRGM
        tap(KEY_1, KEY_G, KEY_XY, KEY_2, KEY_ADD, KEY_RS); // 1, g PSE, 2, +, R/S
        tap(KEY_G, KEY_RS, KEY_G, KEY_GSB); // RUN, g RTN -> PC=0
        long t0 = System.currentTimeMillis();
        CountDownLatch pseDone = new CountDownLatch(1);
        new Thread(() -> {
            engine.keyPressed(KEY_RS, false);
            engine.keyPressed(KEY_RS, true);
            engine.executeCalc();
            pseDone.countDown();
        }).start();
        Thread.sleep(60L);
        engine.keyPressed(KEY_XY, false);
        engine.keyPressed(KEY_XY, true);
        assertTrue(pseDone.await(2, TimeUnit.SECONDS));
        long elapsed = System.currentTimeMillis() - t0;
        assertTrue("Expected PSE interrupt well under 800ms, was " + elapsed, elapsed < 800L);
    }

    @Test
    public void testVygrStateFilePersistenceAndPrError() throws Exception {
        Path stateFile = Files.createTempFile("cc16_state_", ".bin");
        try {
            Engine16C writer = new Engine16C(stateFile.toString(), null);
            writer.setTemporaryDisplayDelayMs(0L);
            writer.resetCalc();
            tap(writer, KEY_DEC, KEY_1, KEY_2, KEY_3, KEY_ENTER, KEY_STO, KEY_5);
            writer.saveCalcData();

            byte[] saved = Files.readAllBytes(stateFile);
            assertEquals('R', (char) saved[0]);
            assertEquals('G', (char) saved[1]);
            assertEquals('Y', (char) saved[2]);
            assertEquals('V', (char) saved[3]);

            Engine16C reader = new Engine16C(stateFile.toString(), null);
            reader.setTemporaryDisplayDelayMs(0L);
            String restoredLcd = reader.restoreCalcData();
            assertEquals("     123 d", digits(restoredLcd));
            assertEquals("     123 d", digits(tap(reader, KEY_0, KEY_RCL, KEY_5)));

            // Corrupt bytes -> Pr Error dismissed on key press
            byte[] bad = saved.clone();
            bad[bad.length - 1] ^= 0x55;
            String errLcd = reader.importStateBytes(bad);
            assertTrue(errLcd.contains("Pr Error"));
            assertFalse(tap(reader, KEY_0).contains("Pr Error"));
        } finally {
            Files.deleteIfExists(stateFile);
        }
    }
}
