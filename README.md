# Classic Calc

![Classic Calc Feature Graphic](arts/feature_graphic.png)

<p>
  <a href="https://play.google.com/store/apps/details?id=org.liberty.android.classiccalc"><img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" alt="Get it on Google Play" height="80"></a>
  <a href="https://github.com/helloworld1/ClassicCalc/releases"><img src="https://raw.githubusercontent.com/Kunzisoft/Github-badge/main/get-it-on-github.png" alt="Get it on GitHub" height="80"></a>
</p>

**Classic Calc** (`org.liberty.android.classiccalc`) is an Android calculator application that faithfully reproduces four classic Voyager-series financial, scientific, and computer scientist calculators in a single pure-Java Android app:

- **CC 12C Financial** — Classic RPN financial calculator
- **CC 12C Platinum** — Enhanced financial calculator supporting both **RPN** and **Algebraic (ALG)** operating modes, expanded memory, and additional functions
- **CC 15C Scientific** — Advanced RPN scientific programmable calculator
- **CC 16C Computer Scientist** — Programmer's integer (`HEX`/`DEC`/`OCT`/`BIN`, 1–64 bit words) and floating-point RPN programmable calculator

---

## Screenshots

### Portrait Layouts (Full 39-Key Faceplates)

| CC 12C Financial (TVM) | CC 12C Platinum (ALG & `( )`) | CC 15C Scientific (`RAD` & $\pi$) | CC 16C Computer Scientist (`HEX`) |
| :---: | :---: | :---: | :---: |
| [![CC 12C Portrait](arts/01_12c_portrait_tvm.png)](arts/01_12c_portrait_tvm.png) | [![CC 12C Platinum Portrait](arts/03_12cp_portrait_alg.png)](arts/03_12cp_portrait_alg.png) | [![CC 15C Portrait](arts/05_15c_portrait_scientific.png)](arts/05_15c_portrait_scientific.png) | [![CC 16C Portrait](arts/10_16c_portrait_hex.png)](arts/10_16c_portrait_hex.png) |

### Landscape Layouts (Classic Voyager Faceplates)

| CC 12C Financial (`NPV` Cash Flow) | CC 12C Platinum (`RPN` & `BEGIN`) |
| :---: | :---: |
| [![CC 12C Landscape](arts/02_12c_landscape.png)](arts/02_12c_landscape.png) | [![CC 12C Platinum Landscape](arts/04_12cp_landscape_rpn.png)](arts/04_12cp_landscape_rpn.png) |

| CC 15C Scientific (Complex Mode `C`) | CC 16C Computer Scientist (`BIN` & Carry `C`) |
| :---: | :---: |
| [![CC 15C Landscape](arts/06_15c_landscape_complex.png)](arts/06_15c_landscape_complex.png) | [![CC 16C Landscape](arts/11_16c_landscape_bin.png)](arts/11_16c_landscape_bin.png) |

### Quick Guide, Settings & Program Editor

| Quick Guide Reference Plate | Settings | Program Editor |
| :---: | :---: | :---: |
| [![Quick Guide](arts/07_quick_guide.png)](arts/07_quick_guide.png) | [![Settings](arts/08_settings.png)](arts/08_settings.png) | [![Program Editor](arts/09_program_editor.png)](arts/09_program_editor.png) |

---

## Features & Calculator Modes

