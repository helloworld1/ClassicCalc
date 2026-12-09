package org.liberty.android.classiccalc.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.liberty.android.classiccalc.engine.cc12c.Engine12C;

/**
 * Serializes, parses, and formats HP Voyager keystroke programs in human-readable {@code .txt}
 * format across CC 12C, CC 12C Platinum, CC 15C, and CC 16C engines.
 *
 * <p>Example listing:
 * <pre>
 * ; Mode: 15C
 * 001- 42,21,11 ; f LBL A
 * 002- 44 0     ; STO 0
 * 003- 1        ; 1
 * </pre>
 */
public final class ProgramSerializer {

    /**
     * Metadata for each supported Voyager calculator mode.
     */
    public enum Mode {
        CC_12C("12C", 99, "%02d- ", "43,33,00"),
        CC_12CP("12CP", 399, "%03d- ", "43,33,000"),
        CC_15C("15C", 448, "%03d- ", null),
        CC_16C("16C", 203, "%03d- ", null);

        public final String headerLabel;
        public final int maxSteps;
        final String stepPrefixFormat;
        final String trailingFillerCode;

        Mode(String headerLabel, int maxSteps, String stepPrefixFormat, String trailingFillerCode) {
            this.headerLabel = headerLabel;
            this.maxSteps = maxSteps;
            this.stepPrefixFormat = stepPrefixFormat;
            this.trailingFillerCode = trailingFillerCode;
        }
    }

    /**
     * Checked exception thrown when a program listing fails syntax or calculator step validation,
     * carrying the 1-based source line number when applicable.
     */
    public static final class ProgramLoadException extends Exception {
        public final int lineNumber;

        public ProgramLoadException(int lineNumber, String message) {
            super(lineNumber > 0 ? ("Line " + lineNumber + ": " + message) : message);
            this.lineNumber = lineNumber;
        }
    }

    /**
     * Formatted {@code .txt} program listing and its active step count.
     */
    public static final class SaveResult {
        public final String content;
        public final int stepCount;

        SaveResult(String content, int stepCount) {
            this.content = content;
            this.stepCount = stepCount;
        }
    }

    private static final Pattern HEADER_MODE_PATTERN =
            Pattern.compile("^\\s*;\\s*mode\\s*:\\s*(.+?)\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern STEP_PREFIX_PATTERN =
            Pattern.compile("^\\s*(\\d{1,4})\\s*[-:]\\s*(.*)$");
    private static final Pattern LCD_STEP_PATTERN =
            Pattern.compile("^\\s*(\\d{2,3})[-,](.*)$");
    private static final Pattern DOT_AFTER_CODE_PATTERN =
            Pattern.compile("([0-9A-Fa-f])\\.\\s*([0-9A-Fa-f])");

    private static final int MAX_STEP_SCAN = 500;
    private static final int STATUS_LEN = 11;
    private static final int INDICATOR_USER = 2;
    private static final int INDICATOR_PRGM = 10;

    // Voyager row-column keycode constants used in control sequences and parsing
    private static final int VOYAGER_ON = 41;
    private static final int VOYAGER_G = 43;
    private static final int VOYAGER_RDN_GTO = 33;
    private static final int VOYAGER_DOT = 48;

    // NutEmulator internal key indices (CC 12C, CC 15C, CC 16C)
    private static final int NUT_KEY_R2C1_15C_SST_16C_GSB = 10;
    private static final int NUT_KEY_RS = 20;
    private static final int NUT_KEY_R3C2_12C_16C_SST_15C_GSB = 21;
    private static final int NUT_KEY_RDN = 22;
    private static final int NUT_KEY_CLX = 24;
    private static final int NUT_KEY_F = 31;
    private static final int NUT_KEY_G = 32;
    private static final int NUT_KEY_15C_USER = 34;

    // CalcEngine internal key indices (CC 12C Platinum)
    private static final int CP_KEY_RS = 12;
    private static final int CP_KEY_SST = 16;
    private static final int CP_KEY_F = 17;
    private static final int CP_KEY_RDN = 20;
    private static final int CP_KEY_CLX = 28;

    // Voyager keycode (0..49) -> NutEmulator key index (-1 = invalid / non-programmable)
    private static final int[] NUT_KEY_BY_VOYAGER_CODE = new int[50];
    // Voyager keycode (0..49) -> CalcEngine (12CP) key index (-1 = invalid / non-programmable)
    private static final int[] CP_KEY_BY_VOYAGER_CODE = new int[50];

    static {
        Arrays.fill(NUT_KEY_BY_VOYAGER_CODE, -1);
        Arrays.fill(CP_KEY_BY_VOYAGER_CODE, -1);

        // Digits 0..9
        int[] nutDigits = {36, 26, 27, 28, 16, 17, 18, 6, 7, 8};
        int[] cpDigits = {37, 36, 40, 44, 35, 39, 43, 34, 38, 42};
        for (int d = 0; d <= 9; d++) {
            NUT_KEY_BY_VOYAGER_CODE[d] = nutDigits[d];
            CP_KEY_BY_VOYAGER_CODE[d] = cpDigits[d];
        }

        // Row 1: 10 (÷), 11..16 (cols 1..6)
        int[] nutRow1 = {9, 0, 1, 2, 3, 4, 5};
        int[] cpRow1 = {46, 10, 14, 18, 22, 26, 30};
        for (int i = 0; i <= 6; i++) {
            NUT_KEY_BY_VOYAGER_CODE[10 + i] = nutRow1[i];
            CP_KEY_BY_VOYAGER_CODE[10 + i] = cpRow1[i];
        }

        // Row 2: 20 (×), 21..26 (cols 1..6)
        int[] nutRow2 = {19, 10, 11, 12, 13, 14, 15};
        int[] cpRow2 = {47, 11, 15, 19, 23, 27, 31};
        for (int i = 0; i <= 6; i++) {
            NUT_KEY_BY_VOYAGER_CODE[20 + i] = nutRow2[i];
            CP_KEY_BY_VOYAGER_CODE[20 + i] = cpRow2[i];
        }

        // Row 3: 30 (-), 31..36 (cols 1..6)
        int[] nutRow3 = {29, 20, 21, 22, 23, 24, 25};
        int[] cpRow3 = {48, 12, 16, 20, 24, 28, 32};
        for (int i = 0; i <= 6; i++) {
            NUT_KEY_BY_VOYAGER_CODE[30 + i] = nutRow3[i];
            CP_KEY_BY_VOYAGER_CODE[30 + i] = cpRow3[i];
        }

        // Row 4: 40 (+), 42 (f), 43 (g), 44 (STO), 45 (RCL), 48 (.), 49 (Σ+); 41 (ON) stays -1
        NUT_KEY_BY_VOYAGER_CODE[40] = 39;
        NUT_KEY_BY_VOYAGER_CODE[42] = 31;
        NUT_KEY_BY_VOYAGER_CODE[43] = 32;
        NUT_KEY_BY_VOYAGER_CODE[44] = 33;
        NUT_KEY_BY_VOYAGER_CODE[45] = 34;
        NUT_KEY_BY_VOYAGER_CODE[48] = 37;
        NUT_KEY_BY_VOYAGER_CODE[49] = 38;

        CP_KEY_BY_VOYAGER_CODE[40] = 49;
        CP_KEY_BY_VOYAGER_CODE[42] = 17;
        CP_KEY_BY_VOYAGER_CODE[43] = 21;
        CP_KEY_BY_VOYAGER_CODE[44] = 25;
        CP_KEY_BY_VOYAGER_CODE[45] = 29;
        CP_KEY_BY_VOYAGER_CODE[48] = 41;
        CP_KEY_BY_VOYAGER_CODE[49] = 45;
    }

    private ProgramSerializer() {}

    // -------------------------------------------------------------------------
    // State-File Façade APIs (used by ProgramEditorActivity)
    // -------------------------------------------------------------------------

    /**
     * Reads a persisted calculator state file and exports its in-memory program as a formatted
     * {@code .txt} listing without modifying the state file.
     */
    public static SaveResult exportFromStateFile(Mode mode, String stateFilePath) {
        if (mode == Mode.CC_12CP) {
            CalcEngine engine = new CalcEngine(null, stateFilePath);
            engine.restoreCalcData();
            return saveFrom12CP(engine);
        }
        VoyagerEngine engine = createVoyagerEngine(mode, stateFilePath);
        engine.restoreCalcData();
        return saveFromVoyager(engine, mode);
    }

    /**
     * Atomically validates and writes {@code programText} into the calculator state file for
     * {@code mode}, preserving stack, storage, and financial registers, and returns the resulting
     * normalized program listing.
     */
    public static SaveResult saveToStateFile(
            Mode mode, String stateFilePath, String programText, boolean allowEmpty)
            throws ProgramLoadException {
        if (mode == Mode.CC_12CP) {
            CalcEngine engine = new CalcEngine(null, stateFilePath);
            engine.restoreCalcData();
            loadInto12CP(engine, programText, allowEmpty);
            engine.saveCalcData();
            return saveFrom12CP(engine);
        }
        VoyagerEngine engine = createVoyagerEngine(mode, stateFilePath);
        engine.restoreCalcData();
        loadIntoVoyager(engine, mode, programText, allowEmpty);
        engine.saveCalcData();
        return saveFromVoyager(engine, mode);
    }

    /**
     * Counts the number of non-comment, non-top-of-program ({@code 000-}) instruction lines in
     * {@code text} without mutating any calculator engine.
     */
    public static int countInstructionLines(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        String cleanedText = text.startsWith("\uFEFF") ? text.substring(1) : text;
        String[] rawLines = cleanedText.split("\\r?\\n");
        int count = 0;
        for (String rawLine : rawLines) {
            String line = stripComment(rawLine);
            if (line.isEmpty()) {
                continue;
            }
            Matcher prefixMatcher = STEP_PREFIX_PATTERN.matcher(line);
            if (prefixMatcher.matches()) {
                String rest = prefixMatcher.group(2).trim();
                if (rest.isEmpty()) {
                    continue;
                }
            }
            count++;
        }
        return count;
    }

    /**
     * Extracts the optional {@code ; Mode: ...} header from leading comment lines, or {@code null}
     * if no recognized mode header is present.
     */
    public static Mode parseHeaderMode(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        String[] lines = text.split("\\r?\\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (!trimmed.startsWith(";")) {
                break;
            }
            Matcher matcher = HEADER_MODE_PATTERN.matcher(trimmed);
            if (matcher.matches()) {
                String normalized = matcher.group(1)
                        .trim()
                        .toUpperCase(Locale.US)
                        .replace('_', ' ')
                        .replace('-', ' ')
                        .replaceAll("\\s+", " ");
                if (normalized.equals("12C")
                        || normalized.equals("CC 12C")
                        || normalized.equals("HP 12C")) {
                    return Mode.CC_12C;
                }
                if (normalized.equals("12CP")
                        || normalized.equals("12C PLATINUM")
                        || normalized.equals("CC 12CP")
                        || normalized.equals("CC 12C PLATINUM")
                        || normalized.equals("HP 12CP")
                        || normalized.equals("HP 12C PLATINUM")) {
                    return Mode.CC_12CP;
                }
                if (normalized.equals("15C")
                        || normalized.equals("CC 15C")
                        || normalized.equals("HP 15C")) {
                    return Mode.CC_15C;
                }
                if (normalized.equals("16C")
                        || normalized.equals("CC 16C")
                        || normalized.equals("HP 16C")) {
                    return Mode.CC_16C;
                }
            }
        }
        return null;
    }

