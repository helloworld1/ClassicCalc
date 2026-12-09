package org.liberty.android.classiccalc.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.liberty.android.classiccalc.ui.LcdSegmentRenderer.*;

import org.junit.Test;

/**
 * Unit tests for {@link LcdSegmentRenderer} verifying Voyager 7-segment bitmasks, running vs
 * error/memory text normalization across 12C/12CP/15C/16C, and vector contour metrics.
 */
public class LcdSegmentRendererTest {

    private static final class RecordingSink implements LcdSegmentRenderer.PathSink {
        int moveCount = 0;
        int closeCount = 0;
        float minX = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;

        private void record(float x, float y) {
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
        }

        @Override
        public void moveTo(float x, float y) {
            moveCount++;
            record(x, y);
        }

        @Override
        public void lineTo(float x, float y) {
            record(x, y);
        }

        @Override
        public void quadTo(float cx, float cy, float x, float y) {
            record(cx, cy);
            record(x, y);
        }

        @Override
        public void close() {
            closeCount++;
        }
    }

    @Test
    public void testNormalizationAcrossModesAndIdempotence() {
        // Thousands & European comma separators map to ';'
        assertEquals("1;234.56  ", normalizeDigitsText("1,234.56  ", false));
        assertEquals("1.234;56  ", normalizeDigitsText("1.234,56  ", false));

        // Running banner maps to upper-half r, u, n, i + 9 and is idempotent across blink frames
        String run1 = normalizeDigitsText(" RUNNIN9  ", true);
        assertEquals(" runnin9  ", run1);
        assertEquals(" runnin9  ", normalizeDigitsText(run1, true));
        assertEquals(" runnin9  ", normalizeDigitsText(" RUNNING  ", true));

        // Error and memory status strings map lowercase 'r' to lower-half 'R' (SEG_E | SEG_G)
        assertEquals(" ERRoR 0  ", normalizeDigitsText(" Error 0  ", false));
        assertEquals(" PR ERRoR ", normalizeDigitsText(" Pr Error ", false));
        assertEquals("P-08  R-12", normalizeDigitsText("P-08  r-12", false));
        assertEquals("P-0  R-101", normalizeDigitsText("P-0  r-101", false));

        // 16C hex & 15C matrix descriptors map 'C' to full-height '[' (SEG_A | SEG_D | SEG_E | SEG_F)
        assertEquals("9Ab[dEF1 .h", normalizeDigitsText("9AbCdEF1 .h", false));
        assertEquals("[--   2  2", normalizeDigitsText("C--   2  2", false));
    }

