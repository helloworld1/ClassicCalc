package org.liberty.android.classiccalc.ui;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import java.util.Arrays;

/**
 * Pure-Canvas vector renderer for the 10-digit slanted 7-segment Voyager LCD, decimal/thousands
 * punctuation, leading minus annunciator, and CC 12C Platinum curved undo indicator.
 *
 * <p>Replaces external {@code .ttf} font assets while preserving exact glyph metrics, slant,
 * beveled segment joints, outer corner rounding, baseline alignment, and drop-shadow rendering.
 */
public final class LcdSegmentRenderer {

    public static final int SEG_A = 1 << 0; // Top horizontal
    public static final int SEG_B = 1 << 1; // Top-right vertical
    public static final int SEG_C = 1 << 2; // Bottom-right vertical
    public static final int SEG_D = 1 << 3; // Bottom horizontal
    public static final int SEG_E = 1 << 4; // Bottom-left vertical
    public static final int SEG_F = 1 << 5; // Top-left vertical
    public static final int SEG_G = 1 << 6; // Middle horizontal

    // Parametric cell metrics in normalized em units (1.0f == digit textSize)
    private static final float SLANT = 0.105f;
    private static final float U0 = 0.020f;
    private static final float U1 = 0.449f;
    private static final float V0 = 0.016f;
    private static final float V1 = 0.760f;
    private static final float VM = 0.4005f;
    private static final float TH = 0.095f;
    private static final float HALF_G = 0.0495f;
    private static final float GAP = 0.015f;

    /** Target sink for 2D vector path commands (decouples pure-Java geometry from Android Path). */
    interface PathSink {
        void moveTo(float x, float y);

        void lineTo(float x, float y);

        void quadTo(float cx, float cy, float x, float y);

        void close();
    }

    private static final class AndroidPathSink implements PathSink {
        Path target;

        @Override
        public void moveTo(float x, float y) {
            target.moveTo(x, y);
        }

        @Override
        public void lineTo(float x, float y) {
            target.lineTo(x, y);
        }

        @Override
        public void quadTo(float cx, float cy, float x, float y) {
            target.quadTo(cx, cy, x, y);
        }

        @Override
        public void close() {
            target.close();
        }
    }

    private final Path[] maskCache = new Path[128];
    private final AndroidPathSink pathAdapter = new AndroidPathSink();
    private Path dotPath;
    private Path commaPath;
    private Path undoPath;
    private float configuredDigitSize = -1.0f;
    private float configuredUndoSize = -1.0f;

    /**
     * Normalizes raw engine LCD digit text into display glyph codes, distinguishing upper-half
     * {@code "running"} letters from lower-half {@code "Error"} / {@code "r-"} letters and mapping
     * {@code ','} to {@code ';'} for thousands/radix comma rendering.
     */
    public static String normalizeDigitsText(String rawDigits, boolean isRunningProgram) {
        if (rawDigits == null || rawDigits.isEmpty()) {
            return "";
        }
        String formatted = rawDigits.replace(',', ';');
        String mapped = (!formatted.contains("r") || isRunningProgram)
                ? formatted.replace('R', 'r').replace('G', '9').replace('g', '9')
                : formatted.replace('r', 'R');
        return mapped.replace('U', 'u')
                .replace('I', 'i')
                .replace('N', 'n')
                .replace('C', '[');
    }