    // -------------------------------------------------------------------------
    // Direct Engine Save & Load APIs
    // -------------------------------------------------------------------------

    /**
     * Exports the current program from a {@link NutEmulator} (CC 15C or CC 16C) without mutating
     * the live emulator's state.
     */
    public static SaveResult saveFromNut(NutEmulator emulator) {
        return saveFromVoyager(emulator, nutModelToMode(emulator.getModel()));
    }

    /**
     * Exports the current program from an {@link Engine12C} (CC 12C) without mutating the live
     * engine's state.
     */
    public static SaveResult saveFrom12C(Engine12C engine) {
        return saveFromVoyager(engine, Mode.CC_12C);
    }

    private static SaveResult saveFromVoyager(VoyagerEngine engine, Mode mode) {
        byte[] snapshot = engine.exportStateBytes();

        VoyagerEngine temp = createVoyagerEngine(mode, null);
        temp.setTemporaryDisplayDelayMs(0L);
        String raw = temp.importStateBytes(snapshot);

        // Exit PRGM mode if active so we can normalize RUN-mode state cleanly.
        if (isIndicatorSet(raw, INDICATOR_PRGM)) {
            raw = togglePrgmVoyager(temp, mode);
        }
        if (isErrorDisplay(getDigits(raw))) {
            raw = pressVoyagerKey(temp, NUT_KEY_CLX);
        }
        if (isRunDisplayCommaRadix(getDigits(raw))) {
            temp.swapDecimalSep();
        }

        // Move PC to step 000 / 00 in RUN mode, then enter PRGM mode to scan all steps via SST.
        moveVoyagerPcToZeroInRun(temp, mode);
        togglePrgmVoyager(temp, mode);

        List<String> rawKeycodeLines = new ArrayList<>();
        int sstKey = (mode == Mode.CC_15C)
                ? NUT_KEY_R2C1_15C_SST_16C_GSB
                : NUT_KEY_R3C2_12C_16C_SST_15C_GSB;
        for (int i = 0; i < MAX_STEP_SCAN; i++) {
            raw = pressVoyagerKey(temp, sstKey);
            if (!appendStepFromLcd(getDigits(raw), mode, rawKeycodeLines)) {
                break;
            }
        }

        trimTrailingFiller(rawKeycodeLines, mode.trailingFillerCode);
        return formatProgramListing(mode, rawKeycodeLines);
    }

