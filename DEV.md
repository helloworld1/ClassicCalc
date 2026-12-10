# Classic Calc Developer Guide (`DEV.md`)

This document describes the project layout, architecture, pure-Java calculation engines, Canvas LCD renderer, build instructions, and JVM unit test suite for **Classic Calc** (`org.liberty.android.classiccalc`).

---

## 1. Project Structure

```text
ClassicCalc/
├── app/
│   ├── build.gradle                         # Android application & test configuration (minSdk 24, targetSdk 37)
│   ├── proguard-rules.pro                   # R8 keep rules for persisted enums, LcdView, and API 33+ helper
│   └── src/
│       ├── debug/res/values/strings.xml     # Debug app label override ("CC Debug")
│       ├── main/
│       │   ├── AndroidManifest.xml          # Activities & mode-specific launcher <activity-alias> entries
│       │   ├── res/
│       │   │   ├── drawable*/               # Full 39-key portrait & landscape faceplates, back-covers, icons, and UI drawables
│       │   │   ├── layout/                  # Calculator, Settings, Quick Guide, About, and spinner item XMLs
│       │   │   └── values*/                 # Localized strings, arrays, colors, and Settings themes
│       │   └── java/org/liberty/android/classiccalc/
│       │       ├── ui/                      # Activities, KeypadInput, CalculationThread, LcdView, LcdSegmentRenderer
│       │       └── engine/                  # VoyagerEngine contract, ProgramSerializer, and pure-Java engines:
│       │           ├── voyager/             # Shared 40-key runtime, BCD math, stack, codec & legacy migration helpers
│       │           ├── cc12c/               # CC 12C Financial engine
│       │           ├── cc12cp/              # CC 12C Platinum (RPN + ALG) engine
│       │           ├── cc15c/               # CC 15C Scientific engine
│       │           └── cc16c/               # CC 16C Computer Scientist engine
│       └── test/
│           └── java/org/liberty/android/classiccalc/
│               ├── engine/                  # Local JVM JUnit 4 engine, serialization, and legacy migration suites
│               └── ui/                      # Pure-Canvas LcdSegmentRenderer unit tests
├── arts/                                    # Feature graphic and showcase screenshots linked in README.md
├── fastlane/metadata/android/               # Store listing metadata, translations, and per-version changelogs
├── build.gradle                             # Top-level Gradle build file
├── settings.gradle                          # Gradle project settings
├── README.md                                # User-facing overview, screenshots, and feature guide
└── DEV.md                                   # Developer documentation (this file)
```

---

## 2. Architecture Overview

The codebase is a pure-Java implementation divided into two packages:

```mermaid
flowchart TD
    subgraph UI["UI Layer (org.liberty.android.classiccalc.ui)"]
        App["Application_12c (Application)"]
        Calc["Calculator (Activity)"]
        Keypad["KeypadInput & KeyState"]
        Lcd["LcdView & LcdSegmentRenderer"]
        Thread["CalculationThread"]
        Mode["CalculatorMode (CC_12C, CC_12CP, CC_15C, CC_16C)"]
        Settings["SettingsActivity"]
        ProgEditor["ProgramEditorActivity"]
        QuickGuide["QuickGuideActivity"]
        About["AboutActivity"]
    end

    subgraph Engine["Engine Layer (org.liberty.android.classiccalc.engine)"]
        Contract["VoyagerEngine (Interface)"]
        Core["voyager (AbstractVoyagerEngine, VoyagerBcd, Display, Keys, Entry, Stack, Stats, Codec)"]
        E12C["cc12c (Engine12C)"]
        E12CP["cc12cp (Engine12CP)"]
        E15C["cc15c (Engine15C)"]
        E16C["cc16c (Engine16C)"]
        ProgSer["ProgramSerializer (.txt Save/Load)"]
    end

    App --> Settings
    Calc --> Keypad
    Calc --> Lcd
    Calc --> Thread
    Calc --> Mode
    Calc --> Settings
    Settings --> ProgEditor
    Settings --> QuickGuide
    Settings --> About
    ProgEditor --> ProgSer
    Thread --> Calc
    Calc --> Contract
    Contract --> Core
    E12C --> Core
    E12CP --> Core
    E15C --> Core
    E16C --> Core
    ProgSer --> Contract
```

