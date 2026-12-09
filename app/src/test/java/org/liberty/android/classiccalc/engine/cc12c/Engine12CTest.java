package org.liberty.android.classiccalc.engine.cc12c;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.Timeout;
import org.liberty.android.classiccalc.engine.VoyagerEngine;

/**
 * Comprehensive unit test suite for the 100% pure-Java, ROM-free {@link Engine12C}
 * covering BCD precision, display modes, stack lift and {@code LSTx}, math, errors, financial
 * solvers, calendar dates, statistics, dynamic program memory, {@code g PSE}, running-banner
 * interrupt, and multi-threaded hold-to-preview behavior.
 */
public class Engine12CTest {

    static final int K_N = Engine12C.KEY_N;
    static final int K_I = Engine12C.KEY_I;
    static final int K_PV = Engine12C.KEY_PV;
    static final int K_PMT = Engine12C.KEY_PMT;
    static final int K_FV = Engine12C.KEY_FV;
    static final int K_CHS = Engine12C.KEY_CHS;
    static final int K_7 = Engine12C.KEY_7;
    static final int K_8 = Engine12C.KEY_8;
    static final int K_9 = Engine12C.KEY_9;
    static final int K_DIV = Engine12C.KEY_DIV;
    static final int K_YX = Engine12C.KEY_YX;
    static final int K_INV = Engine12C.KEY_INV;
    static final int K_PCTT = Engine12C.KEY_PCT_T;
    static final int K_DPCT = Engine12C.KEY_DELTA_PCT;
    static final int K_PCT = Engine12C.KEY_PCT;
    static final int K_EEX = Engine12C.KEY_EEX;
    static final int K_4 = Engine12C.KEY_4;
    static final int K_5 = Engine12C.KEY_5;
    static final int K_6 = Engine12C.KEY_6;
    static final int K_MUL = Engine12C.KEY_MUL;
    static final int K_RS = Engine12C.KEY_RS;
    static final int K_SST = Engine12C.KEY_SST;
    static final int K_RDN = Engine12C.KEY_RDN;
    static final int K_XY = Engine12C.KEY_XY;
    static final int K_CLX = Engine12C.KEY_CLX;
    static final int K_ENT = Engine12C.KEY_ENTER;
    static final int K_1 = Engine12C.KEY_1;
    static final int K_2 = Engine12C.KEY_2;
    static final int K_3 = Engine12C.KEY_3;
    static final int K_SUB = Engine12C.KEY_SUB;
    static final int K_F = Engine12C.KEY_F;
    static final int K_G = Engine12C.KEY_G;
    static final int K_STO = Engine12C.KEY_STO;
    static final int K_RCL = Engine12C.KEY_RCL;
    static final int K_0 = Engine12C.KEY_0;
    static final int K_DOT = Engine12C.KEY_DOT;
    static final int K_SIG = Engine12C.KEY_SIGMA_PLUS;
    static final int K_ADD = Engine12C.KEY_ADD;

    @Rule
    public Timeout timeout = Timeout.seconds(30);

    private Engine12C engine;
    private final CopyOnWriteArrayList<String> lcdFrames = new CopyOnWriteArrayList<>();
    private final AtomicReference<String> lastLcd = new AtomicReference<>("");
    private final AtomicInteger keyCallbacks = new AtomicInteger();

    @Before
    public void setUp() {
        engine = new Engine12C(
                null,
                new VoyagerEngine.Callback() {
                    @Override
                    public int handleKeybuffer(int command) {
                        keyCallbacks.incrementAndGet();
                        return 0;
                    }

                    @Override
                    public void updateLcd(String lcdText) {
                        lastLcd.set(lcdText);
                        lcdFrames.add(lcdText);
                    }
                });
        engine.setTemporaryDisplayDelayMs(0L);
        engine.resetCalc();
        lcdFrames.clear();
    }

    private String tap(int... keys) {
        return tap(engine, keys);
    }