### 1. CC 12C Financial (`CC_12C`)
- **Reverse Polish Notation (RPN)** workflow with 4-level stack ($X, Y, Z, T$) and `LSTx`.
- **Time Value of Money (TVM)**: $n$, $i$, $PV$, $PMT$, $FV$, with `BEGIN`/`END` payment modes and compound/simple interest indicator (`C`).
- **Cash Flow Analysis**: Discounted cash flows ($CF_0$, $CF_j$, $N_j$), Net Present Value (`NPV`), and Internal Rate of Return (`IRR`).
- **Amortization, Bonds & Depreciation**: `AMORT`, bond `PRICE` and `YTM`, straight-line (`SL`), sum-of-years'-digits (`SOYD`), and declining-balance (`DB`) depreciation.
- **Date Arithmetic**: Actual and 360-day calendar calculations (`DATE`, `ΔDYS`) in `M.DY` or `D.MY` format.
- **Percentages & Statistics**: `%`, `Δ%`, `%T`, two-variable statistics ($\Sigma+$, $\Sigma-$, $\bar{x}$, $s$, weighted mean $\bar{x}_w$, linear regression $\hat{y}, r$ and $\hat{x}, r$).
- **Keystroke Programming**: Record, step (`SST`, `BST`), and execute (`R/S`) keystroke programs with conditional tests ($x \le y$, $x = 0$) and `GTO`.

### 2. CC 12C Platinum (`CC_12CP`)
- Includes all **CC 12C** financial, statistical, date, and programming functions plus:
- **Dual Operating Modes**: Switch between **RPN** (`f RPN`) and **Algebraic** (`f ALG`) modes with parenthesized expressions `( )`.
- **Additional Math Functions**: Square ($x^2$) and Undo/Backspace support.
- **Expanded Program & Register Capacity**: Larger keystroke program memory and register storage with full storage register arithmetic (`STO +`, `STO -`, `STO ×`, `STO ÷`).

### 3. CC 15C Scientific (`CC_15C`)
- **Scientific & Trigonometric Functions**: $\sin, \cos, \tan$, inverse trig ($\text{SIN}^{-1}, \text{COS}^{-1}, \text{TAN}^{-1}$), hyperbolic functions (`HYP`), degrees (`DEG`), radians (`RAD`), and grads (`GRD`).
- **Logarithmic, Exponential & Power Functions**: $\sqrt{x}, e^x, \ln, 10^x, \log, y^x, 1/x, \%, \Delta\%$.
- **Complex Numbers, Matrices & Calculus/Solver**: Full support for complex stack mode (`I`, `Re≷Im`), matrix operations (`MATRIX`), numerical root solving (`SOLVE`), and numerical integration ($\int_y^x$).
- **Combinatorics, Probability & Conversions**: Factorial ($x!$), permutations ($P_{y,x}$), combinations ($C_{y,x}$), random number generator (`RAN#`), polar/rectangular conversions ($\rightarrow P, \rightarrow R$), and angle/time conversions ($\rightarrow \text{H.MS}, \rightarrow \text{H}, \rightarrow \text{RAD}, \rightarrow \text{DEG}$).
- **Full Keystroke Programmability**: Labels (`LBL`), subroutines (`GSB`, `RTN`), flags, loop control (`ISG`, `DSE`), and indirect addressing (`(i)`, `I`).

### 4. CC 16C Computer Scientist (`CC_16C`)
- **Integer Bases & Word Sizes**: Instant conversion and arithmetic across **Hexadecimal** (`HEX`), **Decimal** (`DEC`), **Octal** (`OCT`), and **Binary** (`BIN`) with configurable word sizes from **1 to 64 bits** (`WSIZE`), **1's Complement** (`1'S`), **2's Complement** (`2'S`), and **Unsigned** (`UNSGN`) representations, leading-zero display control (Flag `3`), temporary radix/status/memory previews (`SHOW HEX`/`DEC`/`OCT`/`BIN`, `STATUS`, `MEM`), and multi-window scrolling (`WINDOW`, `<`, `>`).
- **Bitwise, Shift, Rotate & Mask Operations**: Logical `AND`, `OR`, `XOR`, `NOT`; single- and multi-bit shifts and rotates (`SL`, `SR`, `ASR`, `RL`, `RR`, `RLC`, `RRC`, `RLn`, `RRn`, `RLCn`, `RRCn`), left-justify (`LJ`), bit masks (`MASKL`, `MASKR`), bit population count (`#B`), and bit set/clear/test (`SB`, `CB`, `B?`).
- **Double-Word & Floating-Point Arithmetic**: Double-length integer multiply (`DBL×`), divide (`DBL÷`), and remainder (`DBLR`), plus scientific **Floating-Point** mode (`FLOAT 0`–`9` / `FLOAT .`) with Carry (`C`) and Out-of-Range (`G`) status annunciators.
- **Programmer Keystroke Programmability**: Up to 203 program steps with hexadecimal labels (`LBL 0`–`9`, `A`–`F`), `GSB`/`GTO`/`RTN`, loop counters (`DSZ`, `ISZ`), flags `0`–`5` (`SF`, `CF`, `F?`), conditional comparisons, and index/indirect addressing (`I`, `(i)`).