    /**
     * Exports the current program from a {@link CalcEngine} (CC 12C Platinum) without
     * mutating the live engine's state.
     */
    public static SaveResult saveFrom12CP(CalcEngine engine) {
        byte[] snapshot = engine.exportStateBytes();

        CalcEngine temp = new CalcEngine(null, null);
        temp.resetCalc();
        String raw = temp.importStateBytes(snapshot);

        if (isIndicatorSet(raw, INDICATOR_PRGM)) {
            raw = press12CPKeys(temp, CP_KEY_F, CP_KEY_RS);
        }
        if (isErrorDisplay(getDigits(raw))) {
            press12CPKeys(temp, CP_KEY_CLX);
        }
        if (temp.isCommaDecimalSep()) {
            temp.swapDecimalSep();
        }

        // Reset PC to 000 in RUN mode via f PRGM, then enter PRGM mode via f P/R.
        press12CPKeys(temp, CP_KEY_F, CP_KEY_RDN);
        press12CPKeys(temp, CP_KEY_F, CP_KEY_RS);

        List<String> rawKeycodeLines = new ArrayList<>();
        for (int i = 0; i < MAX_STEP_SCAN; i++) {
            raw = press12CPKeys(temp, CP_KEY_SST);
            if (!appendStepFromLcd(getDigits(raw), Mode.CC_12CP, rawKeycodeLines)) {
                break;
            }
        }

        trimTrailingFiller(rawKeycodeLines, Mode.CC_12CP.trailingFillerCode);
        return formatProgramListing(Mode.CC_12CP, rawKeycodeLines);
    }

    /**
     * Atomically parses, validates, and loads a non-empty {@code .txt} program into a
     * {@link NutEmulator} (CC 15C or CC 16C).
     */
    public static int loadIntoNut(NutEmulator emulator, String text) throws ProgramLoadException {
        return loadIntoNut(emulator, text, false);
    }

    /**
     * Atomically parses, validates, and loads a {@code .txt} program into a {@link NutEmulator}
     * (CC 15C or CC 16C), replacing the current program while preserving stack, storage, and
     * financial registers. On any error, the emulator state is left completely unchanged.
     */
    public static int loadIntoNut(NutEmulator emulator, String text, boolean allowEmpty)
            throws ProgramLoadException {
        return loadIntoVoyager(emulator, nutModelToMode(emulator.getModel()), text, allowEmpty);
    }

    /**
     * Atomically parses, validates, and loads a non-empty {@code .txt} program into an
     * {@link Engine12C} (CC 12C).
     */
    public static int loadInto12C(Engine12C engine, String text) throws ProgramLoadException {
        return loadInto12C(engine, text, false);
    }

    /**
     * Atomically parses, validates, and loads a {@code .txt} program into an {@link Engine12C}
     * (CC 12C), replacing the current program while preserving stack, storage, and financial
     * registers. On any error, the engine state is left completely unchanged.
     */
    public static int loadInto12C(Engine12C engine, String text, boolean allowEmpty)
            throws ProgramLoadException {
        return loadIntoVoyager(engine, Mode.CC_12C, text, allowEmpty);
    }

    private static int loadIntoVoyager(
            VoyagerEngine engine, Mode mode, String text, boolean allowEmpty)
            throws ProgramLoadException {
        List<ParsedLine> parsedLines = validateLineCount(parseProgramText(text, mode), mode, allowEmpty);

        byte[] snapshot = engine.exportStateBytes();
        VoyagerEngine temp = createVoyagerEngine(mode, null);
        temp.setTemporaryDisplayDelayMs(0L);
        String raw = temp.importStateBytes(snapshot);

        if (isIndicatorSet(raw, INDICATOR_PRGM)) {
            raw = togglePrgmVoyager(temp, mode);
        }
        if (isErrorDisplay(getDigits(raw))) {
            raw = pressVoyagerKey(temp, NUT_KEY_CLX);
        }

        boolean wasComma = isRunDisplayCommaRadix(getDigits(raw));
        if (wasComma) {
            raw = temp.swapDecimalSep();
        }

        // On 15C, temporarily disable USER mode while entering raw keycodes so A-E aren't shifted.
        boolean wasUserMode = (mode == Mode.CC_15C) && isIndicatorSet(raw, INDICATOR_USER);
        if (wasUserMode) {
            pressVoyagerKeys(temp, NUT_KEY_F, NUT_KEY_15C_USER);
        }

        // Enter PRGM mode and clear existing program (f CLEAR PRGM)
        togglePrgmVoyager(temp, mode);
        pressVoyagerKeys(temp, NUT_KEY_F, NUT_KEY_RDN);

        for (int idx = 0; idx < parsedLines.size(); idx++) {
            ParsedLine stepLine = parsedLines.get(idx);
            for (int voyagerCode : stepLine.expandedKeycodes) {
                int nutKey = lookupEngineKey(NUT_KEY_BY_VOYAGER_CODE, voyagerCode, stepLine.lineNumber);
                raw = pressVoyagerKey(temp, nutKey);
            }
            verifyRecordedStep(getDigits(raw), idx + 1, stepLine.lineNumber);
        }

        // Exit back to RUN mode, then reset PC to 000 / 00 without modifying stack or program.
        raw = togglePrgmVoyager(temp, mode);
        raw = moveVoyagerPcToZeroInRun(temp, mode);

        if (wasUserMode && !isIndicatorSet(raw, INDICATOR_USER)) {
            pressVoyagerKeys(temp, NUT_KEY_F, NUT_KEY_15C_USER);
        }
        if (wasComma) {
            temp.swapDecimalSep();
        }

        engine.importStateBytes(temp.exportStateBytes());
        return parsedLines.size();
    }

    /**
     * Atomically parses, validates, and loads a non-empty {@code .txt} program into a
     * {@link CalcEngine} (CC 12C Platinum).
     */
    public static int loadInto12CP(CalcEngine engine, String text) throws ProgramLoadException {
        return loadInto12CP(engine, text, false);
    }

