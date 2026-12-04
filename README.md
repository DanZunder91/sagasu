# Sagasu 探す

Find any app on your Android phone by typing in Latin letters, even when its name is written in
Japanese.

Android's app search only matches an app's name exactly as it is written, so an app called
カメラ or 天気予報 can only be found by typing kana or kanji. Android also doesn't let one app rename
other apps or add keywords to the launcher's search. So Sagasu is its own app search: open it from
its icon, or make it your home screen.

## What it does

| You type | It finds | Because |
| --- | --- | --- |
| `kamera` | カメラ | Katakana and hiragana are converted to romaji automatically |
| `suupaa` or `supa` | スーパーマーケット | Romaji can be spelled any common way (see below) |
| `settings`, `clock` | 設定, 時計 | The app's English name is searched when the phone shows another language |
| `maps` | an app with the package `org.example.city_maps` | Words from the package name are searched |
| `tenki` | 天気予報 | You gave it the tag `tenki` (kanji need this, see below) |
| `my` | an app you renamed "My Photos" | Your own name for the app is searched |

- **Rename and tag**: long-press any app. Tag ideas are suggested from the app's English name
  and package name.
- **Enter opens the first result**, which is highlighted.
- **Most used first**: the five apps you open most are shown at the top, and they win ties in search.
- **Open it three ways**: from its icon, as your home screen (Menu ⋮ → *Set as home screen*), or
  with the assist gesture, by choosing Sagasu as the digital assistant app in your phone's
  default-apps settings, where the phone offers that.
- **Latin keyboard**: the search box asks for an English keyboard layout. Switch to kana with the
  globe key whenever you like.
- **Work profile** apps are included.
- **Private**: Sagasu has no internet permission. Your names, tags and launch counts stay on the
  phone.

### Spellings that all work

Long vowels (`suupaa`, `supaa`, `supa`), `shi`/`si`, `chi`/`ti`, `tsu`/`tu`, `fu`/`hu`,
`ja`/`jya`/`zya`, `ou`/`o` (`toukyou` = `tokyo`), double consonants (`chiketto` = `chiketo`), and
`m`/`n` before `b`/`p` (`shimbun` = `shinbun`). Hiragana and katakana queries match either kana,
and full-width and half-width characters match their normal forms.

### Why kanji names need a tag

Android's built-in converter only knows the Chinese readings of kanji (東京 would become
"dong jing"), so Sagasu doesn't guess. Give the app a tag once: long-press it, write `tenki` under
*Search tags*, and save. Kana inside a kanji name still work: 東京ナビ is found by `nabi`.

## Install

Needs Android 10 or newer.

### 1. Build the APK

You need JDK 17 or newer and the Android SDK with platform 37 (Android Studio installs both). If
the SDK is not found, put its path in `local.properties`:

```properties
sdk.dir=/path/to/Android/sdk
```

Then:

```sh
./gradlew :app:assembleRelease
```

The APK is `app/build/outputs/apk/release/app-release.apk`. It is signed with your computer's
Android debug key, which is fine for your own phone; publishing it on a store would need a real
release key.

### 2. Put it on your phone

- **With a USB cable**: turn on *Developer options → USB debugging* on the phone, connect it, and run
  `adb install app/build/outputs/apk/release/app-release.apk`.
- **Without a cable**: copy the APK to the phone and open it. Allow installing from that app when
  Android asks.

### 3. Optional: make it your home screen

In Sagasu, open Menu ⋮ → *Set as home screen* and choose Sagasu. To go back, choose your old
launcher in the same setting.

## Limitations

- Kanji names need a tag (see above).
- Sagasu finds apps only, not contacts, files or web results.
- The search built into your phone's own launcher doesn't change: Android doesn't let other apps
  modify it. Search from Sagasu instead, or use Sagasu as your home screen.

## Development

```
app/src/main/java/app/sagasu/
  search/   matching: romaji, spelling variants, scoring (plain Kotlin, unit tested)
  data/     installed apps, English names, icons; your names, tags and launch counts
  ui/       Jetpack Compose screens
fixture/    test-only app with Japanese-named launcher icons
docs/       design notes
```

- **Unit tests**: `./gradlew :app:testDebugUnitTest`. They use ICU4J, which has the same
  transliteration rules as the ICU copy built into Android.
- **Try it on an emulator**: install both APKs. The fixture adds six launcher icons with
  Japanese-only names (カメラ, スーパーマーケット, ひらがなメモ, 天気予報, モバイルWallet, 東京ナビ):

  ```sh
  ./gradlew :app:assembleRelease :fixture:assembleDebug
  adb install app/build/outputs/apk/release/app-release.apk
  adb install fixture/build/outputs/apk/debug/fixture-debug.apk
  ```

- **See app names in Japanese** without changing the emulator's language (Android 13+), then
  restart Sagasu:

  ```sh
  adb shell cmd locale set-app-locales app.sagasu --locales ja-JP
  ```

How matching and ranking work: [docs/how-search-works.md](docs/how-search-works.md).