    /** Returns the 7-segment bitmask ({@link #SEG_A}..{@link #SEG_G}) for a normalized character. */
    public static int getSegmentMask(char ch) {
        switch (ch) {
            case '0':
                return SEG_A | SEG_B | SEG_C | SEG_D | SEG_E | SEG_F;
            case '1':
                return SEG_B | SEG_C;
            case '2':
                return SEG_A | SEG_B | SEG_D | SEG_E | SEG_G;
            case '3':
                return SEG_A | SEG_B | SEG_C | SEG_D | SEG_G;
            case '4':
                return SEG_B | SEG_C | SEG_F | SEG_G;
            case '5':
            case 'S':
            case 's':
                return SEG_A | SEG_C | SEG_D | SEG_F | SEG_G;
            case '6':
                return SEG_A | SEG_C | SEG_D | SEG_E | SEG_F | SEG_G;
            case '7':
                return SEG_A | SEG_B | SEG_C;
            case '8':
                return SEG_A | SEG_B | SEG_C | SEG_D | SEG_E | SEG_F | SEG_G;
            case '9':
            case 'g':
                return SEG_A | SEG_B | SEG_C | SEG_D | SEG_F | SEG_G;
            case '-':
            case '_':
                return SEG_G;
            case 'A':
            case 'a':
                return SEG_A | SEG_B | SEG_C | SEG_E | SEG_F | SEG_G;
            case 'B':
            case 'b':
                return SEG_C | SEG_D | SEG_E | SEG_F | SEG_G;
            case 'C':
            case '[':
                return SEG_A | SEG_D | SEG_E | SEG_F;
            case 'c':
                return SEG_D | SEG_E | SEG_G;
            case 'D':
            case 'd':
                return SEG_B | SEG_C | SEG_D | SEG_E | SEG_G;
            case 'E':
            case 'e':
                return SEG_A | SEG_D | SEG_E | SEG_F | SEG_G;
            case 'F':
            case 'f':
                return SEG_A | SEG_E | SEG_F | SEG_G;
            case 'G':
                return SEG_A | SEG_C | SEG_D | SEG_E | SEG_F;
            case 'H':
            case 'h':
                return SEG_C | SEG_E | SEG_F | SEG_G;
            case 'I':
                return SEG_B | SEG_C;
            case 'i':
                return SEG_B;
            case 'J':
            case 'j':
                return SEG_B | SEG_C | SEG_D;
            case 'L':
            case 'l':
                return SEG_D | SEG_E | SEG_F;
            case 'N':
                return SEG_C | SEG_E | SEG_G;
            case 'n':
                return SEG_A | SEG_B | SEG_F;
            case 'O':
            case 'o':
                return SEG_C | SEG_D | SEG_E | SEG_G;
            case 'P':
            case 'p':
                return SEG_A | SEG_B | SEG_E | SEG_F | SEG_G;
            case 'R':
                return SEG_E | SEG_G;
            case 'r':
                return SEG_A | SEG_F;
            case 'T':
            case 't':
                return SEG_D | SEG_E | SEG_F | SEG_G;
            case 'U':
                return SEG_B | SEG_C | SEG_D | SEG_E | SEG_F;
            case 'u':
                return SEG_B | SEG_F | SEG_G;
            case 'Y':
            case 'y':
                return SEG_B | SEG_C | SEG_D | SEG_F | SEG_G;
            case ']':
                return SEG_A | SEG_B | SEG_C | SEG_D;
            case '=':
                return SEG_D | SEG_G;
            default:
                return 0;
        }
    }

    /** Horizontal sidebearing adjustment in em units for upper-half running characters. */
    public static float getHorizontalOffsetEm(char normalizedChar) {
        if (normalizedChar == 'r' || normalizedChar == 'u' || normalizedChar == 'n') {
            return -0.038f;
        }
        return 0.0f;
    }

    /** Configures and caches scaled vector paths when layout dimensions change. */
    public void configure(float digitSizePx, float undoSizePx) {
        if (digitSizePx != configuredDigitSize) {
            configuredDigitSize = digitSizePx;
            Arrays.fill(maskCache, null);
            dotPath = buildAndroidPath(out -> appendDotGeometry(digitSizePx, out));
            commaPath = buildAndroidPath(out -> appendCommaGeometry(digitSizePx, out));
        }
        if (undoSizePx != configuredUndoSize) {
            configuredUndoSize = undoSizePx;
            undoPath = buildAndroidPath(out -> appendUndoIndicatorGeometry(undoSizePx, out));
        }
    }

    /** Draws a single normalized 7-segment character at {@code (originX, baselineY)}. */
    public void drawChar(Canvas canvas, char normalizedChar, float originX, float baselineY, Paint paint) {
        if (configuredDigitSize <= 0.0f) {
            return;
        }
        int mask = getSegmentMask(normalizedChar);
        if (mask == 0) {
            return;
        }
        Path path = maskCache[mask];
        if (path == null) {
            final int m = mask;
            final float sz = configuredDigitSize;
            path = buildAndroidPath(out -> appendMaskGeometry(m, sz, out));
            maskCache[mask] = path;
        }
        float drawX = originX + getHorizontalOffsetEm(normalizedChar) * configuredDigitSize;
        canvas.save();
        canvas.translate(drawX, baselineY);
        canvas.drawPath(path, paint);
        canvas.restore();
    }

