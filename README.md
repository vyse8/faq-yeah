<p align="center"><img src="docs/banner.png" alt="FAQ Yeah: game guides beside your game" width="100%"></p>

<p align="center">
  <a href="https://github.com/vyse8/faq-yeah/releases"><img src="https://img.shields.io/github/v/release/vyse8/faq-yeah?include_prereleases&label=download&color=3a6cf4&style=for-the-badge" alt="Download"></a>
  <a href="https://github.com/vyse8/faq-yeah/actions/workflows/build.yml"><img src="https://img.shields.io/github/actions/workflow/status/vyse8/faq-yeah/build.yml?branch=main&label=tests&style=for-the-badge" alt="Tests"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-3a6cf4?style=for-the-badge" alt="GPL-3.0"></a>
</p>

**The game guide that knows where you are.** Lost? Tap **Where am I?** FAQ Yeah reads the names and dialogue on your game's screen and opens the walkthrough at that spot. It's free, with no account, ads or tracking. Every feature is included.

<p align="center"><img src="docs/where.png" alt="The guide has jumped to the boss that is on the game's screen" width="62%"></p>

Built for the AYN Thor and other dual-screen Android handhelds. Great on foldables. Works on any Android phone or tablet.

<table>
  <tr>
    <td width="50%"><img src="docs/home.png" alt="Home screen showing the game being played and a library of covers"></td>
    <td width="50%"><img src="docs/read.png" alt="A guide with a line marked and a checklist"></td>
  </tr>
  <tr>
    <td><b>It knows what you're playing.</b> Start a game and its guide opens by itself.</td>
    <td><b>Never lose your line.</b> Tap to mark your place. Each act or chapter is one page, and maps stay intact.</td>
  </tr>
  <tr>
    <td><img src="docs/step.png" alt="One instruction in large type with one button"></td>
    <td><img src="docs/ask.png" alt="A question answered from the guide, with a link to the source step"></td>
  </tr>
  <tr>
    <td><b>One step at a time.</b> Big type you can read at a glance, and one button.</td>
    <td><b>Ask instead of scrolling.</b> Answers come from your guide and link to the exact step.</td>
  </tr>
</table>

## Get it

1. On your device, open [Releases](https://github.com/vyse8/faq-yeah/releases) and download the APK.
2. Open it, and allow your browser to install apps if asked.
3. Type what you're playing.

Needs a 64-bit device with Android 8 or later with an up-to-date Android System WebView. FAQ Yeah is in preview, so save a backup now and then from Settings.

## Why you'll like it

**Where am I?**
- Works with any emulator, Android game or streamed game that shows English text on the main screen. No plugins or modified emulators.
- Reads pixel fonts, forgives misread letters, and asks you when two places fit.
- **New:** let it follow along. Turn it on in Settings, and the guide turns its own pages as you play. Still being tested.
- Runs entirely on your device. The picture is never saved or sent, and it only looks when you tap or turn on following.
- One screen? Share a screenshot to **Where am I?**, or use split screen.

**Guides in seconds**
- Start typing and pick your game from tens of thousands of titles.
- See the guides that exist for that exact game: GameFAQs for more than 18,000 games, StrategyWiki for more than 3,000.
- One tap opens the GameFAQs list and picks out the best rated walkthrough. Open it, tap **Save this guide**, and start reading.
- Whole free guidebooks in one tap, including big ones for *Ocarina of Time*, *Chrono Trigger* and *Final Fantasy VI* and *VII*, courtesy of [Wikibooks](https://en.wikibooks.org).
- Browse StrategyWiki, Zelda Dungeon, Neoseeker, VGMaps or anywhere else inside the app and save from there too. Multi-page guides join up one tap at a time.
- Opens TXT, HTML, PDF, CBZ, XLSX and pictures. Share files or links to it from any app.

**A shelf worth looking at**
- Box art appears by itself, from the [libretro thumbnail library](https://github.com/libretro-thumbnails/libretro-thumbnails) and Wikipedia.
- Prefer another box? Pick from the closest matches, or use your own picture.

**Made for two screens**
- Opens on the smaller screen and leaves your buttons with the game.
- Tap **Pad** to steer the guide with the controller, and tap again to hand it back.
- On a wide foldable, the map for your section sits beside the text.

**Follows your game**
- Works with RetroArch, any emulator started from ES-DE, RetroAchievements, and games installed as Android apps.
- Jumps to your current area in games that report it to RetroAchievements.
- A Goals tab shows achievements left to earn, flags missable ones, and finds each one in your guide.

**Looks out for you**
- Warns you about steps you can miss for good.
- Can hide the names of sections ahead, so the contents page never spoils anything.
- Drops pins on maps, searches everything, and backs up your whole library to one file.

**Yours to arrange**
- Seven color themes, three typefaces, and any text size.
- Translate a guide into your language, or ask it questions, with your own Gemini key or any OpenAI-compatible service. Entirely optional.

<p align="center"><img src="docs/fold.png" alt="A guide on an unfolded foldable" width="70%"></p>

## Connect your game

Open **Settings** in the app. Each one takes about a minute.

| You use | Do this |
| --- | --- |
| ES-DE | In ES-DE, press Start, open Other Settings, and turn on Custom Event Scripts and Debug Mode. In FAQ Yeah, choose your ES-DE folder. |
| RetroArch | In RetroArch, open Settings, Network, and turn on Network Commands. |
| RetroAchievements | Enter your username and web API key. |
| Android games | Allow usage access when asked. |

**Making a launcher or emulator?** Tell FAQ Yeah what's playing with one broadcast:

```
am broadcast -a app.faqyeah.PLAYING -p app.faqyeah --es game "Game name"
```

Preview builds use the package `app.faqyeah.preview`.

## Your data stays yours

Guides, progress and pins live on your device. FAQ Yeah goes online only for things you ask for: browsing, free guidebooks, box art, RetroAchievements, checking for updates, and the AI service you set up. The list of guides is built in, so finding one tells nobody what you play. To show a cover, it asks libretro's library on GitHub for that picture. If the game isn't in its built-in list, it looks up the name on Wikipedia. You can turn covers off in Settings. Keys you enter are sent only to the service they belong to. **Where am I?** works offline, and Android shows a sign for as long as you allow it.

## Guides belong to their authors

FAQ Yeah doesn't host guides or crawl sites. It saves the page you're looking at, for your own use, when you ask. Its pick on GameFAQs comes from reading the list already on your screen. The built-in list of guide addresses comes from [Wikidata](https://www.wikidata.org). Automatic downloads come only from Wikibooks, whose text is free to share. If a guide helped you, visit its site and thank whoever wrote it.

## Join in

Found a guide that reads badly, or have an idea? [Open an issue](https://github.com/vyse8/faq-yeah/issues). Tests on real hardware are especially welcome: say which device you have and what happened.

<details>
<summary><b>Build it yourself</b></summary>

The reader in `web/` is plain HTML, CSS and JavaScript with no build step. The Android app in `android/` wraps it.

```
node --test tests/*.test.js                                      # guide parser
pip install playwright && playwright install chromium
python3 tests/ui.py                                              # the reader in a real browser
cd android && ./gradlew assemblePreview testDebugUnitTest        # the app
python3 tests/shots.py                                           # the pictures on this page
```

Every push also runs on Android 12, 13 and 15 emulators with a simulated second screen. `android/preview.keystore` is a public, throwaway key used only for preview builds. Bundled libraries, fonts and models are listed in `web/vendor/README.md` and `android/app/src/main/ocr/README.md`.

</details>

Free software under the [GNU GPL 3.0](LICENSE). Screenshots show made-up games.
