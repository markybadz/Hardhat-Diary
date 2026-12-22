package com.example.sitelog

import com.example.sitelog.data.Weather
import org.junit.Assert.*
import org.junit.Test

class WeatherTest {
    private val sample = """{"type":"Feature","properties":{"timeseries":[
      {"time":"2026-12-22T05:00:00Z","data":{"instant":{"details":{"air_temperature":27.6,"wind_speed":3.2}},
        "next_1_hours":{"summary":{"symbol_code":"lightrain"},"details":{"precipitation_amount":0.4}},
        "next_6_hours":{"summary":{"symbol_code":"rainshowers_day"}}}},
      {"time":"2026-12-22T06:00:00Z","data":{"instant":{"details":{"air_temperature":29.1}}}},
      {"time":"2026-12-22T07:00:00Z","data":{"instant":{"details":{"air_temperature":31.4}}}}]}}"""

    @Test fun summarizesNowAndNextHours() {
        assertEquals("Light rain, 28°C, wind 3 m/s, 0.4 mm rain next hour. Next 6 h: rain showers, high 31°C", Weather.summarize(sample))
    }
    @Test fun missingTemperatureOrEmptyDataGivesNull() {
        assertNull(Weather.summarize("""{"properties":{"timeseries":[]}}"""))
        assertNull(Weather.summarize("""{"properties":{"timeseries":[{"data":{"instant":{"details":{}}}}]}}"""))
        assertNull(Weather.summarize("not json"))
    }
    @Test fun symbolNames() {
        assertEquals("Clear sky", Weather.describe("clearsky_day"))
        assertEquals("Partly cloudy", Weather.describe("partlycloudy_night"))
        assertEquals("Heavy rain", Weather.describe("heavyrain"))
        assertEquals("Light rain showers with thunder", Weather.describe("lightrainshowersandthunder_day"))
        assertEquals("Snow", Weather.describe("snow"))
    }
}
