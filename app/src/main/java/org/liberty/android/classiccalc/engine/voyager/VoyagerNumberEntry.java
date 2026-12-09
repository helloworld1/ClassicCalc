package org.liberty.android.classiccalc.engine.voyager;

/**
 * Interactive 10-digit mantissa + 2-digit {@code EEX} number entry buffer shared by Voyager calculators.
 */
public final class VoyagerNumberEntry {

    /** Immutable snapshot of an active entry state for CC 12C Platinum {@code g ↶} UNDO restoration. */
    public static final class Snapshot {
        private final boolean active;
        private final String mantissaDigits;
        private final int decimalIndex;
        private final boolean negMantissa;
        private final boolean eexActive;
        private final boolean negExp;
        private final int expTens;
        private final int expOnes;

        private Snapshot(
                boolean active,
                String mantissaDigits,
                int decimalIndex,
                boolean negMantissa,
                boolean eexActive,
                boolean negExp,
                int expTens,
                int expOnes) {
            this.active = active;
            this.mantissaDigits = mantissaDigits;
            this.decimalIndex = decimalIndex;
            this.negMantissa = negMantissa;
            this.eexActive = eexActive;
            this.negExp = negExp;
            this.expTens = expTens;
            this.expOnes = expOnes;
        }
    }

    private boolean active = false;
    private final StringBuilder mantissaDigits = new StringBuilder(10);
    private int decimalIndex = -1; // digit count before decimal point, or -1 if '.' not yet pressed
    private boolean negMantissa = false;
    private boolean eexActive = false;
    private boolean negExp = false;
    private int expTens = 0;
    private int expOnes = 0;

    public boolean isActive() {
        return active;
    }

    public boolean isNegativeDisplay() {
        return active && negMantissa;
    }

    public void cancel() {
        active = false;
        mantissaDigits.setLength(0);
        decimalIndex = -1;
        negMantissa = false;
        eexActive = false;
        negExp = false;
        expTens = 0;
        expOnes = 0;
    }

    /** Appends a digit {@code '0'..'9'} to the mantissa or shifts the 2-digit exponent. */
    public void appendDigit(int digit, VoyagerStack stack) {
        if (!active) {
            stack.push(VoyagerBcd.ZERO);
            startFresh();
        }
        if (eexActive) {
            expTens = expOnes;
            expOnes = digit;
        } else if (mantissaDigits.length() < 10) {
            // Do not allow more than 1 leading zero before decimal point
            if (decimalIndex < 0 && mantissaDigits.length() == 1 && mantissaDigits.charAt(0) == '0') {
                mantissaDigits.setCharAt(0, (char) ('0' + digit));
            } else {
                mantissaDigits.append((char) ('0' + digit));
            }
        }
        stack.x = toVoyagerBcd();
    }

    /** Appends the decimal point if not yet active and outside {@code EEX} entry. */
    public void appendDot(VoyagerStack stack) {
        if (!active) {
            stack.push(VoyagerBcd.ZERO);
            startFresh();
            mantissaDigits.append('0');
            decimalIndex = 1;
            stack.x = VoyagerBcd.ZERO;
            return;
        }
        if (eexActive || decimalIndex >= 0) {
            return;
        }
        if (mantissaDigits.length() == 0) {
            mantissaDigits.append('0');
        }
        decimalIndex = mantissaDigits.length();
        stack.x = toVoyagerBcd();
    }

    /** Activates scientific exponent entry ({@code EEX}), seeding {@code 1} when pressed first. */
    public void activateEex(VoyagerStack stack) {
        if (!active) {
            stack.push(VoyagerBcd.ONE);
            startFresh();
            mantissaDigits.append('1');
            eexActive = true;
            stack.x = VoyagerBcd.ONE;
            return;
        }
        if (!eexActive && (decimalIndex >= 0 || mantissaDigits.length() <= 7)) {
            if (mantissaDigits.length() == 0) {
                mantissaDigits.append('1');
            }
            eexActive = true;
        }
        stack.x = toVoyagerBcd();
    }

    /** Toggles exponent sign during {@code EEX}, or mantissa sign before {@code EEX}. */
    public void toggleChs(VoyagerStack stack) {
        if (eexActive) {
            negExp = !negExp;
        } else {
            negMantissa = !negMantissa;
        }
        stack.x = toVoyagerBcd();
    }

    /** Handles single-digit backspace ({@code 15C}/{@code 16C} {@code BSP}) when enabled. */
    public void backspace(VoyagerStack stack) {
        if (!active) {
            return;
        }
        if (eexActive) {
            if (expOnes != 0 || expTens != 0) {
                expOnes = expTens;
                expTens = 0;
            } else if (negExp) {
                negExp = false;
            } else {
                eexActive = false;
            }
        } else if (decimalIndex == mantissaDigits.length()) {
            decimalIndex = -1;
        } else if (mantissaDigits.length() > 0) {
            mantissaDigits.setLength(mantissaDigits.length() - 1);
            if (mantissaDigits.length() == 0) {
                mantissaDigits.append('0');
            }
        }
        stack.x = toVoyagerBcd();
    }