---

## 3. UI Layer (`org.liberty.android.classiccalc.ui`)

| Class | Responsibility |
| :--- | :--- |
| [`Application_12c.java`](app/src/main/java/org/liberty/android/classiccalc/ui/Application_12c.java) | Custom `Application` that provides the shared single-threaded `STATE_IO_EXECUTOR`, tracks started activities via `ActivityLifecycleCallbacks`, and updates the launcher `<activity-alias>` according to the `App Icon` setting (`Auto` or pinned model) when the app transitions to the background. |
| [`Calculator.java`](app/src/main/java/org/liberty/android/classiccalc/ui/Calculator.java) | Main calculator `Activity`. Manages orientation-dependent layout switching (`ViewSwitcher`), LCD positioning, Always-on screen flag, state persistence, pending Settings actions (reset / decimal separator swap), and connects the UI to `VoyagerEngine` instances via `EnumMap<CalculatorMode, VoyagerEngine>` (`Engine12C`, `Engine12CP`, `Engine15C`, and `Engine16C`). |
| [`CalculatorMode.java`](app/src/main/java/org/liberty/android/classiccalc/ui/CalculatorMode.java) | Enum defining the four calculator modes (`CC_12C`, `CC_12CP`, `CC_15C`, `CC_16C`), mode index, state filenames (`calc`, `p`, `calc15`, `calc16`), `ProgramSerializer.Mode`, launcher `<activity-alias>` class names, icons, and portrait/landscape faceplate and Quick Guide drawables. |
| [`KeypadInput.java`](app/src/main/java/org/liberty/android/classiccalc/ui/KeypadInput.java) | Scales the high-resolution faceplate bitmaps (`1830×1080` / `1829×1080` 10×4 landscape and `1080×2025` top/bottom 5×4 full-39-key portrait), maps touch and hardware keyboard input (in both portrait and landscape, including `A`–`F` hex keys on `CC_16C`) to all 39 calculator keys plus the **CC** logo hitbox, renders pressed-key highlight overlays, triggers sound/haptic feedback on key-down, and registers keys according to the `Key Trigger` setting (`On release` by default, or `On press`). |
| [`KeyState.java`](app/src/main/java/org/liberty/android/classiccalc/ui/KeyState.java) | Enum representing key highlight states (`IDLE`, `PRESSED`, `RELEASED`) rendered by `KeypadInput.KeyHighlightOverlayView`. |
| [`CalculationThread.java`](app/src/main/java/org/liberty/android/classiccalc/ui/CalculationThread.java) | Background worker thread maintaining a circular key buffer and executing calculator cycles off the Android UI thread. |
| [`LcdSegmentRenderer.java`](app/src/main/java/org/liberty/android/classiccalc/ui/LcdSegmentRenderer.java) | Pure-Canvas vector renderer (`android.graphics.Path`) drawing the slanted 7-segment LCD digits/hex/radix/status characters, decimal dots, curved commas, leading minus, and CC 12C Platinum undo indicator (`↶`). |
| [`LcdView.java`](app/src/main/java/org/liberty/android/classiccalc/ui/LcdView.java) | Custom `View` that parses the engine's display string (`digits + 11 indicator characters`), normalizes text via `LcdSegmentRenderer`, draws the 10-slot 7-segment LCD and punctuation directly on `Canvas`, and renders status annunciators (`-`, `*`/`↶`, `USER`/`RPN`/`ALG`, `( )`, `f`, `g`, `BEGIN`, `G`/`RAD`, `D.MY`, `C`, `PRGM`). |
| [`SettingsActivity.java`](app/src/main/java/org/liberty/android/classiccalc/ui/SettingsActivity.java) | Dedicated Light/Dark-themed Settings screen (`@style/SettingsTheme`) for switching Calculator Mode, opening Program Editor, Quick Guide, or About, toggling Always on / Sound, configuring Vibration (`Off`/`Low`/`Medium`/`High`), Key Trigger (`On release`/`On press`), Orientation (`System`/`Lock Landscape`/`Auto`), Decimal Separator (`Dot (1,234.56)`/`Comma (1.234,56)`), and App Icon (`Auto` or pinned `12C`/`12C Platinum`/`15C`/`16C`), resetting the calculator, and atomically updating `<activity-alias>` launcher icons (`PackageManager.setComponentEnabledSettings` on API 33+, enable-first fallback on API 24–32). |
| [`ProgramEditorActivity.java`](app/src/main/java/org/liberty/android/classiccalc/ui/ProgramEditorActivity.java) | Monospace `.txt` keystroke program editor displaying the active calculator's in-memory program with `; <mnemonic>` comments, `Apply` validation/commit, predictive-back unsaved-changes protection, and overflow menu actions (`Load Program`, `Save Program`, `Clear Program`, `Help`). |
| [`QuickGuideActivity.java`](app/src/main/java/org/liberty/android/classiccalc/ui/QuickGuideActivity.java) | Displays the mode-specific back-cover reference plate with top navigation header and system status/navigation bar insets preserved. |
| [`AboutActivity.java`](app/src/main/java/org/liberty/android/classiccalc/ui/AboutActivity.java) | Displays the resolved app icon, app name, `versionName`, `versionCode`, and clickable GitHub repository link. |

