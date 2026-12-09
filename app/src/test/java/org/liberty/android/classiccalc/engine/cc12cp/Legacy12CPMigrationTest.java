package org.liberty.android.classiccalc.engine.cc12cp;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.zip.GZIPInputStream;
import org.junit.Test;

import static org.junit.Assert.*;
import static org.liberty.android.classiccalc.engine.cc12cp.Engine12CP.*;
import static org.liberty.android.classiccalc.engine.voyager.VoyagerKeys.*;

/**
 * Verifies automatic, lossless migration of real 5,556-byte ({@code 0x31324350} + {@code 0x15b0})
 * legacy {@code p} state dumps into {@link Engine12CP}, as well as rejection of corrupt or
 * truncated blobs.
 */
public class Legacy12CPMigrationTest {

    // Fixture 1: RPN + TVM (N=12, I=6.5, PV=-1000) + 25 cash flows (CF0=100, CF1..25=15) + D.MY + comma decimal
    private static final String LEGACY_FIXTURE_1_GZIP_B64 =
            "H4sIAAAAAAAA/wtwNjJkZGBg+A8EDA5pU2cyMTJfZhdkAAFDUx0DAwYGAwYCwMDA0AAEDA0IKiUaMEIxGDAh2GxAPA1JTgyugREuBteHAngYUcxkCCCLj+5GZJAMxNp6BnDgqg0JEOzuGQX0AgccRUfFqSiOLz2PpnXKAVq5w4QapgFshMohUFnOjCRNSD0jDu4DV0j8f4DSCm4Q2gBKO0DpACjNEIjbfCQxJnT7CLmPgWEysAaYABeWZODAUDEKRsFIBtX/0eFAu2gUjALyAHI7nglJGFkcW7t8VHxUnFJxZDAqPio+Kj4qPtLER8HgBgASaqpitBUAAA==";

    // Fixture 2: ALG mode + R.5=99 + R8=42 + stats points (10,2), (20,4)
    private static final String LEGACY_FIXTURE_2_GZIP_B64 =
            "H4sIAAAAAAAA/wtwNjJkZGBg+A8EDA5pU2cyMTJfZhdkAAEjPQMDBoYi/yIG/MDAwMDQAAIIqCQTMCGYbECsiyQFZzMyMjDCmFgN4WFEE2dC47Ngk0eIKaDLY9iTDMTaegZw4KoNCRCYORzYHTYKaAwOOIqOilNRHD3f4JEbBWQAQuUMjflw7gNXSPx/gNIKbhDaAEo7QOkAKM0QiNt8JDH0che9XMaShiYDa4AJSMIcGCpGwSgYyaD6PzocaBeNglFAHsDVjschzoQsjiTHjCyO1IVgxWEOGw5zmHCYw0iMO7H1H4j0F13FEXITOAeDe0bFR8VHxUfFR8XpLz4KBjcAAISZ+wq0FQAA";

    // Fixture 3: 253+ step PRGM with g GTO 260 at step 251, STO .5, g x^2, PC=251
    private static final String LEGACY_FIXTURE_3_GZIP_B64 =
            "H4sIAAAAAAAA/wtwNjJkZGBg+A8EDA5pU2cyMTJr8AkygICBnoEBg4KJsYKRAYMBA25gYGBoAAV4VJEGGJE5TAgmGxCrIEnB2YyMcD0oeuGAhxFdnNr8ZCDW1jOAA1dtSIAwItQamRoyMGN13iigGTjgKDoqTkVx7PmLsNwoIA7QupwiwIdzH7hC4v8DlFZwg9AGUNoBSgdAaYZA3OYjiTGh20fIfQwMk5l+M0xAEv6LoWIUYAMp/3X4m1kY/4/CkQar/w902hsFo4A8gKsdPyo+Kj4qPio+Kj4qPipOO/FRMLgBALrEyVq0FQAA";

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

