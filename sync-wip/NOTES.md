# Sajo TV — Google sync (WIP, not built, not pushed)

Three files, ready to drop into the repo once the Firebase project exists.

Repo path: `android/app/src/main/java/com/shashti/tv/` and `web/index.html`.

1. `Sync.java`  -> NEW file `android/app/src/main/java/com/shashti/tv/Sync.java`
   OAuth 2.0 device flow (Google /device/code + /token), Firestore REST doc
   `users/{uid}` fields `state` (string) + `at` (int), pull/push with updateMask,
   refresh-token refresh, local fallback in SharedPreferences "sync",
   watch-list merge helpers (prefs "adblock" / "watch").
   TOP OF FILE, still empty on purpose:
       CLIENT_ID, CLIENT_SECRET  (OAuth client type: "TVs and Limited Input devices")
       PROJECT_ID                (Firebase project id)
   While these are empty `Sync.enabled()` is false: the settings row shows
   "المزامنة مش مظبوطة على السيرفر" and nothing is sent anywhere.

2. `MainActivity.java` -> REPLACE `android/app/src/main/java/com/shashti/tv/MainActivity.java`
   Diff vs main is only:
   - onResume: `if (Sync.enabled() && Sync.signedIn(this)) syncPullNow(true);`
   - new methods `syncNote/syncPushNow/syncPullNow/syncAsk`
   - new @JavascriptInterface methods in `Bridge`: syncInfo, syncStart, syncSignOut, syncPush, syncPull
   Nothing else in the file was touched.

3. `index.html` -> REPLACE `web/index.html` (144,707 -> 147,933 bytes)
   Diff vs main is only:
   - settings(): a new section "الحساب والتزامن" (link / unlink / sync now + status)
   - a `SYNC` module at the end of the main script: push every 25 s and on pagehide,
     `window.__sajoSyncApply(json)` merges the cloud favorites list into localStorage
     key `v2follow` (union, max 60) and pushes the result back.

## Behaviour
- Pull on app open, push every 25 s + on exit; everything stays local-first (offline
  keeps working; a failed push just retries on the next tick).
- Favorites: union merge by `u`.
- Watch/continue-watching: merged natively by episode key, newer `at` wins; if the
  entries have no `at`, the local one wins (no data loss either way).
- TV sign-in: the same dialog shows a Google device code + URL on the TV, and the
  user types the code from the phone.

## Not done
- Never compiled or run (build is blocked on google-services.json per main's order).
- No Firebase project yet, so no `google-services.json` and no CLIENT_ID/SECRET/PROJECT_ID.
- Unfavoriting on one device does not delete it on the other (union only).
