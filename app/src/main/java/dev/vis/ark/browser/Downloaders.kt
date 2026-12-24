package dev.vis.ark.browser

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import dev.vis.ark.data.Prefs
import dev.vis.ark.t

/**
 * Download managers: other apps that can take a download over from Ark (Settings › Download with). They get the
 * file's address and nothing else, so Ark keeps what only it can fetch: private tabs, and files a page made itself.
 */
object Downloaders {
    data class App(val pkg: String, val name: String)

    // Apps that may not say they take files of any kind, but do.
    private val KNOWN = listOf(
        "com.dv.adm", "idm.internet.download.manager", "idm.internet.download.manager.plus",
        "idm.internet.download.manager.adm.lite", "org.freedownloadmanager.fdm",
    )
    private const val ANY = "application/octet-stream"
    private const val ZIP = "application/zip"

    /** The installed ones, by name. Asks the package manager: not for every frame. */
    fun installed(ctx: Context): List<App> {
        val pm = ctx.packageManager
        val probe = Uri.parse("https://example.com/file.zip")
        val found = listOf(ANY, ZIP).flatMap { query(pm, Intent(Intent.ACTION_VIEW).setDataAndType(probe, it)) }.map { it.packageName }
        return (found + KNOWN.filter { target(pm, it, probe) != null }).distinct().filter { it != ctx.packageName }
            .map { App(it, name(pm, it)) }.sortedBy { it.name.lowercase() }
    }

    /** The chosen app's name, or null while Ark downloads files itself (also when that app is gone). */
    fun chosen(ctx: Context): String? {
        val pkg = Prefs.downloader.ifBlank { return null }
        return name(ctx.packageManager, pkg).takeIf { target(ctx.packageManager, pkg, Uri.parse("https://example.com/file.zip")) != null }
    }

    /** Hands a download to the chosen app. False if Ark should download it. */
    fun send(ctx: Context, url: String, mime: String?, referrer: String?, private: Boolean): Boolean {
        val pkg = Prefs.downloader
        if (pkg.isBlank() || private || Browser.handover || !url.startsWith("http")) return false
        val intent = target(ctx.packageManager, pkg, Uri.parse(url)) ?: return false
        if (intent.action == Intent.ACTION_VIEW && !mime.isNullOrBlank()) intent.setDataAndType(Uri.parse(url), mime)
        if (referrer != null && referrer.startsWith("http")) intent.putExtra(Intent.EXTRA_REFERRER, Uri.parse(referrer))
        if (runCatching { ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isFailure) return false
        val name = name(ctx.packageManager, pkg)
        val at = SystemClock.elapsedRealtime()
        sent = {
            if (SystemClock.elapsedRealtime() - at < 120_000)
                Browser.host?.snack("Sent to %s".t(name), "Use Ark".t) { Downloads.fetch(ctx, url, referrer, false, here = true) }
        }
        return true
    }

    // The other app isn't signed in to the site, so a file behind a login may need Ark after all: that's offered
    // on the way back to Ark, since the other app is what's on screen until then.
    private var sent: (() -> Unit)? = null

    /** Ark is in front again. */
    fun back() { sent?.invoke(); sent = null }

    /** What to start in an app for an address: the part of it that takes files, links, or shared text. */
    private fun target(pm: PackageManager, pkg: String, uri: Uri): Intent? = sequenceOf(
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, ANY),
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, ZIP),
        Intent(Intent.ACTION_VIEW).setData(uri),
        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, uri.toString()),
    ).firstNotNullOfOrNull { i -> query(pm, i.setPackage(pkg)).firstOrNull()?.let { i.setPackage(null).setComponent(it) } }

    private fun query(pm: PackageManager, i: Intent): List<ComponentName> =
        runCatching { pm.queryIntentActivities(i, PackageManager.MATCH_ALL) }.getOrDefault(emptyList())
            .map { it.activityInfo }.filter { it.exported && it.permission == null }.map { ComponentName(it.packageName, it.name) }

    private fun name(pm: PackageManager, pkg: String): String =
        runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
}