    /**
     * Atomically parses, validates, and loads a {@code .txt} program into a {@link CalcEngine}
     * (CC 12C Platinum), replacing the current program while preserving stack, storage, and
     * financial registers. On any error, the engine state is left completely unchanged.
     */
    public static int loadInto12CP(CalcEngine engine, String text, boolean allowEmpty)
            throws ProgramLoadException {
        List<ParsedLine> parsedLines =
                validateLineCount(parseProgramText(text, Mode.CC_12CP), Mode.CC_12CP, allowEmpty);

        byte[] snapshot = engine.exportStateBytes();
        CalcEngine temp = new CalcEngine(null, null);
        temp.resetCalc();
        String raw = temp.importStateBytes(snapshot);

        if (isIndicatorSet(raw, INDICATOR_PRGM)) {
            raw = press12CPKeys(temp, CP_KEY_F, CP_KEY_RS);
        }
        if (isErrorDisplay(getDigits(raw))) {
            press12CPKeys(temp, CP_KEY_CLX);
        }

        boolean wasComma = temp.isCommaDecimalSep();
        if (wasComma) {
            temp.swapDecimalSep();
        }

        // Enter PRGM mode (f P/R) and clear program memory (f CLEAR PRGM)
        press12CPKeys(temp, CP_KEY_F, CP_KEY_RS);
        press12CPKeys(temp, CP_KEY_F, CP_KEY_RDN);

        for (int idx = 0; idx < parsedLines.size(); idx++) {
            ParsedLine stepLine = parsedLines.get(idx);
            for (int voyagerCode : stepLine.expandedKeycodes) {
                int cpKey = lookupEngineKey(CP_KEY_BY_VOYAGER_CODE, voyagerCode, stepLine.lineNumber);
                raw = press12CPKeys(temp, cpKey);
            }
            verifyRecordedStep(getDigits(raw), idx + 1, stepLine.lineNumber);
        }

        // Exit PRGM mode via f P/R (resets currpos to 0 and restores X display)
        press12CPKeys(temp, CP_KEY_F, CP_KEY_RS);
        if (wasComma) {
            temp.swapDecimalSep();
        }

        engine.importStateBytes(temp.exportStateBytes());
        return parsedLines.size();
    }

    // -------------------------------------------------------------------------
    // Parsing, Validation & Keycode Mapping
    // -------------------------------------------------------------------------

    private static final class ParsedLine {
        final int lineNumber;
        final List<Integer> expandedKeycodes;

        ParsedLine(int lineNumber, List<Integer> expandedKeycodes) {
            this.lineNumber = lineNumber;
            this.expandedKeycodes = expandedKeycodes;
        }
    }

    private static List<ParsedLine> validateLineCount(
            List<ParsedLine> parsedLines, Mode mode, boolean allowEmpty)
            throws ProgramLoadException {
        if (parsedLines.isEmpty() && !allowEmpty) {
            throw new ProgramLoadException(0, "No program steps found in file.");
        }
        if (parsedLines.size() > mode.maxSteps) {
            throw new ProgramLoadException(
                    parsedLines.get(mode.maxSteps).lineNumber,
                    "Program exceeds " + mode.headerLabel + " maximum of " + mode.maxSteps + " steps.");
        }
        return parsedLines;
    }

    private static void verifyRecordedStep(String lcdDigits, int expectedStep, int lineNumber)
            throws ProgramLoadException {
        if (isErrorDisplay(lcdDigits)) {
            throw new ProgramLoadException(
                    lineNumber,
                    "Calculator rejected instruction (out of program memory or invalid operand).");
        }
        Matcher m = LCD_STEP_PATTERN.matcher(lcdDigits);
        if (!m.matches()) {
            throw new ProgramLoadException(
                    lineNumber, "Instruction did not record a valid program step.");
        }
        int actualStep = Integer.parseInt(m.group(1));
        if (actualStep != expectedStep) {
            throw new ProgramLoadException(
                    lineNumber,
                    actualStep < expectedStep
                            ? "Incomplete or invalid instruction (expected step "
                                    + expectedStep + ", stayed at " + actualStep + ")."
                            : "Multiple instructions on one line (expected 1 step per line).");
        }
    }

    static List<ParsedLine> parseProgramText(String text, Mode mode) throws ProgramLoadException {
        if (text == null) {
            throw new ProgramLoadException(0, "Program file is empty.");
        }
        String cleanedText = text.startsWith("\uFEFF") ? text.substring(1) : text;
        String[] rawLines = cleanedText.split("\\r?\\n");
        List<ParsedLine> result = new ArrayList<>();

        for (int i = 0; i < rawLines.length; i++) {
            int lineNum = i + 1;
            String line = stripComment(rawLines[i]);
            if (line.isEmpty()) {
                continue;
            }

            Matcher prefixMatcher = STEP_PREFIX_PATTERN.matcher(line);
            if (prefixMatcher.matches()) {
                int stepPrefixVal;
                try {
                    stepPrefixVal = Integer.parseInt(prefixMatcher.group(1));
                } catch (NumberFormatException e) {
                    throw new ProgramLoadException(lineNum, "Invalid step prefix.");
                }
                String rest = prefixMatcher.group(2).trim();
                if (rest.isEmpty()) {
                    if (stepPrefixVal == 0) {
                        // Ignore top-of-program "000-" / "00-" line
                        continue;
                    }
                    throw new ProgramLoadException(lineNum, "Missing keycodes after step prefix.");
                }
                line = rest;
            }

            // Convert Nut LCD "42,21. 0" / "42,21.0" dot-after-code notation to "42,21,.0"
            line = DOT_AFTER_CODE_PATTERN.matcher(line).replaceAll("$1,.$2");
            line = line.replaceAll("(\\d)\\.$", "$1,48");

            String[] rawTokens = line.split("[,\\s]+");
            List<String> tokens = new ArrayList<>(rawTokens.length);
            for (String t : rawTokens) {
                if (!t.isEmpty()) {
                    tokens.add(t);
                }
            }
            if (tokens.isEmpty()) {
                continue;
            }

            result.add(new ParsedLine(lineNum, expandTokensForMode(tokens, mode, lineNum)));
        }
        return result;
    }

    private static String stripComment(String rawLine) {
        int commentIdx = rawLine.indexOf(';');
        String withoutComment = commentIdx >= 0 ? rawLine.substring(0, commentIdx) : rawLine;
        return withoutComment.trim();
    }

    private static List<Integer> expandTokensForMode(
            List<String> tokens, Mode mode, int lineNum) throws ProgramLoadException {
        List<Integer> codes = new ArrayList<>(tokens.size() + 2);

        // Expand 12C / 12CP merged GTO step targets: "43, 33, 05" or "43, 33, 025" (or "43, 33, 5")
        if ((mode == Mode.CC_12C || mode == Mode.CC_12CP)
                && tokens.size() == 3
                && isTokenCode(tokens.get(0), VOYAGER_G)
                && isTokenCode(tokens.get(1), VOYAGER_RDN_GTO)
                && tokens.get(2).matches("^\\d{1,3}$")) {
            int targetStep = Integer.parseInt(tokens.get(2));
            if (targetStep > mode.maxSteps) {
                throw new ProgramLoadException(
                        lineNum,
                        "GTO target '" + tokens.get(2) + "' exceeds "
                                + mode.maxSteps + " for " + mode.headerLabel + ".");
            }
            codes.add(VOYAGER_G);
            codes.add(VOYAGER_RDN_GTO);
            if (mode == Mode.CC_12CP) {
                codes.add(targetStep / 100);
            }
            codes.add((targetStep / 10) % 10);
            codes.add(targetStep % 10);
            return codes;
        }

        for (String token : tokens) {
            if (token.equals(".")) {
                codes.add(VOYAGER_DOT);
                continue;
            }
            if (token.matches("^\\.(\\d)$")) {
                codes.add(VOYAGER_DOT);
                codes.add(token.charAt(1) - '0');
                continue;
            }
            if (mode == Mode.CC_16C) {
                if (token.matches("^\\.([A-Fa-f])$")) {
                    codes.add(VOYAGER_DOT);
                    codes.add(hexLetterToVoyagerCode(token.charAt(1)));
                    continue;
                }
                if (token.matches("^[A-Fa-f]$")) {
                    codes.add(hexLetterToVoyagerCode(token.charAt(0)));
                    continue;
                }
            }
            if (!token.matches("^\\d{1,2}$")) {
                throw new ProgramLoadException(lineNum, "Invalid keycode '" + token + "'.");
            }
            int code = Integer.parseInt(token);
            if (code == VOYAGER_ON) {
                throw new ProgramLoadException(lineNum, "Keycode 41 (ON) is not programmable.");
            }
            if (code < 0 || code >= NUT_KEY_BY_VOYAGER_CODE.length
                    || NUT_KEY_BY_VOYAGER_CODE[code] < 0) {
                throw new ProgramLoadException(lineNum, "Invalid keycode '" + token + "'.");
            }
            codes.add(code);
        }
        return codes;
    }

