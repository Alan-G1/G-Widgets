# Pulse: Remote Compose feasibility experiment

This branch is a research prototype, not a release. The existing Pulse implementation
and main remain unchanged; the extra widget is only for comparing rendering in the same
application. Signing policy and app ID are unchanged.

- AndroidX Remote Compose 1.0.0-alpha24 (2026-11-18).
- DrawInstructions exists from API 35 but may be flagged or unavailable. The first
  experiment deliberately gates on Android 16/API 36 and uses WIDGETS_V6. A positive
  getSupportedVersion is not proof of launcher compatibility.
- Host-side discrete wall-clock variables select two cells per field from horizontal strips of ten
  pre-rendered Google Sans glyphs (700/500). No repeating app timer, network access,
  alarm, wake lock or foreground service. The system host must be tested separately
  for actual redraw cadence, off-screen scheduling and power use.
- The probe captures the current theme and 12/24h preference, uses existing drawable
  resources, and has a fixed 2x2 test layout. Responsive geometry, live theme/format
  changes, accessibility and click behavior are NOT release-ready.
- Android 12–14 cannot host DrawInstructions. Android 15 must be independently tested.
  The original Pulse TextClock prototype remains available, but its cross-device
  font guarantee is unresolved. The experiment reports an unavailable/failed status
  rather than silently pretending to be the Remote Compose clock.
- The signed alpha14 test APK is built on the private repository’s approved alpha branch.
  Install it over the existing G•Widgets app and select Pulse (RC test) in the widget picker.
  Physical Pixel and Samsung launcher tests are still needed.

## Device test gate

1. Check compilation and dependency compatibility (alpha24 may require newer SDK/AGP).
2. On Android 16/17 Pixel and Samsung, add Pulse (RC test). Confirm all six digits
   visibly change, including 59->00, hour/day rollover and both time formats.
3. Check logcat tag PulseRC: document size and reported host protocol. Verify actual
   launcher rendering, not merely successful updateAppWidget().
4. Verify seconds after backgrounding, screen-off/resume, time-zone changes and app
   process death (do not force-stop the package; that changes platform semantics).
5. Compare Perfetto CPU activity and batterystats with the original TextClock Pulse
   and without either widget, both visible and screen-off; check for 60fps redraws.
6. Verify theme changes, device-specific sizing, Google Sans glyph fidelity, and
   older Android fallback before any main merge. No release without these gates.

## Sources

- https://developer.android.com/develop/ui/views/appwidgets/layouts
- https://developer.android.com/reference/kotlin/androidx/compose/remote/creation/compose/layout/RemoteDrawScope
- https://developer.android.com/develop/ui/compose/system/remote-compose
- https://developer.android.com/jetpack/androidx/releases/compose-remote
- https://developer.android.com/reference/android/widget/RemoteViews.DrawInstructions
- https://developer.android.com/reference/kotlin/androidx/compose/remote/creation/compose/state/RemoteTimeVariables
- https://developer.android.com/reference/kotlin/androidx/compose/remote/creation/compose/layout/RemoteStateLayout.composable
- https://android.googlesource.com/platform/frameworks/support/+/706f6038fb9429bb5809ff499418735f4cd27762%5E2..706f6038fb9429bb5809ff499418735f4cd27762/