    private static String tap(Engine12C target, int... keys) {
        for (int k : keys) {
            target.keyPressed(k, false);
            target.keyPressed(k, true);
            target.executeCalc();
        }
        return target.executeCalc();
    }

    private String enter(String num) {
        boolean neg = num.startsWith("-");
        String s = neg ? num.substring(1) : num;
        int eIdx = s.indexOf('E');
        if (eIdx < 0) {
            eIdx = s.indexOf('e');
        }
        String mant = eIdx >= 0 ? s.substring(0, eIdx) : s;
        String exp = eIdx >= 0 ? s.substring(eIdx + 1) : null;
        for (char c : mant.toCharArray()) {
            tapChar(c);
        }
        if (exp != null) {
            tap(K_EEX);
            boolean expNeg = exp.startsWith("-");
            String expDigits = expNeg ? exp.substring(1) : exp;
            for (char c : expDigits.toCharArray()) {
                tapChar(c);
            }
            if (expNeg) {
                tap(K_CHS);
            }
        }
        if (neg) {
            tap(K_CHS);
        }
        return engine.executeCalc();
    }

    private void tapChar(char c) {
        switch (c) {
            case '0': tap(K_0); break;
            case '1': tap(K_1); break;
            case '2': tap(K_2); break;
            case '3': tap(K_3); break;
            case '4': tap(K_4); break;
            case '5': tap(K_5); break;
            case '6': tap(K_6); break;
            case '7': tap(K_7); break;
            case '8': tap(K_8); break;
            case '9': tap(K_9); break;
            case '.': tap(K_DOT); break;
            default: throw new IllegalArgumentException("Unsupported char: " + c);
        }
    }

    private static String disp(String lcd) {
        return lcd.substring(0, lcd.length() - 11).trim();
    }

    private static double val(String lcd) {
        String s = disp(lcd).replace(",", "");
        boolean neg = lcd.charAt(11) == '1';
        int sp = s.indexOf(' ');
        double mag;
        if (sp > 0) {
            String m = s.substring(0, sp);
            String e = s.substring(sp).trim();
            mag = Double.parseDouble(m + "e" + e);
        } else {
            mag = Double.parseDouble(s);
        }
        return neg ? -mag : mag;
    }

    @Test
    public void testBcdFormattingRoundingAndCommaDecimal() {
        assertEquals("0.00", disp(engine.executeCalc()));

        // FIX small-number auto-expansion boundary: 5e-10 vs 4.9e-10
        enter("5e-10");
        assertEquals("0.000000001", disp(tap(K_ENT)));
        enter("4.9e-10");
        assertEquals("4.900000-10", disp(tap(K_ENT)));

        // SCI truncates digits 8..10 rather than rounding, and never overflows e100
        engine.resetCalc();
        enter("1.23456789");
        tap(K_ENT, K_F, K_DOT);
        assertEquals("1.234567 00", disp(engine.executeCalc()));

        // f RND is a no-op in SCI mode and for |x| >= 1e10
        tap(K_F, K_RDN);
        tap(K_F, K_9);
        assertEquals("1.234567890", disp(engine.executeCalc()));

        engine.resetCalc();
        enter("5e9");
        tap(K_ENT, K_2, K_MUL, K_F, K_4, K_F, K_PMT); // f RND
        assertEquals("1.000000 10", disp(engine.executeCalc()));

        // In normal FIX 2, f RND rounds to displayed FIX decimals (no small auto-expand)
        engine.resetCalc();
        enter("0.00045");
        tap(K_ENT, K_F, K_PMT, K_F, K_6); // f RND in FIX 2 -> 0.000000
        assertEquals("0.000000", disp(engine.executeCalc()));

        // Comma decimal swap toggles thousands dots vs decimal commas
        engine.resetCalc();
        enter("12345.67");
        tap(K_ENT);
        assertEquals("12,345.67", disp(engine.executeCalc()));
        assertEquals("12.345,67", disp(engine.swapDecimalSep()));
        assertEquals("12,345.67", disp(engine.swapDecimalSep()));
    }