    private static int hexLetterToVoyagerCode(char ch) {
        char upper = Character.toUpperCase(ch);
        return 11 + (upper - 'A');
    }

    private static boolean isTokenCode(String token, int expected) {
        return token.matches("^\\d{1,2}$") && Integer.parseInt(token) == expected;
    }

    private static int lookupEngineKey(int[] keyTable, int voyagerCode, int lineNum)
            throws ProgramLoadException {
        if (voyagerCode < 0 || voyagerCode >= keyTable.length || keyTable[voyagerCode] < 0) {
            throw new ProgramLoadException(lineNum, "Unsupported keycode '" + voyagerCode + "'.");
        }
        return keyTable[voyagerCode];
    }

    // -------------------------------------------------------------------------
    // Formatting & Mnemonic Comment Generation
    // -------------------------------------------------------------------------

    private static boolean appendStepFromLcd(
            String lcdDigits, Mode mode, List<String> rawKeycodeLines) {
        Matcher m = LCD_STEP_PATTERN.matcher(lcdDigits);
        if (!m.matches()) {
            return false;
        }
        int stepNum = Integer.parseInt(m.group(1));
        if (stepNum == 0) {
            return false;
        }
        rawKeycodeLines.add(normalizeLcdKeycodes(m.group(2), mode));
        return true;
    }

