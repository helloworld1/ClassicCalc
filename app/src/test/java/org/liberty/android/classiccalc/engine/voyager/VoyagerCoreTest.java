package org.liberty.android.classiccalc.engine.voyager;

import org.junit.Test;

import static org.junit.Assert.*;

/** Unit tests for shared pure-Java Voyager math, keycodes, number entry, display, and codec helpers. */
public class VoyagerCoreTest {

    @Test
    public void testVoyagerKeysRoundTrip() {
        for (int idx = 0; idx < 40; idx++) {
            int rc = VoyagerKeys.toVoyagerRowColCode(idx);
            if (idx == 35) {
                assertEquals(-1, rc);
            } else {
                assertEquals(idx, VoyagerKeys.fromVoyagerRowColCode(rc));
            }
        }
        assertEquals(7, VoyagerKeys.keyToDigit(VoyagerKeys.KEY_7));
        assertEquals(-1, VoyagerKeys.keyToDigit(VoyagerKeys.KEY_ADD));
    }

    @Test
    public void testVoyagerBcdAndSquare() {
        VoyagerBcd five = VoyagerBcd.fromLong(5L);
        assertEquals("25", five.square().toBigDecimal().stripTrailingZeros().toPlainString());
        VoyagerBcd neg = VoyagerBcd.parse("-12.5");
        assertEquals("156.25", neg.square().toBigDecimal().stripTrailingZeros().toPlainString());
    }

    @Test
    public void testVoyagerStateCodecCrcVerification() {
        byte[] payload = new byte[] {1, 2, 3, 4, 5, 6};
        byte[] encoded = VoyagerStateCodec.encode(VoyagerStateCodec.MODEL_12CP, 1, payload);
        assertTrue(VoyagerStateCodec.isVygrState(encoded));
        assertArrayEquals(payload,
                VoyagerStateCodec.decodePayload(encoded, VoyagerStateCodec.MODEL_12CP, 1));
        assertNull(VoyagerStateCodec.decodePayload(encoded, VoyagerStateCodec.MODEL_12C, 1));

        encoded[encoded.length - 1] ^= 0x01;
        assertNull(VoyagerStateCodec.decodePayload(encoded, VoyagerStateCodec.MODEL_12CP, 1));
    }

    @Test
    public void testNumberEntryBackspace12CPAndSnapshot() {
        VoyagerStack stack = new VoyagerStack();
        VoyagerNumberEntry entry = new VoyagerNumberEntry();

        entry.appendDigit(1, stack);
        entry.appendDot(stack);
        entry.appendDigit(2, stack);
        entry.appendDigit(5, stack);

        VoyagerNumberEntry.Snapshot snap = entry.captureSnapshot();
        assertFalse(entry.backspace12CP(stack)); // removes '5' -> "1.2"
        assertEquals(1.2, stack.x.toBigDecimal().doubleValue(), 1e-9);
        assertFalse(entry.backspace12CP(stack)); // removes '2' -> "1."
        assertFalse(entry.backspace12CP(stack)); // removes '.' -> "1"
        assertTrue(entry.backspace12CP(stack));  // removes '1' -> exits to 0
        assertFalse(entry.isActive());

        entry.restoreSnapshot(snap, stack);
        assertTrue(entry.isActive());
        assertEquals(1.25, stack.x.toBigDecimal().doubleValue(), 1e-9);
    }

    @Test
    public void testDisplayIndicatorsAndMemory12CP() {
        String ind = VoyagerDisplay.buildIndicators12CP(
                true, true, false, true, true, true, false, true, true, true, false);
        assertEquals("11011101110", ind);
        assertEquals("P-008 r-20", VoyagerDisplay.formatMemoryStatus12CP(8, 20));
        assertEquals("P-399 r-20", VoyagerDisplay.formatMemoryStatus12CP(399, 20));
        assertEquals("19 46  0-0", VoyagerDisplay.formatMemoryStatus15C(19, 46, 0, 0));
        assertEquals("A     2  3", VoyagerDisplay.formatMatrixDescriptor15C(0, 2, 3, false));
        assertEquals("A--   2  2", VoyagerDisplay.formatMatrixDescriptor15C(0, 2, 2, true));
        assertEquals(" Error  3 ", VoyagerDisplay.formatError15C(3));
        assertEquals(" Error 10 ", VoyagerDisplay.formatError15C(10));
    }

