package org.liberty.android.classiccalc.engine.cc15c;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.zip.GZIPInputStream;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.Timeout;

import static org.junit.Assert.*;
import static org.liberty.android.classiccalc.engine.cc15c.Engine15C.*;

/**
 * Verifies automatic, lossless migration of real 2,048-byte legacy {@code calc15} snapshots into
 * {@link Engine15C}, as well as rejection of corrupt or truncated payloads with {@code Pr Error}.
 */
public class Legacy15CMigrationTest {

    @Rule
    public Timeout globalTimeout = Timeout.seconds(10);

    // Fixture 1: Complex 3 + 4i in FIX 4, RAD mode, comma decimal, R0=12, R.5=99
    private static final String LEGACY_FIXTURE_1_GZIP_B64 =
            "H4sIAAAAAAAA/2P48P8/AwMzAwOUXsfHAAQHGCCAmYEDyuIBYhYg1oDyQWxGIJ7GgB+A1HBwQGiGCZwQWoERTsMB1H4eKBdmL6p7GBgalF69P71en8EBajaxAMM+HOA6GBwlwsQFJNg+CkbBKBgFgx2w0M0mWH0wCugE2CHU+hDLfzfT9wjBhAE6sstQAAgAAA==";

    // Fixture 2: Matrix A = [[4,7],[2,6]] inverted via 1/x into RESULT B (2x2), A marked A-- 2 2
    private static final String LEGACY_FIXTURE_2_GZIP_B64 =
            "H4sIAAAAAAAA/2NQ+P/p///dDAxQeh0fw40mXQYokIbSTAw8QJIFiDWgIiA2IwNhAFbDAeOxwc2DAHYIdYMBbj9MKQ+URnUPCMQwMDSA0BOgMU+IcAGGa7C4XArOugUE1y4dwGlCPdBWIACyNpBo9ygYBaNgFIwCBGCB0tB6AF4vsDHM5ESmp0PpSVCahWEUkAigQbw+xPLfzfQ9QjBhAJPo3EwACAAA";

    // Fixture 3: Program LBL A: x^2 - 2 RTN, SOLVE A result sqrt(2) in X
    private static final String LEGACY_FIXTURE_3_GZIP_B64 =
            "H4sIAAAAAAAA/2P48P+/kyMjAwOUXic3c6LlTAYGBoUwYbC4AYTmAQqxALEGAwSA2MwMmGAaGp8RRHAwwM2ZyAkSmAjnM3yQhxgDtZ8Dqo8HSsPdAwUNDB3bei2VsNhMCWBiMIc4guE6GBxl+M9KSM8CKrthFIyCUTAKaARg5a0CcjnMhFkej4JhBbh2ffq9CcRgh/DXh1j+u5m+RwgmDwD+10UrAAgAAA==";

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
            throw new AssertionError("Failed to decompress fixture", e);
        }
    }

    private static String tap(Engine15C e, int... keys) {
        String out = "";
        for (int k : keys) {
            e.keyPressed(k, false);
            e.keyPressed(k, true);
            out = e.executeCalc();
        }
        return out;
    }

    private static double val(String lcd, boolean commaDecimal) {
        String d = lcd.substring(0, lcd.length() - 11).trim().replace(" ", "");
        String norm = commaDecimal ? d.replace(".", "").replace(",", ".") : d.replace(",", "");
        double v = Double.parseDouble(norm);
        return lcd.charAt(lcd.length() - 11) == '1' ? -v : v;
    }

    @Test
    public void testMigrateComplexModeCommaDecimalAndPoolRegisters() {
        byte[] raw = decodeGzipFixture(LEGACY_FIXTURE_1_GZIP_B64);
        assertEquals(2048, raw.length);

        Engine15C e = new Engine15C(null, null);
        e.setTemporaryDisplayDelayMs(0L);
        String lcd = e.importStateBytes(raw);

        assertEquals("3,0000     ", lcd.substring(0, lcd.length() - 11));
        String ind = lcd.substring(lcd.length() - 11);
        assertEquals('1', ind.charAt(7)); // RAD
        assertEquals('1', ind.charAt(9)); // C

        assertEquals(4.0, val(tap(e, KEY_F, KEY_SUB), true), 1e-9);
        assertEquals(12.0, val(tap(e, KEY_RCL, KEY_0), true), 1e-9);
        assertEquals(99.0, val(tap(e, KEY_RCL, KEY_DOT, KEY_5), true), 1e-9);
    }

    @Test
    public void testMigrateMatrixLuAndInverseResult() {
        byte[] raw = decodeGzipFixture(LEGACY_FIXTURE_2_GZIP_B64);
        assertEquals(2048, raw.length);

        Engine15C e = new Engine15C(null, null);
        e.setTemporaryDisplayDelayMs(0L);
        String lcd = e.importStateBytes(raw);

        // X was RESULT B (2x2)
        assertEquals("B     2  2", lcd.substring(0, lcd.length() - 11).trim());
        // Inverse of [[4,7],[2,6]] is [[0.6,-0.7],[-0.2,0.4]]
        assertEquals(0.6, val(tap(e, KEY_1, KEY_ENTER, KEY_1, KEY_RCL, KEY_G, KEY_EXP), false), 1e-8);
        assertEquals(-0.7, val(tap(e, KEY_1, KEY_ENTER, KEY_2, KEY_RCL, KEY_G, KEY_EXP), false), 1e-8);
        assertEquals(-0.2, val(tap(e, KEY_2, KEY_ENTER, KEY_1, KEY_RCL, KEY_G, KEY_EXP), false), 1e-8);
        assertEquals(0.4, val(tap(e, KEY_2, KEY_ENTER, KEY_2, KEY_RCL, KEY_G, KEY_EXP), false), 1e-8);

        // Matrix A dimensions migrated cleanly (2x2)
        String aDesc = tap(e, KEY_RCL, KEY_CHS, KEY_SQRT);
        assertTrue(aDesc.startsWith("A") && aDesc.contains("2  2"));
    }

    @Test
    public void testMigrateSolveProgramAndContinueExecuting() {
        byte[] raw = decodeGzipFixture(LEGACY_FIXTURE_3_GZIP_B64);
        assertEquals(2048, raw.length);

        Engine15C e = new Engine15C(null, null);
        e.setTemporaryDisplayDelayMs(0L);
        String lcd = e.importStateBytes(raw);

        assertEquals(Math.sqrt(2.0), val(lcd, false), 1e-4);
        assertEquals(5, e.getState().program.size());
        // Execute migrated subroutine LBL A on 5 -> 5^2 - 2 = 23
        assertEquals(23.0, val(tap(e, KEY_5, KEY_GSB, KEY_SQRT), false), 1e-9);
    }

    @Test
    public void testRejectCorruptAndTruncatedSnapshots() {
        Engine15C e = new Engine15C(null, null);
        e.setTemporaryDisplayDelayMs(0L);

        String truncLcd = e.importStateBytes(new byte[128]);
        assertTrue(truncLcd.contains("Pr Error"));

        // Corrupt header/checksum on a VYGR snapshot
        byte[] valid = e.exportStateBytes();
        valid[valid.length - 1] ^= (byte) 0xff;
        String corruptLcd = e.importStateBytes(valid);
        assertTrue(corruptLcd.contains("Pr Error"));
    }
}
