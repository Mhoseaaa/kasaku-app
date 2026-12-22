package id.kasaku.app.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI

object UpdateManifestParser {

    private val json = Json { ignoreUnknownKeys = true }
    private val versionCodeInBodyRegex = Regex(
        "versionCode\\s*[:=]\\s*(\\d+)",
        RegexOption.IGNORE_CASE,
    )
    private val sha256InBodyRegex = Regex(
        "sha256\\s*[:=]\\s*([0-9a-fA-F]{64})",
        RegexOption.IGNORE_CASE,
    )

    fun isSafeUpdateUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase()?.takeIf { it.isNotBlank() } ?: return false
        if (scheme == "https") return true
        if (scheme == "http") return isPrivateOrLocalHost(host)
        return false
    }

    private fun isPrivateOrLocalHost(host: String): Boolean {
        if (host == "localhost" || host == "127.0.0.1" || host == "::1") return true
        if (host.endsWith(".local") || host.endsWith(".ts.net")) return true
        if (host.startsWith("10.") || host.startsWith("192.168.")) return true

        val parts = host.split('.')
        if (parts.size == 4) {
            val first = parts[0].toIntOrNull() ?: return false
            val second = parts[1].toIntOrNull() ?: return false
            if (first == 172 && second in 16..31) return true
            // Tailscale CGNAT 100.64.0.0/10
            if (first == 100 && second in 64..127) return true
        }
        return false
    }

    fun parse(rawJson: String): UpdateManifest? {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return null

        // Format A: Direct JSON manifest { versionCode, versionName, apkUrl, changelog, sha256 }
        val directApkUrl = root.stringOrNull("apkUrl")
        if (!directApkUrl.isNullOrBlank()) {
            if (!isSafeUpdateUrl(directApkUrl)) return null
            val versionName = root.stringOrNull("versionName")?.trim()?.removePrefix("v")?.removePrefix("V")
                ?: return null
            val versionCode = root["versionCode"]?.jsonPrimitive?.intOrNull ?: 0
            val changelog = root.stringOrNull("changelog").orEmpty()
            val sha256 = root.stringOrNull("sha256")?.trim()?.takeIf { it.length == 64 }
            return UpdateManifest(
                versionCode = versionCode,
                versionName = versionName,
                apkUrl = directApkUrl.trim(),
                changelog = changelog,
                sha256 = sha256,
            )
        }

        // Format B: GitHub Releases API JSON
        val tagName = root.stringOrNull("tag_name")?.trim().orEmpty()
        val assets = runCatching { root["assets"]?.jsonArray }.getOrNull().orEmpty()
        val apkAssetPair = assets.firstNotNullOfOrNull { el ->
            val obj = runCatching { el.jsonObject }.getOrNull() ?: return@firstNotNullOfOrNull null
            val name = obj.stringOrNull("name").orEmpty()
            val url = obj.stringOrNull("browser_download_url").orEmpty()
            val apiUrl = obj.stringOrNull("url")?.trim()?.takeIf { isSafeUpdateUrl(it) }
            if (name.endsWith(".apk", ignoreCase = true) && isSafeUpdateUrl(url)) {
                url.trim() to apiUrl
            } else {
                null
            }
        } ?: return null

        val cleanVersionName = tagName.removePrefix("v").removePrefix("V").ifBlank { "0.0.0" }
        val body = root.stringOrNull("body").orEmpty()
        val parsedCode = versionCodeInBodyRegex.find(body)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val parsedSha = sha256InBodyRegex.find(body)?.groupValues?.getOrNull(1)

        return UpdateManifest(
            versionCode = parsedCode,
            versionName = cleanVersionName,
            apkUrl = apkAssetPair.first,
            changelog = body.trim(),
            sha256 = parsedSha,
            apiAssetUrl = apkAssetPair.second,
        )
    }

    fun isNewerVersion(
        manifest: UpdateManifest,
        currentVersionCode: Int,
        currentVersionName: String,
    ): Boolean {
        if (manifest.versionCode > 0 && currentVersionCode > 0) {
            if (manifest.versionCode > currentVersionCode) return true
            if (manifest.versionCode < currentVersionCode) return false
        }
        return compareSemver(manifest.versionName, currentVersionName) > 0
    }

    fun compareSemver(remote: String, local: String): Int {
        val rParts = parseVersionParts(remote)
        val lParts = parseVersionParts(local)
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }

    private fun parseVersionParts(version: String): List<Int> {
        val clean = version.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        return clean.split('.').mapNotNull { it.trim().toIntOrNull() }
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull()
}
