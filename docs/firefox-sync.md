# Firefox Sync in Ark — implementation handoff

**Status:** sign-in, open tabs, pins and passwords implemented; history migration pending  
**Owner:** Ali120B (ark-browser-updated)  
**Last updated:** 2026-12-04

This document is the handoff for the Firefox Sync part of
[#1](https://github.com/visiuun/ark-browser/issues/1). It is written so the
maintainer — or an agent working for the maintainer — can finish the feature
without re-deriving the design.

Sign-in, open tabs, the “Ark Pins” bookmark mapping and the password store are
implemented in `dev.vis.ark.sync`. History still lives in Ark's own database and
is the next step (section 7).

For personal testing the build uses Firefox for Android's public OAuth client
(`fxa.clientId` in `local.properties`, not committed). That is not a legitimate
client for a public release: Ark still needs its own Mozilla OAuth client
(section 2) before Sync can ship.

---

## 1. What “done” means

A user signs in with a Mozilla account in Ark and gets:

- **No history sync.** Ark is privacy-focused: browsing history never leaves the
  device and there is no switch to turn it on.
- **Open tabs** visible in Ark from other devices, and Ark's tabs visible in
  Firefox/Zen. Sleeping/unloaded tabs are included and marked as inactive.
- **Pins** represented as an **“Ark Pins”** bookmark folder, so they appear in
  Firefox/Zen as bookmarks and come back as pins in Ark.
- **Passwords** synced through Application Services' `logins` component
  (Firefox's `passwords` engine), end-to-end encrypted with the account's
  scoped key. Ark's existing password manager becomes the local UI over the
  synced store.
- A sync screen with account, last sync, per-engine toggles, sync now, sign out.
- A “Synced tabs” list (or a section in the tab switcher).
- Background sync through WorkManager.
- No private tabs and no Fire-mode data.

Out of scope for the first release: a full bookmarks UI, a custom Ark sync
server, iOS/desktop.

---

## 2. Hard blocker: the Mozilla OAuth client

Firefox's client ID cannot be reused. Ark needs its own Firefox Accounts
(FxA) OAuth client, registered and allowlisted for the **oldsync** scope.

Required values:

| Value | Notes |
|---|---|
| `client_id` | Issued by Mozilla/FxA. Public, but release-specific. |
| `redirect_uri` | HTTPS URL Ark can intercept. Must be allowlisted for scoped keys. |
| scopes | `profile`, `identity.mozilla.com/apps/oldsync` |
| token server | `https://token.services.mozilla.com` (default; `FxaConfig` can override) |

The redirect URI must be an HTTPS page (or Mozilla-hosted success URL) that
Ark opens in a tab and intercepts in `NavigationDelegate.onLoadRequest`. A
custom scheme is not accepted for scoped keys. No domain is needed if Mozilla
registers the standard success page,
`https://accounts.firefox.com/oauth/success/<client_id>` — that is what Firefox
for Android itself uses.

### Ready-to-send registration request

> **Application name:** Ark  
> **Platform:** Android (Kotlin, GeckoView)  
> **Company / maintainer:** visiuun (Ark browser)  
> **Repository:** https://github.com/visiuun/ark-browser  
> **Requested scopes:** `profile`, `identity.mozilla.com/apps/oldsync`  
> **Redirect URI:** `https://<ark-domain>/fxa/redirect`  
> **Purpose:** Let an Ark user sync their existing Firefox Account history,
> open tabs and bookmarks between Ark on Android and Firefox/Zen on desktop
> and other devices, using the standard Firefox Sync protocol and
> end-to-end encryption. Ark does not operate a sync server and does not
> receive plaintext user data.  
> **Data handling:** Sync records are end-to-end encrypted by the Firefox
> Sync protocol. Ark stores the FxA refresh/access tokens encrypted with an
> Android Keystore key. Tokens are never logged. Sign-out disconnects the
> device and deletes the local FxA state.  
> **Privacy policy:** <link>  
> **Contact:** <maintainer email>

Request it as a Jira issue in the **FXA** project on
<https://mozilla-hub.atlassian.net> (Mozilla moved OAuth client registration
from Bugzilla to Jira). State that this is a native Android browser, that no
webhook is possible, and ask for the Mozilla-hosted success URL as the redirect
so no domain is required. Fill in the privacy policy and the contact address
before sending. Mozilla review is external and typically takes 1–2 weeks.

Until the client exists, develop against a test client and keep the feature
behind `BuildConfig.FXA_CLIENT_ID != ""`.

---

## 3. Architecture

```
Settings › Firefox Sync
        │
        ▼
FirefoxSync (singleton, dev.vis.ark.sync)
  ├── FirefoxAccount (fxaclient)  ── OAuth state machine, scoped keys
  ├── SyncManager (syncmanager)   ── engines, persisted state, backoff
  ├── PlacesApi (places)          ── history + bookmarks ("Ark Pins")
  └── TabsStore (tabs)            ── local/remote open tabs
        │
        ▼
WorkManager SyncWorker (periodic + on-change, debounced)
```

Use Mozilla Application Services directly, not Android Components
`service-firefox-accounts`, to avoid the browser-state stack.

All Rust/UniFFI calls run off the main thread (single-thread executor or
`Dispatchers.IO` + `Mutex`).

---

## 4. Dependencies

`settings.gradle.kts` already has `maven.mozilla.org`. Add to
`app/build.gradle.kts`:

```kotlin
implementation("org.mozilla.appservices:fxaclient:162.0")
implementation("org.mozilla.appservices:syncmanager:162.0")
implementation("org.mozilla.appservices:places:162.0")
implementation("org.mozilla.appservices:tabs:162.0")
implementation("org.mozilla.appservices:logins:162.0")
implementation("androidx.work:work-runtime-ktx:2.10.5") // current stable
```

- Version `162.0` is verified on `maven.mozilla.org` and matches Kotlin
  `2.4.21`.
- The AARs pull the **full megazord** native library. Measure the APK delta
  early (`assembleArm64Release`); it is large.
- Glean/telemetry may be pulled in. Decide whether Ark sends telemetry; if
  not, verify the components work with Glean uninitialized. If yes, complete
  Mozilla's data review and update the privacy policy.
- Add UniFFI/JNA keep rules if R8 strips appservices classes.

Add `BuildConfig` fields (from `local.properties` / CI, not hard-coded):

```kotlin
buildConfigField("String", "FXA_CLIENT_ID", "\"" + (localProp("FXA_CLIENT_ID") ?: "") + "\"")
buildConfigField("String", "FXA_REDIRECT_URI", "\"" + (localProp("FXA_REDIRECT_URI") ?: "") + "\"")
```

Do not ship with an empty client ID; gate the settings row on it.

---

## 5. Storage and state

New package `dev.vis.ark.sync`:

### `FxaStore.kt`

Persist `FirefoxAccount.toJson()` in `filesDir/fxa.bin`, encrypted with
AES-256-GCM using an Android Keystore key (`ark_fxa_v1`). Follow the existing
`data/Vault.kt` pattern exactly. Never put tokens in SharedPreferences, never
log them.

### `FirefoxSync.kt`

Singleton facade:

- `init(context)` — load state, create `FirefoxAccount(FxaConfig(...))`,
  send `FxaEvent.Initialize(DeviceConfig(name, DeviceType.MOBILE, capabilities))`,
  create `SyncManager`, `PlacesApi`, `TabsStore`, register stores.
- `beginSignIn()` — send `FxaEvent.BeginOAuthFlow(service = "sync", scopes =
  listOf("profile", SYNC_SCOPE), entrypoint = "ark-android")`; read
  `FxaState.Authenticating.oauthUrl`.
- `interceptAuthRedirect(uri)` — validate redirect + `state`, send
  `FxaEvent.CompleteOAuthFlow(code, state)`, persist, close auth tab, first sync.
- `signOut()` — `FxaEvent.Disconnect`, `syncManager.disconnect()`, delete
  `fxa.bin`.
- `syncNow(reason)`, `remoteTabs()`, `lastSync`, `accountEmail`, `isSignedIn`.

### `SyncAuth.kt`

Pending auth tab id, expected `state`, timeout. Clear on success, cancel or
timeout (`FxaEvent.CancelOAuthFlow`).

### New `Prefs` keys

```kotlin
var syncEnabled by Pref("syncEnabled", false)
var syncPersistedState by Pref("syncPersistedState", "")
var syncLastAt by Pref("syncLastAt", 0L)
var syncEngines by Pref("syncEngines", "history,tabs,bookmarks,passwords")
var syncDeviceName by Pref("syncDeviceName", "")
var placesMigrated by Pref("placesMigrated", false)
```

`syncPersistedState` is opaque and must round-trip exactly.

---

## 6. Sign-in flow

1. Settings › Firefox Sync → **Sign in with Mozilla**.
2. `beginSignIn()` returns an `accounts.firefox.com` URL.
3. `Browser.newTab(oauthUrl)`; record tab id and `state`.
4. In `Browser`'s `NavigationDelegate.onLoadRequest`, before normal scheme
   handling:

   ```kotlin
   if (FirefoxSync.interceptAuthRedirect(request.uri)) return GeckoResult.deny()
   ```

5. `interceptAuthRedirect` extracts `code`/`state`, completes the flow off the
   main thread, closes the auth tab, shows “Signed in as …”, triggers sync.
6. If the tab is closed or the flow times out, cancel and clear `SyncAuth`.

Use Ark itself for the FxA page (no WebView/Custom Tabs), so the user's
password manager and passkeys work during sign-in.

---

## 7. History: deliberately not synced

Cancelled by design. Ark keeps its own history database and never uploads it.
Everything below in this section is kept only as a record of the earlier plan
and must not be implemented.

Firefox Sync history is a Places collection. Refactor `data/HistoryStore.kt`
behind a feature flag:

- `PlacesApi(placesApiNew(File(filesDir, "places.sqlite").path))`
- `visit(url, title)` → `connection.applyObservation(VisitObservation(url, title, VisitType.LINK, at = now))`
- `setTitle` → `VisitObservation(..., VisitType.UPDATE_PLACE)`
- `recent(limit)` → `getVisitPage(0, limit, excludeTypes = 0)`; aggregate by URL
- `search(q, limit)` → `queryAutocomplete` for the address bar,
  `queryHistoryMetadata` / filtered visits for the History screen
- `count()` → `getVisitCount(0)`
- `delete(url)` → `deleteVisitsFor(url)`
- `clear()` → `deleteEverythingHistory()`
- `warmSites()` → `getTopFrecentSiteInfos(limit, FrecencyThresholdOption.NONE)`
- `PlacesApi.registerWithSyncManager()`

One-time migration:

1. If `history.db` exists and `placesMigrated` is false, read every row and
   `applyObservation` with `at = last`.
2. Keep `history.db` as a read-only backup for one release.
3. Set `placesMigrated = true`.

Keep `HistoryStore.version` bumping after writes and after remote imports.
Private tabs still never write history. Fire mode calls
`deleteEverythingHistory()`.

Do this behind `BuildConfig.FXA_CLIENT_ID != ""` and test all History/address-bar
queries before enabling Sync.

---

## 8. Open tabs

- `TabsStore(File(filesDir, "tabs-sync.sqlite").path)`, registered with the
  sync manager.
- On tab changes (debounce ~1 s), `setLocalTabs` with:

  ```kotlin
  RemoteTabRecord(
      title = t.displayTitle,
      urlHistory = t.historyUrls(),      // current first, up to 20
      icon = t.iconUrl,
      lastUsed = t.lastUsed,
      inactive = t.session == null,       // sleeping/restored
      pinned = Prefs.isPinned(t.url),
      index = index.toUInt(),
      windowId = "",
      tabGroupId = "",
  )
  ```

- Exclude private tabs, `about:blank`, `about:*`, `file:`, non-http(s).
- After sync, `tabsStore.getAll()` → remote devices/tabs:

  ```kotlin
  data class RemoteDevice(val id: String, val name: String, val tabs: List<RemoteTab>)
  data class RemoteTab(val title: String, val url: String, val lastUsed: Long,
                       val inactive: Boolean, val pinned: Boolean)
  ```

- UI: **Synced tabs** screen, or a “From other devices” section at the top of
  the tab switcher. Tap opens a local tab; never auto-open remote tabs.

Tabs sync is a snapshot, not live push. Sleeping tabs still sync URL/title.

---

## 9. Pins: an “Ark Pins” bookmark folder

Firefox Sync has no native pins collection. Use bookmarks:

- Use the `mobile` bookmarks root (or `unfiled`); create **“Ark Pins”** if
  missing.
- Map each `Prefs.Pin` to an `InsertableBookmark` in that folder.
- Add an optional `guid` to `Pin` (or a `url -> guid` map in `Prefs`) so
  updates/deletes target the right bookmark.
- On pin/unpin: insert/delete the bookmark, then update `Prefs.pins`.
- After sync: read the folder's direct children, merge into `Prefs.pins`
  (URL + title), avoid duplicates, and do not overwrite a local change made
  while the sync was in flight.
- Enable the **bookmarks** engine. Ark downloads the full bookmark tree into
  Places but only surfaces “Ark Pins”; a full bookmarks UI can come later.
- In Firefox/Zen the pins appear as a normal “Ark Pins” bookmark folder.
- If the folder is missing on other devices, create it on first sync.

This is the only interoperable representation without a custom collection.
Document last-write-wins for pins.

### 9.1 Passwords (included in the first release)

Firefox Sync's password engine is the `logins` component. It stores logins in
its own SQLite database, encrypted with a key manager backed by the account's
`identity.mozilla.com/apps/oldsync` scoped key.

- Create the store once:
  ```kotlin
  val access = account.getAccessToken("https://identity.mozilla.com/apps/oldsync")
  val key = access.key ?: error("No scoped key")
  val keyManager = object : KeyManager {
      override fun getKey(): ByteArray = Base64.getUrlDecoder().decode(key.k)
  }
  val encdec = createManagedEncdec(keyManager)
  val logins = LoginStore(File(filesDir, "logins.sqlite").path, encdec)
  logins.registerWithSyncManager()
  ```
- The `KeyManager` must return the current scoped key bytes. When the account
  re-authenticates or the key rotates, rebuild the store/encdec and run
  `checkDecryptability()`; use
  `deleteUndecryptableRecordsForRemoteReplacement()` only when the user
  confirms, because it deletes local records that cannot be decrypted.
- **Migration from Ark's current `Vault`:** on first sync, read the decrypted
  logins from `Vault` and `logins.addMany(...)` them. Keep `Vault` as the
  autofill source for one release, or replace `Vault.storage` with a
  `LoginStore`-backed `AutocompleteStorageDelegate`; do not maintain two
  independent copies long-term. The store is the source of truth once Sync is
  enabled.
- **FxA session credentials:** the store contains a special login used by the
  FxA stack. Never delete it on sign-out; use `wipeLocalExceptFxa()` /
  `deleteAllExceptFxa()` when the user asks to clear local passwords.
- Enable the `passwords` engine in `SyncEngineSelection.Specific(...)`.
- Passwords are end-to-end encrypted; never log usernames, passwords or the
  scoped key. The sync screen must say passwords are included and link to the
  privacy note.
- Sign-out: disconnect the device and delete `fxa.bin`; keep local logins
  unless the user chooses “Delete synced data”. If the user chooses delete,
  call `wipeLocalExceptFxa()` and then clear the FxA session login through the
  account state machine.
- Passkeys, cards and addresses remain out of scope; the `logins` component
  covers passwords only.

---

## 10. Sync engine and background work

`SyncParams`:

- `reason`: `SyncReason.User`, `SyncReason.Schedule`, `SyncReason.Startup`,
  `SyncReason.EngineChange`.
- `engines`: `SyncEngineSelection.Specific(listOf("tabs", "bookmarks", "passwords"))`
  or the user's enabled set.
- `engineChoicesModel`: `EngineChoicesModel.Account(mapOf(
  "tabs" to true, "bookmarks" to true, "passwords" to true))` (the legacy
  account-wide model used by Firefox/Zen; `EngineChoicesModel.Device` is
  test-only).
- `localEncryptionKeys`: empty map.
- `authInfo`:

  ```kotlin
  val access = account.getAccessToken("https://identity.mozilla.com/apps/oldsync")
  SyncAuthInfo(
      kid = access.key?.kid ?: error("No scoped key"),
      fxaAccessToken = access.token,
      syncKey = access.key?.k ?: error("No sync key"),
      tokenserverUrl = account.getTokenServerEndpointUrl(),
  )
  ```

- `persistedState`: `Prefs.syncPersistedState`.
- `deviceSettings = DeviceSettings(
      fxaDeviceId = account.getCurrentDeviceId(),
      name = deviceName,
      kind = DeviceType.MOBILE,
      enabledEngines = enabled,
  )`.

Run on `Dispatchers.IO` with a `Mutex`. Persist `result.persistedState` after
every sync, update `syncLastAt`, surface `result.failures` and auth errors,
respect `nextSyncAllowedAt`.

WorkManager:

- `SyncWorker : CoroutineWorker` → `FirefoxSync.syncNow(SyncReason.Schedule)`.
- Periodic every 15 min, `NetworkType.CONNECTED`, `KEEP`.
- One-time on foreground if last sync > 5 min.
- One-time after tab/pin changes, debounced 2–3 s.
- UI “Sync now” uses `KEEP` to avoid duplicates.

No foreground service for sync; WorkManager is enough.

---

## 11. UI

Add `Screen.Sync` and `Screen.SyncedTabs` to `ui/Screens.kt` and `Root.kt`.

**Settings row** (Your stuff, or a new Sync section):

- Signed out: “Firefox Sync — Sync history, tabs, pins with Firefox/Zen.”
- Signed in: “user@example.com · synced 2 min ago.”

**Sync screen:**

- Signed out: explanation, what syncs (History, Open tabs, Pins, Passwords),
  **Sign in with Mozilla**, privacy note (“end-to-end encrypted; Mozilla stores
  encrypted records”).
- Signed in: account, **Sync now**, last sync/status, toggles for
  History/Open tabs/Pins/Passwords, **Manage account**, **Sign out** (confirm),
  error card for offline/expired/backoff.

**Synced tabs:**

- Devices with tab count and last sync.
- Each tab: favicon/monogram, title, host, bedtime icon if inactive.
- Tap opens locally; pull-to-refresh syncs.

---

## 12. Privacy and safety

- Never sync private tabs, Fire-mode sessions or `Prefs.forget` data. If
  `Prefs.forget` is on, disable Sync and explain why.
- Encrypt FxA state with Android Keystore; never log tokens, sync keys or full
  URLs at info level.
- Sign-out deletes FxA state and disconnects the device; local history/tabs
  remain unless the user chooses “Delete synced data.”
- Remove the OAuth `code` from the address bar/history where possible.
- “Sync paused: sign in again” for expired auth; do not retry forever.
- Branding: say “Sync with Mozilla” / “Firefox Sync” accurately and link to
  Mozilla's terms/privacy notice.

---

## 13. Ordered task list for the next agent

1. **Decide the OAuth client owner.** Maintainer fills section 2 and sends the
   request. Do not write UI that pretends sign-in works without a client ID.
2. **Add dependencies + BuildConfig fields.** Verify `assembleArm64Debug`
   still builds; measure APK size.
3. **Add `FxaStore` + `FirefoxSync` skeleton** with `init`, `beginSignIn`,
   `interceptAuthRedirect`, `signOut`, `syncNow`, `isSignedIn`. No UI yet.
4. **Wire the auth tab + `onLoadRequest` intercept.** Test with a test client;
   confirm the code/state round-trip and encrypted state survives a restart.
5. **Refactor `HistoryStore` to Places behind a flag.** Run the existing
   History/address-bar tests; add migration. Keep `history.db` read-only.
6. **Add `TabsStore` + local tab publishing.** Verify sleeping tabs map to
   `inactive = true` and private/blank tabs are excluded.
7. **Add the “Ark Pins” bookmark mapping + merge.** Test pin/unpin and a
   simulated remote bookmark.
8. **Add `LoginStore` + password sync.** Create the store with a scoped-key
   `KeyManager`, register it with the sync manager, migrate `Vault` logins once,
   and verify decryptability/rotation. Never log credentials.
9. **Add `SyncManager` + `SyncWorker`.** Verify persisted state, backoff,
   network loss and process death.
10. **Build the Sync + Synced tabs UI.** Settings row, sign-in/out, toggles
    (including Passwords), errors, pull-to-refresh.
11. **Enable the history/tabs/bookmarks/passwords engines and full sync.** Test
    both directions with Firefox/Zen.
12. **Telemetry/data review + privacy policy + branding.** Required before
    beta.
13. **Release behind a flag**, then default on after the OAuth client and data
    review are approved.

File pointers:

- `app/src/main/java/dev/vis/ark/data/HistoryStore.kt` — replace with Places.
- `app/src/main/java/dev/vis/ark/data/Vault.kt` — current password vault; migrate
  into `LoginStore` and keep the Keystore pattern for `fxa.bin`.
- `app/src/main/java/dev/vis/ark/data/SessionStore.kt` — tab state/thumbnails.
- `app/src/main/java/dev/vis/ark/browser/Browser.kt` — `save()`, `tabs`,
  `NavigationDelegate.onLoadRequest`, `Tab.historyUrls()`.
- `app/src/main/java/dev/vis/ark/ui/Screens.kt` — Settings rows, new screens.
- `app/src/main/java/dev/vis/ark/ui/Root.kt` — screen routing.
- `app/src/main/AndroidManifest.xml` — WorkManager needs no receiver; add
  `FOREGROUND_SERVICE` only if a sync service is ever added.
- `app/build.gradle.kts` — dependencies, BuildConfig fields, R8 keep rules.

---

## 14. Testing

Unit:

- Tab → `RemoteTabRecord` mapping (private/blank excluded, sleeping inactive,
  pinned).
- Pin ↔ bookmark mapping and merge.
- FxA state encryption/decryption; token redaction.
- History facade queries against an in-memory Places DB.

Manual/integration:

- Sign in on Ark; device appears in Firefox/Zen “Connected devices.”
- History both directions.
- Tabs: 3 Ark tabs (one sleeping) appear on Zen, sleeping marked inactive;
  a Zen tab appears in Ark.
- Pins: pin on Ark → “Ark Pins” folder in Zen; add a bookmark there → pin in
  Ark.
- Passwords: save a login on Ark, sync, verify it appears in Firefox/Zen
  password manager; change a password on Zen, sync, verify it updates in Ark;
  sign out and verify local logins remain unless “Delete synced data” is used.
- Sign out: device disappears, no more syncs.
- Network loss, expired token, server backoff, app kill during sync.
- Fire mode: Sync disabled, nothing uploaded.
- APK size and R8 keep rules on arm64 release.

---

## 15. Risks and rollback

- **Critical path:** OAuth client approval. Without it, do not ship.
- **Biggest technical risk:** Places migration. Use a feature flag, one-time
  migration, read-only `history.db` backup, and a rollback path.
- **Size:** full megazord + Glean. Measure early; a custom megazord is a later
  optimization.
- **Compliance:** telemetry/data review and brand usage before beta.
- **Conflicts:** pins are last-write-wins through bookmarks; history merges in
  Places; tabs are snapshots; passwords merge by record id in `LoginStore`.
- **Password key rotation:** a re-authenticated account can change the scoped
  key. Rebuild the `KeyManager`/`LoginStore`, run `checkDecryptability()`, and
  only delete undecryptable records with user confirmation.

---

## 16. What not to do

- Do not hard-code Firefox's client ID or a production redirect URI.
- Do not put FxA tokens in SharedPreferences or logs.
- Do not sync private/Fire-mode data.
- Do not enable Sync by default before the OAuth client and data review.
- Do not build a custom sync protocol; use the Firefox Sync protocol via
  Application Services.