---

## 4. Engine Layer (`org.liberty.android.classiccalc.engine`)

All four calculator modes implement the unified [`VoyagerEngine`](app/src/main/java/org/liberty/android/classiccalc/engine/VoyagerEngine.java) interface as pure-Java implementations backed by a shared core library.

### 4.1 Shared Voyager Core (`org.liberty.android.classiccalc.engine.voyager`)
- [`AbstractVoyagerEngine.java`](app/src/main/java/org/liberty/android/classiccalc/engine/voyager/AbstractVoyagerEngine.java): Manages the 16-entry circular key queue, key-press mask, hold-to-preview temporary displays, interruptible `PSE` pauses, `" RUNNIN9  "` banner gating (`> 100 ms`), and continuous-memory file persistence.
- [`VoyagerBcd.java`](app/src/main/java/org/liberty/android/classiccalc/engine/voyager/VoyagerBcd.java) & [`VoyagerStack.java`](app/src/main/java/org/liberty/android/classiccalc/engine/voyager/VoyagerStack.java): 10-digit BCD scientific arithmetic (`[-9.999999999E99 .. 9.999999999E99]`) with internal guard digits, overflow saturation/Flag 9 support, and 4-level RPN stack (`X, Y, Z, T`) + `LSTx`.
- [`VoyagerNumberEntry.java`](app/src/main/java/org/liberty/android/classiccalc/engine/voyager/VoyagerNumberEntry.java) & [`VoyagerDisplay.java`](app/src/main/java/org/liberty/android/classiccalc/engine/voyager/VoyagerDisplay.java): Digit/`DOT`/`EEX`/`CHS`/backspace entry state machine and 10-slot LCD + 11-indicator formatter.
- [`VoyagerStats2Var.java`](app/src/main/java/org/liberty/android/classiccalc/engine/voyager/VoyagerStats2Var.java): 6-register 2-variable accumulation ($\Sigma+, \Sigma-$), mean, sample standard deviation, weighted mean, and linear regression / correlation ($L.R.$).
- [`VoyagerKeys.java`](app/src/main/java/org/liberty/android/classiccalc/engine/voyager/VoyagerKeys.java) & [`CalcErrorException.java`](app/src/main/java/org/liberty/android/classiccalc/engine/voyager/CalcErrorException.java): Shared 40-key Voyager layout mappings and `Error n` / `Pr Error` exceptions.
- [`VoyagerStateCodec.java`](app/src/main/java/org/liberty/android/classiccalc/engine/voyager/VoyagerStateCodec.java) & [`VoyagerBcd56Codec.java`](app/src/main/java/org/liberty/android/classiccalc/engine/voyager/VoyagerBcd56Codec.java): CRC-32-verified `"VYGR"` binary persistence format plus automatic, lossless importers for legacy 2,048-byte (`calc`, `calc15`, `calc16`) and 5,556-byte (`p`) continuous-memory state files.