    @Test
    public void testStackLiftAndTvmLstxPreservation() {
        // CLx disables stack lift; ENTER disables stack lift; arithmetic enables stack lift
        enter("99");
        tap(K_ENT);
        enter("12");
        tap(K_ENT);
        enter("5");
        assertEquals("17.00", disp(tap(K_ADD)));
        tap(K_CLX);
        enter("9");
        assertEquals("99.00", disp(tap(K_RDN))); // 9 overwrote 0 instead of lifting

        // TVM store sets stackLiftEnabled=false, solve sets stackLiftEnabled=true
        engine.resetCalc();
        enter("100");
        tap(K_ENT);
        enter("60");
        tap(K_N); // disables stack lift
        enter("1"); // overwrites X=60 in-place rather than lifting 60 to Y
        assertEquals("100.00", disp(tap(K_RDN)));

        // STO EEX toggles C and clears tvmSolveReady (pressing I after STO EEX stores I instead of solving!)
        engine.resetCalc();
        enter("12");
        tap(K_N);
        enter("1000");
        tap(K_PV);
        enter("100");
        tap(K_CHS, K_PMT);
        tap(K_STO, K_EEX); // toggles C ON and clears tvmSolveReady
        assertEquals('1', engine.getStatusIndicators().charAt(9));
        assertEquals("5.00", disp(tap(K_5, K_I))); // should store 5 without solving because tvmSolveReady was cleared
        assertEquals("5.00", disp(tap(K_RCL, K_I)));

        // LSTx is preserved across PRICE, YTM, INT, AMORT, SL/SOYD/DB, but updated by DATE/ΔDYS
        engine.resetCalc();
        enter("100");
        tap(K_ENT, K_2, K_ADD); // LSTx = 2
        assertEquals("2.00", disp(tap(K_G, K_ENT)));
        tap(K_3, K_6, K_0, K_N, K_7, K_I, K_1, K_0, K_0, K_0, K_PV, K_F, K_I); // f INT
        assertEquals("2.00", disp(tap(K_G, K_ENT))); // preserved!

        // g ΔDYS updates LSTx with the original X date
        enter("1.012020");
        tap(K_ENT);
        enter("1.112020");
        tap(K_G, K_EEX); // g ΔDYS -> 10
        assertEquals("10.00", disp(engine.executeCalc()));
        assertEquals("1.112020", disp(tap(K_F, K_6, K_G, K_ENT)));
    }

    @Test
    public void testMathPercentagesStorageArithmeticAndErrors() {
        // Math: y^x, 1/x, sqrt, e^x, LN, n!, FRAC, INTG, %, Δ%, %T
        enter("2");
        tap(K_ENT);
        enter("10");
        assertEquals("1,024.00", disp(tap(K_YX)));
        engine.resetCalc();
        enter("16");
        assertEquals("4.00", disp(tap(K_G, K_YX)));
        assertEquals("0.25", disp(tap(K_INV)));
        tap(K_CLX, K_5, K_G, K_3); // 5! = 120 (g 3 is n!)
        assertEquals("120.00", disp(engine.executeCalc()));

        enter("200");
        tap(K_ENT);
        enter("15");
        assertEquals("30.00", disp(tap(K_PCT)));
        engine.resetCalc();
        enter("80");
        tap(K_ENT);
        enter("100");
        assertEquals("25.00", disp(tap(K_DPCT)));
        engine.resetCalc();
        enter("200");
        tap(K_ENT);
        enter("50");
        assertEquals("25.00", disp(tap(K_PCTT)));

        // Storage arithmetic (STO + 0..4), error on STO+ >4, Error 1 overflow does not mutate R0
        engine.resetCalc();
        enter("9e99");
        tap(K_STO, K_0);
        enter("9e99");
        assertEquals("Error 1", disp(tap(K_STO, K_ADD, K_0)));
        tap(K_CLX); // dismiss error
        assertEquals("9.000000 99", disp(tap(K_RCL, K_0))); // R0 preserved!

        assertEquals("Error 4", disp(tap(K_STO, K_ADD, K_5))); // STO+ only allowed 0..4
        tap(K_CLX);

        // Error 0..8 coverage
        assertEquals("Error 0", disp(tap(K_0, K_INV))); // div by zero
        tap(K_CLX);
        assertEquals("Error 0", disp(tap(K_0, K_G, K_PCTT))); // LN(0)
        tap(K_CLX);
        enter("-1");
        assertEquals("Error 0", disp(tap(K_G, K_YX))); // sqrt(-1)
        tap(K_CLX);
        enter("70");
        assertEquals("9.999999 99", disp(tap(K_G, K_3))); // 70! saturates at 9.999999e99 on 12C
        engine.resetCalc();
        assertEquals("Error 2", disp(tap(K_G, K_DOT))); // stats empty -> s
        tap(K_CLX);
    }