    @Test
    public void testScientificBcdAnd15CDisplayAndStats() {
        assertEquals(0.5, VoyagerBcd.fromLong(30L).sin(VoyagerBcd.AngleMode.DEG).toDouble(), 1e-9);
        assertEquals(0.0, VoyagerBcd.fromLong(180L).sin(VoyagerBcd.AngleMode.DEG).toDouble(), 1e-12);
        assertEquals(0.0, VoyagerBcd.fromLong(90L).cos(VoyagerBcd.AngleMode.DEG).toDouble(), 1e-12);
        assertEquals(1.0, VoyagerBcd.fromLong(100L).sin(VoyagerBcd.AngleMode.GRD).toDouble(), 1e-9);
        VoyagerBcd.Result tan90 = VoyagerBcd.fromLong(90L).tanWithOverflow(VoyagerBcd.AngleMode.DEG);
        assertTrue(tan90.overflowed);
        assertEquals(VoyagerBcd.MAX_POS.mantissa10, tan90.value.mantissa10);

        assertEquals(3.0, VoyagerBcd.fromLong(1000L).log10().toDouble(), 1e-9);
        assertEquals(1000.0, VoyagerBcd.fromLong(3L).exp10().toDouble(), 1e-9);

        // Generalized gamma factorial
        assertEquals(0.8862269255, VoyagerBcd.parse("0.5").gammaFactorialWithOverflow().value.toDouble(), 1e-9);
        assertEquals(1.772453851, VoyagerBcd.parse("-0.5").gammaFactorialWithOverflow().value.toDouble(), 1e-8);
        assertEquals(-0.9453087205, VoyagerBcd.parse("-3.5").gammaFactorialWithOverflow().value.toDouble(), 1e-9);
        VoyagerBcd.Result negFact = VoyagerBcd.fromLong(-2L).gammaFactorialWithOverflow();
        assertTrue(negFact.overflowed && negFact.value.negative);

        // P(5, 2) = 20, C(5, 2) = 10
        assertEquals(20.0, VoyagerBcd.permutationsWithOverflow(
                VoyagerBcd.fromLong(5L), VoyagerBcd.fromLong(2L)).value.toDouble(), 1e-9);
        assertEquals(10.0, VoyagerBcd.combinationsWithOverflow(
                VoyagerBcd.fromLong(5L), VoyagerBcd.fromLong(2L)).value.toDouble(), 1e-9);

        // Polar <-> Rectangular (3, 4) -> r=5, theta=36.86989765 deg
        VoyagerBcd.PolarResult pol = VoyagerBcd.toPolarWithOverflow(
                VoyagerBcd.fromLong(4L), VoyagerBcd.fromLong(3L), VoyagerBcd.AngleMode.DEG);
        assertEquals(5.0, pol.r.toDouble(), 1e-9);
        assertEquals(36.86989765, pol.theta.toDouble(), 1e-7);

        // 15C SCI / ENG / FIX formatting
        assertEquals("1.23     00", VoyagerDisplay.formatNumber15C(
                VoyagerBcd.parse("1.23456789"), VoyagerDisplay.Notation.SCI, 2, false));
        assertEquals("1.234567 00", VoyagerDisplay.formatNumber15C(
                VoyagerBcd.parse("1.23456789"), VoyagerDisplay.Notation.ENG, 8, false));
        assertEquals("10.0     00", VoyagerDisplay.formatNumber15C(
                VoyagerBcd.parse("9.999"), VoyagerDisplay.Notation.ENG, 2, false));
        assertEquals("1.000000-04", VoyagerDisplay.formatNumber15C(
                VoyagerBcd.parse("0.0001"), VoyagerDisplay.Notation.FIX, 2, false));

        // Stats R2..R7 linear regression & recallSums
        VoyagerStack st = new VoyagerStack();
        VoyagerBcd[] regs = new VoyagerBcd[10];
        java.util.Arrays.fill(regs, VoyagerBcd.ZERO);
        VoyagerStats2Var stats = new VoyagerStats2Var(2);
        st.x = VoyagerBcd.fromLong(1L);
        st.y = VoyagerBcd.fromLong(10L);
        stats.accumulate(st, regs, 1);
        st.x = VoyagerBcd.fromLong(2L);
        st.y = VoyagerBcd.fromLong(30L);
        stats.accumulate(st, regs, 1);
        stats.computeLinearRegression(st, regs);
        assertEquals(-10.0, st.x.toDouble(), 1e-9); // intercept b
        assertEquals(20.0, st.y.toDouble(), 1e-9);  // slope m
        stats.recallSums(st, regs);
        assertEquals(3.0, st.x.toDouble(), 1e-9);   // sumX
        assertEquals(40.0, st.y.toDouble(), 1e-9);  // sumY
    }
}