### 4.2 Pure-Java Mode Engines
1. **CC 12C Financial (`org.liberty.android.classiccalc.engine.cc12c`)**:
   - [`Engine12C.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc12c/Engine12C.java), [`State12C.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc12c/State12C.java), [`Financial12C.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc12c/Financial12C.java), [`FinancialState12C.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc12c/FinancialState12C.java), [`Program12C.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc12c/Program12C.java).
   - Implements RPN financial/date/statistics/bond/depreciation calculations, TVM & `IRR` solvers, dynamic register/program pool (`99` steps / `R0..R.9`), and `"VYGR"` + legacy `calc` state persistence.
2. **CC 12C Platinum (`org.liberty.android.classiccalc.engine.cc12cp`)**:
   - [`Engine12CP.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc12cp/Engine12CP.java), [`State12CP.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc12cp/State12CP.java), [`Algebraic12CP.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc12cp/Algebraic12CP.java), [`Program12CP.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc12cp/Program12CP.java).
   - Shares [`Financial12C`](app/src/main/java/org/liberty/android/classiccalc/engine/cc12c/Financial12C.java) for TVM/bonds/depreciation/dates and adds RPN + chain-algebraic (`ALG`) modes with 13-level parentheses, deferred-commit `UNDO`/backspace, storage register arithmetic, up to 81 dynamic cash flows, 399-step programs, and `"VYGR"` + legacy `p` state persistence.
3. **CC 15C Scientific (`org.liberty.android.classiccalc.engine.cc15c`)**:
   - [`Engine15C.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc15c/Engine15C.java), [`State15C.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc15c/State15C.java), [`Value15C.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc15c/Value15C.java), [`Complex15C.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc15c/Complex15C.java), [`Matrix15C.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc15c/Matrix15C.java), [`SolverIntegrator15C.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc15c/SolverIntegrator15C.java), [`Program15C.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc15c/Program15C.java).
   - Implements real/complex arithmetic, matrix operations (`A`–`E` with partial-pivoted LU decomposition), numerical root solving (`SOLVE`), numerical integration ($\int_y^x$), combinatorics/probability, Flag 9 overflow blinking, `USER` mode, `ISG`/`DSE`, 448-step 1/2-byte keystroke programming, and `"VYGR"` + legacy `calc15` state persistence.
4. **CC 16C Computer Scientist (`org.liberty.android.classiccalc.engine.cc16c`)**:
   - [`Engine16C.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc16c/Engine16C.java), [`State16C.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc16c/State16C.java), [`IntegerAlu16C.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc16c/IntegerAlu16C.java), [`Float16C.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc16c/Float16C.java), [`Program16C.java`](app/src/main/java/org/liberty/android/classiccalc/engine/cc16c/Program16C.java).
   - Implements `HEX`/`DEC`/`OCT`/`BIN` arithmetic with 1–64 bit `WSIZE`, `1'S`/`2'S`/`UNSGN` modes, double-word (`DBL×`, `DBL÷`, `DBLR`) and bitwise/shift/rotate/mask/bit ops, `FLOAT` mode and $Y \cdot 2^X$ conversions, non-destructive 406-nibble register/program pool, window scrolling, 203-step 1-byte keystroke programs, and `"VYGR"` + legacy `calc16` state persistence.

### 4.3 `ProgramSerializer` (`.txt` Keystroke Program Import & Export)
- **File**: [`ProgramSerializer.java`](app/src/main/java/org/liberty/android/classiccalc/engine/ProgramSerializer.java)
- **Design**: Mode-aware serializer and parser supporting `; Mode: 12C` / `12CP` / `15C` / `16C` headers, step prefixes (`01-` / `001-`), hex keycode tokens (`A`–`F`) on 16C, auto-generated `; <mnemonic>` comments, per-engine APIs (`saveFrom12C`/`loadInto12C`, `saveFrom12CP`/`loadInto12CP`, `saveFrom15C`/`loadInto15C`, `saveFrom16C`/`loadInto16C`), state-file façade APIs (`exportFromStateFile`, `saveToStateFile`), and atomic snapshot-backed program replacement that preserves stack, storage, and matrices.

