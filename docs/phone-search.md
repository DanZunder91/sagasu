# Your names in the phone's own search

Android gives other apps no way to rename an app or to add keywords to the launcher's search. What
a launcher's search does find is every launcher icon, by its label. So Sagasu makes launcher icons
of its own: a helper app, **Sagasu names** (`app.sagasu.names`), with one icon for each app that
you renamed or tagged. Each icon has your name followed by your tags as its label (for example
"天気予報 tenki weather") and the app's picture as its icon, and it opens the app. The launcher
tested (the Pixel launcher) matches the start of any word of a label, so `tenki` and `weather`
both find that icon.

Sagasu itself only names and tags apps; tapping an app in Sagasu opens its name and tags, not the
app. Each save updates the helper app.

App shortcuts (the menu you get by long-pressing an icon) would need no extra app, but they are
not a way in: the launcher tested (the Pixel launcher) doesn't search them.

## The template

A label is part of an app's manifest, so changing it means installing a new version of the app.
The `namepack` module is a template that Sagasu completes and installs on the phone. Its
manifest (made by `namepack/generate_slots.py`) declares 50 **slots**, `S00` to `S49`:

- Each slot is an `<activity-alias>` with a launcher intent filter, `android:enabled="false"` and a
  placeholder label such as `@@SAGASU_SLOT_07@@`.
- Its icon is an adaptive icon with a white background and the foreground
  `res/drawable-nodpi/s07.png`, a 1×1 placeholder.
- Every alias leads to one activity, `Open`. It looks up its slot in `assets/targets.txt` (lines
  like `S07<tab>com.example.weather/.Main`), starts that app and closes.

The template's unsigned release APK (about 60 KB) is bundled into Sagasu as an asset by the
`bundleNamePackTemplate` Gradle task. R8 keeps its code small. Resource names are kept
(`android.enableResourceOptimizations=false`) so that Sagasu finds the icon files by name.

## On the phone

When you save a name or tags, or tap **Add** or **Update** on the card, Sagasu:

1. Takes every app in the personal profile that has a custom name or tags and gives it a slot.
   An app keeps its slot from one version to the next, so a helper icon on the home screen
   keeps opening the same app. A new app takes a slot that no app has had before, and only when
   those run out one left behind by an app that is gone.
2. Edits the compiled `AndroidManifest.xml` (Android binary XML, see `BinaryXml.kt`). It replaces
   the placeholder label strings in the string pool, sets `android:enabled` to true for the slots
   in use and to false for the others, and raises `android:versionCode`.
3. Draws each app's icon into its slot's PNG: an adaptive icon with both its layers, at full size,
   and an old-style icon in the middle, on white. Then it writes `targets.txt`. Entries that were
   stored uncompressed (`resources.arsc`) stay uncompressed, as Android requires.
4. Signs the result with APK Signature Scheme v2 (apksig). The key is an RSA key made on the phone
   in the Android keystore. It can't be exported and stays there as long as Sagasu is installed.
5. Installs it with `PackageInstaller`.

Android asks before the first install, as it does for any app from outside a store, once Sagasu
has the *Install unknown apps* permission. Updates ask for `USER_ACTION_NOT_REQUIRED` (with the
`UPDATE_PACKAGES_WITHOUT_USER_ACTION` permission, Android 12+), so Android's own question is
skipped and an update can run right after every save. Google Play Protect may still show *App scan
recommended* for each new version, because each is an APK it has never seen. **More details →
Install without scanning** installs it and keeps it on the phone. **Scan app** sends it, with your
names and tags, to Google.

Sagasu remembers what it last installed: the slot, label and target of every icon. The card at the
top of the list stays for the first setup and as a fallback: **Add** installs the helper app for
names you already have, and **Update** appears when the helper app doesn't match your names and
tags, for example after an install was cancelled.

## Limits

- 50 slots. More renamed or tagged apps than that are left out, and the card says so.
- Apps in the work profile are left out. The helper app lives in the personal profile and can't
  open them.
- The helper icons also show in the app drawer, because the launcher's search and its drawer list
  the same icons.
- The phone's search matches your labels the way it matches any app name. It doesn't know
  Sagasu's romaji rules, so tag カメラ with `kamera` if you want to find it there.
- The Pixel launcher's search shows at most one result per package, and every helper icon is in
  one package, `app.sagasu.names`. So when two renamed apps both match what you type, only one of
  them shows. Give apps different names and tags, or type more letters.
- Each update may bring up Play Protect's *App scan recommended*.
- Android only accepts an update signed with the same key. A reinstalled Sagasu has a new key, so
  remove the old helper app first (Menu ⋮ → *Remove from phone search*).
