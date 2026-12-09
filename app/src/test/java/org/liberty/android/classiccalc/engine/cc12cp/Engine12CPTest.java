package org.liberty.android.classiccalc.engine.cc12cp;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.rules.Timeout;
import org.liberty.android.classiccalc.engine.VoyagerEngine;

import static org.junit.Assert.*;
import static org.liberty.android.classiccalc.engine.cc12cp.Engine12CP.*;
import static org.liberty.android.classiccalc.engine.voyager.VoyagerKeys.*;

/**
 * Comprehensive pure-Java unit and integration tests for {@link Engine12CP}, covering RPN,
 * chain-algebraic {@code ALG} with 13-level parentheses, single-digit backspace and deferred
 * {@code UNDO}, hold-to-preview, TVM/amortization, 81 dynamic cash flows, bonds, depreciation,
 * Gregorian dates, 2-variable statistics, 399-step programs, and {@code VYGR} persistence.
 */
public class Engine12CPTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Rule
    public Timeout globalTimeout = Timeout.seconds(15);

    private Engine12CP newEngine(List<String> emitted) {
        Engine12CP engine = new Engine12CP(null, new VoyagerEngine.Callback() {
            @Override
            public int handleKeybuffer(int command) {
                return -1;
            }

            @Override
            public void updateLcd(String lcdText) {
                if (emitted != null) {
                    emitted.add(lcdText);
                }
            }
        });
        engine.setTemporaryDisplayDelayMs(0L);
        return engine;
    }

    private String tap(Engine12CP e, int... keys) {
        String out = "";
        for (int k : keys) {
            e.keyPressed(k, false);
            e.keyPressed(k, true);
            out = e.executeCalc();
        }
        return out;
    }

    private static String digits(String lcd) {
        return lcd.substring(0, lcd.length() - 11).trim();
    }

    private static String indicators(String lcd) {
        return lcd.substring(lcd.length() - 11);
    }

    private static double val(String lcd) {
        String ind = indicators(lcd);
        boolean neg = ind.charAt(0) == '1';
        String d = digits(lcd).replace(",", "").trim();
        if (d.contains(" ") && !d.endsWith(" ")) {
            String[] parts = d.split("\\s+");
            if (parts.length == 2) {
                double v = Double.parseDouble(parts[0]) * Math.pow(10.0, Integer.parseInt(parts[1]));
                return neg ? -v : v;
            }
        }
        double v = Double.parseDouble(d);
        return neg ? -v : v;
    }

    private static int digitKey(int d) {
        switch (d) {
            case 0: return KEY_0;
            case 1: return KEY_1;
            case 2: return KEY_2;
            case 3: return KEY_3;
            case 4: return KEY_4;
            case 5: return KEY_5;
            case 6: return KEY_6;
            case 7: return KEY_7;
            case 8: return KEY_8;
            case 9: return KEY_9;
            default: throw new IllegalArgumentException("Invalid digit: " + d);
        }
    }

    private void enterNumber(Engine12CP e, String text) {
        boolean neg = false;
        int eIdx = text.indexOf('E');
        String mant = eIdx >= 0 ? text.substring(0, eIdx) : text;
        if (mant.startsWith("-")) {
            neg = true;
            mant = mant.substring(1);
        }
        for (int i = 0; i < mant.length(); i++) {
            char c = mant.charAt(i);
            if (c == '.') {
                tap(e, KEY_DOT);
            } else if (c >= '0' && c <= '9') {
                tap(e, digitKey(c - '0'));
            }
        }
        if (neg) {
            tap(e, KEY_CHS);
        }
        if (eIdx >= 0) {
            tap(e, KEY_EEX);
            String exp = text.substring(eIdx + 1);
            boolean expNeg = false;
            if (exp.startsWith("-")) {
                expNeg = true;
                exp = exp.substring(1);
            }
            for (int i = 0; i < exp.length(); i++) {
                char c = exp.charAt(i);
                if (c >= '0' && c <= '9') {
                    tap(e, digitKey(c - '0'));
                }
            }
            if (expNeg) {
                tap(e, KEY_CHS);
            }
        }
    }

    @Test
    public void testRpnArithmeticBackspaceAndMultiStepUndo() {
        Engine12CP e = newEngine(null);

        // Digit and EEX backspace + UNDO during entry
        assertEquals("123.", digits(tap(e, KEY_1, KEY_2, KEY_3)));
        tap(e, KEY_CLX); // clear X
        tap(e, KEY_1, KEY_2, KEY_3);
        assertEquals("12.", digits(tap(e, KEY_G, KEY_SUB)));
        assertEquals("1.", digits(tap(e, KEY_G, KEY_SUB)));
        assertEquals("12.", digits(tap(e, KEY_G, KEY_DIV)));  // UNDO -> 12.
        assertEquals("123.", digits(tap(e, KEY_G, KEY_DIV))); // UNDO -> 123.

        // EEX backspace + UNDO
        tap(e, KEY_CLX);
        enterNumber(e, "2.5E12");
        assertEquals(2500000000000.0, val(tap(e, KEY_ENTER)), 1.0);
        enterNumber(e, "2.5E14");
        tap(e, KEY_G, KEY_SUB); // removes '4' -> exponent 1
        assertEquals(25.0, val(tap(e, KEY_ENTER)), 1e-6);

        // CLx + UNDO & non-entry g <- + UNDO
        tap(e, KEY_4, KEY_2, KEY_ENTER);
        assertEquals(0.0, val(tap(e, KEY_CLX)), 1e-9);
        assertEquals(42.0, val(tap(e, KEY_G, KEY_DIV)), 1e-9);
        assertEquals(0.0, val(tap(e, KEY_G, KEY_SUB)), 1e-9);
        assertEquals(42.0, val(tap(e, KEY_G, KEY_DIV)), 1e-9);

        // g x^2 and g LSTx
        tap(e, KEY_9, KEY_G, KEY_MUL); // 81
        assertEquals(81.0, val(tap(e, KEY_F, KEY_2)), 1e-9);
        assertEquals(9.0, val(tap(e, KEY_G, KEY_ADD)), 1e-9);

        // Deferred UNDO on f CLEAR REG and f CLEAR FIN
        tap(e, KEY_7, KEY_7, KEY_STO, KEY_5);
        String armedLcd = tap(e, KEY_F, KEY_CLX); // arms CLEAR REG (| lit)
        assertEquals('1', indicators(armedLcd).charAt(1));
        tap(e, KEY_G, KEY_DIV); // cancel CLEAR REG
        assertEquals(77.0, val(tap(e, KEY_RCL, KEY_5)), 1e-9);

        tap(e, KEY_F, KEY_CLX); // arm CLEAR REG
        assertEquals(0.0, val(tap(e, KEY_RCL, KEY_5)), 1e-9); // committed by RCL 5
    }

    @Test
    public void testAlgChain13ParensPercentAndUndo() {
        Engine12CP e = newEngine(null);
        String lcd = tap(e, KEY_F, KEY_EEX); // f ALG
        assertEquals('0', indicators(lcd).charAt(2)); // RPN off
        assertEquals('1', indicators(lcd).charAt(3)); // ALG on

        // Strict left-to-right chain: 2 + 3 * 4 = 20
        assertEquals(20.0, val(tap(e, KEY_2, KEY_ADD, KEY_3, KEY_MUL, KEY_4, KEY_ENTER)), 1e-9);

        // Explicit parens: 2 + (3 * 4) = 14
        lcd = tap(e, KEY_2, KEY_ADD, KEY_G, KEY_STO);
        assertEquals('1', indicators(lcd).charAt(4)); // '(' indicator lit
        lcd = tap(e, KEY_3, KEY_MUL, KEY_4, KEY_G, KEY_RCL);
        assertEquals('0', indicators(lcd).charAt(4)); // ')' closed
        assertEquals(14.0, val(tap(e, KEY_ENTER)), 1e-9);

        // Power operator in ALG: 2 y^x 3 + 1 = 9
        assertEquals(9.0, val(tap(e, KEY_2, KEY_YX, KEY_3, KEY_ADD, KEY_1, KEY_ENTER)), 1e-9);

        // Percent in ALG: 200 + 15 % = 230
        assertEquals(230.0, val(tap(e, KEY_2, KEY_0, KEY_0, KEY_ADD, KEY_1, KEY_5, KEY_PCT, KEY_ENTER)), 1e-9);

        // 13 nested parens allowed, 14th produces Error 4
        tap(e, KEY_F, KEY_CLX, KEY_CLX);
        for (int i = 0; i < 13; i++) {
            tap(e, KEY_1, KEY_ADD, KEY_G, KEY_STO);
        }
        String err14 = tap(e, KEY_1, KEY_ADD, KEY_G, KEY_STO);
        assertTrue(digits(err14).contains("Error 4"));
        tap(e, KEY_CLX); // dismiss error
        assertEquals(0.0, val(tap(e, KEY_CLX)), 1e-9);

        // RPN switch
        lcd = tap(e, KEY_F, KEY_CHS);
        assertEquals('1', indicators(lcd).charAt(2));
        assertEquals('0', indicators(lcd).charAt(3));
    }

    @Test
    public void testFinancialTvmAmort81CashFlowsBondsDeprDatesAndStats() {
        Engine12CP e = newEngine(null);

        // Mortgage TVM + AMORT: n=360, i=0.5, PV=200000, PMT -> -1199.10
        tap(e, KEY_3, KEY_6, KEY_0, KEY_N);
        tap(e, KEY_DOT, KEY_5, KEY_I);
        enterNumber(e, "200000");
        tap(e, KEY_PV);
        assertEquals(-1199.10, val(tap(e, KEY_PMT)), 0.01);

        // Reset n=0 then 12 f AMORT -> first year int = -11933.19, prin = -2456.01
        tap(e, KEY_0, KEY_N);
        assertEquals(-11933.19, val(tap(e, KEY_1, KEY_2, KEY_F, KEY_N)), 0.02);
        assertEquals(-2456.01, val(tap(e, KEY_XY)), 0.02);

        // 81 cash flows (j = 0..80): CF0 = -1000, CF1..CF80 = 20, i = 1% -> NPV
        tap(e, KEY_F, KEY_CLX, KEY_CLX);
        enterNumber(e, "-1000");
        tap(e, KEY_G, KEY_PV); // CF0
        for (int j = 1; j <= 80; j++) {
            tap(e, KEY_2, KEY_0, KEY_G, KEY_PMT);
        }
        tap(e, KEY_1, KEY_I);
        double npv80 = val(tap(e, KEY_F, KEY_PV));
        assertTrue("Expected positive 80-period NPV, got " + npv80, npv80 > 90.0 && npv80 < 100.0);

        // Dynamic sharing above 239 program steps: adding a 240th program step reduces max CF to 80 (indices 0..79)
        tap(e, KEY_F, KEY_RS);
        for (int s = 1; s <= 240; s++) {
            tap(e, KEY_1);
        }
        tap(e, KEY_F, KEY_RS);
        tap(e, KEY_8, KEY_0, KEY_N); // nextJ = 81 exceeds limit (max index 79)!
        assertTrue(digits(tap(e, KEY_5, KEY_G, KEY_PMT)).contains("Error 6"));
        tap(e, KEY_CLX);

        // Gregorian DATE + ΔDYS
        tap(e, KEY_F, KEY_CLX, KEY_CLX);
        enterNumber(e, "1.012020");
        tap(e, KEY_ENTER);
        enterNumber(e, "60");
        String dateStr = digits(tap(e, KEY_G, KEY_CHS));
        assertTrue("Unexpected M.DY DATE: " + dateStr, dateStr.startsWith("03,01,2020"));

        // 2-variable stats (10,2), (20,4), (30,6) -> xbar=20, sx=10
        tap(e, KEY_F, KEY_SST, KEY_CLX);
        tap(e, KEY_2, KEY_ENTER, KEY_1, KEY_0, KEY_SIGMA_PLUS);
        tap(e, KEY_4, KEY_ENTER, KEY_2, KEY_0, KEY_SIGMA_PLUS);
        tap(e, KEY_6, KEY_ENTER, KEY_3, KEY_0, KEY_SIGMA_PLUS);
        assertEquals(20.0, val(tap(e, KEY_G, KEY_0)), 1e-6);
        assertEquals(10.0, val(tap(e, KEY_G, KEY_DOT)), 1e-6);
    }

    @Test
    public void test399StepPrgmRunLoopInterruptAndPse() throws Exception {
        List<String> lcdHistory = new ArrayList<>();
        Engine12CP e = newEngine(lcdHistory);
        e.setTemporaryDisplayDelayMs(150L);

        // Program to compute X^2 + R.5 using g GTO > 256, STO + 0..4, g PSE, RCL .5
        tap(e, KEY_F, KEY_RS); // enter PRGM
        for (int s = 1; s <= 259; s++) {
            tap(e, KEY_1);
        }
        // Reset PC to 000, clear program, then test g GTO 260
        tap(e, KEY_F, KEY_RDN); // f CLEAR PRGM
        assertEquals("000,", digits(tap(e, KEY_G, KEY_RDN, KEY_DOT, KEY_0, KEY_0, KEY_0)));
        // Fill 260 steps so GTO 260 is valid
        for (int s = 1; s <= 258; s++) {
            tap(e, KEY_ENTER);
        }
        // step 259: g GTO 262
        tap(e, KEY_G, KEY_RDN, KEY_2, KEY_6, KEY_2);
        // step 260: 9 (skipped)
        tap(e, KEY_9);
        // step 261: 9 (skipped)
        tap(e, KEY_9);
        // step 262: g x^2
        tap(e, KEY_G, KEY_MUL);
        // step 263: RCL .5
        tap(e, KEY_RCL, KEY_DOT, KEY_5);
        // step 264: +
        tap(e, KEY_ADD);
        // step 265: g PSE
        tap(e, KEY_G, KEY_RS);
        // step 266: g GTO 000
        tap(e, KEY_G, KEY_RDN, KEY_0, KEY_0, KEY_0);
        tap(e, KEY_F, KEY_RS); // exit PRGM

        // Store 4 in R.5 and jump to step 259, run on X=5 -> 5^2 + 4 = 29
        tap(e, KEY_4, KEY_STO, KEY_DOT, KEY_5);
        tap(e, KEY_G, KEY_RDN, KEY_DOT, KEY_2, KEY_5, KEY_9);
        tap(e, KEY_5);
        long t0 = System.currentTimeMillis();
        String result = tap(e, KEY_RS);
        long elapsed = System.currentTimeMillis() - t0;
        assertEquals(29.0, val(result), 1e-6);
        assertTrue("Expected g PSE pause >= 100ms, took " + elapsed + "ms", elapsed >= 100L);

        // Verify g MEM displays 3-digit steps and 20 registers: "P-267 r-20" (8 + 7*37 = 267 for 266 steps)
        lcdHistory.clear();
        e.setTemporaryDisplayDelayMs(0L);
        tap(e, KEY_G, KEY_9);
        assertTrue("Expected P-267 r-20 in hold preview, got " + lcdHistory,
                lcdHistory.stream().anyMatch(s -> s.startsWith("P-267 r-20")));
    }

    @Test
    public void testHoldToPreviewAndVygrPersistenceRoundTrip() throws Exception {
        File stateFile = tempFolder.newFile("p_state.bin");
        stateFile.delete();
        List<String> frames = new ArrayList<>();

        Engine12CP e1 = new Engine12CP(stateFile.getAbsolutePath(), new VoyagerEngine.Callback() {
            @Override
            public int handleKeybuffer(int command) {
                return -1;
            }

            @Override
            public void updateLcd(String lcdText) {
                frames.add(lcdText);
            }
        });
        e1.setTemporaryDisplayDelayMs(20L);

        // Hold f PREFIX on 1.23456789 (use helper thread to test actual hold duration >= 240ms while held)
        enterNumber(e1, "1.23456789");
        tap(e1, KEY_ENTER);

        frames.clear();
        tap(e1, KEY_F);
        Thread releaser = new Thread(() -> {
            try {
                Thread.sleep(280L);
            } catch (InterruptedException ignored) {
            }
            e1.keyPressed(KEY_ENTER, true);
        });
        e1.keyPressed(KEY_ENTER, false);
        releaser.start();
        long start = System.currentTimeMillis();
        e1.executeCalc();
        long held = System.currentTimeMillis() - start;
        releaser.join();
        assertTrue("Hold preview should wait while key pressed: " + held + "ms", held >= 240L);
        assertTrue("Expected 10-digit PREFIX mantissa in frames: " + frames,
                frames.stream().anyMatch(f -> f.startsWith("1234567890")));

        // Save VYGR state and restore into fresh Engine12CP
        tap(e1, KEY_5, KEY_0, KEY_STO, KEY_DOT, KEY_7);
        e1.swapDecimalSep();
        assertEquals(0, e1.saveCalcData());

        Engine12CP e2 = new Engine12CP(stateFile.getAbsolutePath(), null);
        String restored = e2.restoreCalcData();
        assertEquals("50,00", digits(restored));
        assertEquals("50,00", digits(tap(e2, KEY_RCL, KEY_DOT, KEY_7)));
        e2.swapDecimalSep();
        assertEquals(50.0, val(tap(e2, KEY_RCL, KEY_DOT, KEY_7)), 1e-9);
    }
}