---

## 5. Display String Format

Every engine implements `VoyagerEngine.executeCalc()`, returning a combined LCD string:

```text
<digits_portion><11_indicator_chars>
```

- **Last 11 characters** (`raw.substring(raw.length() - 11)`): Each character is `'0'` (off) or `'1'` (on):
  - **CC 12C / CC 15C / CC 16C**:
    `[0]="-"`, `[1]="*"`, `[2]="USER"`, `[3]="f"`, `[4]="g"`, `[5]="BEGIN"`, `[6]="G"`, `[7]="RAD"`, `[8]="D.MY"`, `[9]="C"`, `[10]="PRGM"`
  - **CC 12C Platinum**:
    `[0]="-"`, `[1]="|"` *(drawn as curved `↶` via `LcdSegmentRenderer`)*, `[2]="RPN"`, `[3]="ALG"`, `[4]="( )"`, `[5]="f"`, `[6]="g"`, `[7]="BEGIN"`, `[8]="D.MY"`, `[9]="C"`, `[10]="PRGM"`
- **Leading characters** (`raw.substring(0, raw.length() - 11)`): The formatted LCD digits, decimal point, and thousands separators. On `CC_12C`, `CC_12CP`, `CC_15C`, and `FLOAT` mode of `CC_16C`, negative sign state is carried in indicator `[0] == '1'` (while scrolled `DEC` values in `CC_16C` can render `-` either inline or via indicator `[0]`).

---

## 6. Building & Deploying the App

Compile debug/release APKs or the Google Play App Bundle (`.aab`) using the Gradle wrapper (`compileSdk = 37`, `targetSdk = 37`, `minSdk = 24`). In [`app/build.gradle`](app/build.gradle), `release` enables R8 code and resource shrinking (`minifyEnabled = true`, `shrinkResources = true`, [`app/proguard-rules.pro`](app/proguard-rules.pro)), while `dependenciesInfo` (`includeInApk = false`, `includeInBundle = false`) and `release.vcsInfo.include = false` are disabled for F-Droid scanner compatibility and reproducible release builds:

```bash
# Debug APK (applicationId: org.liberty.android.classiccalcdebug)
./gradlew --offline assembleDebug

# Release APK & App Bundle (applicationId: org.liberty.android.classiccalc)
./gradlew --offline assembleRelease bundleRelease
```

Outputs:
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Release APK: `app/build/outputs/apk/release/app-release-unsigned.apk`
- Release AAB: `app/build/outputs/bundle/release/app-release.aab`

Install the debug APK onto the main Android user profile:

```bash
adb install --user 0 -r app/build/outputs/apk/debug/app-debug.apk
```

---

## 7. Unit Tests

The project has a fast, parallelized JUnit 4 local JVM unit test suite under `app/src/test/java/org/liberty/android/classiccalc/` (**12 test suites, 76 tests**):