    @Test
    public void testSevenSegmentMasksForDigitsHexStatusAndRunning() {
        assertEquals(SEG_A | SEG_B | SEG_C | SEG_D | SEG_E | SEG_F, getSegmentMask('0'));
        assertEquals(SEG_B | SEG_C, getSegmentMask('1'));
        assertEquals(SEG_A | SEG_B | SEG_D | SEG_E | SEG_G, getSegmentMask('2'));
        assertEquals(SEG_A | SEG_B | SEG_C | SEG_D | SEG_G, getSegmentMask('3'));
        assertEquals(SEG_B | SEG_C | SEG_F | SEG_G, getSegmentMask('4'));
        assertEquals(SEG_A | SEG_C | SEG_D | SEG_F | SEG_G, getSegmentMask('5'));
        assertEquals(SEG_A | SEG_C | SEG_D | SEG_E | SEG_F | SEG_G, getSegmentMask('6'));
        assertEquals(SEG_A | SEG_B | SEG_C, getSegmentMask('7'));
        assertEquals(SEG_A | SEG_B | SEG_C | SEG_D | SEG_E | SEG_F | SEG_G, getSegmentMask('8'));
        assertEquals(SEG_A | SEG_B | SEG_C | SEG_D | SEG_F | SEG_G, getSegmentMask('9'));
        assertEquals(SEG_G, getSegmentMask('-'));
        assertEquals(0, getSegmentMask(' '));

        // Hex digits & radix letters
        assertEquals(SEG_A | SEG_B | SEG_C | SEG_E | SEG_F | SEG_G, getSegmentMask('A'));
        assertEquals(SEG_C | SEG_D | SEG_E | SEG_F | SEG_G, getSegmentMask('b'));
        assertEquals(SEG_A | SEG_D | SEG_E | SEG_F, getSegmentMask('['));
        assertEquals(SEG_A | SEG_D | SEG_E | SEG_F, getSegmentMask('C'));
        assertEquals(SEG_B | SEG_C | SEG_D | SEG_E | SEG_G, getSegmentMask('d'));
        assertEquals(SEG_A | SEG_D | SEG_E | SEG_F | SEG_G, getSegmentMask('E'));
        assertEquals(SEG_A | SEG_E | SEG_F | SEG_G, getSegmentMask('F'));
        assertEquals(SEG_C | SEG_E | SEG_F | SEG_G, getSegmentMask('h'));
        assertEquals(SEG_C | SEG_D | SEG_E | SEG_G, getSegmentMask('o'));
        assertEquals(SEG_A | SEG_B | SEG_E | SEG_F | SEG_G, getSegmentMask('P'));

        // Lower-half 'R' ("Error", "r-") vs upper-half 'r', 'u', 'n', 'i' ("running")
        assertEquals(SEG_E | SEG_G, getSegmentMask('R'));
        assertEquals(SEG_A | SEG_F, getSegmentMask('r'));
        assertEquals(SEG_B | SEG_F | SEG_G, getSegmentMask('u'));
        assertEquals(SEG_A | SEG_B | SEG_F, getSegmentMask('n'));
        assertEquals(SEG_B, getSegmentMask('i'));
        assertEquals(-0.038f, getHorizontalOffsetEm('r'), 1e-6f);
        assertEquals(0.0f, getHorizontalOffsetEm('8'), 1e-6f);
    }

    @Test
    public void testVectorContourMetricsAndSlant() {
        // Test '8' at 1.0f em scale -> 7 closed segment contours, exact 0.49 x 0.744 em box
        RecordingSink eight = new RecordingSink();
        appendMaskGeometry(getSegmentMask('8'), 1.0f, eight);
        assertEquals(7, eight.moveCount);
        assertEquals(7, eight.closeCount);
        assertEquals(0.030f, eight.minX, 0.015f);
        assertEquals(0.520f, eight.maxX, 0.015f);
        assertEquals(-0.760f, eight.minY, 0.005f);
        assertEquals(-0.016f, eight.maxY, 0.005f);

        // Verify rightward slant: top segment A sits further right than bottom segment D
        RecordingSink topA = new RecordingSink();
        appendMaskGeometry(SEG_A, 29.0f, topA);
        RecordingSink botD = new RecordingSink();
        appendMaskGeometry(SEG_D, 29.0f, botD);
        assertTrue((topA.minX + topA.maxX) > (botD.minX + botD.maxX));

        // Decimal dot: 1 contour above baseline
        RecordingSink dot = new RecordingSink();
        appendDotGeometry(29.0f, dot);
        assertEquals(1, dot.closeCount);
        assertTrue(dot.maxY < 0.0f);

        // Comma: 2 contours (dot above baseline + curved tail extending below baseline +Y)
        RecordingSink comma = new RecordingSink();
        appendCommaGeometry(29.0f, comma);
        assertEquals(2, comma.closeCount);
        assertTrue(comma.minY < 0.0f);
        assertTrue(comma.maxY > 4.0f);

        // 12C Platinum undo indicator at 40px scale: 1 unified closed contour above baseline
        RecordingSink undo = new RecordingSink();
        appendUndoIndicatorGeometry(40.0f, undo);
        assertEquals(1, undo.moveCount);
        assertEquals(1, undo.closeCount);
        assertEquals(0.126f * 40.0f, undo.minX, 0.5f);
        assertEquals(0.400f * 40.0f, undo.maxX, 0.5f);
        assertEquals(-0.391f * 40.0f, undo.minY, 0.5f);
        assertEquals(-0.218f * 40.0f, undo.maxY, 0.5f);
    }
}
