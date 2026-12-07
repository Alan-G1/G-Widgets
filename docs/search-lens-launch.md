G•Search Lens routing

New widgets use a direct immutable activity PendingIntent: standalone Lens launcher if exported and available, otherwise the observed integrated home-screen shortcut (ACTION_VIEW, google://lens, LensExportedActivity, LensHomescreenShortcut=true). This is an undocumented Google app contract observed in another launcher widget; device compatibility is not guaranteed. The existing LensActionActivity and mobile-web deep link are retained for older PendingIntents and missing direct targets. No additional permissions, browser redirects or caller identity spoofing.

Android documentation: https://developer.android.com/develop/ui/views/appwidgets ; https://developer.android.com/reference/android/app/PendingIntent ; https://developer.android.com/reference/android/widget/RemoteViews .

G•Search Lens routing

The integrated Google app is tried via the observed mobile-web Google Search Lens deep link (googleapp://lens?lens_data=KAw), explicitly scoped to Google's package. The standalone Lens launcher remains the fallback if Android rejects the deep link. The URI is not a documented compatibility guarantee; device testing is necessary. A successful dispatch alone does not establish that the Lens UI opened.

References: Chromium LensUtils.java (https://chromium.googlesource.com/chromium/src/+/5ce55c161eed982e49ceb58e0d3265ef58c14238/chrome/android/java/src/org/chromium/chrome/browser/share/LensUtils.java); observed mobile web link https://urlscan.io/result/01a1f86c-c180-77ca-aa0c-403241ae4df8 . Icon geometry: Simple Icons Google Lens (https://github.com/simple-icons/simple-icons/blob/develop/icons/googlelens.svg). Trademark terms still apply.
