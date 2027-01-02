package app.pixelhome.widget.weather

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherRepositoryTest {

    @Test
    fun parseForecastJson_parsesCurrentAndThreeDayDaily() {
        val json = JSONObject(
            """
            {
              "current": {
                "temperature_2m": 26.6,
                "weather_code": 2,
                "is_day": 1
              },
              "daily": {
                "time": ["2026-12-31", "2027-01-01", "2027-01-02"],
                "weather_code": [2, 61, 0],
                "temperature_2m_max": [30.4, 28.6, 31.2],
                "temperature_2m_min": [19.5, 18.2, 20.1]
              }
            }
            """.trimIndent()
        )

        val snapshot = WeatherRepository.parseForecastJson(json, "Bengaluru, Karnataka, India")
        assertNotNull(snapshot)
        snapshot!!
        assertEquals("Bengaluru, Karnataka, India", snapshot.city)
        assertEquals(27, snapshot.temp)
        assertEquals(2, snapshot.weatherCode)
        assertTrue(snapshot.isDay)
        assertEquals(3, snapshot.daily.size)
        assertEquals(WeatherDay("2026-12-31", 2, 30, 20), snapshot.daily[0])
        assertEquals(WeatherDay("2027-01-01", 61, 29, 18), snapshot.daily[1])
        assertEquals(WeatherDay("2027-01-02", 0, 31, 20), snapshot.daily[2])
    }

    @Test
    fun parseForecastJson_handlesNightAndMissingDaily() {
        val json = JSONObject(
            """
            {
              "current": {
                "temperature_2m": 18.2,
                "weather_code": 0,
                "is_day": 0
              }
            }
            """.trimIndent()
        )

        val snapshot = WeatherRepository.parseForecastJson(json, "Rome")
        assertNotNull(snapshot)
        snapshot!!
        assertEquals(18, snapshot.temp)
        assertFalse(snapshot.isDay)
        assertTrue(snapshot.daily.isEmpty())
    }

    @Test
    fun parseForecastJson_returnsNullWhenCurrentMissing() {
        assertNull(WeatherRepository.parseForecastJson(JSONObject("{}"), "Rome"))
    }
}