    /** Draws a decimal point at {@code (dotX, dotBaselineY)}. */
    public void drawDecimalPoint(Canvas canvas, float dotX, float dotBaselineY, Paint paint) {
        if (dotPath == null || configuredDigitSize <= 0.0f) {
            return;
        }
        canvas.save();
        canvas.translate(dotX, dotBaselineY);
        canvas.drawPath(dotPath, paint);
        canvas.restore();
    }

    /** Draws a comma separator (dot + curved descending tail) at {@code (commaX, commaBaselineY)}. */
    public void drawComma(Canvas canvas, float commaX, float commaBaselineY, Paint paint) {
        if (commaPath == null || configuredDigitSize <= 0.0f) {
            return;
        }
        canvas.save();
        canvas.translate(commaX, commaBaselineY);
        canvas.drawPath(commaPath, paint);
        canvas.restore();
    }

    /** Draws the CC 12C Platinum curved undo arrow indicator at {@code (x, baselineY)}. */
    public void drawUndoIndicator(Canvas canvas, float x, float baselineY, Paint paint) {
        if (undoPath == null || configuredUndoSize <= 0.0f) {
            return;
        }
        canvas.save();
        canvas.translate(x, baselineY);
        canvas.drawPath(undoPath, paint);
        canvas.restore();
    }

    private interface GeometryBuilder {
        void build(PathSink sink);
    }

    private Path buildAndroidPath(GeometryBuilder builder) {
        Path p = new Path();
        p.setFillType(Path.FillType.WINDING);
        pathAdapter.target = p;
        builder.build(pathAdapter);
        pathAdapter.target = null;
        return p;
    }

    private static float sx(float u, float v, float size) {
        return (u + SLANT * v) * size;
    }

    private static float sy(float v, float size) {
        return -v * size;
    }

    /** Emits vector contours for all active segments in {@code mask} at the given pixel scale. */
    static void appendMaskGeometry(int mask, float size, PathSink out) {
        if ((mask & SEG_A) != 0) {
            appendSegmentA(size, out);
        }
        if ((mask & SEG_B) != 0) {
            appendSegmentB(size, out);
        }
        if ((mask & SEG_C) != 0) {
            appendSegmentC(size, out);
        }
        if ((mask & SEG_D) != 0) {
            appendSegmentD(size, out);
        }
        if ((mask & SEG_E) != 0) {
            appendSegmentE(size, out);
        }
        if ((mask & SEG_F) != 0) {
            appendSegmentF(size, out);
        }
        if ((mask & SEG_G) != 0) {
            appendSegmentG(size, out);
        }
    }

    private static void appendSegmentA(float s, PathSink out) {
        out.moveTo(sx(U0 + 0.030f, V1 - 0.015f, s), sy(V1 - 0.015f, s));
        out.quadTo(
                sx(U0 + 0.046f, V1, s), sy(V1, s),
                sx(U0 + 0.072f, V1, s), sy(V1, s));
        out.lineTo(sx(U1 - 0.072f, V1, s), sy(V1, s));
        out.quadTo(
                sx(U1 - 0.046f, V1, s), sy(V1, s),
                sx(U1 - 0.030f, V1 - 0.015f, s), sy(V1 - 0.015f, s));
        out.lineTo(sx(U1 - TH - GAP * 0.5f, V1 - TH, s), sy(V1 - TH, s));
        out.lineTo(sx(U0 + TH + GAP * 0.5f, V1 - TH, s), sy(V1 - TH, s));
        out.close();
    }

    private static void appendSegmentD(float s, PathSink out) {
        out.moveTo(sx(U0 + TH + GAP * 0.5f, V0 + TH, s), sy(V0 + TH, s));
        out.lineTo(sx(U1 - TH - GAP * 0.5f, V0 + TH, s), sy(V0 + TH, s));
        out.lineTo(sx(U1 - 0.030f, V0 + 0.018f, s), sy(V0 + 0.018f, s));
        out.quadTo(
                sx(U1 - 0.046f, V0, s), sy(V0, s),
                sx(U1 - 0.072f, V0, s), sy(V0, s));
        out.lineTo(sx(U0 + 0.072f, V0, s), sy(V0, s));
        out.quadTo(
                sx(U0 + 0.046f, V0, s), sy(V0, s),
                sx(U0 + 0.030f, V0 + 0.018f, s), sy(V0 + 0.018f, s));
        out.close();
    }