    private static String tap(Engine12CP e, int... keys) {
        String out = "";
        for (int k : keys) {
            e.keyPressed(k, false);
            e.keyPressed(k, true);
            out = e.executeCalc();
        }
        return out;
    }

    private static double val(String lcd) {
        return val(lcd, false);
    }

    private static double val(String lcd, boolean commaDecimal) {
        String d = lcd.substring(0, lcd.length() - 11).trim().replace(" ", "");
        if (commaDecimal) {
            d = d.replace(".", "").replace(",", ".");
        } else {
            d = d.replace(",", "");
        }
        double v = Double.parseDouble(d);
        return lcd.charAt(lcd.length() - 11) == '1' ? -v : v;
    }

    @Test
    public void testMigrateRpnTvm25CashFlowsDmyCommaDecimal() {
        byte[] bytes = decodeGzipFixture(LEGACY_FIXTURE_1_GZIP_B64);
        assertEquals(State12CP.LEGACY_FILE_LEN, bytes.length);

        Engine12CP e = new Engine12CP(null, null);
        e.setTemporaryDisplayDelayMs(0L);
        String lcd = e.importStateBytes(bytes);

        // Comma decimal + D.MY + RPN indicators
        assertEquals("15,00", lcd.substring(0, lcd.length() - 11).trim());
        String ind = lcd.substring(lcd.length() - 11);
        assertEquals('1', ind.charAt(2)); // RPN
        assertEquals('1', ind.charAt(8)); // D.MY

        // 25 cash flows (CF0=100, CF1..25=15) -> NPV at i=6.5%
        double npv = val(tap(e, KEY_F, KEY_PV), true);
        assertTrue("Expected migrated 25-CF NPV > 250, got " + npv, npv > 250.0);

        // TVM PV was -1000
        assertEquals(-1000.0, val(tap(e, KEY_RCL, KEY_PV), true), 1e-6);
    }

    @Test
    public void testMigrateAlgRegistersAndStats() {
        byte[] bytes = decodeGzipFixture(LEGACY_FIXTURE_2_GZIP_B64);
        assertEquals(State12CP.LEGACY_FILE_LEN, bytes.length);

        Engine12CP e = new Engine12CP(null, null);
        e.setTemporaryDisplayDelayMs(0L);
        String lcd = e.importStateBytes(bytes);

        String ind = lcd.substring(lcd.length() - 11);
        assertEquals('0', ind.charAt(2)); // RPN off
        assertEquals('1', ind.charAt(3)); // ALG on

        assertEquals(99.0, val(tap(e, KEY_RCL, KEY_DOT, KEY_5)), 1e-6);
        assertEquals(42.0, val(tap(e, KEY_RCL, KEY_8)), 1e-6);
        assertEquals(15.0, val(tap(e, KEY_G, KEY_0)), 1e-6); // mean xbar of (10, 20)
    }

    @Test
    public void testMigrateHighStepProgramWithGto260AndRun() {
        byte[] bytes = decodeGzipFixture(LEGACY_FIXTURE_3_GZIP_B64);
        assertEquals(State12CP.LEGACY_FILE_LEN, bytes.length);

        Engine12CP e = new Engine12CP(null, null);
        e.setTemporaryDisplayDelayMs(0L);
        e.importStateBytes(bytes);

        String prgmLcd = tap(e, KEY_F, KEY_RS);
        assertTrue(prgmLcd.startsWith("251,43,33,260"));
        tap(e, KEY_F, KEY_RS); // back to RUN
    }

    @Test
    public void testRejectsCorruptOrTruncatedState() {
        Engine12CP e = new Engine12CP(null, null);
        e.setTemporaryDisplayDelayMs(0L);

        assertTrue(e.importStateBytes(new byte[100]).contains("Pr Error"));
        byte[] badMagic = decodeGzipFixture(LEGACY_FIXTURE_1_GZIP_B64);
        badMagic[0] ^= 0x55;
        assertTrue(e.importStateBytes(badMagic).contains("Pr Error"));
    }
}
