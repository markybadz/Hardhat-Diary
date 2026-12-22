package com.example.sitelog.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Weather for the diary, from the phone's GPS position.
 *
 * Provider: MET Norway Locationforecast (free, no API key, data under CC BY 4.0 / NLOD 2.0, which allows commercial use with credit).
 * Only called when the user taps the button. The position is cut to 4 decimals (about 11 m), which is also what the provider requires.
 * No key or secret is stored in the app. If the connection fails nothing is changed.
 */
object Weather {
    const val ATTRIBUTION = "Weather data: MET Norway (CC BY 4.0)"
    private const val USER_AGENT = "HardhatDiary/0.4.2 github.com/markybadz/Hardhat-Diary"

    class WeatherException(message: String) : Exception(message)

    /** "lightrainshowersandthunder_day" -> "Light rain showers with thunder". */
    fun describe(symbolCode: String): String {
        val base = symbolCode.substringBefore('_').lowercase(Locale.ROOT)
        when (base) {
            "clearsky" -> return "Clear sky"
            "fair" -> return "Fair"
            "partlycloudy" -> return "Partly cloudy"
            "cloudy" -> return "Cloudy"
            "fog" -> return "Fog"
        }
        var s = base
        val thunder = s.contains("andthunder"); s = s.replace("andthunder", "")
        val intensity = when { s.startsWith("light") -> "Light "; s.startsWith("heavy") -> "Heavy "; else -> "" }
        s = s.removePrefix("light").removePrefix("heavy")
        val showers = s.endsWith("showers"); s = s.removeSuffix("showers")
        val kind = when (s) { "rain" -> "rain"; "sleet" -> "sleet"; "snow" -> "snow"; else -> return base.replaceFirstChar { it.uppercase() } }
        return (intensity + kind + (if (showers) " showers" else "") + (if (thunder) " with thunder" else "")).replaceFirstChar { it.uppercase() }
    }

    /** One line for the diary field, or null if the response has no usable data. Pure function, unit tested. */
    fun summarize(json: String): String? {
        val series = runCatching { JSONObject(json).getJSONObject("properties").getJSONArray("timeseries") }.getOrNull() ?: return null
        if (series.length() == 0) return null
        val now = series.getJSONObject(0).getJSONObject("data")
        val details = now.getJSONObject("instant").getJSONObject("details")
        val temp = details.optDouble("air_temperature", Double.NaN)
        if (temp.isNaN()) return null
        val wind = details.optDouble("wind_speed", Double.NaN)
        val symbol = now.optJSONObject("next_1_hours")?.optJSONObject("summary")?.optString("symbol_code")
            ?: now.optJSONObject("next_6_hours")?.optJSONObject("summary")?.optString("symbol_code")
        val rain1h = now.optJSONObject("next_1_hours")?.optJSONObject("details")?.optDouble("precipitation_amount", 0.0) ?: 0.0
        val sb = StringBuilder()
        if (!symbol.isNullOrBlank()) sb.append(describe(symbol)).append(", ")
        sb.append(Math.round(temp)).append("°C")
        if (!wind.isNaN()) sb.append(", wind ").append(Math.round(wind)).append(" m/s")
        if (rain1h > 0.0) sb.append(", ").append(String.format(Locale.US, "%.1f", rain1h)).append(" mm rain next hour")
        // Short forecast: the next 6 hours.
        val sixH = now.optJSONObject("next_6_hours")?.optJSONObject("summary")?.optString("symbol_code")
        var high = temp
        for (i in 0 until minOf(series.length(), 7)) high = maxOf(high, series.getJSONObject(i).getJSONObject("data").getJSONObject("instant").getJSONObject("details").optDouble("air_temperature", high))
        if (!sixH.isNullOrBlank()) sb.append(". Next 6 h: ").append(describe(sixH).lowercase(Locale.ROOT)).append(", high ").append(Math.round(high)).append("°C")
        return sb.toString()
    }

    suspend fun forPosition(lat: Double, lon: Double): String = withContext(Dispatchers.IO) {
        val url = URL("https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=${String.format(Locale.US, "%.4f", lat)}&lon=${String.format(Locale.US, "%.4f", lon)}")
        val c = url.openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 8000; c.readTimeout = 8000
            c.setRequestProperty("User-Agent", USER_AGENT)
            c.setRequestProperty("Accept", "application/json")
            val code = c.responseCode
            if (code != 200) throw WeatherException("The weather service answered with code $code.")
            summarize(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }) ?: throw WeatherException("The weather service sent no usable data.")
        } finally { c.disconnect() }
    }
}
