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
    }
}
