# G•Weather — providers (2.2.0 alpha12)

Open-Meteo is the sole weather provider; choose Best Match, ECMWF IFS, ECMWF AIFS, DWD ICON or NOAA GFS. The app default is inherited unless a widget overrides it. Old widget preferences are retained; changing location or effective model invalidates the displayed snapshot and revision. Requests for the same coordinates and model are shared within a worker run. Geocoding is unchanged.

## References
- [Open-Meteo models](https://open-meteo.com/en/docs)
- [Open-Meteo OpenAPI](https://github.com/open-meteo/open-meteo/blob/main/openapi/forecast.yml)
- [Android widgets: configuration](https://developer.android.com/develop/ui/views/appwidgets/configuration)
- [Android widgets: advanced](https://developer.android.com/develop/ui/views/appwidgets/advanced)
- [WorkManager periodic work](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work)
- [Android shared preferences](https://developer.android.com/training/data-storage/shared-preferences)

## Alpha acceptance
- Install the signed alpha over 2.1.0; no package ID or signature changes.
- Test default and per-widget models, existing widgets, city changes, offline states and resizing.
- Check dark/light themes and EN/RU locales. Validate API responses in Russia/CIS separately.

## CI fixes
- Use `FrameLayout.LayoutParams` for the direct child of ScrollView ([Android Developers](https://developer.android.com/reference/android/widget/ScrollView)).
- Set the Robolectric runtime repository to Maven Central's canonical endpoint and enable full test exception output ([Robolectric configuration](https://robolectric.org/configuring/)). No tests are skipped.

## Home UI feedback (alpha03)
Compact horizontal category cards with dynamic palette icon containers, Google Sans labels and trailing chevrons. Existing weather artwork is reused without altering widget resources. [Android ImageView](https://developer.android.com/reference/android/widget/ImageView) · [LinearLayout](https://developer.android.com/reference/android/widget/LinearLayout).

## Weather settings (alpha04)
Compact preference rows and single-choice dialogs use bundled Google Sans and dynamic palette colors. Global model and temperature changes save immediately. Per-widget model selection is staged until city selection or Save settings. Celsius is the default; Fahrenheit is explicitly marked. The worker stores original Celsius precision separately from the legacy rounded cache. Unit changes only re-render widgets, without invalidating the cache or scheduling network work. Legacy cache values can be converted approximately until the next successful fetch. [Android dialogs](https://developer.android.com/develop/ui/views/components/dialogs) · [RadioButton](https://developer.android.com/reference/android/widget/RadioButton) · [Widget updates](https://developer.android.com/develop/ui/views/appwidgets/advanced).

## UI corrections (alpha05)
All home category cards share the maximum natural measured height at the current width and font scale, with narrower horizontal bounds and reduced padding. Weather settings end after the update interval; the existing attribution in city configuration links to the official Open-Meteo license page. Scrollbars are hidden while scrolling remains available. Content is clipped to the inset-safe viewport. [Android LinearLayout](https://developer.android.com/reference/android/widget/LinearLayout) · [Android View](https://developer.android.com/reference/android/view/View) · [Open-Meteo attribution](https://open-meteo.com/en/license).

## Rates screen (alpha06)
Removed the obsolete collection header and intro from the rates layout; retain the back button, selection summary, seven instrument switches and refresh button. Hide scrollbar without disabling scrolling, and clip content to inset-safe bounds. [Android View](https://developer.android.com/reference/android/view/View#attr_android:scrollbars) · [Edge-to-edge](https://developer.android.com/develop/ui/views/layout/edge-to-edge).

## Widget raster quality (alpha07)
Replace the fixed 240 dpi text/dial limit and 300 px Discs layers with native-density rendering, with uniform downsampling only when the estimated bitmap budget requires it. ARGB_8888 is retained for compatibility; the budget reserves 30% of the documented 1.5-screen limit. Text masks account for density metadata; explicitly sized dial and disc images use DENSITY_NONE. DiscFrame shares one raster across the largest reported side and all flipper/size variants, with a single cached raster per frame. Full RemoteViews updates, font weights, geometry, animations, and native TextClock behavior remain unchanged. The system picker XML/vector previews remain unchanged; in-app Discs and analog previews use the revised renderer. Device/launcher visual testing remains necessary.
- [AppWidgetManager bitmap limit](https://developer.android.com/reference/android/appwidget/AppWidgetManager)
- [Bitmap density](https://developer.android.com/reference/android/graphics/Bitmap#setDensity(int))
- [Flexible widget layouts](https://developer.android.com/develop/ui/views/appwidgets/layouts)
- [Advanced widgets and full updates](https://developer.android.com/develop/ui/views/appwidgets/advanced)
- [Paint flags](https://developer.android.com/reference/android/graphics/Paint)

## Raster CI regression (alpha08)
The weather glyph-width test now explicitly uses Robolectric native graphics and checks measured bundled-font width, physical density, and nontransparent glyph pixels. The separate disc geometry and budget tests remain enabled. Production rendering is unchanged from the successful alpha07 raster-budget commit. [Robolectric native graphics simulator](https://robolectric.org/simulator/) · [Android Paint](https://developer.android.com/reference/android/graphics/Paint) · [Android Bitmap](https://developer.android.com/reference/android/graphics/Bitmap).

## Single provider (alpha12)
Only Open-Meteo is supported. Provider name is informational, with no chooser or arrow; model and temperature selection remain interactive. The unused second-provider parser, resources and parser-specific tests are removed. A regression test verifies the provider row is non-clickable in both settings modes, and the five existing model identifiers and preference keys remain unchanged. [Android settings components and attributes](https://developer.android.com/develop/ui/views/components/settings/components-and-attributes).

## Pulse weather (2.3.0-alpha01)
Per-instance Classic/Pulse style, selected in the existing configuration with actual RemoteViews previews. Classic remains the default. Pulse uses the same dynamic background and seconds-pill drawable as G•Clock Pulse, existing weather icons, natural bundled Google Sans Bold masks at native density, responsive geometry and separate tap targets. The style-only change preserves cached readings and revisions, and does not enqueue a weather fetch when a reading is present. The single-provider launcher preview remains Classic; both styles are previewed in the configuration dialog. [RemoteViews](https://developer.android.com/reference/android/widget/RemoteViews) · [Flexible layouts](https://developer.android.com/develop/ui/views/appwidgets/layouts) · [Previews](https://developer.android.com/develop/ui/views/appwidgets/previews) · [Advanced widgets](https://developer.android.com/develop/ui/views/appwidgets/advanced).

## Pulse geometry corrections (2.3.0-alpha02)
Both Pulse pill backgrounds now use Android's system_app_widget_inner_radius instead of fixed 4dp, paired with the existing system background radius. The weather pill is centered and matches the actual temperature glyph bounds; it is no wider than the glyph height or 40% of the usable width. Temperature uses natural bundled Bold glyphs cropped to their ink bounds, rasterized at native density within the existing bitmap budget. The configuration preview uses the same renderer. No clock typography or classic layout changes. [Android 12 widget corners](https://developer.android.com/about/versions/12/features/widgets) · [System radius dimensions](https://developer.android.com/reference/android/R.dimen#system_app_widget_inner_radius) · [RemoteViews](https://developer.android.com/reference/android/widget/RemoteViews).

## Wide clock Pulse (2.3.0-alpha03)
Compact clock geometry is identical to alpha02 up to aspect ratio 1.5:1. The natural font sizes, column widths and gaps are recomputed together, with a linear reduction reaching 15% at 2.2:1 and above; the full-size background, optical centering, live seconds and system inner radius remain. Live and preview use the same geometry. Weather layouts and Classic are unchanged. [Android flexible widget layouts](https://developer.android.com/develop/ui/views/appwidgets/layouts) · [RemoteViews size methods](https://developer.android.com/reference/android/widget/RemoteViews).

## Weather refresh reliability (2.3.0-alpha04)
A transient download failure no longer marks a recent cached temperature stale. After two hours since the last successful retrieval, a small independent clock indicator appears on the next render and requests refresh when tapped; it does not change glyph or icon dimensions. Both weather styles keep the cache, use network-constrained work and retry transient network/HTTP 408/5xx failures up to twice (exponential 5/10 minute backoff), including partial failures. HTTP 429 waits at least one hour per configured widget; other HTTP client errors wait at least 30 minutes. Duplicate work skips recently retrieved readings and respects cooldown. The existing update interval row requests refresh, and tapping the weather shortcut requests a refresh when due. Logcat records sanitized failure classes and HTTP status codes. WorkManager timing is approximate, not guaranteed. [Android work constraints and backoff](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work) · [Open-Meteo API errors](https://open-meteo.com/en/docs) · [Free API limits](https://open-meteo.com/en/pricing).

## App UI design standard (2.3.0-alpha05)
Material 3 Expressive is mandatory in AGENTS.md. Existing native Views are styled to follow its visual language (not a migration to the official Compose component library): shared pill-shaped dynamic filled buttons with enabled/disabled states and ripple, preference cards, selected dialog rows, matching information dialog and rate switch state colors. Weather save/search, rates refresh and clock permission action use one button style. Keep native RemoteViews and existing widget geometries. [Material 3 Expressive](https://developer.android.com/develop/ui/compose/designsystems/material3) · [Buttons](https://developer.android.com/develop/ui/compose/components/button) · [Color state lists](https://developer.android.com/guide/topics/resources/color-list-resource) · [RippleDrawable](https://developer.android.com/reference/android/graphics/drawable/RippleDrawable).

## Style name Plus (2.3.0-alpha06)
Clock and weather share the visible, nontranslatable name Plus in all locales. The existing `pulse` persisted keys, resource identifiers and rendering classes are retained to preserve installed widgets. Historical release notes retain their original terminology. [Android string localization](https://developer.android.com/guide/topics/resources/localization) · [Untranslatable names](https://developer.android.com/studio/write/translations-editor).

## Paired widget sizing (2.3.0-alpha07)
Clock and Weather providers share dimensions via `paired_widget_dimensions.xml`: default 3×2 cells, fallback 150×100 dp, minimum resize 100×48 dp, horizontal and vertical resizing, no explicit maximum. Existing component IDs, rendering, style preferences and signing remain unchanged. Launcher grid metrics and cached provider metadata determine actual available sizes; installed widgets may need the launcher to reload metadata. [Android flexible widget layouts](https://developer.android.com/develop/ui/views/appwidgets/layouts).

## Dense-grid compatibility (2.3.0-alpha08)
Keep preferred initial placement at 3×2 cells, but lower both fallback dimensions to 72×72 dp and explicit resize minimums to 72×48 dp. This avoids imposing the 150dp fallback width on dense grids in hosts that consult minWidth/minHeight rather than target cell spans. Test the dimensional contract against a simulated dense 2×2 grid and the classic sizing calculations at smaller bounds. Host-specific behavior and cached metadata require device verification; no rendering, provider identity or signature changes. [Android widget sizing](https://developer.android.com/develop/ui/views/appwidgets/layouts) · [AppWidgetProviderInfo](https://developer.android.com/reference/android/appwidget/AppWidgetProviderInfo).

## 2×1 and 2×2 Plus faces (2.3.0-alpha09)
The owner corrected the desired initial placement to 2×1 cells, with 2×2 square faces mandatory on Pixel Launcher and Smart Launcher. Both providers advertise targetCellWidth=2 and targetCellHeight=1 with 72×48 dp fallback and resize floor. Both Plus renderers share a centered square face when host width/height is 0.65–1.20 (including the reported 250×357 ratio), and otherwise fill the host. This deliberately distinguishes the visible face from the grid allocation; actual launcher spans are not exposed in size options and unused space in the allocation remains transparent. Classic rendering is unchanged. Regression tests inflate actual clock and weather live and preview RemoteViews for square, non-square two-row and horizontal hosts. [Android widget sizing and exact layouts](https://developer.android.com/develop/ui/views/appwidgets/layouts) · [Provider metadata](https://developer.android.com/reference/android/appwidget/AppWidgetProviderInfo).

## Natural numeral spacing (2.3.0-alpha10)
Audited numeric widget layouts and rendering paths: explicit `tnum` was confined to the three Plus clock layouts and PulseViews measurement/preview paint. Replace those with proportional `pnum` for hours, minutes and seconds; fixed fields are sized by widest legal two-digit advances, rather than the current time. Other widget styles do not force `tnum` and keep their approved layouts and existing font behavior. Tests check all widget layout families for forced tabular settings and stretching, and native bundled-font measurements compare 11 with 88 and verify all valid pairs fit in horizontal and square Plus faces. Live font feature support on the actual device must still be verified. [TextView font features](https://developer.android.com/reference/android/widget/TextView#setFontFeatureSettings(java.lang.String)) · [Paint font features](https://developer.android.com/reference/android/graphics/Paint#setFontFeatureSettings(java.lang.String)) · [OpenType proportional figures](https://learn.microsoft.com/en-us/typography/opentype/spec/features_pt#tag-pnum).
