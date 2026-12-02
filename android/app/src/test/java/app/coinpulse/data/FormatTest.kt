package app.coinpulse.data

import app.coinpulse.core.Format
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    @Test
    fun `prices match the macOS app`() {
        assertEquals("$60,118.37", Format.price(60_118.37))
        assertEquals("$60,118", Format.price(60_118.37, compact = true))
        assertEquals("$72.67", Format.price(72.666))
        assertEquals("$0.9485", Format.price(0.94851))
        assertEquals("$0.05937", Format.price(0.059371))
        assertEquals("—", Format.price(null))
    }

    @Test
    fun `large numbers use suffixes`() {
        assertEquals("$1.27B", Format.large(1_270_000_000.0))
        assertEquals("$263.84K", Format.large(263_840.0))
    }

    @Test
    fun `percentages and arrows`() {
        assertEquals("+2.50%", Format.percent(2.5))
        assertEquals("-0.80%", Format.percent(-0.8))
        assertEquals("▼0.9%", Format.arrowPercent(-0.87, 1))
        assertEquals("5", Format.plain(5.0))
        assertEquals("2.5", Format.plain(2.5))
    }

    @Test
    fun `tiny status bar prices`() {
        assertEquals("60.1K", Format.tiny(60_118.0))
        assertEquals("1674", Format.tiny(1_674.44))
        assertEquals("72.7", Format.tiny(72.66))
        assertEquals("1h", Format.window(60))
        assertEquals("15m", Format.window(15))
    }
}
