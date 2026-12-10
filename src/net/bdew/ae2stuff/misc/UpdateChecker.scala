package net.bdew.ae2stuff.misc

import java.io.InputStreamReader
import java.net.{HttpURLConnection, URL}
import java.nio.charset.StandardCharsets

import com.google.gson.JsonParser
import net.bdew.ae2stuff.{AE2Stuff, Tuning}

/**
 * Checks GitHub releases for a newer version of the mod.
 * Runs once per launch, in a background thread, on both client and server.
 * Can be disabled via the UpdateChecker.Enabled config option.
 */
object UpdateChecker {
  final val repoUrl = "https://github.com/Max-Haswell/AE2-Stuff"
  final val releasesUrl = repoUrl + "/releases"
  final val apiLatestUrl = "https://api.github.com/repos/Max-Haswell/AE2-Stuff/releases/latest"

  private final val connectTimeoutMs = 5000
  private final val readTimeoutMs = 5000

  /** Check finished (successfully or not) and the result is available */
  @volatile private[ae2stuff] var checkCompleted = false

  /** Some(newVersion, currentVersion) if an update was found */
  @volatile private[ae2stuff] var availableUpdate: Option[(String, String)] = None

  def enabled: Boolean =
    try {
      val sec = Tuning.getSection("UpdateChecker")
      if (sec.hasValue("Enabled")) sec.getBoolean("Enabled") else true
    } catch {
      // Сломанная секция конфига не должна ломать запуск - считаем включённой по умолчанию
      case _: Throwable => true
    }

  /** Version from @Mod metadata; unknown in dev environment (unreplaced token) */
  def currentVersion: Option[String] =
    Option(AE2Stuff.version).filter(v => v.nonEmpty && v != "AE2STUFF_VER")

  private val numRx = """\d+""".r

  private[ae2stuff] def versionNumbers(s: String): Option[Vector[Int]] = {
    val parts = numRx.findAllMatchIn(s).map(_.matched.toInt).toVector
    if (parts.nonEmpty) Some(parts) else None
  }

  /** Compares "v0.5.1.23" style versions numerically, component by component */
  private[ae2stuff] def isNewer(candidate: String, current: String): Boolean =
    (for {
      cand <- versionNumbers(candidate)
      cur <- versionNumbers(current)
    } yield {
      val n = math.max(cand.size, cur.size)
      cand.padTo(n, 0).zip(cur.padTo(n, 0))
        .find { case (a, b) => a != b }
        .exists { case (a, b) => a > b }
    }).getOrElse(false)

  /** Only tags in release format (v1, v0.5.1.23, ...) are considered */
  private final val releaseTagRx = """^v\d+(\.\d+)*$""".r

  def checkAsync(): Unit = {
    if (!enabled) {
      AE2Stuff.logDebug("Update checker is disabled in config")
      return
    }
    currentVersion match {
      case None =>
        AE2Stuff.logDebug("Mod version is unknown (dev environment?), update check skipped")
      case Some(current) =>
        val thread = new Thread(new Runnable {
          override def run(): Unit = doCheck(current)
        }, "AE2 Stuff Update Checker")
        thread.setDaemon(true)
        thread.start()
    }
  }

  private def doCheck(current: String): Unit = {
    try {
      fetchLatestReleaseTag() match {
        case Some(tag) =>
          if (isNewer(tag, current)) {
            availableUpdate = Some((tag, current))
            AE2Stuff.logInfo("New version of AE2 Stuff is available: %s (current: %s) - %s", tag, current, releasesUrl)
          } else {
            AE2Stuff.logDebug("AE2 Stuff %s is up to date (latest release on GitHub: %s)", current, tag)
          }
        case None =>
          AE2Stuff.logDebug("Update check failed (no data from GitHub)")
      }
    } finally {
      checkCompleted = true
    }
  }

  private def fetchLatestReleaseTag(): Option[String] = {
    var conn: HttpURLConnection = null
    try {
      conn = new URL(apiLatestUrl).openConnection().asInstanceOf[HttpURLConnection]
      conn.setConnectTimeout(connectTimeoutMs)
      conn.setReadTimeout(readTimeoutMs)
      conn.setRequestProperty("User-Agent", s"AE2Stuff/${currentVersion.getOrElse("unknown")} (update checker)")
      conn.setRequestProperty("Accept", "application/vnd.github+json")
      val code = conn.getResponseCode
      if (code < 200 || code >= 300) {
        AE2Stuff.logDebug("Update check: GitHub API returned HTTP %d", code)
        None
      } else {
        val json = new JsonParser()
          .parse(new InputStreamReader(conn.getInputStream, StandardCharsets.UTF_8))
          .getAsJsonObject
        val tag = json.get("tag_name")
        if (tag == null || tag.isJsonNull) {
          AE2Stuff.logDebug("Update check: GitHub API response has no tag_name")
          None
        } else Option(tag.getAsString).filter(t => t.nonEmpty && releaseTagRx.pattern.matcher(t).matches())
      }
    } catch {
      case t: Throwable =>
        AE2Stuff.logDebug("Update check failed: %s", t.toString)
        None
    } finally if (conn != null) conn.disconnect()
  }
}
