# Overcast ☁️
<p align="center">
<img width="100" height="100" alt="ic_playstore" src="https://github.com/user-attachments/assets/2f3e9b3f-6d22-48f4-af5c-91d9a1723258" />
<a href="https://play.google.com/store/apps/details?id=com.sameerasw.overcast&pcampaignid=web_share"> <img width="350" alt="image" src="https://github.com/user-attachments/assets/babf6b39-5634-406b-9ecd-1cab2e61276b" /> </a>
</p>

Weather is also Essential.
An immersive weather app for Android built with Material 3 Expressive. Further integrate with [Essentials](https://github.com/sameerasw/essentials) island and brief.

<p align="center">
  <a href="https://github.com/sameerasw/Overcast/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/sameerasw/Overcast?style=for-the-badge&logo=android&logoColor=%23fff&labelColor=%2348C&color=%2348C"></a>
  <a href="https://github.com/sameerasw/Overcast/issues/new?template=bug_report.yml"><img alt="Report a bug" src="https://img.shields.io/badge/Report-a%20bug-2a6?style=for-the-badge&logo=openbugbounty&logoColor=%23fff&labelColor=%232a6"></a>
  <a href="https://github.com/sameerasw/Overcast/issues/new?template=feature_request.yml"><img alt="Request a feature" src="https://img.shields.io/badge/Request-a%20feature-a26?style=for-the-badge&logo=apachespark&logoColor=%23fff&labelColor=%23a26"></a>
</p>

<p align="center">
<img width="33%" alt="rain" src="https://github.com/user-attachments/assets/93e83128-bb93-40c1-8472-ea5e689d877f" />
<img width="33%" alt="snow" src="https://github.com/user-attachments/assets/49997203-5c13-483a-b651-23f7e3b67a69" />
<img width="33%" alt="hot" src="https://github.com/user-attachments/assets/b877dbed-0814-4b73-9b43-10e00b57fcb3" />
</p>

<p align="center">
<h3 align="center"> <a href="https://crowdin.com/project/overcast" >Help us translate Overcast into your language!</a> </h3>
</p>

---

## Navigation

- [Forecast sources](#forecast-sources)
- [Essentials integration](#essentials-integration)
- [Installation](#installation)
- [Building](#building)
- [Contributing](#contributing)
- [Credits](#credits)


## Forecast sources

Overcast reads from the source you choose in settings. API keys are kept on the device.

| Source | API key | Notes |
| --- | --- | --- |
| Open-Meteo | No | Default. Forecast model can be pinned (ECMWF IFS HRES 0.1°, ECMWF IFS 0.25°, GFS, ICON, UK Met Office and others). |
| MET Norway (Yr) | No | |
| US National Weather Service | No | United States only. |
| IMGW-PIB | No | Poland only. Station measurements and official warnings (in Polish) from IMGW, on top of the Open-Meteo forecast. |
| Pirate Weather | Yes | |
| Tomorrow.io | Yes | |
| Visual Crossing | Yes | |
| OpenWeatherMap | Yes | |
| WeatherAPI.com | Yes | |
| The Weather Channel | Yes | Weather Company key. Free keys for personal weather station owners may only cover the daily forecast; current conditions and hourly are filled from it when not included. |
| Yandex Weather | Yes | Free key for personal, non-commercial use. Today and tomorrow only, 30 requests a day. No humidity or pressure. Yandex requires its attribution. |

NWS, IMGW-PIB, Pirate Weather, Visual Crossing and WeatherAPI.com bring their own weather alerts. The other sources use official warnings from the [FOSS Public Alert Server](https://alerts.kde.org). Not every region is covered.

## Custom icons

Weather icons can be replaced with your own by importing a zip file. See the [icon pack guide](docs/ICON_PACKS.md) for the file names and format.

## Essentials integration

Overcast is a Dynamic Island provider for [Essentials](https://github.com/sameerasw/essentials). Essentials binds to Overcast's island service once the user enables it there, and Overcast pushes its own icons, text and the expanded view.

- The service is declared with the `com.sameerasw.island.PROVIDER` action and only accepts the Essentials package.
- The compact pill and line are sent as data; the expanded view is rendered by Overcast and embedded by Essentials.
- Island options (when to show, alert peeks, effects) live in Overcast's settings.

## Weather for other apps

Launchers, widgets and watch apps can read the weather, forecast, warnings and icons from Overcast once you allow it. See the [weather API](docs/WEATHER_API.md) to add it to your app.

Apps that support Gadgetbridge's weather broadcast work too. Turn them on in Settings, under Location and sources.

## Installation

Download the latest APK from the [releases page](https://github.com/sameerasw/Overcast/releases/latest) and install it.

Requires Android 13 or newer.

## Building

You need Android Studio with a recent Android SDK (the project compiles against API 37.1) and JDK 21.

```bash
git clone https://github.com/sameerasw/Overcast.git
cd Overcast
./gradlew assembleGithubDebug
```

The debug APK is written to `app/build/outputs/apk/github/debug/`.

## Contributing

Bug reports, feature requests and pull requests are welcome. Use the [issue templates](https://github.com/sameerasw/Overcast/issues/new/choose) to report a problem or suggest something.

Help translate Overcast into your language on [Crowdin](https://crowdin.com/project/overcast).

Please read the [code of conduct](CODE_OF_CONDUCT.md) and the [security policy](SECURITY.md) before contributing.

## Credits

- [Open-Meteo](https://open-meteo.com) for the default forecast and geocoding data
- [FOSS Public Alert Server](https://alerts.kde.org) for official weather warnings worldwide
- Everyone behind the other forecast sources listed above.

## License

[MIT](LICENSE)


<p align="center">
  <a href="https://www.reddit.com/r/MadebySameerasw"><img  width="49%"  alt=" reddit-banner" src="https://github.com/user-attachments/assets/a5197458-d64a-4c6a-a6a3-9e1f36030205" /></a>
  <a href="https://t.me/tidwib"><img  width="49%"  alt=" telegram-banner" src="https://github.com/user-attachments/assets/425b3cc1-9ac6-46ec-8f48-71c7af9c9ca2" /></a>
</p>