---

## User Interface & Controls

- **Full-Function Portrait & Landscape Layouts**: Dedicated high-resolution 39-key faceplates in both portrait (top/bottom 5×4 split) and classic Voyager landscape (10×4) orientations across all four calculator modes.
- **Tactile Key Response & Hardware Keyboard**: Plays audio/haptic feedback immediately on key press (and **CC** badge tap) with configurable key trigger timing (`On release` by default, or `On press`), plus physical keyboard input in both portrait and landscape (including direct `A`–`F` hexadecimal entry in `16C` mode).
- **Interactive LCD**: Pure-Canvas vector 7-segment LCD rendering (`LcdSegmentRenderer`) supporting hexadecimal digits (`A`, `b`, `C`, `d`, `E`, `F`), radix suffixes (`h`, `d`, `o`, `b`), and active status annunciators (`-`, `*`/`↶`, `USER`/`RPN`/`ALG`, `( )`, `f`, `g`, `BEGIN`, `G`/`RAD`, `D.MY`, `C`, `PRGM`).
- **Light & Dark Theme Support**: Settings, Quick Guide navigation, and About automatically adapt to system Light and Dark mode while keeping the calculator screen framed in black.
- **Dynamic Launcher Icon**: Updates the app launcher icon automatically to match the active calculator mode by default (`Auto`), or lets you pin a specific icon (`12C`, `12C Platinum`, `15C`, or `16C`).
- **Automatic State Persistence**: Stack contents, financial registers, storage registers, modes, and programs are automatically saved on pause/exit and restored on launch for each calculator mode independently.

---

## Settings

Accessible by tapping the **CC** badge at the top right of the calculator faceplate:

- **Calculator Mode**: Switch seamlessly between **12C**, **12C Platinum**, **15C**, and **16C**.
- **Quick Guide**: View the built-in quick reference back-cover plate for the active calculator mode.
- **Always on**: Keep the screen awake while the calculator is open (default off).
- **Sound**: Enable or disable audible key click feedback on key press.
- **Vibration**: Configure haptic feedback intensity on key press (`Off`, `Low`, `Medium`, `High`).
- **Key Trigger**: Choose when keys trigger (`On release` by default, or `On press`).
- **Orientation**: Choose between `Auto` (full sensor), `Lock Landscape`, or `System`.
- **Decimal Separator**: Select the decimal and thousands separator format (`Dot (1,234.56)` by default, or `Comma (1.234,56)`).
- **App Icon**: Choose whether the launcher icon follows the active calculator mode (`Auto` by default) or stays pinned to a specific model (`12C`, `12C Platinum`, `15C`, or `16C`).
- **Program Editor**: View and edit the active calculator's in-memory keystroke program in `.txt` format with auto-aligned step numbers and `; <mnemonic>` comments across all four modes (`12C`: 99 steps, `12C Platinum`: 399 steps, `15C`: 448 steps, `16C`: 203 steps with `A`–`F` hex keycode support), with menu options to **Load Program**, **Save Program**, **Clear Program**, and view built-in **Help** while preserving stack and data registers.
- **Reset Calculator**: Clear and reset the active calculator's memory to factory defaults.
- **About Classic Calc**: View version details and project repository link.

---

## Developer Documentation

See [`DEV.md`](DEV.md) for details on the codebase structure, engine architecture, display protocol, build commands, and unit test suite.