| Test Class | Coverage |
| :--- | :--- |
| [`VoyagerCoreTest.java`](app/src/test/java/org/liberty/android/classiccalc/engine/voyager/VoyagerCoreTest.java) | **6 tests**: 40-key row/column conversions, BCD arithmetic and squaring, `"VYGR"` CRC-32 envelope verification, `VoyagerNumberEntry`, and display formatting/exponential analysis. |
| [`Engine12CTest.java`](app/src/test/java/org/liberty/android/classiccalc/engine/cc12c/Engine12CTest.java) | **5 tests**: CC 12C BCD precision, display modes, stack lift and `LSTx`, TVM/IRR solvers, calendar dates, statistics, dynamic program memory, `g PSE`, running-banner interrupt, and hold-to-preview behavior. |
| [`Legacy12CMigrationTest.java`](app/src/test/java/org/liberty/android/classiccalc/engine/cc12c/Legacy12CMigrationTest.java) | **3 tests**: Lossless import of 2,048-byte legacy `calc` snapshots into `Engine12C` (stack, `R0..R10`, program, `PC`, TVM, `Nj`, flags), `"VYGR"` round-trips, and `Pr Error` rejection. |
| [`Engine12CPTest.java`](app/src/test/java/org/liberty/android/classiccalc/engine/cc12cp/Engine12CPTest.java) | **5 tests**: CC 12C Platinum RPN and `ALG` (13-level parentheses), single-digit backspace and deferred `UNDO`, hold previews, TVM/bonds/depreciation/81 cash flows, 399-step programs, and `"VYGR"` persistence. |
| [`Legacy12CPMigrationTest.java`](app/src/test/java/org/liberty/android/classiccalc/engine/cc12cp/Legacy12CPMigrationTest.java) | **4 tests**: Lossless migration of 5,556-byte legacy `p` state dumps into `Engine12CP` (`RPN`, `ALG`, >250-step programs, cash flows, stats), `"VYGR"` round-trips, and `Pr Error` rejection. |
| [`Engine15CTest.java`](app/src/test/java/org/liberty/android/classiccalc/engine/cc15c/Engine15CTest.java) | **7 tests**: CC 15C scientific/hyperbolic/combinatoric math, Flag 9 overflow blinking, Complex mode, Matrix operations `A..E` (LU decomposition), `f SOLVE`, `f ∫_y^x`, 2-variable stats, `ISG`/`DSE`, indirect addressing, interruptible programs, and `"VYGR"` persistence. |
| [`Legacy15CMigrationTest.java`](app/src/test/java/org/liberty/android/classiccalc/engine/cc15c/Legacy15CMigrationTest.java) | **4 tests**: Lossless migration of 2,048-byte legacy `calc15` snapshots (Complex mode, Matrix LU/RESULT, `SOLVE` programs) into `Engine15C` and `Pr Error` rejection. |
| [`Engine16CTest.java`](app/src/test/java/org/liberty/android/classiccalc/engine/cc16c/Engine16CTest.java) | **8 tests**: CC 16C `HEX`/`DEC`/`OCT`/`BIN` bases, `1'S`/`2'S`/`UNSGN` complements, 1–64 bit `WSIZE`, window scrolling, integer & double-precision ALU, bitwise/shifts/rotates/masks/bit ops, 406-nibble pool, `FLOAT` conversions, hold previews, `R/S` `" RUNNIN9  "` / `g PSE` interrupt, and `"VYGR"` persistence. |
| [`Legacy16CMigrationTest.java`](app/src/test/java/org/liberty/android/classiccalc/engine/cc16c/Legacy16CMigrationTest.java) | **4 tests**: Lossless migration of 2,048-byte legacy `calc16` snapshots (64-bit `HEX`, flags/window, `FLOAT`/comma decimal, pooled programs) into `Engine16C`, `"VYGR"` round-trips, and `Pr Error` rejection. |
| [`VoyagerIntegrationTest.java`](app/src/test/java/org/liberty/android/classiccalc/engine/VoyagerIntegrationTest.java) | **18 tests**: End-to-end integration tests across `Engine12C`, `Engine12CP`, `Engine15C`, and `Engine16C` (arithmetic, financial/scientific/programmer workflows, annunciators, hold previews, decimal swap, and state files). |
| [`ProgramSerializerTest.java`](app/src/test/java/org/liberty/android/classiccalc/engine/ProgramSerializerTest.java) | **9 tests**: `.txt` Save & Load round-trips across all four modes, state-file APIs, `; Mode:` header detection, 16C hex keycode tokens, `; <mnemonic>` comments, dot registers/labels, and atomic error rollback. |
| [`LcdSegmentRendererTest.java`](app/src/test/java/org/liberty/android/classiccalc/ui/LcdSegmentRendererTest.java) | **3 tests**: LCD string normalization across modes, 7-segment bitmasks (`0–9`, hex/radix/status, running glyphs), and vector contour bounding-box/slant/comma/undo metrics. |

### Running the Unit Tests

```bash
./gradlew --offline testDebugUnitTest
```

HTML test reports are generated at:
`app/build/reports/tests/testDebugUnitTest/index.html`
