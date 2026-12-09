package org.liberty.android.classiccalc.engine.cc15c;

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
import static org.liberty.android.classiccalc.engine.cc15c.Engine15C.*;

/**
 * Comprehensive pure-Java unit test suite for {@link Engine15C} covering scientific math,
 * hyperbolics, gamma factorial, combinatorics, Flag 9 overflow blinking and single-{@code <-}
 * acknowledgment, Complex mode ({@code Flag 8}), Matrix operations {@code A..E} with partial-pivoted
 * LU decomposition, {@code f SOLVE}, {@code f ∫_y^x}, 2-variable statistics, {@code DSE}/{@code ISG},
 * indirect addressing, interruptible programs, and {@code "VYGR"} persistence.
 */
public class Engine15CTest {

    @Rule
    public Timeout globalTimeout = Timeout.seconds(10);

    private final AtomicReference<String> lastLcd = new AtomicReference<>("");
    private final CopyOnWriteArrayList<String> frames = new CopyOnWriteArrayList<>();
    private Engine15C engine;

    @Before
    public void setUp() {
        frames.clear();
        engine = new Engine15C(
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

    private static String tap(Engine15C target, int... keys) {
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

    private static double val(String lcd) {
        String d = digits(lcd).trim();
        String neg = (inds(lcd).charAt(0) == '1') ? "-" : "";
        if (d.contains(" ")) {
            int sp = d.lastIndexOf(' ');
            String mant = d.substring(0, sp).trim().replace(",", ".");
            String exp = d.substring(sp + 1).trim();
            return Double.parseDouble(neg + mant + "e" + exp);
        }
        int len = d.length();
        if (len >= 4 && (d.charAt(len - 3) == '-' || d.charAt(len - 3) == '+')) {
            String mant = d.substring(0, len - 3).trim().replace(",", ".");
            String exp = d.substring(len - 3).trim();
            return Double.parseDouble(neg + mant + "e" + exp);
        }
        boolean comma = d.contains(",") && !d.contains(".");
        String norm = comma ? d.replace(".", "").replace(",", ".") : d.replace(",", "");
        return Double.parseDouble(neg + norm);
    }

    private double fullX() {
        return engine.getState().x.bcd.toDouble();
    }

    @Test
    public void testScientificTrigHypGammaAndComb() {
        // DEG, RAD, GRD trig
        assertEquals(0.5, val(tap(KEY_3, KEY_0, KEY_SIN)), 1e-9);
        assertEquals(0.5, val(tap(KEY_6, KEY_0, KEY_COS)), 1e-9);
        assertEquals(1.0, val(tap(KEY_4, KEY_5, KEY_TAN)), 1e-9);

        tap(KEY_G, KEY_8); // RAD
        assertEquals('1', inds(engine.executeCalc()).charAt(7));
        tap(KEY_G, KEY_EEX, KEY_2, KEY_DIV, KEY_SIN);
        assertEquals(1.0, fullX(), 1e-9);

        tap(KEY_G, KEY_9); // GRD
        assertEquals('1', inds(engine.executeCalc()).charAt(6));
        assertEquals(1.0, val(tap(KEY_5, KEY_0, KEY_TAN)), 1e-9);

        // Inverse trig in GRD
        tap(KEY_G, KEY_TAN);
        assertEquals(50.0, fullX(), 1e-8);
        tap(KEY_G, KEY_7); // back to DEG

        // Hyperbolics + inverses (verify internal 10-digit precision)
        tap(KEY_1, KEY_F, KEY_GTO, KEY_SIN);
        assertEquals(Math.sinh(1.0), fullX(), 1e-9);
        tap(KEY_G, KEY_GTO, KEY_SIN);
        assertEquals(1.0, fullX(), 1e-9);
        tap(KEY_2, KEY_F, KEY_GTO, KEY_COS);
        assertEquals(Math.cosh(2.0), fullX(), 1e-9);
        tap(KEY_G, KEY_GTO, KEY_COS);
        assertEquals(2.0, fullX(), 1e-8);
        tap(KEY_DOT, KEY_5, KEY_F, KEY_GTO, KEY_TAN);
        assertEquals(Math.tanh(0.5), fullX(), 1e-9);
        tap(KEY_G, KEY_GTO, KEY_TAN);
        assertEquals(0.5, fullX(), 1e-9);

        // Generalized gamma factorial: 0.5! = sqrt(pi)/2, (-3.5)! = Gamma(-2.5)
        tap(KEY_DOT, KEY_5, KEY_F, KEY_0);
        assertEquals(0.8862269255, fullX(), 1e-9);
        tap(KEY_3, KEY_DOT, KEY_5, KEY_CHS, KEY_F, KEY_0);
        assertEquals(-0.9453087205, fullX(), 1e-9);

        // Permutations & Combinations
        assertEquals(60.0, val(tap(KEY_5, KEY_ENTER, KEY_3, KEY_F, KEY_ADD)), 1e-9);
        assertEquals(10.0, val(tap(KEY_5, KEY_ENTER, KEY_3, KEY_G, KEY_ADD)), 1e-9);

        // ->H.MS / ->H, ->RAD / ->DEG, ->P / ->R
        assertEquals(1.3000, val(tap(KEY_1, KEY_DOT, KEY_5, KEY_F, KEY_2)), 1e-9);
        assertEquals(1.5000, val(tap(KEY_G, KEY_2)), 1e-9);
        tap(KEY_1, KEY_8, KEY_0, KEY_F, KEY_3);
        assertEquals(Math.PI, fullX(), 1e-9);
        tap(KEY_G, KEY_3);
        assertEquals(180.0, fullX(), 1e-7);

        // Polar (3, 4) -> r=5, theta=atan2(4,3) -> Rect (3, 4)
        assertEquals(5.0, val(tap(KEY_4, KEY_ENTER, KEY_3, KEY_G, KEY_1)), 1e-9);
        tap(KEY_XY);
        assertEquals(Math.toDegrees(Math.atan2(4.0, 3.0)), fullX(), 1e-7);
        tap(KEY_XY);
        tap(KEY_F, KEY_1);
        assertEquals(3.0, fullX(), 1e-8);
        tap(KEY_XY);
        assertEquals(4.0, fullX(), 1e-8);
    }

    @Test
    public void testFlag9BlinkBackArrowAndNotationRounding() {
        // 90 TAN DEG saturates to +9.999999 99 (7 digits in FIX overflow) and activates Flag 9 blink
        String ov = tap(KEY_9, KEY_0, KEY_TAN);
        assertEquals("9.999999 99", digits(ov).trim());
        assertTrue(engine.isDisplayBlinking());

        // First <- clears ONLY Flag 9 blink without clearing X
        String after1 = tap(KEY_BACK);
        assertFalse(engine.isDisplayBlinking());
        assertEquals("9.999999 99", digits(after1).trim());

        // Second <- clears X to 0.0000
        String after2 = tap(KEY_BACK);
        assertEquals(0.0, val(after2), 1e-12);

        // Negative integer factorial saturates -9.999999999e99 + Flag 9
        String negFact = tap(KEY_1, KEY_CHS, KEY_F, KEY_0);
        assertEquals("9.999999 99", digits(negFact).trim());
        assertEquals('1', inds(negFact).charAt(0));
        assertTrue(engine.isDisplayBlinking());
        tap(KEY_BACK, KEY_BACK);

        // SCI / ENG / RND / PRNG
        String sci = tap(KEY_1, KEY_2, KEY_3, KEY_4, KEY_5, KEY_F, KEY_8, KEY_3); // SCI 3
        assertEquals("1.235    04", digits(sci));
        String eng = tap(KEY_F, KEY_9, KEY_2); // ENG 2
        assertEquals("12.3     03", digits(eng));
        tap(KEY_G, KEY_XY); // RND -> 12300
        tap(KEY_F, KEY_7, KEY_4); // FIX 4
        assertEquals(12300.0, val(engine.executeCalc()), 1e-9);

        // PRNG from seed 0 matches canonical 15C sequence (10-digit exact)
        tap(KEY_0, KEY_STO, KEY_ENTER);
        tap(KEY_F, KEY_ENTER);
        assertEquals(0.1017980433, fullX(), 1e-10);
        tap(KEY_F, KEY_ENTER);
        assertEquals(0.7365289446, fullX(), 1e-10);
        tap(KEY_RCL, KEY_ENTER); // RCL RAN# preserves seed
        assertEquals(0.7365289446, fullX(), 1e-10);
    }

    @Test
    public void testTwoVarStatistics() {
        tap(KEY_F, KEY_GSB); // CLEAR Sigma
        tap(KEY_2, KEY_ENTER, KEY_1, KEY_SIGMA);
        tap(KEY_4, KEY_ENTER, KEY_2, KEY_SIGMA);
        tap(KEY_6, KEY_ENTER, KEY_3, KEY_SIGMA);

        assertEquals(2.0, val(tap(KEY_G, KEY_0)), 1e-9); // mean x = 2
        assertEquals(4.0, val(tap(KEY_XY)), 1e-9);         // mean y = 4
        assertEquals(1.0, val(tap(KEY_G, KEY_DOT)), 1e-9); // sx = 1
        assertEquals(2.0, val(tap(KEY_XY)), 1e-9);         // sy = 2

        // Linear regression: y = 2x -> b=0, m=2
        assertEquals(0.0, val(tap(KEY_F, KEY_SIGMA)), 1e-9);
        assertEquals(2.0, val(tap(KEY_XY)), 1e-9);

        // yHat for x=5 -> yHat=10, r=1
        assertEquals(10.0, val(tap(KEY_5, KEY_F, KEY_DOT)), 1e-9);
        assertEquals(1.0, val(tap(KEY_XY)), 1e-9);

        // RCL Sigma+ -> X = SumX (6), Y = SumY (12)
        assertEquals(6.0, val(tap(KEY_RCL, KEY_SIGMA)), 1e-9);
        assertEquals(12.0, val(tap(KEY_XY)), 1e-9);
    }

    @Test
    public void testComplexModeAndComplexTrigBranching() {
        // 3 + 4i -> sqrt -> 2 + 1i
        tap(KEY_3, KEY_ENTER, KEY_4, KEY_F, KEY_TAN);
        assertEquals('1', inds(engine.executeCalc()).charAt(9)); // C annunciator on
        assertEquals(2.0, val(tap(KEY_SQRT)), 1e-9);
        assertEquals(1.0, val(tap(KEY_F, KEY_SUB)), 1e-9); // Re<>Im
        tap(KEY_F, KEY_SUB);
        assertEquals(5.0, val(tap(KEY_3, KEY_ENTER, KEY_4, KEY_F, KEY_TAN, KEY_G, KEY_CHS)), 1e-9); // ABS

        // Complex arithmetic: (1 + 2i) * (3 + 4i) = -5 + 10i
        tap(KEY_1, KEY_ENTER, KEY_2, KEY_F, KEY_TAN);
        tap(KEY_3, KEY_ENTER, KEY_4, KEY_F, KEY_TAN);
        assertEquals(-5.0, val(tap(KEY_MUL)), 1e-9);
        assertEquals(10.0, val(tap(KEY_F, KEY_SUB)), 1e-9);

        // Trig in Complex mode ALWAYS uses radians even when DEG mode is active
        tap(KEY_G, KEY_7); // DEG
        tap(KEY_3, KEY_0, KEY_ENTER, KEY_0, KEY_F, KEY_TAN);
        tap(KEY_SIN);
        assertEquals(Math.sin(30.0), fullX(), 1e-9);

        // Polar <-> Rect in Complex mode honors active DEG mode
        tap(KEY_1, KEY_ENTER, KEY_1, KEY_F, KEY_TAN);
        tap(KEY_G, KEY_1);
        assertEquals(Math.sqrt(2.0), fullX(), 1e-9);
        tap(KEY_F, KEY_SUB);
        assertEquals(45.0, fullX(), 1e-8);
        tap(KEY_F, KEY_SUB);
        tap(KEY_F, KEY_1);
        assertEquals(1.0, fullX(), 1e-8);
        tap(KEY_F, KEY_SUB);
        assertEquals(1.0, fullX(), 1e-8);

        // Clear Complex mode frees 5 registers
        tap(KEY_G, KEY_5, KEY_8);
        assertEquals('0', inds(engine.executeCalc()).charAt(9));
    }

    @Test
    public void testMatricesLuDecompInvertAndComplexPartitions() {
        // Setup A (2x2) = [[1,2],[3,4]] and B (2x1) = [[5],[6]] via USER mode
        tap(KEY_2, KEY_ENTER, KEY_2, KEY_F, KEY_SIN, KEY_SQRT);
        tap(KEY_2, KEY_ENTER, KEY_1, KEY_F, KEY_SIN, KEY_EXP);
        tap(KEY_F, KEY_CHS, KEY_1); // HOME R0=1, R1=1
        tap(KEY_F, KEY_RCL); // USER ON
        tap(KEY_1, KEY_STO, KEY_SQRT, KEY_2, KEY_STO, KEY_SQRT, KEY_3, KEY_STO, KEY_SQRT, KEY_4, KEY_STO, KEY_SQRT);
        tap(KEY_5, KEY_STO, KEY_EXP, KEY_6, KEY_STO, KEY_EXP);
        tap(KEY_F, KEY_RCL); // USER OFF

        tap(KEY_F, KEY_EEX, KEY_10X); // RESULT C
        // det(A) puts LU into RESULT (C-- 2 2) while preserving A
        assertEquals(-2.0, val(tap(KEY_RCL, KEY_CHS, KEY_SQRT, KEY_F, KEY_CHS, KEY_9)), 1e-8);
        assertEquals("A     2  2", digits(tap(KEY_RCL, KEY_CHS, KEY_SQRT)));
        assertEquals("C--   2  2", digits(tap(KEY_RCL, KEY_EEX)));

        // Solve A*x = B -> C = [-4, 4.5], leaves A as A-- 2 2
        tap(KEY_RCL, KEY_CHS, KEY_EXP, KEY_RCL, KEY_CHS, KEY_SQRT, KEY_DIV);
        assertEquals("A--   2  2", digits(tap(KEY_RCL, KEY_CHS, KEY_SQRT)));
        assertEquals(-4.0, val(tap(KEY_1, KEY_ENTER, KEY_1, KEY_RCL, KEY_G, KEY_10X)), 1e-8);
        assertEquals(4.5, val(tap(KEY_2, KEY_ENTER, KEY_1, KEY_RCL, KEY_G, KEY_10X)), 1e-8);

        // RCL MATRIX B, scalar fill STO MATRIX D, Z~ <-> Z^P round-trip on A (reloaded)
        tap(KEY_2, KEY_ENTER, KEY_2, KEY_F, KEY_SIN, KEY_SQRT); // DIM A 2x2
        tap(KEY_F, KEY_CHS, KEY_1);
        tap(KEY_7, KEY_7, KEY_ENTER, KEY_1, KEY_ENTER, KEY_2, KEY_STO, KEY_G, KEY_SQRT);
        assertEquals(77.0, val(tap(KEY_1, KEY_ENTER, KEY_2, KEY_RCL, KEY_G, KEY_SQRT)), 1e-9);
        tap(KEY_RCL, KEY_CHS, KEY_SQRT, KEY_F, KEY_CHS, KEY_2); // 2x2 -> 2x4
        assertEquals("A     2  4", digits(engine.executeCalc()));
        tap(KEY_F, KEY_CHS, KEY_3); // 2x4 -> 2x2
        assertEquals("A     2  2", digits(engine.executeCalc()));

        // Singular matrix invert throws Error 11; pool exhaustion throws Error 10
        tap(KEY_0, KEY_STO, KEY_CHS, KEY_SQRT); // zero fill A
        assertEquals("Error 11", digits(tap(KEY_RCL, KEY_CHS, KEY_SQRT, KEY_INV)).trim());
        tap(KEY_BACK); // dismiss error
        assertEquals("Error 10", digits(tap(KEY_8, KEY_ENTER, KEY_8, KEY_F, KEY_SIN, KEY_SQRT)).trim());
    }

    @Test
    public void testSolveIntegrateLoopsAndVygrPersistence() {
        tap(KEY_G, KEY_RS); // PRGM
        // LBL A: x^2 - 2, RTN
        tap(KEY_F, KEY_SST, KEY_SQRT, KEY_G, KEY_SQRT, KEY_2, KEY_SUB, KEY_G, KEY_GSB);
        // LBL B: x^2 + 1 (no root), RTN
        tap(KEY_F, KEY_SST, KEY_EXP, KEY_G, KEY_SQRT, KEY_1, KEY_ADD, KEY_G, KEY_GSB);
        // LBL C: SOLVE B (no root -> skips 9), 9, 7, RTN
        tap(KEY_F, KEY_SST, KEY_10X, KEY_F, KEY_DIV, KEY_EXP, KEY_9, KEY_7, KEY_G, KEY_GSB);
        // LBL .1: 1/sqrt(x) endpoint singularity test on (0, 1], RTN
        tap(KEY_F, KEY_SST, KEY_DOT, KEY_1, KEY_SQRT, KEY_INV, KEY_G, KEY_GSB);
        // LBL D: 1.00301 -> R0, g CLx; LBL 0: 1 + ISG 0, GTO 0, RTN (sum 3)
        tap(KEY_F, KEY_SST, KEY_YX, KEY_1, KEY_DOT, KEY_0, KEY_0, KEY_3, KEY_0, KEY_1, KEY_STO, KEY_0, KEY_G, KEY_BACK);
        tap(KEY_F, KEY_SST, KEY_0, KEY_1, KEY_ADD, KEY_F, KEY_6, KEY_0, KEY_GTO, KEY_0, KEY_G, KEY_GSB);
        tap(KEY_G, KEY_RS); // RUN

        // SOLVE A with guesses 1, 2 -> sqrt(2)
        tap(KEY_1, KEY_ENTER, KEY_2, KEY_F, KEY_DIV, KEY_SQRT);
        assertEquals(Math.sqrt(2.0), fullX(), 1e-8);
        assertEquals(0.0, val(tap(KEY_RDN, KEY_RDN)), 1e-8); // Z = f(root) ~ 0

        // Interactive SOLVE B (no root) -> Error 8; Program SOLVE B (LBL C) skips 9 -> 7
        assertEquals("Error  8", digits(tap(KEY_0, KEY_ENTER, KEY_1, KEY_F, KEY_DIV, KEY_EXP)).trim());
        tap(KEY_BACK);
        assertEquals(7.0, val(tap(KEY_0, KEY_ENTER, KEY_1, KEY_GSB, KEY_10X)), 1e-9);

        // Integrator on 1/sqrt(x) from 0 to 1 -> 2.0 (open Kahan transform avoids x=0 pole)
        assertEquals(2.0, val(tap(KEY_0, KEY_ENTER, KEY_1, KEY_F, KEY_MUL, KEY_DOT, KEY_1)), 5e-3);

        // ISG loop LBL D -> 3
        assertEquals(3.0, val(tap(KEY_0, KEY_GSB, KEY_YX)), 1e-9);

        // Negative I GSB jump to line 1 (1, GSB -1 -> starts at LBL A: x^2 - 2 -> 4^2 - 2 = 14)
        tap(KEY_1, KEY_CHS, KEY_STO, KEY_TAN);
        assertEquals(14.0, val(tap(KEY_4, KEY_GSB, KEY_TAN)), 1e-9);

        // Export & import "VYGR" state round-trip
        byte[] snap = engine.exportStateBytes();
        Engine15C restored = new Engine15C(null, null);
        restored.setTemporaryDisplayDelayMs(0L);
        String lcd = restored.importStateBytes(snap);
        assertEquals(14.0, val(lcd), 1e-9);
        assertEquals(3.0, val(tap(restored, KEY_0, KEY_GSB, KEY_YX)), 1e-9);
    }

    @Test
    public void testRunningBannerAndKeyAbort() throws Exception {
        tap(KEY_G, KEY_RS); // PRGM
        // Infinite loop: LBL 1, 1, +, GTO 1
        tap(KEY_F, KEY_SST, KEY_1, KEY_1, KEY_ADD, KEY_GTO, KEY_1);
        tap(KEY_G, KEY_RS); // RUN

        CountDownLatch started = new CountDownLatch(1);
        AtomicReference<String> runningResult = new AtomicReference<>("");
        Thread runner = new Thread(() -> {
            started.countDown();
            runningResult.set(tap(engine, KEY_0, KEY_GSB, KEY_1));
        });
        runner.start();
        assertTrue(started.await(2, TimeUnit.SECONDS));

        // Wait until RUNNIN9 banner appears (> 100 ms), then send a key to abort
        long deadline = System.currentTimeMillis() + 3000L;
        while (!frames.stream().anyMatch(f -> f.contains("RUNNIN9"))
                && System.currentTimeMillis() < deadline) {
            Thread.sleep(10L);
        }
        assertTrue("Expected RUNNIN9 banner during long loop",
                frames.stream().anyMatch(f -> f.contains("RUNNIN9")));

        engine.keyPressed(KEY_RS, false);
        engine.keyPressed(KEY_RS, true);
        runner.join(3000L);
        assertFalse(runner.isAlive());
        assertTrue(val(runningResult.get()) > 0.0);
    }
}