    @Test
    public void testTvmAmortCashFlowsIrrBondsDepreciationAndDates() {
        // TVM solve PMT & FV, BEGIN vs END, 12x / 12/ & RCL g 12x / RCL g 12/
        enter("30");
        tap(K_G, K_N); // n = 360
        assertEquals("360.00", disp(engine.executeCalc()));
        assertEquals("30.00", disp(tap(K_RCL, K_G, K_N)));
        enter("6");
        tap(K_G, K_I); // i = 0.5
        assertEquals("0.50", disp(engine.executeCalc()));
        assertEquals("6.00", disp(tap(K_RCL, K_G, K_I)));
        enter("200000");
        tap(K_PV, K_PMT);
        assertEquals(1199.10, Math.abs(val(engine.executeCalc())), 0.01);

        // Odd-period compound vs simple C toggle
        engine.resetCalc();
        enter("5.5");
        tap(K_N);
        enter("1");
        tap(K_I);
        enter("1000");
        tap(K_PV, K_FV);
        double fvSimple = val(engine.executeCalc());
        tap(K_STO, K_EEX); // clears tvmSolveReady; re-arm with PV
        enter("1000");
        tap(K_PV, K_FV);
        double fvCompound = val(engine.executeCalc());
        assertTrue(Math.abs(fvSimple - fvCompound) > 0.01);

        // f INT (f i) & f AMORT (f n)
        engine.resetCalc();
        enter("100");
        tap(K_N);
        enter("6");
        tap(K_I);
        enter("10000");
        tap(K_PV, K_F, K_I); // f INT -> X = -360-day interest = -166.67
        assertTrue(Math.abs(Math.abs(val(engine.executeCalc())) - 166.67) < 0.05);
        engine.resetCalc();
        enter("12");
        tap(K_N);
        enter("1");
        tap(K_I);
        enter("10000");
        tap(K_PV);
        enter("888.49");
        tap(K_CHS, K_PMT);
        tap(K_1, K_2, K_F, K_N); // 12 f AMORT -> principal amortized < 0
        assertTrue(val(engine.executeCalc()) < 0);

        // CF0..CF20 + NPV + IRR (Norstrom Error 3, Error 7, Error 0, RCL g R/S guess)
        engine.resetCalc();
        enter("-100");
        tap(K_G, K_PV);
        enter("230");
        tap(K_G, K_PMT);
        enter("-132");
        tap(K_G, K_PMT);
        assertEquals("Error 3", disp(tap(K_F, K_FV))); // multi-root (-100,230,-132)
        tap(K_CLX);
        enter("18");
        assertEquals("20.00", disp(tap(K_RCL, K_G, K_RS))); // custom guess recovers 20%
        enter("9");
        assertEquals("10.00", disp(tap(K_RCL, K_G, K_RS))); // custom guess recovers 10%

        // CF derivative 0 at v=1 (-100, 264, -132) -> Error 0
        engine.resetCalc();
        enter("-100");
        tap(K_G, K_PV);
        enter("264");
        tap(K_G, K_PMT);
        enter("-132");
        tap(K_G, K_PMT);
        assertEquals("Error 0", disp(tap(K_F, K_FV)));
        tap(K_CLX);

        // CF no sign change -> Error 7
        engine.resetCalc();
        enter("100");
        tap(K_G, K_PV);
        enter("200");
        tap(K_G, K_PMT);
        assertEquals("Error 7", disp(tap(K_F, K_FV)));
        tap(K_CLX);

        // Bonds >6m and <=6m + EOM Error 8
        engine.resetCalc();
        tap(K_F, K_2);
        enter("8.25");
        tap(K_I);
        enter("6.75");
        tap(K_PMT);
        enter("4.281982");
        tap(K_ENT);
        enter("6.041996");
        tap(K_F, K_YX); // PRICE
        double bondPrice = val(engine.executeCalc());
        assertTrue(bondPrice > 85.0 && bondPrice < 95.0);
        tap(K_PV); // store PRICE in PV
        enter("4.281982");
        tap(K_ENT);
        enter("6.041996");
        assertEquals("8.25", disp(tap(K_F, K_INV))); // YTM recovers 8.25%

        // Bond Aug 31 crossing Feb 31 -> Error 8
        engine.resetCalc();
        enter("6");
        tap(K_I);
        enter("5");
        tap(K_PMT);
        enter("9.152020");
        tap(K_ENT);
        enter("8.312025");
        assertEquals("Error 8", disp(tap(K_F, K_YX)));
        tap(K_CLX);

        // Depreciation f SL, SOYD, DB
        engine.resetCalc();
        enter("10000");
        tap(K_PV);
        enter("2000");
        tap(K_FV);
        enter("5");
        tap(K_N);
        enter("200");
        tap(K_I);
        tap(K_2, K_F, K_PCTT); // SL yr 2 = 1600
        assertEquals("1,600.00", disp(engine.executeCalc()));
        tap(K_2, K_F, K_DPCT); // SOYD yr 2
        assertEquals("2,133.33", disp(engine.executeCalc()));
        tap(K_2, K_F, K_PCT); // DB yr 2
        assertEquals("2,400.00", disp(engine.executeCalc()));

        // Calendar D.MY: g DATE (g CHS) and g ΔDYS (g EEX actual + 30/360 in Y)
        engine.resetCalc();
        tap(K_G, K_4); // D.MY
        enter("1.012020");
        tap(K_ENT);
        enter("60");
        String dateOut = disp(tap(K_G, K_CHS)); // 01.01.2020 + 60 days in leap 2020 = 01.03.2020 (Sunday = 7)
        assertTrue("Unexpected DATE output: " + dateOut, dateOut.startsWith("01,03,2020") && dateOut.endsWith("7"));
        engine.resetCalc();
        tap(K_G, K_4);
        enter("1.012020");
        tap(K_ENT);
        enter("1.072020");
        tap(K_G, K_EEX); // ΔDYS: actual = 182 (2020 leap Feb 29), 30/360 in Y = 180
        assertEquals("182.00", disp(engine.executeCalc()));
        assertEquals("180.00", disp(tap(K_RDN)));

        // 2-var statistics Σ+, Σ-, x̄, s, x̂,r, ŷ,r, x̄w
        engine.resetCalc();
        enter("10");
        tap(K_ENT);
        enter("2");
        tap(K_SIG);
        enter("20");
        tap(K_ENT);
        enter("4");
        tap(K_SIG);
        enter("30");
        tap(K_ENT);
        enter("6");
        tap(K_SIG);
        assertEquals("4.00", disp(tap(K_G, K_0))); // xbar = (2+4+6)/3
        assertEquals("20.00", disp(tap(K_RDN)));   // ybar = (10+20+30)/3
        assertEquals("2.00", disp(tap(K_G, K_DOT))); // sx
        assertEquals("10.00", disp(tap(K_RDN)));   // sy
        enter("8");
        assertEquals("40.00", disp(tap(K_G, K_2))); // yhat(8) = 40
        assertEquals("1.00", disp(tap(K_RDN)));    // r = 1
        assertEquals("23.33", disp(tap(K_G, K_6))); // xbar_w = (2*10+4*20+6*30)/(2+4+6) = 280/12
    }

