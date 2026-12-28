# Ark's backup file

How to read an `.arkbackup` file (Settings › Backup › Encrypted backup) in another app. Described as of Ark 1.21.0.

The key comes only from the password the user chose. Nothing in it is tied to Ark, the phone or the Android Keystore, so any app can open the file **once the user picks it and types that password**. Without the password it can't be opened, by Ark either.

[`tools/backup/read_backup.py`](../tools/backup/read_backup.py) is a small working reader to compare against.

## The file

| Bytes | What |
|---|---|
| 0–3 | `ARKB` in ASCII |
| 4 | Format version, `1`. Refuse anything else |
| 5–20 | Salt (16 bytes) |
| 21–32 | IV (12 bytes) |
| 33–end | AES-256-GCM ciphertext, with its 16-byte tag at the end |

1. Key: PBKDF2 with HMAC-SHA256, the password as UTF-8, the salt above, **210,000** rounds, 32 bytes out.
2. Decrypt with AES-256-GCM, 128-bit tag, no associated data. If the tag doesn't match, the password is wrong or the file is damaged.
3. Gunzip the result. It is one JSON object in UTF-8.

In Kotlin, with nothing but the platform's own classes:

```kotlin
fun readArkBackup(data: ByteArray, password: CharArray): JSONObject {
    require(data.size > 49 && String(data, 0, 4, Charsets.US_ASCII) == "ARKB") { "Not an Ark backup" }
    require(data[4].toInt() == 1) { "Unknown backup version" }
    val salt = data.copyOfRange(5, 21)
    val iv = data.copyOfRange(21, 33)
    val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        .generateSecret(PBEKeySpec(password, salt, 210_000, 256)).encoded
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
    val zipped = cipher.doFinal(data, 33, data.size - 33) // AEADBadTagException: wrong password
    val json = GZIPInputStream(zipped.inputStream()).use { it.readBytes() }
    return JSONObject(String(json, Charsets.UTF_8))
}
```

Run it off the main thread: the key takes a moment on purpose.

## The JSON

| Key | What |
|---|---|
| `ark` | The Ark version that made the backup |
| `created` | When, in milliseconds since 1970 (as are all times here) |
| `prefs` | Settings, and also pins, spaces, bookmarks and the reading list |
| `vault` | Saved passwords, cards and addresses |
| `profiles` | Each profile's open tabs and history |

Treat every field as optional and ignore ones you don't know: older backups have fewer, and later versions may add some.

### `profiles`

An array of `{ id, name, color, symbol, locked, tabs, history }`. Profile `0` is the first one. `color` is a signed 32-bit ARGB number. `locked` means the user protects that profile with their screen lock.

- `tabs`: `{ url, title, space }`. Private tabs are never included.
- `history`: arrays of `[url, title, visits, lastVisit]`, newest first, at most 20,000 for each profile.

### `prefs`

Each setting is `{ "t": type, "v": value }`, where the type is `b` (boolean), `i` (int), `l` (long), `f` (float) or `s` (string). These strings hold JSON of their own, so **parse `v` a second time**:

| Setting | Its `v`, once parsed |
|---|---|
| `pins` | `[{ url, title, space }]`, in the user's order |
| `spaces` | `[{ id, name, color, emoji }]` |
| `saved` | `[{ url, title, at, folder?, reading?, read? }]`: bookmarks, or reading list entries when `reading` is true |

`space` is the `id` of a space, or `0` for none. A setting the user never touched may be missing. The other settings are Ark's own, and can change between versions.

### `vault`

- `logins`: `{ guid, origin, formActionOrigin, httpRealm, username, password, created, changed, lastUsed, timesUsed }`
- `cards`: `{ guid, name, number, expMonth, expYear, created }`
- `addresses`: `{ guid, fields, created }`, where `fields` can have `name`, `givenName`, `additionalName`, `familyName`, `organization`, `streetAddress`, `addressLevel3`, `addressLevel2`, `addressLevel1`, `postalCode`, `country`, `tel` and `email`

These are **not encrypted a second time**, so handle the decrypted JSON as carefully as the passwords in it: keep it in memory, and don't log it or write it to storage.

## Not in the file

Cookies and website sign-ins, passkeys, private tabs, downloads, profile pictures, and API keys for AI services.

## If you only need bookmarks or passwords

Ark also exports bookmarks as the HTML file every browser reads, and passwords as a CSV like Chrome's and Firefox's. Neither needs any of this, but the CSV isn't encrypted.