    private static void appendSegmentG(float s, PathSink out) {
        out.moveTo(sx(U0 + 0.044f, VM, s), sy(VM, s));
        out.lineTo(sx(U0 + TH + 0.004f, VM + HALF_G, s), sy(VM + HALF_G, s));
        out.lineTo(sx(U1 - TH - 0.004f, VM + HALF_G, s), sy(VM + HALF_G, s));
        out.lineTo(sx(U1 - 0.060f, VM, s), sy(VM, s));
        out.lineTo(sx(U1 - TH - 0.004f, VM - HALF_G, s), sy(VM - HALF_G, s));
        out.lineTo(sx(U0 + TH + 0.004f, VM - HALF_G, s), sy(VM - HALF_G, s));
        out.close();
    }

    private static void appendSegmentF(float s, PathSink out) {
        out.moveTo(sx(U0, V1 - 0.064f, s), sy(V1 - 0.064f, s));
        out.quadTo(
                sx(U0 + 0.002f, V1 - 0.038f, s), sy(V1 - 0.038f, s),
                sx(U0 + 0.018f, V1 - 0.026f, s), sy(V1 - 0.026f, s));
        out.lineTo(sx(U0 + TH, V1 - TH - GAP * 0.5f, s), sy(V1 - TH - GAP * 0.5f, s));
        out.lineTo(sx(U0 + TH, VM + HALF_G + GAP, s), sy(VM + HALF_G + GAP, s));
        out.lineTo(sx(U0 + 0.033f, VM + GAP, s), sy(VM + GAP, s));
        out.quadTo(
                sx(U0 + 0.005f, VM + GAP + 0.016f, s), sy(VM + GAP + 0.016f, s),
                sx(U0, VM + 0.052f, s), sy(VM + 0.052f, s));
        out.close();
    }

    private static void appendSegmentE(float s, PathSink out) {
        out.moveTo(sx(U0, VM - 0.036f, s), sy(VM - 0.036f, s));
        out.quadTo(
                sx(U0 + 0.006f, VM - GAP - 0.006f, s), sy(VM - GAP - 0.006f, s),
                sx(U0 + 0.033f, VM - GAP, s), sy(VM - GAP, s));
        out.lineTo(sx(U0 + TH, VM - HALF_G - GAP, s), sy(VM - HALF_G - GAP, s));
        out.lineTo(sx(U0 + TH, V0 + TH + GAP * 0.5f, s), sy(V0 + TH + GAP * 0.5f, s));
        out.lineTo(sx(U0 + 0.020f, V0 + 0.028f, s), sy(V0 + 0.028f, s));
        out.quadTo(
                sx(U0 + 0.003f, V0 + 0.045f, s), sy(V0 + 0.045f, s),
                sx(U0, V0 + 0.075f, s), sy(V0 + 0.075f, s));
        out.close();
    }

    private static void appendSegmentB(float s, PathSink out) {
        out.moveTo(sx(U1, VM + 0.038f, s), sy(VM + 0.038f, s));
        out.lineTo(sx(U1, V1 - 0.072f, s), sy(V1 - 0.072f, s));
        out.quadTo(
                sx(U1 - 0.004f, V1 - 0.044f, s), sy(V1 - 0.044f, s),
                sx(U1 - 0.020f, V1 - 0.032f, s), sy(V1 - 0.032f, s));
        out.lineTo(sx(U1 - TH, V1 - TH - GAP * 0.5f, s), sy(V1 - TH - GAP * 0.5f, s));
        out.lineTo(sx(U1 - TH, VM + HALF_G + GAP, s), sy(VM + HALF_G + GAP, s));
        out.lineTo(sx(U1 - 0.042f, VM + GAP, s), sy(VM + GAP, s));
        out.quadTo(
                sx(U1 - 0.010f, VM + GAP + 0.008f, s), sy(VM + GAP + 0.008f, s),
                sx(U1, VM + 0.038f, s), sy(VM + 0.038f, s));
        out.close();
    }

