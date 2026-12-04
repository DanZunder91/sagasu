# Sagasu 探す

Give the apps on your Android phone your own names and tags, so that your phone's own search finds
them by typing Latin letters, even when their names are written in Japanese.

Android's app search only matches an app's name exactly as it is written, so an app called
カメラ or 天気予報 can only be found by typing kana or kanji. Android also doesn't let one app rename
other apps or add keywords to the launcher's search. So Sagasu works around it: for the names and
tags you choose, it keeps a small helper app with one icon per app, and your phone's own search
finds those icons (see [Your names in the phone's own search](#your-names-in-the-phones-own-search)).

Sagasu is for naming apps, not for opening them. Tap an app in Sagasu to rename or tag it. Open
your apps from the phone's search or home screen as before.

## What it does

Sagasu's own search box finds the app you want to rename:

| You type | It finds | Because |
| --- | --- | --- |
| `kamera` | カメラ | Katakana and hiragana are converted to romaji automatically |
| `suupaa` or `supa` | スーパーマーケット | Romaji can be spelled any common way (see below) |
| `settings`, `clock` | 設定, 時計 | The app's English name is searched when the phone shows another language |
| `maps` | an app with the package `org.example.city_maps` | Words from the package name are searched |
| `tenki` | 天気予報 | You gave it the tag `tenki` (kanji need this, see below) |
| `my` | an app you renamed "My Photos" | Your own name for the app is searched |

- **Tap an app to rename or tag it.** Sagasu doesn't open apps. Tag ideas are suggested from the
  app's English name and package name.
- **Enter edits the first result**, which is highlighted.
- **Saving updates the phone's own search** right away (see below).
- **Latin keyboard**: the search box asks for an English keyboard layout. Switch to kana with the
  globe key whenever you like.
- **Work profile** apps are listed too, but only apps in the personal profile get into the phone's
  own search.
- **Private**: Sagasu has no internet permission. Your names and tags stay on the phone, unless
  you let Google Play Protect scan the helper app (see below).

### Spellings that all work

In Sagasu's search box: long vowels (`suupaa`, `supaa`, `supa`), `shi`/`si`, `chi`/`ti`,
`tsu`/`tu`, `fu`/`hu`, `ja`/`jya`/`zya`, `ou`/`o` (`toukyou` = `tokyo`), double consonants
(`chiketto` = `chiketo`), and `m`/`n` before `b`/`p` (`shimbun` = `shinbun`). Hiragana and katakana
queries match either kana, and full-width and half-width characters match their normal forms.

### Why kanji names need a tag

Android's built-in converter only knows the Chinese readings of kanji (東京 would become
"dong jing"), so Sagasu doesn't guess. Give the app a tag once: tap it, write `tenki` under
*Search tags*, and save. The tag works in the phone's own search too. Kana inside a kanji name
still work in Sagasu: 東京ナビ is found by `nabi`.

## Your names in the phone's own search

Sagasu can't change your launcher's search, but the launcher's search finds every app icon by its
name. So Sagasu makes a small extra app, **Sagasu names**, with one icon for each app you
renamed or tagged. An icon is called by your name followed by your tags, for example
"天気予報 tenki weather", looks like the real app, and opens it. The phone's search matches the
start of any word of a name, so typing `tenki` or `weather` there finds it.

1. In Sagasu, tap an app, give it a name or tags, and save.
2. The first time, Android asks you to allow Sagasu to install apps, then asks *Do you want to
   install this app?* for Sagasu names.
3. After that, each save updates the phone's search right away.

Google Play Protect may show *App scan recommended* when you save, because Sagasu builds each new
version of Sagasu names on the phone and Play Protect has never seen it. **More details → Install
without scanning** keeps it on the phone. **Scan app** sends the helper app, which contains your
names and tags, to Google.

The card at the top of the list does the same by hand: **Add** puts in names you already have,
and **Update** catches up when an update didn't go through. Menu ⋮ → *Add names to phone search*
works too.

Good to know:

- The phone's search shows at most one result per app (seen on the Pixel launcher), and all the
  helper icons belong to one app, Sagasu names. So when two renamed apps both match what you
  type, only one of them shows. Give them different names and tags, or type more letters.
- The helper app has room for 50 apps. Apps in the work profile aren't included.
- Its icons also appear in your app drawer, next to the real apps.
- An icon you put on the home screen keeps opening the same app after updates.
- To undo it all: Menu ⋮ → *Remove from phone search*.
- If you reinstall Sagasu, remove Sagasu names first. It is signed with a key that only Sagasu
  has, and a reinstalled Sagasu has a new key.

How it works: [docs/phone-search.md](docs/phone-search.md).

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

### 3. Name your apps

Open Sagasu, tap an app, give it a name or tags, and save. Allow the installs Android asks about
the first time (see [Your names in the phone's own search](#your-names-in-the-phones-own-search)).

## Limitations

- Kanji names need a tag (see above).
- Sagasu doesn't open apps. Open them from the phone's search or home screen.
- Your phone's own search knows only the names and tags you set, through the helper app, not
  Sagasu's romaji matching: it finds カメラ by `kamera` only if you tag it `kamera`.
- On the Pixel launcher, when two renamed apps both match what you type in the phone's search,
  only one of them shows (see above).
- Each save may bring up Google Play Protect's *App scan recommended*.

## Development

```
app/src/main/java/app/sagasu/
  search/   matching: romaji, spelling variants, scoring (plain Kotlin, unit tested)
  data/     installed apps, English names, icons; your names and tags
  namepack/ builds, signs and installs the "Sagasu names" helper app
  ui/       Jetpack Compose screens
namepack/   template of the helper app, bundled into Sagasu
fixture/    test-only app with Japanese-named launcher icons
docs/       design notes
```

- **Unit tests**: `./gradlew :app:testDebugUnitTest`. They use ICU4J, which has the same
  transliteration rules as the ICU copy built into Android. The helper-app tests build and sign a
  real helper app from the template; the signed result is kept in `app/build/namepack-test/`.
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