    private static String normalizeLcdKeycodes(String rawCodes, Mode mode) {
        String s = rawCodes.trim();
        // Convert Nut LCD "42,21. 0" -> "42,21,.0" and trailing "42,45." -> "42,45,48"
        s = DOT_AFTER_CODE_PATTERN.matcher(s).replaceAll("$1,.$2");
        s = s.replaceAll("(\\d)\\.$", "$1,48");
        if (s.contains(",")) {
            String[] parts = s.split(",");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) {
                    sb.append(',');
                }
                sb.append(parts[i].trim().replaceAll("\\s+", " "));
            }
            s = sb.toString();
        } else {
            s = s.replaceAll("\\s+", " ");
        }
        // On 16C, 7-segment hex digits 'b' and 'd' decode lowercase; normalize hex tokens to A-F
        if (mode == Mode.CC_16C) {
            s = uppercase16CHexTokens(s);
        }
        // On 12C, GTO displays as "43,33 nn" (space before target); normalize to "43,33,nn"
        if (mode == Mode.CC_12C && s.matches("^43,33 (\\d{2})$")) {
            s = "43,33," + s.substring(6);
        }
        // On 12CP, "44 48 5" / "45 48 5" is STO/RCL .5; normalize to "44 .5" / "45 .5"
        if (mode == Mode.CC_12CP && s.matches("^(44|45) 48 (\\d)$")) {
            s = s.substring(0, 2) + " ." + s.charAt(s.length() - 1);
        }
        return s;
    }

    private static String uppercase16CHexTokens(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        int n = s.length();
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            if (c >= 'a' && c <= 'f') {
                boolean leftBoundary =
                        (i == 0)
                                || s.charAt(i - 1) == ' '
                                || s.charAt(i - 1) == ','
                                || s.charAt(i - 1) == '.';
                boolean rightBoundary =
                        (i + 1 == n) || s.charAt(i + 1) == ' ' || s.charAt(i + 1) == ',';
                if (leftBoundary && rightBoundary) {
                    c = Character.toUpperCase(c);
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    private static void trimTrailingFiller(List<String> lines, String fillerCode) {
        if (fillerCode == null) {
            return;
        }
        while (!lines.isEmpty() && lines.get(lines.size() - 1).equals(fillerCode)) {
            lines.remove(lines.size() - 1);
        }
    }

    private static SaveResult formatProgramListing(Mode mode, List<String> keycodeLines) {
        StringBuilder sb = new StringBuilder();
        sb.append("; Mode: ").append(mode.headerLabel).append('\n');

        int maxCodeLen = 8;
        for (String codes : keycodeLines) {
            if (codes.length() > maxCodeLen) {
                maxCodeLen = codes.length();
            }
        }

        for (int i = 0; i < keycodeLines.size(); i++) {
            String codes = keycodeLines.get(i);
            String mnemonic = describeMnemonic(codes, mode);
            sb.append(String.format(Locale.US, mode.stepPrefixFormat, i + 1));
            sb.append(codes);
            if (!mnemonic.isEmpty()) {
                int pad = (maxCodeLen + 1) - codes.length();
                for (int p = 0; p < pad; p++) {
                    sb.append(' ');
                }
                sb.append("; ").append(mnemonic);
            }
            sb.append('\n');
        }
        return new SaveResult(sb.toString(), keycodeLines.size());
    }

    static String describeMnemonic(String normalizedCodes, Mode mode) {
        String[] tokens = normalizedCodes.trim().split("[,\\s]+");
        if (tokens.length == 0 || tokens[0].isEmpty()) {
            return "";
        }
        if (mode == Mode.CC_15C) {
            return describe15CMnemonic(tokens);
        }
        if (mode == Mode.CC_16C) {
            return describe16CMnemonic(tokens);
        }
        return describe12CMnemonic(tokens, mode == Mode.CC_12CP);
    }

    private static String describe12CMnemonic(String[] tokens, boolean is12CP) {
        if (tokens.length == 3 && tokens[0].equals("43") && tokens[1].equals("33")) {
            return "g GTO " + tokens[2];
        }
        if (tokens[0].equals("44") || tokens[0].equals("45")) {
            String op = tokens[0].equals("44") ? "STO" : "RCL";
            if (tokens.length == 2) {
                return op + " " + format12CRegTarget(tokens[1]);
            }
            if (tokens.length == 3) {
                if (tokens[1].equals("43")) {
                    if (tokens[2].equals("14")) return op + " g CFj";
                    if (tokens[2].equals("15")) return op + " g Nj";
                }
                String arith = arithSymbol(tokens[1]);
                if (arith != null) {
                    return op + " " + arith + " " + format12CRegTarget(tokens[2]);
                }
            }
        }
        if (tokens.length == 2 && tokens[0].equals("42")) {
            return describe12CFShift(tokens[1], is12CP);
        }
        if (tokens.length == 2 && tokens[0].equals("43")) {
            return describe12CGShift(tokens[1], is12CP);
        }
        if (tokens.length == 1) {
            return base12CKeyName(tokens[0]);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < tokens.length; i++) {
            if (i > 0) sb.append(' ');
            sb.append(base12CKeyName(tokens[i]));
        }
        return sb.toString();
    }

    private static String format12CRegTarget(String tok) {
        switch (tok) {
            case "11": return "n";
            case "12": return "i";
            case "13": return "PV";
            case "14": return "PMT";
            case "15": return "FV";
            default: return tok;
        }
    }

    private static String describe12CFShift(String tok, boolean is12CP) {
        if (tok.matches("^\\d$")) {
            return "f " + tok;
        }
        switch (tok) {
            case "11": return "f AMORT";
            case "12": return "f INT";
            case "13": return "f NPV";
            case "14": return "f RND";
            case "15": return "f IRR";
            case "16": return is12CP ? "f RPN" : "f CHS";
            case "21": return "f PRICE";
            case "22": return "f YTM";
            case "23": return "f SL";
            case "24": return "f SOYD";
            case "25": return "f DB";
            case "26": return is12CP ? "f ALG" : "f EEX";
            case "32": return "f CLEAR Σ";
            case "33": return "f CLEAR PRGM";
            case "34": return "f CLEAR FIN";
            case "35": return "f CLEAR REG";
            case "36": return "f PREFIX";
            case "48": return "f .";
            default: return "f " + base12CKeyName(tok);
        }
    }

    private static String describe12CGShift(String tok, boolean is12CP) {
        switch (tok) {
            case "11": return "g 12x";
            case "12": return "g 12÷";
            case "13": return "g CF0";
            case "14": return "g CFj";
            case "15": return "g Nj";
            case "16": return "g DATE";
            case "7": return "g BEG";
            case "8": return "g END";
            case "9": return "g MEM";
            case "20": return is12CP ? "g x^2" : "g ×";
            case "21": return "g SQRT";
            case "22": return "g e^x";
            case "23": return "g LN";
            case "24": return "g FRAC";
            case "25": return "g INTG";
            case "26": return "g ΔDYS";
            case "4": return "g D.MY";
            case "5": return "g M.DY";
            case "6": return "g x̄w";
            case "31": return "g PSE";
            case "32": return "g BST";
            case "33": return "g GTO";
            case "34": return "g x<=y";
            case "35": return "g x=0";
            case "36": return "g LSTx";
            case "1": return "g x̂,r";
            case "2": return "g ŷ,r";
            case "3": return "g n!";
            case "44": return is12CP ? "g (" : "g STO";
            case "45": return is12CP ? "g )" : "g RCL";
            case "0": return "g x̄";
            case "48": return "g s";
            case "49": return "g Σ-";
            default: return "g " + base12CKeyName(tok);
        }
    }

    private static String base12CKeyName(String tok) {
        if (tok.matches("^\\.?\\d$")) {
            return tok;
        }
        switch (tok) {
            case "10": return "÷";
            case "11": return "n";
            case "12": return "i";
            case "13": return "PV";
            case "14": return "PMT";
            case "15": return "FV";
            case "16": return "CHS";
            case "20": return "×";
            case "21": return "y^x";
            case "22": return "1/x";
            case "23": return "%T";
            case "24": return "Δ%";
            case "25": return "%";
            case "26": return "EEX";
            case "30": return "-";
            case "31": return "R/S";
            case "32": return "SST";
            case "33": return "R↓";
            case "34": return "x<>y";
            case "35": return "CLx";
            case "36": return "ENTER";
            case "40": return "+";
            case "42": return "f";
            case "43": return "g";
            case "44": return "STO";
            case "45": return "RCL";
            case "48": return ".";
            case "49": return "Σ+";
            default: return tok;
        }
    }

    private static String describe15CMnemonic(String[] tokens) {
        if (tokens.length == 1) {
            return base15CKeyName(tokens[0]);
        }
        if (tokens.length == 2 && (tokens[0].equals("22") || tokens[0].equals("32"))) {
            String op = tokens[0].equals("22") ? "GTO" : "GSB";
            return op + " " + format15CLabelOrReg(tokens[1]);
        }
        if (tokens[0].equals("44") || tokens[0].equals("45")) {
            String op = tokens[0].equals("44") ? "STO" : "RCL";
            if (tokens.length == 2) {
                return op + " " + format15CReg(tokens[1]);
            }
            if (tokens.length == 3) {
                String arith = arithSymbol(tokens[1]);
                if (arith != null) {
                    return op + " " + arith + " " + format15CReg(tokens[2]);
                }
                if (tokens[1].equals("16")) {
                    return op + " MATRIX " + format15CLabelOrReg(tokens[2]);
                }
            }
        }
        if (tokens[0].equals("42")) {
            if (tokens.length == 3) {
                switch (tokens[1]) {
                    case "21": return "f LBL " + format15CLabelOrReg(tokens[2]);
                    case "16": return "f MATRIX " + tokens[2];
                    case "10": return "f SOLVE " + format15CLabelOrReg(tokens[2]);
                    case "20": return "f INTG " + format15CLabelOrReg(tokens[2]);
                    case "22": return "f HYP " + base15CKeyName(tokens[2]);
                    case "23": return "f DIM " + format15CLabelOrReg(tokens[2]);
                    case "4": return "f x<> " + format15CReg(tokens[2]);
                    case "5": return "f DSE " + format15CReg(tokens[2]);
                    case "6": return "f ISG " + format15CReg(tokens[2]);
                    case "7": return "f FIX " + format15CReg(tokens[2]);
                    case "8": return "f SCI " + format15CReg(tokens[2]);
                    case "9": return "f ENG " + format15CReg(tokens[2]);
                }
            }
            if (tokens.length == 2) {
                return describe15CFShift(tokens[1]);
            }
        }
        if (tokens[0].equals("43")) {
            if (tokens.length == 3) {
                switch (tokens[1]) {
                    case "22": return "g HYP-1 " + base15CKeyName(tokens[2]);
                    case "4": return "g SF " + format15CReg(tokens[2]);
                    case "5": return "g CF " + format15CReg(tokens[2]);
                    case "6": return "g F? " + format15CReg(tokens[2]);
                    case "30": return "g TEST " + tokens[2];
                }
            }
            if (tokens.length == 2) {
                return describe15CGShift(tokens[1]);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < tokens.length; i++) {
            if (i > 0) sb.append(' ');
            sb.append(base15CKeyName(tokens[i]));
        }
        return sb.toString();
    }

    private static String format15CLabelOrReg(String tok) {
        switch (tok) {
            case "11": return "A";
            case "12": return "B";
            case "13": return "C";
            case "14": return "D";
            case "15": return "E";
            case "24": return "(i)";
            case "25": return "I";
            default: return tok;
        }
    }

    private static String format15CReg(String tok) {
        switch (tok) {
            case "24": return "(i)";
            case "25": return "I";
            default: return tok;
        }
    }

    private static String describe15CFShift(String tok) {
        switch (tok) {
            case "0": return "f x!";
            case "1": return "f ->R";
            case "2": return "f ->H.MS";
            case "3": return "f ->RAD";
            case "25": return "f I";
            case "26": return "f RESULT";
            case "30": return "f Re<>Im";
            case "31": return "f PSE";
            case "32": return "f CLEAR Σ";
            case "33": return "f CLEAR PRGM";
            case "34": return "f CLEAR REG";
            case "35": return "f CLEAR PREFIX";
            case "36": return "f RAN#";
            case "40": return "f Py,x";
            case "48": return "f FRAC";
            case "49": return "f L.R.";
            default: return "f " + base15CKeyName(tok);
        }
    }

    private static String describe15CGShift(String tok) {
        switch (tok) {
            case "0": return "g x̄";
            case "1": return "g ->P";
            case "2": return "g ->H";
            case "3": return "g ->DEG";
            case "7": return "g DEG";
            case "8": return "g RAD";
            case "9": return "g GRD";
            case "10": return "g x<=y";
            case "11": return "g x^2";
            case "12": return "g LN";
            case "13": return "g LOG";
            case "14": return "g %";
            case "15": return "g Δ%";
            case "16": return "g ABS";
            case "20": return "g x=0";
            case "23": return "g SIN-1";
            case "24": return "g COS-1";
            case "25": return "g TAN-1";
            case "26": return "g PI";
            case "32": return "g RTN";
            case "33": return "g R↑";
            case "34": return "g RND";
            case "35": return "g CLx";
            case "36": return "g LSTx";
            case "40": return "g Cy,x";
            case "44": return "g INT";
            case "48": return "g s";
            case "49": return "g Σ-";
            default: return "g " + base15CKeyName(tok);
        }
    }

    private static String base15CKeyName(String tok) {
        if (tok.matches("^\\.?\\d$")) {
            return tok;
        }
        switch (tok) {
            case "10": return "÷";
            case "11": return "SQRT";
            case "12": return "e^x";
            case "13": return "10^x";
            case "14": return "y^x";
            case "15": return "1/x";
            case "16": return "CHS";
            case "20": return "×";
            case "21": return "SST";
            case "22": return "GTO";
            case "23": return "SIN";
            case "24": return "COS";
            case "25": return "TAN";
            case "26": return "EEX";
            case "30": return "-";
            case "31": return "R/S";
            case "32": return "GSB";
            case "33": return "R↓";
            case "34": return "x<>y";
            case "35": return "<-";
            case "36": return "ENTER";
            case "40": return "+";
            case "42": return "f";
            case "43": return "g";
            case "44": return "STO";
            case "45": return "RCL";
            case "48": return ".";
            case "49": return "Σ+";
            default: return tok;
        }
    }

    private static String describe16CMnemonic(String[] tokens) {
        if (tokens.length == 1) {
            return base16CKeyName(tokens[0]);
        }
        if (tokens.length == 2 && (tokens[0].equals("21") || tokens[0].equals("22"))) {
            String op = tokens[0].equals("22") ? "GTO" : "GSB";
            return op + " " + format16CLabelOrReg(tokens[1]);
        }
        if (tokens[0].equals("44") || tokens[0].equals("45")) {
            String op = tokens[0].equals("44") ? "STO" : "RCL";
            if (tokens.length == 2) {
                return op + " " + format16CLabelOrReg(tokens[1]);
            }
            if (tokens.length == 3 && tokens[1].equals("42")) {
                return op + " " + format16CLabelOrReg(tokens[2]);
            }
        }
        if (tokens[0].equals("42")) {
            if (tokens.length == 3) {
                if (tokens[1].equals("45")) {
                    String arg = tokens[2].equals("48") ? "." : tokens[2];
                    return "f FLOAT " + arg;
                }
                if (tokens[1].equals("36")) {
                    return "f WINDOW " + tokens[2];
                }
            }
            if (tokens.length == 2) {
                return describe16CFShift(tokens[1]);
            }
        }
        if (tokens[0].equals("43")) {
            if (tokens.length == 3) {
                switch (tokens[1]) {
                    case "22": return "g LBL " + format16CLabelOrReg(tokens[2]);
                    case "4": return "g SF " + format16CLabelOrReg(tokens[2]);
                    case "5": return "g CF " + format16CLabelOrReg(tokens[2]);
                    case "6": return "g F? " + format16CLabelOrReg(tokens[2]);
                }
            }
            if (tokens.length == 2) {
                return describe16CGShift(tokens[1]);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < tokens.length; i++) {
            if (i > 0) sb.append(' ');
            sb.append(base16CKeyName(tokens[i]));
        }
        return sb.toString();
    }

    private static String format16CLabelOrReg(String tok) {
        String upper = tok.toUpperCase(Locale.US);
        switch (upper) {
            case "11":
            case "A": return "A";
            case "12":
            case "B": return "B";
            case "13":
            case "C": return "C";
            case "14":
            case "D": return "D";
            case "15":
            case "E": return "E";
            case "16":
            case "F": return "F";
            case "31": return "(i)";
            case "32": return "I";
            default: return upper;
        }
    }

    private static String describe16CFShift(String tok) {
        switch (tok.toUpperCase(Locale.US)) {
            case "11":
            case "A": return "f SL";
            case "12":
            case "B": return "f SR";
            case "13":
            case "C": return "f RL";
            case "14":
            case "D": return "f RR";
            case "15":
            case "E": return "f RLn";
            case "16":
            case "F": return "f RRn";
            case "7":
            case "17": return "f MASKL";
            case "8":
            case "18": return "f MASKR";
            case "9":
            case "19": return "f RMD";
            case "10": return "f XOR";
            case "21": return "f x<>(i)";
            case "22": return "f x<>I";
            case "23": return "f SHOW HEX";
            case "24": return "f SHOW DEC";
            case "25": return "f SHOW OCT";
            case "26": return "f SHOW BIN";
            case "4":
            case "27": return "f SB";
            case "5":
            case "28": return "f CB";
            case "6":
            case "29": return "f B?";
            case "20": return "f AND";
            case "31": return "f (i)";
            case "32": return "f I";
            case "33": return "f CLEAR PRGM";
            case "34": return "f CLEAR REG";
            case "35": return "f CLEAR PREFIX";
            case "36": return "f WINDOW";
            case "1":
            case "37": return "f 1'S";
            case "2":
            case "38": return "f 2'S";
            case "3":
            case "39": return "f UNSGN";
            case "30": return "f NOT";
            case "44": return "f WSIZE";
            case "45": return "f FLOAT";
            case "0":
            case "47": return "f MEM";
            case "48": return "f STATUS";
            case "49": return "f EEX";
            case "40": return "f OR";
            default: return "f " + base16CKeyName(tok);
        }
    }

    private static String describe16CGShift(String tok) {
        switch (tok.toUpperCase(Locale.US)) {
            case "11":
            case "A": return "g LJ";
            case "12":
            case "B": return "g ASR";
            case "13":
            case "C": return "g RLC";
            case "14":
            case "D": return "g RRC";
            case "15":
            case "E": return "g RLCn";
            case "16":
            case "F": return "g RRCn";
            case "7":
            case "17": return "g #B";
            case "8":
            case "18": return "g ABS";
            case "9":
            case "19": return "g DBLR";
            case "10": return "g DBL÷";
            case "21": return "g RTN";
            case "22": return "g LBL";
            case "23": return "g DSZ";
            case "24": return "g ISZ";
            case "25": return "g SQRT";
            case "26": return "g 1/x";
            case "4":
            case "27": return "g SF";
            case "5":
            case "28": return "g CF";
            case "6":
            case "29": return "g F?";
            case "20": return "g DBL×";
            case "31": return "g P/R";
            case "32": return "g BST";
            case "33": return "g R↑";
            case "34": return "g PSE";
            case "35": return "g CLx";
            case "36": return "g LSTx";
            case "1":
            case "37": return "g x<=y";
            case "2":
            case "38": return "g x<0";
            case "3":
            case "39": return "g x>y";
            case "30": return "g x>0";
            case "44": return "g <";
            case "45": return "g >";
            case "0":
            case "47": return "g x≠y";
            case "48": return "g x≠0";
            case "49": return "g x=y";
            case "40": return "g x=0";
            default: return "g " + base16CKeyName(tok);
        }
    }

    private static String base16CKeyName(String tok) {
        if (tok.matches("^\\.?[0-9A-Fa-f]$")) {
            return tok.toUpperCase(Locale.US);
        }
        switch (tok) {
            case "10": return "÷";
            case "11": return "A";
            case "12": return "B";
            case "13": return "C";
            case "14": return "D";
            case "15": return "E";
            case "16": return "F";
            case "20": return "×";
            case "21": return "GSB";
            case "22": return "GTO";
            case "23": return "HEX";
            case "24": return "DEC";
            case "25": return "OCT";
            case "26": return "BIN";
            case "30": return "-";
            case "31": return "R/S";
            case "32": return "SST";
            case "33": return "R↓";
            case "34": return "x<>y";
            case "35": return "BSP";
            case "36": return "ENTER";
            case "40": return "+";
            case "42": return "f";
            case "43": return "g";
            case "44": return "STO";
            case "45": return "RCL";
            case "48": return ".";
            case "49": return "CHS";
            default: return tok;
        }
    }

    private static String arithSymbol(String tok) {
        switch (tok) {
            case "40": return "+";
            case "30": return "-";
            case "20": return "×";
            case "10": return "÷";
            default: return null;
        }
    }

    // -------------------------------------------------------------------------
    // Internal Engine Keystroke & Display Helpers
    // -------------------------------------------------------------------------

    private static VoyagerEngine createVoyagerEngine(Mode mode, String stateFilePath) {
        if (mode == Mode.CC_12C) {
            return new Engine12C(stateFilePath, null);
        }
        return new NutEmulator(modeToNutModel(mode), stateFilePath, null);
    }

    private static String pressVoyagerKey(VoyagerEngine engine, int keyCode) {
        engine.keyPressed(keyCode, false);
        engine.keyPressed(keyCode, true);
        return engine.executeCalc();
    }

    private static String pressVoyagerKeys(VoyagerEngine engine, int... keyCodes) {
        String res = "";
        for (int code : keyCodes) {
            res = pressVoyagerKey(engine, code);
        }
        return res;
    }

    private static NutEmulator.NutModel modeToNutModel(Mode mode) {
        if (mode == Mode.CC_15C) {
            return NutEmulator.NutModel.CC_15C;
        }
        if (mode == Mode.CC_16C) {
            return NutEmulator.NutModel.CC_16C;
        }
        throw new IllegalArgumentException("Mode is not backed by NutEmulator: " + mode);
    }

    private static Mode nutModelToMode(NutEmulator.NutModel model) {
        if (model == NutEmulator.NutModel.CC_15C) {
            return Mode.CC_15C;
        }
        if (model == NutEmulator.NutModel.CC_16C) {
            return Mode.CC_16C;
        }
        throw new IllegalArgumentException("Unsupported NutModel: " + model);
    }

    private static String togglePrgmVoyager(VoyagerEngine engine, Mode mode) {
        int shiftKey = (mode == Mode.CC_12C) ? NUT_KEY_F : NUT_KEY_G;
        return pressVoyagerKeys(engine, shiftKey, NUT_KEY_RS);
    }

    private static String moveVoyagerPcToZeroInRun(VoyagerEngine engine, Mode mode) {
        if (mode == Mode.CC_15C) {
            // In RUN mode on 15C, g RTN (43, 32) sets PC to 000 without altering stack or program
            return pressVoyagerKeys(engine, NUT_KEY_G, NUT_KEY_R3C2_12C_16C_SST_15C_GSB);
        }
        if (mode == Mode.CC_16C) {
            // In RUN mode on 16C, g RTN (43, 21) sets PC to 000 without altering stack or program
            return pressVoyagerKeys(engine, NUT_KEY_G, NUT_KEY_R2C1_15C_SST_16C_GSB);
        }
        // In RUN mode on 12C, f PRGM sets PC to 00 without clearing program memory
        return pressVoyagerKeys(engine, NUT_KEY_F, NUT_KEY_RDN);
    }

    private static String press12CPKeys(CalcEngine engine, int... keyCodes) {
        String res = "";
        for (int code : keyCodes) {
            engine.keyPressed(code, (byte) 0);
            res = engine.keyPressed(code, (byte) 1);
        }
        return res;
    }

    private static String getDigits(String raw) {
        if (raw == null || raw.length() < STATUS_LEN) {
            return "";
        }
        return raw.substring(0, raw.length() - STATUS_LEN);
    }

    private static boolean isIndicatorSet(String raw, int indicatorIndex) {
        if (raw == null || raw.length() < STATUS_LEN) {
            return false;
        }
        String indicators = raw.substring(raw.length() - STATUS_LEN);
        return indicators.charAt(indicatorIndex) == '1';
    }

    private static boolean isErrorDisplay(String digits) {
        String upper = digits.toUpperCase(Locale.US);
        return upper.contains("ERR") || upper.contains("ER:");
    }

    private static boolean isRunDisplayCommaRadix(String runDigits) {
        int lastDot = runDigits.lastIndexOf('.');
        int lastComma = runDigits.lastIndexOf(',');
        return lastComma > lastDot;
    }
}
