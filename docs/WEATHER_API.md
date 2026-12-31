# Weather API

Any Android app can read the weather from Overcast: launchers, widgets, dashboards, watch companions. It includes the user's own icon style and units, so your app can match Overcast without any setup.

There are two ways in:

- **[Content provider](#content-provider):** current weather, hours, days, warnings and icons, whenever you ask. Android asks the user to allow it once per app. Use this for new apps.
- **[Gadgetbridge broadcast](#gadgetbridge-broadcast):** for apps that already support Gadgetbridge's weather broadcast.

## Content provider

### 1. Declare it

```xml
<uses-permission android:name="com.sameerasw.overcast.permission.READ_WEATHER" />

<queries>
    <package android:name="com.sameerasw.overcast" />
</queries>
```

### 2. Ask the user

`READ_WEATHER` is a runtime permission, so request it like location or camera. Overcast has to be installed first, because it's the app that defines the permission.

```kotlin
private const val READ_WEATHER = "com.sameerasw.overcast.permission.READ_WEATHER"

val askForWeather = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    if (granted) loadWeather()
}

askForWeather.launch(READ_WEATHER)
```

### 3. Read it

Query off the main thread.

```kotlin
val uri = Uri.parse("content://com.sameerasw.overcast.weather/current")

contentResolver.query(uri, arrayOf("location", "temperature_c", "condition_text", "icon_uri"), null, null, null)?.use { row ->
    if (row.moveToFirst()) {
        val location = row.getString(0)
        val celsius = row.getDouble(1)
        val condition = row.getString(2)
        val icon = Uri.parse(row.getString(3))
    }
}
```

There are no rows until Overcast has loaded weather for the first time. Pass `null` instead of the column names to get every column. Selections and sort orders are ignored.

### 4. Keep it up to date

While your app is running, watch for changes:

```kotlin
contentResolver.registerContentObserver(Uri.parse("content://com.sameerasw.overcast.weather"), true, observer)
```

To be told while it isn't running, add a receiver. Overcast only sends this to apps that hold the permission. It carries no data, so query the provider when it arrives.

```xml
<receiver android:name=".WeatherReceiver" android:exported="true">
    <intent-filter>
        <action android:name="com.sameerasw.overcast.action.WEATHER_UPDATED" />
    </intent-filter>
</receiver>
```

Both also fire when the user changes their icon style or units. Overcast refreshes on the schedule the user picked, every hour by default. In between, `current` follows the forecast, so asking again later can give a slightly different temperature.

## Tables

All of these are under `content://com.sameerasw.overcast.weather/`.

- Numbers are always metric. Convert them with the `*_unit` columns if you want to match the user's choice.
- Times are in milliseconds since 1970. `date` is a day in the place's time zone, like `2026-12-25`.
- `is_day` and `icon_tintable` are `1` or `0`.
- Any column can be `null`, because weather sources differ. Check with `isNull()`.
- New columns may be added. Existing ones won't be renamed or removed, so look them up by name.

### `current`

One row.

| Column | Type | Meaning |
| --- | --- | --- |
| `location` | text | Name of the place |
| `time_zone` | text | Its time zone, like `Asia/Colombo` |
| `updated_at` | integer | When Overcast last fetched the weather |
| `condition` | text | One of the [conditions](#conditions) |
| `condition_text` | text | Description to show, usually in the user's language |
| `is_day` | integer | |
| `icon_uri`, `icon_tintable` | text, integer | See [icons](#icons) |
| `temperature_c`, `feels_like_c`, `high_c`, `low_c`, `dew_point_c` | real | °C |
| `humidity`, `precipitation_chance`, `cloud_cover` | integer | % |
| `precipitation_mm` | real | mm |
| `wind_kph`, `wind_gust_kph` | real | km/h |
| `wind_direction` | real | Where it blows from, in degrees |
| `uv_index` | real | |
| `pressure_hpa` | real | hPa |
| `visibility_km` | real | km |
| `sunrise`, `sunset` | integer | |
| `source` | text | Weather source, like `Open-Meteo`. Please credit it where you show the weather. |
| `temperature_unit` | text | `celsius`, `fahrenheit` |
| `wind_unit` | text | `kph`, `mph`, `mps`, `knots` |
| `pressure_unit` | text | `hpa`, `inhg`, `mmhg`, `kpa` |
| `distance_unit` | text | `km`, `mi` |
| `precipitation_unit` | text | `mm`, `in` |

### `hourly`

From the current hour on, usually up to 48 hours.

`time`, `condition`, `condition_text`, `is_day`, `icon_uri`, `icon_tintable`, `temperature_c`, `feels_like_c`, `humidity`, `precipitation_chance`, `precipitation_mm`, `snowfall_cm`, `wind_kph`, `wind_gust_kph`, `wind_direction`, `uv_index`, `cloud_cover`

### `daily`

From today on. Empty for sources without a daily forecast.

`date`, `condition`, `condition_text`, `icon_uri`, `icon_tintable`, `high_c`, `low_c`, `precipitation_chance`, `precipitation_mm`, `snowfall_cm`, `wind_kph`, `wind_gust_kph`, `wind_direction`, `uv_index`, `sunrise`, `sunset`

Wind is the day's strongest.

### `alerts`

Official warnings that haven't ended.

| Column | Type | Meaning |
| --- | --- | --- |
| `id` | text | |
| `event`, `headline`, `description` | text | As written by the issuing office. Don't change the wording. |
| `severity` | text | `minor`, `moderate`, `severe`, `extreme`, `unknown` |
| `type` | text | Like `flood`, `wind` or `thunderstorm`, or `other` |
| `starts`, `ends` | integer | |
| `source` | text | The issuing office. Please show it with the warning. |

## Conditions

`clear`, `partly_cloudy`, `cloudy`, `fog`, `drizzle`, `rain`, `heavy_rain`, `sleet`, `snow`, `hail`, `thunderstorm`, `unknown`

## Icons

`icon_uri` opens a 256 × 256 PNG in the user's icon style, including icon packs they imported. Image libraries like Coil and Glide can load it directly:

```kotlin
val bitmap = contentResolver.openInputStream(icon)?.use(BitmapFactory::decodeStream)
```

- If `icon_tintable` is `1`, the icon is a white shape. Tint it with your own color.
- If it's `0`, the icon has its own colors. Show it as it is.
- The address changes with the icon style, so it's safe to cache.
- For other conditions, use `icon/<condition>/day` or `icon/<condition>/night`.

The icons belong to their authors. Load them when you need them instead of copying them into your app.

## Gadgetbridge broadcast

Overcast can send the weather to apps that receive [Gadgetbridge's weather broadcast](https://gadgetbridge.org/internals/development/weather-support/). Those apps show up in Overcast under **Settings → Location and sources → Send weather to**, and each one is off until the user turns it on.

- Action: `nodomain.freeyourgadget.gadgetbridge.ACTION_GENERIC_WEATHER`
- Extra: `WeatherGz`, a gzipped JSON array with one place
- Extra: `WeatherJson`, the same place as a JSON string, for apps that only read the older format

It's sent when a toggle is turned on and after every weather update.

## Trying it out

The normal adb shell can't hold the permission, so this needs root. An emulator image without Google Play works:

```bash
adb root
adb shell content query --uri content://com.sameerasw.overcast.weather/current
```

## Privacy

Overcast shares the name of the place but not its coordinates. Users can take the permission back at any time in Android's settings.