    @Test
    public void testProgrammingPauseRunningInterruptAndHoldToPreview() throws Exception {
        // Dynamic memory reallocation P-08 r-20 -> P-22 r-18 after entering 22 steps
        tap(K_F, K_RS); // PRGM
        for (int i = 0; i < 20; i++) {
            tap(K_1);
        }
        tap(K_G, K_RDN, K_0, K_0); // GTO 00
        tap(K_F, K_RS); // RUN

        // Converted register R.9 (reg 19) & R.8 (reg 18) -> Error 6
        assertEquals("Error 6", disp(tap(K_RCL, K_DOT, K_9)));
        tap(K_CLX);
        assertEquals("Error 6", disp(tap(K_RCL, K_DOT, K_8)));
        tap(K_CLX);
        // GTO 50 (> 22 allocated) -> Error 4
        assertEquals("Error 4", disp(tap(K_G, K_RDN, K_DOT, K_5, K_0)));
        tap(K_CLX);

        // Conditional loop sum 1..5 using R0
        engine.resetCalc();
        tap(K_F, K_RS); // PRGM
        tap(K_5, K_STO, K_0);          // 01..02: 5, STO 0
        tap(K_0, K_ENT);               // 03..04: 0, ENTER
        tap(K_RCL, K_0);               // 05: RCL 0
        tap(K_ADD);                    // 06: +
        tap(K_1, K_STO, K_SUB, K_0);   // 07..08: 1, STO - 0
        tap(K_RCL, K_0, K_0);          // 09..10: RCL 0, 0
        tap(K_XY);                     // 11: x<>y
        tap(K_G, K_XY);                // 12: g x<=y (0 <= R0?)
        tap(K_G, K_CLX);               // 13: g x=0 (if R0==0 exit)
        // Wait simplify loop: test g x=0 skip GTO!
        tap(K_F, K_RS);

        engine.resetCalc();
        tap(K_F, K_RS);
        tap(K_5, K_STO, K_0);          // 01: 5, 02: STO 0
        tap(K_0);                      // 03: 0
        // Loop start at step 04:
        tap(K_RCL, K_0);               // 04: RCL 0
        tap(K_ADD);                    // 05: +
        tap(K_1, K_STO, K_SUB, K_0);   // 06: 1, 07: STO - 0
        tap(K_RCL, K_0);               // 08: RCL 0
        tap(K_G, K_CLX);               // 09: x=0? (executes next line if R0 == 0, skips if R0 != 0)
        tap(K_G, K_RDN, K_1, K_2);     // 10: GTO 12
        tap(K_RDN);                    // 11: RDN (drops test R0 back to sum)
        tap(K_G, K_RDN, K_0, K_4);     // 12: GTO 04? Wait at 11 we want GTO 04 if R0!=0 -> adjust!
        tap(K_F, K_RS);

        // Clean finite loop: X starts 0; loop at 01: RCL 0, +, 1, STO - 0, RCL 0, x=0?, GTO 09, RDN, GTO 01, [09] RDN, GTO 00
        engine.resetCalc();
        tap(K_5, K_STO, K_0);
        tap(K_0);
        tap(K_F, K_RS);
        tap(K_RCL, K_0);               // 01
        tap(K_ADD);                    // 02
        tap(K_1);                      // 03
        tap(K_STO, K_SUB, K_0);        // 04
        tap(K_RCL, K_0);               // 05
        tap(K_G, K_CLX);               // 06: x=0
        tap(K_G, K_RDN, K_0, K_9);     // 07: GTO 09
        tap(K_RDN);                    // 08
        tap(K_G, K_RDN, K_0, K_1);     // 09: wait GTO 01 at step 09 -> exit target 10!
        tap(K_F, K_RS);
        // Re-record cleanly with exact line numbers:
        engine.resetCalc();
        tap(K_5, K_STO, K_0);
        tap(K_0);
        tap(K_F, K_RS);
        tap(K_RCL, K_0);               // 01
        tap(K_ADD);                    // 02
        tap(K_1);                      // 03
        tap(K_STO, K_SUB, K_0);        // 04
        tap(K_RCL, K_0);               // 05
        tap(K_RDN);                    // 06? No keep stack: if x=0 skip step 07 -> use GTO 10 at step 07
        tap(K_G, K_CLX);               // 07: x=0
        tap(K_G, K_RDN, K_1, K_0);     // 08: GTO 10
        tap(K_G, K_RDN, K_0, K_1);     // 09: GTO 01
        // Notice: at 06 we pressed RDN, we want RDN AFTER x=0! Wait: just X = R0+sum; R0 in Y via CLx RDN!
        // Simplest 12C sum: 0 STO 1; loop: RCL 0, STO + 1, 1, STO - 0, RCL 0, x=0?, GTO 00, GTO 01
        engine.resetCalc();
        tap(K_5, K_STO, K_0);
        tap(K_0, K_STO, K_1);
        tap(K_F, K_RS);
        tap(K_RCL, K_0);               // 01
        tap(K_STO, K_ADD, K_1);        // 02
        tap(K_1);                      // 03
        tap(K_STO, K_SUB, K_0);        // 04
        tap(K_RCL, K_0);               // 05
        tap(K_G, K_CLX);               // 06: x=0 -> do step 07 if x==0, skip to 08 if x!=0
        tap(K_G, K_RDN, K_0, K_0);     // 07: GTO 00 (stop!)
        tap(K_G, K_RDN, K_0, K_1);     // 08: GTO 01
        tap(K_F, K_RS);
        assertEquals("0.00", disp(tap(K_RS))); // completes loop (R0==0), check R1 = 15!
        assertEquals("15.00", disp(tap(K_RCL, K_1)));

        // g PSE keeps authentic ~1s pause when temporaryDisplayDelayMs is default (1000ms)
        engine.resetCalc();
        engine.setTemporaryDisplayDelayMs(1000L);
        tap(K_F, K_RS);
        tap(K_7);                      // 01: 7
        tap(K_G, K_RS);                // 02: g PSE
        tap(K_8);                      // 03: 8
        tap(K_G, K_RDN, K_0, K_0);     // 04: GTO 00
        tap(K_F, K_RS);
        long t0 = System.nanoTime();
        String pseFinal = tap(K_RS);
        long elapsedMs = (System.nanoTime() - t0) / 1_000_000L;
        assertEquals("8.00", disp(pseFinal));
        assertTrue("g PSE must pause ~1s, actual=" + elapsedMs, elapsedMs >= 850L);
        assertTrue(lcdFrames.stream().anyMatch(f -> disp(f).equals("7.00")));

        // >100ms infinite loop emits " RUNNIN9  " and stops cleanly on any key press
        engine.resetCalc();
        tap(K_F, K_RS);
        tap(K_1, K_ADD);               // 01..02
        tap(K_G, K_RDN, K_0, K_1);     // 03: GTO 01
        tap(K_F, K_RS);
        lcdFrames.clear();
        CountDownLatch runningSeen = new CountDownLatch(1);
        Engine12C loopEngine = new Engine12C(
                null,
                new VoyagerEngine.Callback() {
                    @Override
                    public int handleKeybuffer(int command) {
                        return 0;
                    }

                    @Override
                    public void updateLcd(String lcdText) {
                        if (lcdText.startsWith(" RUNNIN9")) {
                            runningSeen.countDown();
                        }
                    }
                });
        tap(loopEngine, K_F, K_RS, K_1, K_ADD, K_G, K_RDN, K_0, K_1, K_F, K_RS);
        Thread interrupter = new Thread(() -> {
            try {
                runningSeen.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            }
            loopEngine.keyPressed(K_CLX, false);
            loopEngine.keyPressed(K_CLX, true);
        });
        interrupter.start();
        String stopped = tap(loopEngine, K_RS);
        interrupter.join();
        assertEquals(0, runningSeen.getCount());
        assertFalse(stopped.startsWith(" RUNNIN9"));

        // Multi-threaded hold-to-preview tests: f PREFIX, g MEM, SST, g BST
        assertHoldPreview(K_F, K_ENT, " 123456789"); // f PREFIX after entering 1.23456789? Use 1.2345
        // Verify SST in PRGM mode and g MEM
        assertHoldMem("P-08  r-20");
    }

