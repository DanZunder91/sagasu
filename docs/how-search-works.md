# How search works

Sagasu compares what you type with several texts for every app, in several spellings, and
ranks the apps by the best match. The matching code is plain Kotlin with no Android
dependencies ([`search/`](../app/src/main/java/app/sagasu/search)), and is covered by unit tests
([`SearchEngineTest`](../app/src/test/java/app/sagasu/search/SearchEngineTest.kt)).

This is Sagasu's own search box, which finds the app you want to rename or tag. The phone's own
search knows only your names and tags: see [phone-search.md](phone-search.md).

## What is searched

| Source | Example | Weight |
| --- | --- | --- |
| Custom name (set by you) | `My Photos` | 1.0 |
| The app's name as the phone shows it | `カメラ` | 1.0 |
| Tags (set by you) | `tenki`, `weather` | 1.0 |
| The app's English name, when the phone shows another language | `Settings` for `設定` | 0.9 |
| Words from the package name | `city maps` from `org.example.city_maps` | 0.6 |

English names are read from each app's own resources with an English configuration, so they
are only there when the app ships an English translation.

Package words drop parts that say nothing about the app (`com`, `jp`, `co`, `android`, `app`,
`mobile`, …) and parts shorter than 3 letters.

## The three spellings of every text

1. **Compact**: Unicode NFKC (full-width `ＡＢＣ` → `abc`, half-width `ｶﾒﾗ` → `カメラ`), lower case,
   letters and digits only, and katakana folded into hiragana. So `カメラ`, `かめら` and `ｶﾒﾗ` are the
   same text.
2. **Romaji**: the text converted to Latin letters with ICU (`[^[:Han:]] Any-Latin; Latin-ASCII`),
   after removing long-vowel marks (`ー`). `カメラ` → `kamera`, `スーパーマーケット` → `supamaketto`.
3. **Loose romaji**: spelling differences folded together. It is applied to both the query and the
   app, so it only has to be consistent, not correct:
   - `tsu` → `tu`, `shi` → `si`, `sh` → `sy`, `chi` → `ti`, `ch` → `ty`, `ji` → `zi`, `j` → `zy`, `fu` → `hu`
   - `m` before `b`/`p` → `n` (`shimbun` = `shinbun`)
   - `ou` → `o`, repeated vowels → one (`toukyou` = `tookyoo` = `tokyo`)
   - repeated consonants → one (`chiketto` = `chiketo`)

## Why kanji need tags

ICU can only read kanji with their Chinese (Mandarin) readings: `東京` would become `dong jing`,
not `tokyo`. That would give wrong matches, so kanji are deliberately left out of the romaji
spelling (the `[^[:Han:]]` filter). Reading kanji the Japanese way needs a large dictionary and a
morphological analyser, which would make the app many megabytes bigger, and even then app names
often have unusual readings. A tag you add once is smaller and always right.

Kana inside a kanji name still work: `東京ナビ` is found by `nabi`.

## Scoring

For each text and spelling:

| Match | Score |
| --- | --- |
| Same text | 100 |
| Text starts with the query | 90 |
| A word starts with the query | 80 |
| Text contains the query (2+ letters; 4+ for package words) | 60 |

Words are split at spaces and punctuation, at camel case (`PhotoBook` → `Photo`, `Book`) and where
Latin letters meet Japanese (`モバイルWallet` → `モバイル`, `Wallet`).

A match through romaji loses 5 points, through loose romaji 15. The best score of an app is
multiplied by the weight of its source. Apps with the same score are listed alphabetically.

## Alphabetical order

The full list is sorted A–Z by each app's Latin spelling, in any phone language: kana names by
their romaji (`カメラ` under K), kanji names by their first tag or their English name (`時計` under C
for "Clock"). Names with no Latin spelling at all (kanji without a tag or English name) come last.

## Keyboard

The search box and the tag field ask the keyboard for an English layout (`hintLocales`), since
search is typed in romaji. It is only a hint: switch to a kana keyboard with the globe key when you
want to type kana. The name field has no hint, so a Japanese name can be typed as usual.
