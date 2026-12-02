package app.coinpulse.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertEngineTest {
    private fun alert(kind: AlertKind, target: Double, repeat: Repeat = Repeat.ONCE) =
        PriceAlert(id = "a", symbol = "BTC", kind = kind, target = target, repeat = repeat, createdAt = 0)

    private fun at(price: Double, high: Double = price, low: Double = price, open: Double? = null) = Observation(price, high, low, open)

    @Test
    fun `above fires when crossed and a once alert switches off`() {
        val (updated, fired) = AlertEngine.evaluate(alert(AlertKind.ABOVE, 65_000.0), at(65_100.0), now = 1)
        assertEquals(Signal.UP, fired!!.signal)
        assertFalse(updated.enabled)
        assertEquals(1, updated.firedCount)
    }

    @Test
    fun `above does not fire below the target`() {
        assertNull(AlertEngine.evaluate(alert(AlertKind.ABOVE, 65_000.0), at(64_000.0), 1).second)
    }

    @Test
    fun `quick spike between checks still fires`() {
        val fired = AlertEngine.evaluate(alert(AlertKind.ABOVE, 65_000.0), at(64_500.0, high = 65_020.0), 1).second
        assertNotNull(fired)
    }

    @Test
    fun `below fires on the candle low`() {
        val fired = AlertEngine.evaluate(alert(AlertKind.BELOW, 1_500.0), at(1_510.0, low = 1_499.0), 1).second
        assertEquals(Signal.DOWN, fired!!.signal)
    }

    @Test
    fun `every-time alert does not spam while the price hovers at the line`() {
        var a = alert(AlertKind.ABOVE, 100.0, Repeat.EVERY_TIME)
        var fires = 0
        for (p in listOf(100.1, 99.8, 100.2, 99.7, 100.05, 99.9)) {
            val (next, fired) = AlertEngine.evaluate(a, at(p), 1)
            if (fired != null) fires++
            a = next
        }
        assertEquals(1, fires)
        assertTrue(a.enabled)
    }

    @Test
    fun `every-time alert re-arms after moving back past the gap`() {
        var a = alert(AlertKind.ABOVE, 100.0, Repeat.EVERY_TIME)
        var fires = 0
        for (p in listOf(101.0, 99.0, 101.0)) {
            val (next, fired) = AlertEngine.evaluate(a, at(p), 1)
            if (fired != null) fires++
            a = next
        }
        assertEquals(2, fires)
    }

    @Test
    fun `big move fires in both directions with the move size`() {
        val up = AlertEngine.evaluate(alert(AlertKind.MOVE, 5.0), at(106.0, open = 100.0), 1).second!!
        assertEquals(Signal.BIG_UP, up.signal)
        assertEquals(6.0, up.movePercent!!, 1e-9)
        assertEquals(Signal.BIG_DOWN, AlertEngine.evaluate(alert(AlertKind.MOVE, 5.0), at(94.0, open = 100.0), 1).second!!.signal)
        assertNull(AlertEngine.evaluate(alert(AlertKind.MOVE, 5.0), at(103.0, open = 100.0), 1).second)
    }

    @Test
    fun `big move re-arms once the move calms to half the threshold`() {
        var a = alert(AlertKind.MOVE, 5.0, Repeat.EVERY_TIME)
        a = AlertEngine.evaluate(a, at(106.0, open = 100.0), 1).first
        assertFalse(a.armed)
        assertFalse(AlertEngine.evaluate(a, at(103.0, open = 100.0), 2).first.armed)
        assertTrue(AlertEngine.evaluate(a, at(102.0, open = 100.0), 2).first.armed)
    }

    @Test
    fun `move alert without history does nothing`() {
        assertNull(AlertEngine.evaluate(alert(AlertKind.MOVE, 5.0), at(200.0), 1).second)
    }

    @Test
    fun `disabled alert never fires`() {
        assertNull(AlertEngine.evaluate(alert(AlertKind.ABOVE, 1.0).copy(enabled = false), at(5.0), 1).second)
    }

    @Test
    fun `kindFor picks the direction from the current price`() {
        assertEquals(AlertKind.ABOVE, AlertEngine.kindFor(70_000.0, 60_000.0))
        assertEquals(AlertKind.BELOW, AlertEngine.kindFor(50_000.0, 60_000.0))
    }
}