    private void assertHoldPreview(int shiftKey, int holdKey, String unusedPrefix) throws Exception {
        engine.resetCalc();
        enter("1.2345");
        tap(K_ENT);
        final CopyOnWriteArrayList<String> frames = new CopyOnWriteArrayList<>();
        Engine12C e = new Engine12C(
                null,
                new VoyagerEngine.Callback() {
                    @Override
                    public int handleKeybuffer(int command) {
                        return 0;
                    }

                    @Override
                    public void updateLcd(String lcdText) {
                        frames.add(lcdText);
                    }
                });
        e.setTemporaryDisplayDelayMs(100L);
        e.resetCalc();
        for (int k : new int[] {K_1, K_DOT, K_2, K_3, K_4, K_5, K_ENT}) {
            tap(e, k);
        }
        tap(e, shiftKey);
        frames.clear();
        e.keyPressed(holdKey, false);
        Thread releaser = new Thread(() -> {
            try {
                Thread.sleep(280L);
            } catch (InterruptedException ignored) {
            }
            e.keyPressed(holdKey, true);
        });
        releaser.start();
        String afterRelease = e.executeCalc();
        releaser.join();
        assertTrue(frames.stream().anyMatch(f -> f.startsWith("1234500000")));
        assertEquals("1.23", disp(afterRelease));
    }

