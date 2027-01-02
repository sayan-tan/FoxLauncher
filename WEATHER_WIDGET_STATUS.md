# Weather Widget — Built vs. Left

## Built

- **Custom widget plugin & registration**
  - `src/app/pixelhome/widget/weather/PixelHomeWeatherWidgetPlugin.kt` — picker-only `CustomWidgetPlugin` (4×1 default, `minSpanX=2`, `minSpanY=1`, resizable X/Y, live Bengaluru preview, `ic_weather_clear_day` icon, opens `SettingsWeatherFragment`).
  - `res/values/config.xml` — registered after `PixelHomeQuoteWidgetPlugin` in `custom_widget_providers`.
- **Repository & data layer**
  - `src/app/pixelhome/widget/weather/WeatherRepository.kt` — private `pixelhome_weather_widget` `SharedPreferences`, one-time read-only seed from Glance city/unit if empty, Open-Meteo `current` + 3-day `daily` fetch and JSON cache, WMO-to-drawable and WMO-to-string-resource mapping.
  - `tests/src/app/pixelhome/widget/weather/WeatherRepositoryTest.kt` — `parseForecastJson` tests (current + 3-day daily, night/missing daily, missing `current`).
- **View & layouts**
  - `src/app/pixelhome/widget/weather/PixelHomeWeatherView.kt` — single view switching between Compact (default), Editorial, and Forecast groups + empty-city state; tap to refresh (or open settings if no city); tracks `LabelColors.clockColor`, `FontOverride.applyTypeface`, and weather/clock-color/font prefs while attached.
  - `res/layout/pixelhome_weather_widget.xml` and `res/drawable/bg_weather_icon_circle.xml`.
- **Settings & strings**
  - `src/app/pixelhome/settings/SettingsWeatherFragment.kt` and `res/xml/pixelhome_prefs_weather.xml` — Layout (`ListPreference`), City search (reusing `OpenMeteoWeatherProvider.searchCity`), Unit (C/F), Refresh interval (`CustomSeekBarPreference`, 15–180 min).
  - `res/values/strings_pixelhome.xml` and `res/values-it/strings_pixelhome.xml` — EN + IT strings appended at the end.
- **Build check**
  - `assembleAospWithoutQuickstepDebug` compiled and packaged cleanly.
  - Clock, Glance, Quote, and `ModelCallbacks.kt` remain untouched.

## Left

- **Run `WeatherRepositoryTest`** — not executed yet (located under instrumentation `tests/src/`; needs a connected device/emulator or a JVM unit-test source set).
- **On-device UI verification (Pixel 9a / Pixel 10 Pro)** — verify widget picker live preview, placement, resizing (4×1 Compact and ~2-row Editorial/Forecast), text/icon contrast with `LabelColors.clockColor`, custom launcher font updates, tap-to-refresh, and empty-city flow.
- **On-device settings & Glance isolation check** — verify city search, C/F switch, refresh interval, one-time read-only seed from Glance, and that Glance weather stays independent.
- **Other translations (later)** — only EN + IT are added per repo localization policy; remaining shipped locales can be translated once wording is settled.
