# FAQ Yeah

Game guides beside your game. Free, with no account, no ads and no tracking. Built for dual-screen Android handhelds such as the AYN Thor, and at home on foldables and phones.

**Get it:** the latest preview APK is on the [Releases page](https://github.com/vyse8/faq-yeah/releases). Android 8 or later, with Android System WebView 86 or newer.

## What it does

- **Reads TXT, HTML, PDF, CBZ and image guides offline.** Prose reflows to fit. ASCII maps and tables are found and kept whole.
- **Step view.** One instruction at a time in large type, with a Done button.
- **Two screens.** Opens on the smaller screen and leaves the controller with the game. Tap **Pad** to hand the buttons to the guide and back.
- **Foldables.** The map for your current section stays open beside or above the text. Folding shut keeps your place.
- **Follows your game.** Switches to the right guide when RetroArch loads a game, and jumps to your area using RetroAchievements location text. Both are optional.
- **Maps in one place**, with pins you can drop.
- **Fewer regrets.** Steps you can miss for good are flagged, and names of sections ahead stay hidden.
- **Saves guides as you browse.** Open a guide in the built-in browser and tap Save. You can also share files or links to the app.
- **Backup** of your whole library in one file.

## Connecting your game

- **RetroArch:** Settings, Network, turn on Network Commands.
- **RetroAchievements:** in the app, open Look, then enter your username and web API key. The key stays on your device and is sent only to RetroAchievements.

## Guides belong to their authors

FAQ Yeah has no guide library and does not crawl sites. It saves a page you are looking at, for your own use, when you press Save. Please support the people and sites who write guides.

## Building

The reader in `web/` is plain HTML, CSS and JavaScript with no build step. Open `web/index.html` through any local web server to work on it. The Android app in `android/` wraps the same files.

```
node --test tests/*.test.js            # guide parser
pip install playwright && playwright install chromium
python3 tests/ui.py                    # the reader in a real browser
cd android && ./gradlew assemblePreview testDebugUnitTest
```

`android/preview.keystore` is a public, throwaway key used only for preview builds.

Bundled libraries and fonts are listed in `web/vendor/README.md`.