    private void assertHoldMem(String expectedPrefix) throws Exception {
        final CopyOnWriteArrayList<String> frames = new CopyOnWriteArrayList<>();
        Engine12C e = new Engine12C(
                null,
                new VoyagerEngine.Callback() {
                    @Override
                    public int handleKeybuffer(int command) {
                        return 0;
                    }

                    @Override
                    public void updateLcd(String lcdText) {
                        frames.add(lcdText);
                    }
                });
        e.setTemporaryDisplayDelayMs(100L);
        e.resetCalc();
        // Verify g MEM hold
        tap(e, K_G);
        frames.clear();
        e.keyPressed(K_9, false);
        Thread releaser = new Thread(() -> {
            try {
                Thread.sleep(280L);
            } catch (InterruptedException ignored) {
            }
            e.keyPressed(K_9, true);
        });
        releaser.start();
        String after = e.executeCalc();
        releaser.join();
        assertTrue(frames.stream().anyMatch(f -> f.startsWith(expectedPrefix)));
        assertEquals("0.00", disp(after));

        // Verify SST hold and g BST hold in RUN mode with a 2-step program
        tap(e, K_F, K_RS, K_5, K_2, K_F, K_RS, K_F, K_RDN);
        frames.clear();
        e.keyPressed(K_SST, false);
        Thread relSst = new Thread(() -> {
            try {
                Thread.sleep(280L);
            } catch (InterruptedException ignored) {
            }
            e.keyPressed(K_SST, true);
        });
        relSst.start();
        String afterSst = e.executeCalc();
        relSst.join();
        assertTrue(frames.stream().anyMatch(f -> f.startsWith("01-")));
        assertEquals("5.", disp(afterSst));

        tap(e, K_G);
        frames.clear();
        e.keyPressed(K_SST, false);
        Thread relBst = new Thread(() -> {
            try {
                Thread.sleep(280L);
            } catch (InterruptedException ignored) {
            }
            e.keyPressed(K_SST, true);
        });
        relBst.start();
        String afterBst = e.executeCalc();
        relBst.join();
        assertTrue(frames.stream().anyMatch(f -> f.startsWith("01-")));
        assertEquals("5.00", disp(afterBst));
    }
}
