package org.liberty.android.classiccalc.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.rules.Timeout;
import org.liberty.android.classiccalc.engine.ProgramSerializer.Mode;
import org.liberty.android.classiccalc.engine.ProgramSerializer.ProgramLoadException;
import org.liberty.android.classiccalc.engine.ProgramSerializer.SaveResult;
import org.liberty.android.classiccalc.engine.cc12c.Engine12C;
import org.liberty.android.classiccalc.engine.cc12cp.Engine12CP;
import org.liberty.android.classiccalc.engine.cc15c.Engine15C;
import org.liberty.android.classiccalc.engine.cc16c.Engine16C;

/**
 * Unit tests for {@link ProgramSerializer} covering CC 12C, CC 12C Platinum, CC 15C, and CC 16C
 * program save/load round-trips, mnemonic comments, optional line numbers, mode headers,
 * dot registers, forward GTO jumps, register/stack preservation, and atomic error handling.
 */
public class ProgramSerializerTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Rule
    public Timeout globalTimeout = Timeout.seconds(15);

    private File state12c;
    private File state15c;
    private File state16c;
    private File state12cp;

    @Before
    public void setUp() throws Exception {
        state12c = tempFolder.newFile("calc12c");
        state15c = tempFolder.newFile("calc15c");
        state16c = tempFolder.newFile("calc16c");
        state12cp = tempFolder.newFile("calc12cp");
        state12c.delete();
        state15c.delete();
        state16c.delete();
        state12cp.delete();
    }

    private static String pressKey(VoyagerEngine engine, int keyCode) {
        engine.keyPressed(keyCode, false);
        engine.keyPressed(keyCode, true);
        return engine.executeCalc();
    }

    private static String pressKeys(VoyagerEngine engine, int... keyCodes) {
        String res = "";
        for (int code : keyCodes) {
            res = pressKey(engine, code);
        }
        return res;
    }

    private static double parseDisplayDouble(String raw) {
        String digits = raw.substring(0, raw.length() - 11).trim()
                .replace(",", "")
                .replace(" ", "");
        double val = Double.parseDouble(digits);
        String indicators = raw.substring(raw.length() - 11);
        return indicators.charAt(0) == '1' ? -val : val;
    }

    @Test
    public void testHeaderModeParsing() {
        assertEquals(Mode.CC_15C, ProgramSerializer.parseHeaderMode("; Mode: 15C\n001- 1\n"));
        assertEquals(Mode.CC_12C, ProgramSerializer.parseHeaderMode("\n  ; mode: 12c\n01- 1\n"));
        assertEquals(
                Mode.CC_12CP,
                ProgramSerializer.parseHeaderMode("; Mode: 12C Platinum\n001- 1\n"));
        assertEquals(Mode.CC_12CP, ProgramSerializer.parseHeaderMode("; Mode: 12CP\n001- 1\n"));
        assertEquals(Mode.CC_16C, ProgramSerializer.parseHeaderMode("; Mode: 16C\n001- A\n"));
        assertEquals(Mode.CC_16C, ProgramSerializer.parseHeaderMode("; Mode: CC 16C\n001- 11\n"));
        assertEquals(Mode.CC_16C, ProgramSerializer.parseHeaderMode("; Mode: CC-16C\n001- 11\n"));
        assertNull(ProgramSerializer.parseHeaderMode("; Custom program without mode header\n001- 1\n"));
    }

    @Test
    public void test16cLoadExecuteSaveHexKeysAndMnemonics() throws Exception {
        Engine16C engine16 = new Engine16C(state16c.getAbsolutePath(), null);
        engine16.resetCalc();
        engine16.executeCalc();

        // Store 0xAB in R1 before loading to verify registers survive program load
        pressKeys(engine16, 0, 1, 33, 26); // A B STO 1
        assertEquals(0, ProgramSerializer.saveFrom16C(engine16).stepCount);

        // Program accepting both hex letters (B, F) and row-col code (11 = A):
        // LBL B: STO 0,SL (<< 1), XOR with 0xAF, RTN
        String prog16c =
                "; Mode: 16C\n"
                + "001- 43,22,B  ; g LBL B\n"
                + "002- 44 0     ; STO 0\n"
                + "003- 42 11    ; f SL\n"
                + "004- 11       ; A\n"
                + "005- f        ; F (lowercase accepted)\n"
                + "006- 42 10    ; f XOR\n"
                + "007- 43 21    ; g RTN\n";

        int loaded = ProgramSerializer.loadInto16C(engine16, prog16c);
        assertEquals(7, loaded);

        // Verify R1 == 0xAB preserved
        String raw = pressKeys(engine16, 34, 26); // RCL 1
        assertTrue("Expected Ab h, got: " + raw, raw.contains("Ab h"));

        // Execute GSB B on X = 0x12 -> (0x12 << 1) ^ 0xAF = 0x24 ^ 0xAF = 0x8B, R0 == 0x12
        raw = pressKeys(engine16, 26, 27, 10, 1); // 1 2 GSB B
        assertTrue("Expected 8b h, got: " + raw, raw.contains("8b h"));
        raw = pressKeys(engine16, 34, 36); // RCL 0
        assertTrue("Expected 12 h, got: " + raw, raw.contains("12 h"));

        // Export and verify normalized formatting & 16C mnemonics
        SaveResult saved = ProgramSerializer.saveFrom16C(engine16);
        assertEquals(7, saved.stepCount);
        assertTrue(saved.content.startsWith("; Mode: 16C\n"));
        assertTrue("Saved listing:\n" + saved.content, saved.content.contains("; g LBL B"));
        assertTrue("Saved listing:\n" + saved.content, saved.content.contains("; STO 0"));
        assertTrue("Saved listing:\n" + saved.content, saved.content.contains("; f SL"));
        assertTrue("Saved listing:\n" + saved.content, saved.content.contains("; A"));
        assertTrue("Saved listing:\n" + saved.content, saved.content.contains("; F"));
        assertTrue("Saved listing:\n" + saved.content, saved.content.contains("; f XOR"));
        assertTrue("Saved listing:\n" + saved.content, saved.content.contains("; g RTN"));

        // Round-trip reload of saved output while calculator is switched to BIN mode
        pressKey(engine16, 15); // BIN (Row 2 Col 6 = key index 15)
        assertEquals(7, ProgramSerializer.loadInto16C(engine16, saved.content));
        // Confirm BIN mode is still active after loadInto16C (RCL 0 = 0x12 = 10010 b)
        raw = pressKeys(engine16, 34, 36); // RCL 0
        assertTrue("Expected 10010 b in BIN mode, got: " + raw, raw.contains("10010 b"));

        // Verify FLOAT mode + comma radix + dot register (.5) + SF + FLOAT . round-trip
        pressKeys(engine16, 31, 34, 27); // f FLOAT 2
        String swapped = engine16.swapDecimalSep();
        assertTrue("Expected comma float display, got: " + swapped, swapped.contains(","));
        String floatProg =
                "; Mode: 16C\n"
                + "43,22,D\n"
                + "44 .5\n"
                + "43,4,3\n"
                + "42,45,4\n"
                + "42,45,48\n"
                + "43,21\n";
        assertEquals(6, ProgramSerializer.loadInto16C(engine16, floatProg));
        SaveResult floatSaved = ProgramSerializer.saveFrom16C(engine16);
        assertEquals(6, floatSaved.stepCount);
        assertTrue("Float saved:\n" + floatSaved.content, floatSaved.content.contains("; g LBL D"));
        assertTrue("Float saved:\n" + floatSaved.content, floatSaved.content.contains("; STO .5"));
        assertTrue("Float saved:\n" + floatSaved.content, floatSaved.content.contains("; g SF 3"));
        assertTrue("Float saved:\n" + floatSaved.content, floatSaved.content.contains("; f FLOAT 4"));
        assertTrue("Float saved:\n" + floatSaved.content, floatSaved.content.contains("; f FLOAT ."));
        assertEquals(6, ProgramSerializer.loadInto16C(engine16, floatSaved.content));
    }

    @Test
    public void test15cLoadExecuteAndSaveWithMnemonics() throws Exception {
        Engine15C engine15 = new Engine15C(state15c.getAbsolutePath(), null);
        engine15.resetCalc();
        engine15.executeCalc();

        // Store 99 in R1 before loading to verify registers & stack survive program load
        pressKeys(engine15, 8, 8, 33, 26); // 99 STO 1
        pressKeys(engine15, 26, 36, 25);   // 10 ENTER

        SaveResult emptySave = ProgramSerializer.saveFrom15C(engine15);
        assertEquals(0, emptySave.stepCount);

        String programTxt =
                "; Sample 15C Program\n"
                + "001- 42,21,11 ; f LBL A\n"
                + "002- 44 0     ; STO 0\n"
                + "003- 1        ; 1\n"
                + "004- 40       ; +\n"
                + "005- 43 32    ; g RTN\n";

        int loaded = ProgramSerializer.loadInto15C(engine15, programTxt);
        assertEquals(5, loaded);

        // Verify R1 == 99 was preserved, then run GSB A on input 41 -> 42 and R0 == 41
        String raw = pressKeys(engine15, 34, 26); // RCL 1
        assertEquals(99.0, parseDisplayDouble(raw), 1e-6);

        raw = pressKeys(engine15, 16, 26, 21, 0); // 4 1 GSB A
        assertEquals(42.0, parseDisplayDouble(raw), 1e-6);

        raw = pressKeys(engine15, 34, 36); // RCL 0
        assertEquals(41.0, parseDisplayDouble(raw), 1e-6);

        // Save back out and check formatting + mnemonics
        SaveResult saved = ProgramSerializer.saveFrom15C(engine15);
        assertEquals(5, saved.stepCount);
        assertTrue(saved.content.startsWith("; Mode: 15C\n"));
        assertTrue(saved.content.contains("001- 42,21,11"));
        assertTrue(saved.content.contains("; f LBL A"));
        assertTrue(saved.content.contains("002- 44 0"));
        assertTrue(saved.content.contains("; STO 0"));
        assertTrue(saved.content.contains("003- 1"));
        assertTrue(saved.content.contains("; 1"));
        assertTrue(saved.content.contains("; g RTN"));

        // Dot labels and dot registers (.0 / .5) round-trip on 15C
        String dotProgram =
                "; Mode: 15C\n"
                + "42,21,.0 ; f LBL .0 (no step prefix)\n"
                + "44 .5    ; STO .5\n"
                + "2        ; 2\n"
                + "20       ; *\n"
                + "43,32    ; g RTN\n";
        assertEquals(5, ProgramSerializer.loadInto15C(engine15, dotProgram));
        SaveResult dotSaved = ProgramSerializer.saveFrom15C(engine15);
        assertEquals(5, dotSaved.stepCount);
        assertTrue(dotSaved.content.contains("42,21,.0"));
        assertTrue(dotSaved.content.contains("; f LBL .0"));
        assertTrue(dotSaved.content.contains("44 .5"));
        assertTrue(dotSaved.content.contains("; STO .5"));

        // Run GSB .0 on 12 -> 24 and R.5 == 12
        raw = pressKeys(engine15, 26, 27, 21, 37, 36); // 1 2 GSB . 0
        assertEquals(24.0, parseDisplayDouble(raw), 1e-6);
        raw = pressKeys(engine15, 34, 37, 17); // RCL . 5
        assertEquals(12.0, parseDisplayDouble(raw), 1e-6);
    }

    @Test
    public void test12cForwardGtoCommaDecimalAndRoundTrip() throws Exception {
        Engine12C engine12 = new Engine12C(state12c.getAbsolutePath(), null);
        engine12.resetCalc();
        engine12.executeCalc();

        // Empty 12C has 0 user steps (all default 43,33,00 filler trimmed)
        assertEquals(0, ProgramSerializer.saveFrom12C(engine12).stepCount);

        // Enable European comma decimal separator and store 7 in R2
        pressKeys(engine12, 6, 33, 27); // 7 STO 2
        String swapped = engine12.swapDecimalSep();
        assertTrue(swapped.contains("7,00"));

        // Program: if X == 0 jump to 05 (return 10), else multiply by 3 and halt
        String prog12c =
                "; Mode: 12C\n"
                + "00-          \n"
                + "01- 43,35    ; g x=0\n"
                + "02- 43,33,06 ; g GTO 06\n"
                + "03- 3        ; 3\n"
                + "04- 20       ; *\n"
                + "05- 43,33,00 ; g GTO 00\n"
                + "06- 1        ; 1\n"
                + "07- 0        ; 0\n";

        int count = ProgramSerializer.loadInto12C(engine12, prog12c);
        assertEquals(7, count);

        // Verify comma decimal separator & R2 == 7 were preserved
        String raw = pressKeys(engine12, 34, 27); // RCL 2
        assertTrue(raw.contains("7,00"));

        // Run with X = 5 -> 15
        raw = pressKeys(engine12, 17, 20); // 5 R/S
        assertTrue(raw.contains("15,00"));

        // Run with X = 0 -> 10
        raw = pressKeys(engine12, 36, 20); // 0 R/S
        assertTrue(raw.contains("10,00"));

        SaveResult saved = ProgramSerializer.saveFrom12C(engine12);
        assertEquals(7, saved.stepCount);
        assertTrue(saved.content.startsWith("; Mode: 12C\n"));
        assertTrue(saved.content.contains("02- 43,33,06"));
        assertTrue(saved.content.contains("; g GTO 06"));

        // Re-load saved output directly (round-trip)
        assertEquals(7, ProgramSerializer.loadInto12C(engine12, saved.content));
    }

    @Test
    public void test12cpSaveLoadDotRegistersGtoAndDiskReload() throws Exception {
        Engine12CP engine = new Engine12CP(state12cp.getAbsolutePath(), null);
        engine.resetCalc();
        engine.executeCalc();

        assertEquals(0, ProgramSerializer.saveFrom12CP(engine).stepCount);

        // Store 50 in R1
        pressKeys(engine, 17, 36, 33, 26); // 5 0 STO 1

        String prog12cp =
                "; Mode: 12CP\n"
                + "001- 44 .5     ; STO .5\n"
                + "002- 43,35     ; g x=0\n"
                + "003- 43,33,006 ; g GTO 006\n"
                + "004- 43,20     ; g x^2\n"
                + "005- 43,33,000 ; g GTO 000\n"
                + "006- 9         ; 9\n";

        int steps = ProgramSerializer.loadInto12CP(engine, prog12cp);
        assertEquals(6, steps);
        engine.saveCalcData();

        // Verify restoreCalcData picks up the saved program into a fresh Engine12CP
        Engine12CP liveEngine = new Engine12CP(state12cp.getAbsolutePath(), null);
        liveEngine.resetCalc();
        liveEngine.executeCalc();
        liveEngine.restoreCalcData();

        // R1 == 50 preserved
        String raw = pressKeys(liveEngine, 34, 26); // RCL 1
        assertEquals(50.0, parseDisplayDouble(raw), 1e-6);

        SaveResult saved = ProgramSerializer.saveFrom12CP(liveEngine);
        assertEquals(6, saved.stepCount);
        assertTrue(saved.content.startsWith("; Mode: 12CP\n"));
        assertTrue(saved.content.contains("001- 44 .5"));
        assertTrue(saved.content.contains("; STO .5"));
        assertTrue(saved.content.contains("003- 43,33,006"));
        assertTrue(saved.content.contains("; g GTO 006"));
        assertTrue(saved.content.contains("; g x^2"));

        // Run on X = 6 -> 6^2 = 36, and R.5 == 6
        raw = pressKeys(liveEngine, 18, 20); // 6 R/S
        assertEquals(36.0, parseDisplayDouble(raw), 1e-6);
        raw = pressKeys(liveEngine, 34, 37, 17); // RCL . 5
        assertEquals(6.0, parseDisplayDouble(raw), 1e-6);

        // Also test X = 0 branch -> jumps to step 006 and returns 9
        raw = pressKeys(liveEngine, 36, 20); // 0 R/S
        assertEquals(9.0, parseDisplayDouble(raw), 1e-6);

        // Round-trip reload
        assertEquals(6, ProgramSerializer.loadInto12CP(liveEngine, saved.content));

        // Verify direct register (STO 2) and register arithmetic (STO + 2) round-trip on 12CP
        String regArithProg = "001- 44 2\n002- 44 40 2\n003- 45 2\n";
        assertEquals(3, ProgramSerializer.loadInto12CP(liveEngine, regArithProg));
        SaveResult regSaved = ProgramSerializer.saveFrom12CP(liveEngine);
        assertEquals(3, regSaved.stepCount);
        assertTrue(regSaved.content.contains("001- 44 2"));
        assertTrue(regSaved.content.contains("; STO 2"));
        assertTrue(regSaved.content.contains("002- 44 40 2"));
        assertTrue(regSaved.content.contains("; STO + 2"));
        raw = pressKeys(liveEngine, 6, 20); // 7 R/S -> R2 = 7 + 7 = 14
        assertEquals(14.0, parseDisplayDouble(raw), 1e-6);
    }

    @Test
    public void testAtomicErrorHandlingLeavesExistingProgramIntact() throws Exception {
        Engine15C engine15 = new Engine15C(state15c.getAbsolutePath(), null);
        engine15.resetCalc();
        engine15.executeCalc();

        String validProg = "001- 36 ; ENTER\n002- 40 ; +\n";
        assertEquals(2, ProgramSerializer.loadInto15C(engine15, validProg));

        // 1. Non-programmable ON key (41) on line 2
        try {
            ProgramSerializer.loadInto15C(engine15, "001- 1\n002- 41\n");
            fail("Expected ProgramLoadException for keycode 41");
        } catch (ProgramLoadException e) {
            assertEquals(2, e.lineNumber);
        }

        // 2. Incomplete prefix instruction (lone STO = 44) on line 1
        try {
            ProgramSerializer.loadInto15C(engine15, "001- 44\n");
            fail("Expected ProgramLoadException for incomplete STO");
        } catch (ProgramLoadException e) {
            assertEquals(1, e.lineNumber);
        }

        // 3. Invalid token on line 3
        try {
            ProgramSerializer.loadInto15C(engine15, "; comment\n001- 2\n002- ABC\n");
            fail("Expected ProgramLoadException for invalid token");
        } catch (ProgramLoadException e) {
            assertEquals(3, e.lineNumber);
        }

        // Verify original 2-step program (ENTER, +) is still intact: 15 -> 30
        SaveResult stillIntact = ProgramSerializer.saveFrom15C(engine15);
        assertEquals(2, stillIntact.stepCount);
        String raw = pressKeys(engine15, 26, 17, 20); // 1 5 R/S
        assertEquals(30.0, parseDisplayDouble(raw), 1e-6);
    }

    @Test
    public void testClearProgramViaAllowEmptyPreservesRegisters() throws Exception {
        // 15C: load program, store R3 = 77, then clear via allowEmpty = true
        Engine15C engine15 = new Engine15C(state15c.getAbsolutePath(), null);
        engine15.resetCalc();
        engine15.executeCalc();
        pressKeys(engine15, 6, 6, 33, 28); // 77 STO 3
        assertEquals(2, ProgramSerializer.loadInto15C(engine15, "001- 36\n002- 40\n"));
        assertEquals(0, ProgramSerializer.loadInto15C(engine15, "; Mode: 15C\n", true));
        assertEquals(0, ProgramSerializer.saveFrom15C(engine15).stepCount);
        assertEquals(77.0, parseDisplayDouble(pressKeys(engine15, 34, 28)), 1e-6);

        // 12CP: load program, store R3 = 88, then clear via allowEmpty = true
        Engine12CP engine = new Engine12CP(state12cp.getAbsolutePath(), null);
        engine.resetCalc();
        engine.executeCalc();
        pressKeys(engine, 7, 7, 33, 28); // 88 STO 3
        assertEquals(2, ProgramSerializer.loadInto12CP(engine, "001- 36\n002- 40\n"));
        assertEquals(0, ProgramSerializer.loadInto12CP(engine, "; Mode: 12CP\n", true));
        assertEquals(0, ProgramSerializer.saveFrom12CP(engine).stepCount);
        assertEquals(88.0, parseDisplayDouble(pressKeys(engine, 34, 28)), 1e-6);
    }

    @Test
    public void testStateFileFacadeAndInstructionCounting() throws Exception {
        assertEquals(0, ProgramSerializer.countInstructionLines(null));
        assertEquals(0, ProgramSerializer.countInstructionLines(""));
        assertEquals(
                0,
                ProgramSerializer.countInstructionLines(
                        "\uFEFF; Mode: 15C\n; header comment\n000-\n00-   ; top\n"));
        assertEquals(
                3,
                ProgramSerializer.countInstructionLines(
                        "; Mode: 12C\n00-\n01- 36 ; ENTER\n40 ; +\n03: 43,33,00\n"));

        // Persist initial state with R1 = 42 across 12C, 12CP, and 15C
        Engine12C engine12 = new Engine12C(state12c.getAbsolutePath(), null);
        engine12.resetCalc();
        engine12.executeCalc();
        pressKeys(engine12, 16, 27, 33, 26); // 42 STO 1
        engine12.saveCalcData();

        Engine12CP engine12cp = new Engine12CP(state12cp.getAbsolutePath(), null);
        engine12cp.resetCalc();
        engine12cp.executeCalc();
        pressKeys(engine12cp, 16, 27, 33, 26); // 42 STO 1
        engine12cp.saveCalcData();

        Engine15C engine15 = new Engine15C(state15c.getAbsolutePath(), null);
        engine15.resetCalc();
        engine15.executeCalc();
        pressKeys(engine15, 16, 27, 33, 26); // 42 STO 1
        engine15.saveCalcData();

        Engine16C engine16 = new Engine16C(state16c.getAbsolutePath(), null);
        engine16.resetCalc();
        engine16.executeCalc();
        pressKeys(engine16, 16, 27, 33, 26); // 0x42 STO 1
        engine16.saveCalcData();

        String doubleProg = "36 ; ENTER\n40 ; +\n";
        for (Mode mode : Mode.values()) {
            String path;
            if (mode == Mode.CC_12C) {
                path = state12c.getAbsolutePath();
            } else if (mode == Mode.CC_12CP) {
                path = state12cp.getAbsolutePath();
            } else if (mode == Mode.CC_16C) {
                path = state16c.getAbsolutePath();
            } else {
                path = state15c.getAbsolutePath();
            }
            assertEquals(0, ProgramSerializer.exportFromStateFile(mode, path).stepCount);

            SaveResult saved = ProgramSerializer.saveToStateFile(mode, path, doubleProg, false);
            assertEquals(2, saved.stepCount);
            assertTrue(saved.content.startsWith("; Mode: " + mode.headerLabel + "\n"));

            SaveResult exported = ProgramSerializer.exportFromStateFile(mode, path);
            assertEquals(saved.content, exported.content);

            // Failed saveToStateFile leaves on-disk program untouched
            try {
                ProgramSerializer.saveToStateFile(mode, path, "01- 41\n", false);
                fail("Expected ProgramLoadException");
            } catch (ProgramLoadException e) {
                assertEquals(1, e.lineNumber);
            }
            assertEquals(2, ProgramSerializer.exportFromStateFile(mode, path).stepCount);
        }

        // Verify R1 == 42 survived state-file program writes on all 3 engines
        engine12.restoreCalcData();
        assertEquals(42.0, parseDisplayDouble(pressKeys(engine12, 34, 26)), 1e-6);

        engine12cp.restoreCalcData();
        assertEquals(42.0, parseDisplayDouble(pressKeys(engine12cp, 34, 26)), 1e-6);

        engine15.restoreCalcData();
        assertEquals(42.0, parseDisplayDouble(pressKeys(engine15, 34, 26)), 1e-6);

        engine16.restoreCalcData();
        assertTrue(pressKeys(engine16, 34, 26).contains("42 h"));
    }

    @Test
    public void testFlexibleGtoTargetExpansionAndBounds() throws Exception {
        // 1-digit and 3-digit GTO targets load into 12C (up to 99)
        Engine12C engine12 = new Engine12C(state12c.getAbsolutePath(), null);
        engine12.resetCalc();
        engine12.executeCalc();
        String gto12c =
                "01- 43,35\n"
                + "02- 43,33,5\n"     // 1-digit target
                + "03- 2\n"
                + "04- 43,33,000\n"   // 3-digit 12CP-style target
                + "05- 8\n";
        assertEquals(5, ProgramSerializer.loadInto12C(engine12, gto12c));
        assertEquals(8.0, parseDisplayDouble(pressKeys(engine12, 36, 20)), 1e-6); // 0 R/S -> 8

        try {
            ProgramSerializer.loadInto12C(engine12, "01- 43,33,100\n");
            fail("Expected ProgramLoadException for GTO > 99 on 12C");
        } catch (ProgramLoadException e) {
            assertEquals(1, e.lineNumber);
        }

        // 1-digit and 2-digit GTO targets load into 12CP (up to 399)
        Engine12CP engine = new Engine12CP(state12cp.getAbsolutePath(), null);
        engine.resetCalc();
        engine.executeCalc();
        String gto12cp =
                "001- 43,35\n"
                + "002- 43,33,5\n"    // 1-digit target
                + "003- 2\n"
                + "004- 43,33,00\n"   // 2-digit 12C-style target
                + "005- 9\n";
        assertEquals(5, ProgramSerializer.loadInto12CP(engine, gto12cp));
        assertEquals(9.0, parseDisplayDouble(pressKeys(engine, 36, 20)), 1e-6); // 0 R/S -> 9

        try {
            ProgramSerializer.loadInto12CP(engine, "001- 43,33,400\n");
            fail("Expected ProgramLoadException for GTO > 399 on 12CP");
        } catch (ProgramLoadException e) {
            assertEquals(1, e.lineNumber);
        }
    }
}