    private static void appendSegmentC(float s, PathSink out) {
        out.moveTo(sx(U1, V0 + 0.068f, s), sy(V0 + 0.068f, s));
        out.lineTo(sx(U1, VM - 0.042f, s), sy(VM - 0.042f, s));
        out.quadTo(
                sx(U1 - 0.010f, VM - GAP - 0.008f, s), sy(VM - GAP - 0.008f, s),
                sx(U1 - 0.042f, VM - GAP, s), sy(VM - GAP, s));
        out.lineTo(sx(U1 - TH, VM - HALF_G - GAP, s), sy(VM - HALF_G - GAP, s));
        out.lineTo(sx(U1 - TH, V0 + TH + GAP * 0.5f, s), sy(V0 + TH + GAP * 0.5f, s));
        out.lineTo(sx(U1 - 0.022f, V0 + 0.032f, s), sy(V0 + 0.032f, s));
        out.quadTo(
                sx(U1 - 0.004f, V0 + 0.045f, s), sy(V0 + 0.045f, s),
                sx(U1, V0 + 0.068f, s), sy(V0 + 0.068f, s));
        out.close();
    }

    /** Emits the slanted rounded decimal dot contour. */
    static void appendDotGeometry(float s, PathSink out) {
        float u0 = 0.026f;
        float u1 = 0.132f;
        float v0 = 0.016f;
        float v1 = 0.109f;
        float r = 0.036f;
        out.moveTo(sx(u0 + r, v0, s), sy(v0, s));
        out.lineTo(sx(u1 - r, v0, s), sy(v0, s));
        out.quadTo(sx(u1, v0, s), sy(v0, s), sx(u1, v0 + r, s), sy(v0 + r, s));
        out.lineTo(sx(u1, v1 - r, s), sy(v1 - r, s));
        out.quadTo(sx(u1, v1, s), sy(v1, s), sx(u1 - r, v1, s), sy(v1, s));
        out.lineTo(sx(u0 + r, v1, s), sy(v1, s));
        out.quadTo(sx(u0, v1, s), sy(v1, s), sx(u0, v1 - r, s), sy(v1 - r, s));
        out.lineTo(sx(u0, v0 + r, s), sy(v0 + r, s));
        out.quadTo(sx(u0, v0, s), sy(v0, s), sx(u0 + r, v0, s), sy(v0, s));
        out.close();
    }

    /** Emits the decimal dot + descending comma tail contours. */
    static void appendCommaGeometry(float s, PathSink out) {
        appendDotGeometry(s, out);
        out.moveTo(0.025f * s, 0.024f * s);
        out.lineTo(0.125f * s, 0.027f * s);
        out.quadTo(0.085f * s, 0.118f * s, -0.031f * s, 0.161f * s);
        out.quadTo(0.014f * s, 0.075f * s, 0.025f * s, 0.024f * s);
        out.close();
    }

    /** Emits a single unified contour for the CC 12C Platinum counter-clockwise undo arrow. */
    static void appendUndoIndicatorGeometry(float s, PathSink out) {
        float baseV = 0.301f;
        float cxOut = 0.284f;
        float rxOut = 0.116f;
        float ryOut = 0.090f;
        float cxIn = 0.288f;
        float rxIn = 0.066f;
        float ryIn = 0.043f;
        int steps = 16;

        out.moveTo((cxOut + rxOut) * s, sy(baseV, s));
        for (int k = 1; k <= steps; k++) {
            double theta = Math.PI * k / steps;
            float x = (float) (cxOut + rxOut * Math.cos(theta));
            float v = (float) (baseV + ryOut * Math.sin(theta));
            out.lineTo(x * s, sy(v, s));
        }
        // Left downward-pointing arrowhead
        out.lineTo(0.126f * s, sy(baseV, s));
        out.lineTo(0.199f * s, sy(0.218f, s));
        out.lineTo(0.266f * s, sy(baseV, s));
        // Inner arch back to right base
        for (int k = steps; k >= 0; k--) {
            double theta = Math.PI * k / steps;
            float x = (float) (cxIn + rxIn * Math.cos(theta));
            float v = (float) (baseV + ryIn * Math.sin(theta));
            out.lineTo(x * s, sy(v, s));
        }
        out.close();
    }
}
