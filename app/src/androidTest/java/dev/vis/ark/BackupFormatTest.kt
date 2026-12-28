package dev.vis.ark

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.vis.ark.data.Backup
import dev.vis.ark.data.HistoryStore
import dev.vis.ark.data.Prefs
import dev.vis.ark.data.Saved
import dev.vis.ark.data.Vault
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.GZIPInputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Other apps read Ark's backups by docs/backup-format.md: if this fails, the page and the version byte need a change too. */
@RunWith(AndroidJUnit4::class)
class BackupFormatTest {
    /** The page's own example, on purpose not Backup's code. */
    private fun readArkBackup(data: ByteArray, password: CharArray): JSONObject {
        require(data.size > 49 && String(data, 0, 4, Charsets.US_ASCII) == "ARKB") { "Not an Ark backup" }
        require(data[4].toInt() == 1) { "Unknown backup version" }
        val salt = data.copyOfRange(5, 21)
        val iv = data.copyOfRange(21, 33)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(password, salt, 210_000, 256)).encoded
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        val zipped = cipher.doFinal(data, 33, data.size - 33)
        val json = GZIPInputStream(zipped.inputStream()).use { it.readBytes() }
        return JSONObject(String(json, Charsets.UTF_8))
    }

    @Test fun backupsOpenTheWayTheFormatPageSays() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val ctx = instrumentation.targetContext
        val site = "https://backup-format.example"
        val password = "pässwörd 🔑"
        instrumentation.runOnMainSync {
            Prefs.init(ctx); HistoryStore.init(ctx); Vault.init(ctx)
            Vault.upsertLogin(site, "someone", "s3crét")
            if (Saved.find(site, false) == null) Saved.toggle(site, "Bookmark", false)
            Prefs.addPin(site, "Pin")
        }
        HistoryStore.merge(ctx, Prefs.profile, JSONArray().put(JSONArray().put(site).put("Visited").put(3).put(1_000L)))

        val file = Backup.export(ctx, password)
        File(ctx.cacheDir, "format.arkbackup").writeBytes(file)
        val o = readArkBackup(file, password.toCharArray())

        fun all(a: JSONArray) = (0 until a.length()).map { a.getJSONObject(it) }
        fun setting(name: String) = o.getJSONObject("prefs").getJSONObject(name).also { assertEquals("s", it.getString("t")) }.getString("v")
        assertEquals(BuildConfig.VERSION_NAME, o.getString("ark"))
        assertEquals("s3crét", all(o.getJSONObject("vault").getJSONArray("logins")).single { it.getString("origin") == site }.getString("password"))
        assertEquals("Pin", all(JSONArray(setting("pins"))).single { it.getString("url") == site }.getString("title"))
        assertEquals("Bookmark", all(JSONArray(setting("saved"))).single { it.getString("url") == site }.getString("title"))
        val history = all(o.getJSONArray("profiles")).single { it.getInt("id") == Prefs.profile }.getJSONArray("history")
        val row = (0 until history.length()).map { history.getJSONArray(it) }.single { it.getString(0) == site }
        assertEquals("Visited", row.getString(1)); assertEquals(3, row.getInt(2)); assertEquals(1_000L, row.getLong(3))
        assertTrue(o.getJSONObject("prefs").keys().asSequence().none { it.startsWith("secret.") })
    }
}