    /**
     * Handles single-digit {@code g ←} backspace on CC 12C Platinum, returning {@code true} if
     * deleting the final digit exited number entry to {@code 0}.
     */
    public boolean backspace12CP(VoyagerStack stack) {
        if (!active) {
            return true;
        }
        if (eexActive) {
            if (expOnes != 0 || expTens != 0) {
                expOnes = expTens;
                expTens = 0;
            } else if (negExp) {
                negExp = false;
            } else {
                eexActive = false;
            }
            stack.x = toVoyagerBcd();
            return false;
        }
        if (decimalIndex == mantissaDigits.length()) {
            decimalIndex = -1;
            stack.x = toVoyagerBcd();
            return false;
        }
        if (mantissaDigits.length() > 1) {
            mantissaDigits.setLength(mantissaDigits.length() - 1);
            if (decimalIndex > mantissaDigits.length()) {
                decimalIndex = -1;
            }
            stack.x = toVoyagerBcd();
            return false;
        }
        cancel();
        stack.x = VoyagerBcd.ZERO;
        return true;
    }

    /** Captures the current entry state for undo restoration. */
    public Snapshot captureSnapshot() {
        return new Snapshot(
                active,
                mantissaDigits.toString(),
                decimalIndex,
                negMantissa,
                eexActive,
                negExp,
                expTens,
                expOnes);
    }

    /** Restores a previously captured entry state and updates {@code stack.x} if active. */
    public void restoreSnapshot(Snapshot snap, VoyagerStack stack) {
        if (snap == null) {
            cancel();
            return;
        }
        active = snap.active;
        mantissaDigits.setLength(0);
        mantissaDigits.append(snap.mantissaDigits);
        decimalIndex = snap.decimalIndex;
        negMantissa = snap.negMantissa;
        eexActive = snap.eexActive;
        negExp = snap.negExp;
        expTens = snap.expTens;
        expOnes = snap.expOnes;
        if (active && stack != null) {
            stack.x = toVoyagerBcd();
        }
    }

    /** Commits active entry into {@code stack.x}, returning {@code true} if entry was active. */
    public boolean commit(VoyagerStack stack) {
        if (!active) {
            return false;
        }
        stack.x = toVoyagerBcd();
        stack.stackLiftEnabled = true;
        cancel();
        return true;
    }

    /** Evaluates the current input buffer as a normalized {@link VoyagerBcd}. */
    public VoyagerBcd toVoyagerBcd() {
        if (mantissaDigits.length() == 0) {
            return VoyagerBcd.ZERO;
        }
        StringBuilder sci = new StringBuilder();
        if (negMantissa) {
            sci.append('-');
        }
        int intLen = (decimalIndex >= 0) ? decimalIndex : mantissaDigits.length();
        sci.append(mantissaDigits, 0, intLen);
        if (decimalIndex >= 0 && decimalIndex < mantissaDigits.length()) {
            sci.append('.').append(mantissaDigits, decimalIndex, mantissaDigits.length());
        }
        int exp = (expTens * 10 + expOnes) * (negExp ? -1 : 1);
        if (exp != 0) {
            sci.append('E').append(exp);
        }
        return VoyagerBcd.parse(sci.toString());
    }

    /** Formats the live mid-entry string (10 LCD slots, decimal and thousands separators attached). */
    public String formatDisplay(boolean commaDecimal) {
        return formatDisplay(commaDecimal, false);
    }

    /**
     * Formats the live mid-entry string (10 LCD slots), optionally omitting the trailing decimal
     * separator before {@code .} is pressed (CC 16C {@code FLOAT} entry convention).
     */
    public String formatDisplay(boolean commaDecimal, boolean dotOnlyAfterDotKey) {
        char decChar = commaDecimal ? ',' : '.';
        char grpChar = commaDecimal ? '.' : ',';
        StringBuilder out = new StringBuilder(14);
        int len = mantissaDigits.length();
        int intDigits = (decimalIndex >= 0) ? decimalIndex : len;
        int slotsUsed = 0;

        int maxMantSlots = eexActive ? 7 : 10;
        for (int i = 0; i < len && slotsUsed < maxMantSlots; i++) {
            out.append(mantissaDigits.charAt(i));
            slotsUsed++;
            if (decimalIndex >= 0) {
                if (i == intDigits - 1) {
                    out.append(decChar);
                } else if (i < intDigits - 1 && ((intDigits - 1 - i) % 3 == 0)) {
                    out.append(grpChar);
                }
            } else {
                if (i == len - 1) {
                    if (!dotOnlyAfterDotKey) {
                        out.append(decChar);
                    }
                } else if ((intDigits - 1 - i) % 3 == 0) {
                    out.append(grpChar);
                }
            }
        }
        if (eexActive) {
            while (slotsUsed < 7) {
                out.append(' ');
                slotsUsed++;
            }
            out.append(negExp ? '-' : ' ');
            out.append((char) ('0' + expTens));
            out.append((char) ('0' + expOnes));
        } else {
            while (slotsUsed < 10) {
                out.append(' ');
                slotsUsed++;
            }
        }
        return out.toString();
    }

    private void startFresh() {
        active = true;
        mantissaDigits.setLength(0);
        decimalIndex = -1;
        negMantissa = false;
        eexActive = false;
        negExp = false;
        expTens = 0;
        expOnes = 0;
    }
}
