# Glaze

An icon-theme maker for Honor MagicOS that runs on the phone. Pick a tile shape and colour, choose where
the glyphs come from (Glaze's bundled libraries or any installed icon pack), change single apps, and export:
Glaze writes a `.hnt` theme into `Honor/Themes` that the Themes app lists under *Downloads › Icons*.

Built and tested on a Magic V5 (MagicOS 11). Kotlin, Jetpack Compose, minSdk 33.

## What it does

| Area | What you get |
| --- | --- |
| Library | Your themes with a live mini preview and export status; other `.hnt` files on the phone; the one permission Glaze needs (All files access, to write into `Honor/Themes`) |
| Preview | A corner of a home screen: this theme's icons on your real wallpaper, with a dock |
| Tile | Squircle, circle or rounded square; preset colours, the system's Material You tones, or custom hue/saturation/brightness; optional soft gradient like Honor's own tiles |
| Glyph | Auto-contrast, light, dark or an accent colour; glyph size in pixels |
| Icons from | Glaze glyphs (brand logo → app's monochrome layer → Arcticons → monogram) or an installed icon pack, with the gaps filled by Glaze glyphs |
| Per app | Tap any app: every candidate rendered on your tile, search 3,000+ brand logos, type a monogram, or shrink the original icon onto the tile |
| Settings page | Honor's own homepage glyphs redrawn flat (dark/white) or on small tiles in the theme's colours, for Settings and the apps that add tiles to that page |
| Control panel | Quick-settings active-tile and slider icon colour: monochrome or one colour |
| Wallpaper | Home and lock images picked from your photos, carried inside the theme |
| Live clock | Dial and hands drawn in the theme's colours (`dynamic_icons/`); calendar tile and date colour |
| Export | Builds the `.hnt` (icons, fallback mask and background, preview cards on your wallpaper, launcher colours) and opens Themes on the Icons tab |

Edits are kept as you make them, in Glaze's own storage. Export writes the theme file and replaces the
previous export; renaming a theme renames the file.

## Build

```sh
tools/fetch_glyphs.sh           # Simple Icons via npm, Arcticons via a sparse git clone, Material Symbols -> vendor/
python3 tools/extract_settings.py   # phone connected over adb: Honor's Settings glyphs -> app/src/main/assets/settings
python3 tools/make_bundle.py    # vendor/ -> app/src/main/assets (SVGs + lookup tables; not committed)
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`extract_settings.py` needs `pip install androguard loguru`. Without it the Settings-icons feature falls back
to reading glyphs from the installed apps at export time, which is less reliable.

Needs the Android SDK (`local.properties` with `sdk.dir`), JDK 17, Node (for `npm pack`) and git. The APK is
about 42 MB, nearly all of it the glyph libraries.

On the phone: open Glaze, allow *All files access*, make a theme, tap **Export**, then in Themes go to
*Downloads › Icons* and apply it from there. Applying only the icons leaves your wallpaper, lock screen and
always-on display as they are; applying a full theme resets them.

## Glyph libraries

Glaze draws every icon as a glyph on a tile. The glyphs come from these open libraries, bundled by
`tools/make_bundle.py`:

| Library | Used for | Licence |
| --- | --- | --- |
| [Simple Icons](https://simpleicons.org) | Brand logos, matched to the app's name (3,000+; also what the logo search in the per-app sheet lists) | [CC0 1.0](https://github.com/simple-icons/simple-icons/blob/develop/LICENSE.md) |
| [Arcticons](https://github.com/Arcticons-Team/Arcticons) by the Arcticons Team | Line icons matched by package name, for apps without a brand logo | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); Glaze thickens the strokes so they sit with filled glyphs, which is a modification under that licence |
| The app's own monochrome icon layer | Android 13+ themed-icon layer, read straight from the app's resources | Belongs to the app's publisher |
| [Material Symbols](https://fonts.google.com/icons) (outlined, weight 300) | A handful of Settings-page icons redrawn to match Honor's line weight | [Apache 2.0](https://github.com/google/material-design-icons/blob/master/LICENSE) |
| Honor's Settings glyphs | The Settings homepage icons, pulled off your own phone by `tools/extract_settings.py`; never committed | Honor's |

Order of preference for an app with no override: brand logo, the app's monochrome layer, Arcticons, then a
two-letter monogram. Brand logos belong to their owners; Simple Icons' CC0 covers the drawings, not the
trademarks.

## Foldables and tablets

Layout follows the window, not the device. Under 600 dp wide (a phone, or a folded Magic V) it is one
screen at a time. Wider than that, the library sits in a left pane and the theme being edited on the right;
when the window has a vertical hinge the divider is placed on it (androidx.window's FoldingFeature), so on a
book-style foldable the two panes land on the two halves. Inside an editor pane wider than 560 dp the
preview stays on the left while the controls scroll on the right, and the app grid takes as many columns as
fit. Fold and unfold re-measure in place; nothing is lost.

## Design

Flat and quiet, in the idiom of Apple's grouped lists, Linear and ChatGPT: a plain white or near-black page
that follows the system's light/dark setting, grouped cards with hairline separators, and one tint (blue) kept
for interactive state. Translucent material appears in exactly one place, the title bar once content scrolls
under it, the way an iOS navigation bar behaves; everything else is opaque so the content stays legible.
Controls are drawn to match (iOS-style segmented control, round-knob slider, ring-selected swatches) rather
than Material's defaults; Material 3 is used only for sheets, switches and dialogs. Type is
**Schibsted Grotesk** (SIL OFL, chosen from [FaceTypes](https://facetypes.xyz/), files in `fonts/` with the
licence).

## How the theme file is laid out

Everything Glaze knows about the format came from taking apart themes made with Peafowl and Honor's own
themes, and testing on the device. `engine/HntWriter.kt` and `engine/IconRenderer.kt` hold it all.

```
Name.hnt                      zip (deflated)
├── preview/                  folder entry (the Themes app silently skips files without folder entries)
│   ├── preview_icons_0.jpg   720×1560: a home screen's worth of icons, with labels, on the wallpaper
│   ├── icon_small.jpg, cover.jpg, preview_unlock_0.jpg
├── description.xml           <HwTheme> title/author/version 12
├── icons                     nested zip, STORED
│   ├── <package>.png         192 px, one per launcher app; the tile is 176 px inside it
│   ├── icon_mask.png         fallback shape for unlisted apps (the names official themes use)
│   ├── icon_background.png   fallback tile
│   ├── ic_bg.png, mask.png, ic_mask_0.png, ic_calendar_background.png   Peafowl-era names, kept for compatibility
│   └── dynamic_icons/com.hihonor.deskclock/ic_deskclock_{background,dial,hour,minute,second}.png  (+ com.huawei.deskclock, com.android.calendar)
└── com.hihonor.android.launcher   zip: theme.xml + night/theme.xml with the live calendar's date colour
```

Things that are not obvious: the launcher applies icons for any package name, not just a fixed list; the
fallback for unmapped apps only reshapes the original icon, it never recolours; dark-mode resources in app
parts are read from a top-level `night/` tree, not `res/drawable-night`; and the notification shade can't be
themed at all, since the framework loads apps' original icons there on purpose.

## Next

- Settings-homepage icons, quick-settings colours and Phone-app colours as parts of the same theme
- Wallpapers and fold live wallpapers
- Notice newly installed apps and offer a one-tap re-export
- Share a theme as a file; import a `.hnt` as a starting point

## Credits

Simple Icons (CC0) · Arcticons by the Arcticons Team (CC BY-SA 4.0, stroke width modified) · AndroidSVG
(Apache 2.0) · Haze by Chris Banes (Apache 2.0) · Schibsted Grotesk (SIL OFL 1.1).

## Licence

MIT. Personal project; not affiliated with Honor.
