package org.liberty.android.classiccalc.engine.cc16c;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.zip.GZIPInputStream;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.Timeout;

import static org.junit.Assert.*;
import static org.liberty.android.classiccalc.engine.cc16c.Engine16C.*;

/**
 * Verifies automatic, lossless migration of real 2,048-byte legacy {@code calc16} snapshots into
 * {@link Engine16C}, {@code "VYGR"} round-trips, and rejection of corrupt payloads with
 * {@code Pr Error}.
 */
public class Legacy16CMigrationTest {

    @Rule
    public Timeout globalTimeout = Timeout.seconds(10);

    // Snapshot 1: 64-bit HEX, Flags 0,3,4(C), R0=0x123456789ABCDEF1, I=2, X=0xABCDEF789ABCDEF1
    private static final String SNAP1_B64 =
            "H4sIAAAAAAAA/2NggIILMu/Prv7JsPoDvwLjg1cMH+/tmVXx/iyc5gEqYQZiDahyQQbiACMQN3AwMPyHAAYmqDjY3DATBhY0+wUuQmigHkkGfia4e2CgQelHPfNmcQaGuSUdnAwxRLpiFIyCUTAKRsFIBbD6RmigHUJjwIRLgh1CrQ+x/HczfQ88GAB6e0eYAAgAAA==";

    // Snapshot 2: FLOAT 4, comma decimal, R0=-12.5, R1=1.0 via I=1, X=2.5, Y=3.14
    private static final String SNAP2_B64 =
            "H4sIAAAAAAAA/2NggIIP//8zBDBB2A9eQWgYH0jzAClmINaAKmdhIA4wgggeKEeEGS4KFlediFAIsx9G8zA0MOgfQnUPEDQoPbt3er0+kbaPglEwCkbBKBjpALW+YRxAl9ADYPEfO4RaH2L572b6HiGYMAC5/ugFAAgAAA==";

    // Snapshot 3: DEC program LBL A..LBL B summing 1..I via DSZ with I=5 and PC=0
    private static final String SNAP3_B64 =
            "H4sIAAAAAAAA/2NggIEAIP4AYT54xcDKgAwCGHiAJDMQa0BFmICYkYEwAKvhIEIh1H4FmDtAFp5vgrsHC6hoYDpDjMGjYBSMglEwCkbBsAMNC70TrgBprg8N3NsSzsDr7d+saArZIdT6EMt/N9P3CMGEAVVa9nAACAAA";

    private static byte[] decodeGzipFixture(String b64) {
        byte[] compressed = Base64.getDecoder().decode(b64);
        try (GZIPInputStream gis = new GZIPInputStream(new ByteArrayInputStream(compressed));
             ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[1024];
            int n;
            while ((n = gis.read(buf)) != -1) {
                baos.write(buf, 0, n);
            }
            return baos.toByteArray();
        } catch (IOException e) {
            throw new AssertionError("Failed to decompress legacy fixture", e);
        }
    }

    private static String tap(Engine16C e, int... keys) {
        String out = "";
        for (int k : keys) {
            e.keyPressed(k, false);
            e.keyPressed(k, true);
            out = e.executeCalc();
        }
        return out;
    }

    private static String digits(String lcd) {
        return lcd.substring(0, lcd.length() - 11);
    }

    private static String inds(String lcd) {
        return lcd.substring(lcd.length() - 11);
    }

    @Test
    public void testMigrate64BitHexFlagsWindowAndPool() {
        byte[] raw = decodeGzipFixture(SNAP1_B64);
        assertEquals(2048, raw.length);

        Engine16C e = new Engine16C(null, null);
        e.setTemporaryDisplayDelayMs(0L);
        String lcd = e.importStateBytes(raw);

        // X=0xABCDEF789ABCDEF1 (entry reset window to 0 -> lower 8 digits 9ABCDEF1 with left dot), G=0, C=1
        assertEquals("9AbCdEF1 .h", digits(lcd));
        assertEquals('0', inds(lcd).charAt(6)); // G
        assertEquals('1', inds(lcd).charAt(9)); // C

        // RCL 0 -> 0x123456789ABCDEF1 (at WINDOW 0 shows lower 8 digits 9ABCDEF1 with left dot)
        assertEquals("9AbCdEF1 .h", digits(tap(e, KEY_RCL, KEY_0)));
        assertEquals("12345678 h.", digits(tap(e, KEY_F, KEY_ENTER, KEY_1)));
        // RCL I -> 2 (reset WINDOW 0 shows lower 8 digits 00000002 with left dot due to SF 3)
        tap(e, KEY_F, KEY_ENTER, KEY_0);
        assertEquals("00000002 .h", digits(tap(e, KEY_RCL, KEY_SST)));
    }

    @Test
    public void testMigrateFloatCommaDecimalAndIndirectPool() {
        byte[] raw = decodeGzipFixture(SNAP2_B64);
        assertEquals(2048, raw.length);

        Engine16C e = new Engine16C(null, null);
        e.setTemporaryDisplayDelayMs(0L);
        String lcd = e.importStateBytes(raw);

        assertEquals("2,5000     ", digits(lcd));
        assertEquals("5,6400     ", digits(tap(e, KEY_ADD))); // + 3.14 -> 5.6400
        String r0 = tap(e, KEY_RCL, KEY_0);
        assertEquals("12,5000    ", digits(r0));
        assertEquals('1', inds(r0).charAt(0)); // negative indicator
        assertEquals("1,0000     ", digits(tap(e, KEY_RCL, KEY_RS))); // RCL (i) -> 1.0000

        // FLOAT -> DEC conversion gives -26 (exp) * ... matching migrated value
        String dec = tap(e, KEY_DEC);
        assertTrue(digits(dec).endsWith("d"));
    }

    @Test
    public void testMigrateProgramAndVygrRoundTrip() {
        byte[] raw = decodeGzipFixture(SNAP3_B64);
        assertEquals(2048, raw.length);

        Engine16C e = new Engine16C(null, null);
        e.setTemporaryDisplayDelayMs(0L);
        e.importStateBytes(raw);

        // Execute migrated subroutine GSB A (sum 1..5 in DEC) -> 15 d
        assertEquals("      15 d", digits(tap(e, KEY_GSB, KEY_A)));
        assertEquals("      15 d", digits(tap(e, KEY_RCL, KEY_0)));

        // Round-trip through VYGR bytes preserves full state
        byte[] vygr = e.exportStateBytes();
        Engine16C e2 = new Engine16C(null, null);
        e2.setTemporaryDisplayDelayMs(0L);
        assertEquals("      15 d", digits(e2.importStateBytes(vygr)));
        assertEquals("      15 d", digits(tap(e2, KEY_0, KEY_RCL, KEY_0)));
    }

    @Test
    public void testRejectCorruptAndTruncatedSnapshots() {
        Engine16C e = new Engine16C(null, null);
        e.setTemporaryDisplayDelayMs(0L);

        assertTrue(e.importStateBytes(new byte[128]).contains("Pr Error"));

        byte[] valid = e.exportStateBytes();
        valid[valid.length - 1] ^= (byte) 0xff;
        assertTrue(e.importStateBytes(valid).contains("Pr Error"));
    }
}
