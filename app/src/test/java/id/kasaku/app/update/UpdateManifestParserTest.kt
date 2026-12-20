package id.kasaku.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManifestParserTest {

    @Test
    fun parseCustomManifestJson_andVersionComparison() {
        val raw = """
            {
              "versionCode": 3,
              "versionName": "0.3.0",
              "apkUrl": "https://example.com/kasaku-0.3.0.apk",
              "changelog": "Perbaikan OCR & mode gelap",
              "sha256": "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
            }
        """.trimIndent()

        val manifest = UpdateManifestParser.parse(raw)
        assertNotNull(manifest)
        assertEquals(3, manifest!!.versionCode)
        assertEquals("0.3.0", manifest.versionName)
        assertEquals("https://example.com/kasaku-0.3.0.apk", manifest.apkUrl)
        assertTrue(UpdateManifestParser.isNewerVersion(manifest, currentVersionCode = 2, currentVersionName = "0.2.0"))
        assertFalse(UpdateManifestParser.isNewerVersion(manifest, currentVersionCode = 3, currentVersionName = "0.3.0"))
    }

    @Test
    fun parseGithubLatestReleaseJson_findsApkAssetAndParsesBodyMetadata() {
        val raw = """
            {
              "tag_name": "v0.3.1",
              "body": "Fitur baru\nversionCode: 4\nsha256: aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
              "assets": [
                {
                  "name": "checksums.txt",
                  "browser_download_url": "https://github.com/user/kasaku/releases/download/v0.3.1/checksums.txt"
                },
                {
                  "name": "kasaku-v0.3.1.apk",
                  "browser_download_url": "https://github.com/user/kasaku/releases/download/v0.3.1/kasaku-v0.3.1.apk"
                }
              ]
            }
        """.trimIndent()

        val manifest = UpdateManifestParser.parse(raw)
        assertNotNull(manifest)
        assertEquals(4, manifest!!.versionCode)
        assertEquals("0.3.1", manifest.versionName)
        assertEquals(
            "https://github.com/user/kasaku/releases/download/v0.3.1/kasaku-v0.3.1.apk",
            manifest.apkUrl,
        )
        assertEquals("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", manifest.sha256)
        assertTrue(UpdateManifestParser.isNewerVersion(manifest, currentVersionCode = 2, currentVersionName = "0.2.0"))
    }

    @Test
    fun parseGithubReleaseWithoutVersionCode_fallsBackToSemver() {
        val raw = """
            {
              "tag_name": "v0.2.1",
              "body": "Patch ringan",
              "assets": [
                {
                  "name": "app-debug.apk",
                  "browser_download_url": "https://github.com/user/kasaku/releases/download/v0.2.1/app-debug.apk"
                }
              ]
            }
        """.trimIndent()

        val manifest = UpdateManifestParser.parse(raw)!!
        assertEquals(0, manifest.versionCode)
        assertTrue(UpdateManifestParser.isNewerVersion(manifest, currentVersionCode = 2, currentVersionName = "0.2.0"))
        assertFalse(UpdateManifestParser.isNewerVersion(manifest, currentVersionCode = 2, currentVersionName = "0.2.1"))
    }

    @Test
    fun urlValidation_allowsHttpsAndPrivateLanHttp_rejectsPublicHttp() {
        assertTrue(UpdateManifestParser.isSafeUpdateUrl("https://api.github.com/repos/a/b/releases/latest"))
        assertTrue(UpdateManifestParser.isSafeUpdateUrl("http://192.168.1.50:8080/version.json"))
        assertTrue(UpdateManifestParser.isSafeUpdateUrl("http://100.88.10.2:8080/kasaku.apk"))
        assertTrue(UpdateManifestParser.isSafeUpdateUrl("http://homeserver.ts.net/version.json"))
        assertFalse(UpdateManifestParser.isSafeUpdateUrl("http://public-example.com/app.apk"))

        val unsafeManifestJson = """
            {
              "versionCode": 9,
              "versionName": "1.0.0",
              "apkUrl": "http://public-example.com/app.apk"
            }
        """.trimIndent()
        assertNull(UpdateManifestParser.parse(unsafeManifestJson))
    }
}
