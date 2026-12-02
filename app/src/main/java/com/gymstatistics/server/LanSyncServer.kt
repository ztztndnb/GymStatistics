package com.gymstatistics.server

import android.content.Context
import com.gymstatistics.data.AppJson
import com.gymstatistics.data.BackupBundle
import com.gymstatistics.data.BackupExtras
import com.gymstatistics.data.BodyData
import com.gymstatistics.data.ImportMode
import com.gymstatistics.data.ImportRequest
import com.gymstatistics.data.ImportResponse
import com.gymstatistics.data.ImportResult
import com.gymstatistics.data.SessionRecord
import com.gymstatistics.data.SyncPayload
import com.gymstatistics.data.TrainingPlan
import com.gymstatistics.data.WorkoutData
import com.gymstatistics.data.buildSyncPayload
import com.gymstatistics.data.buildWorkoutsCsv
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.IHTTPSession
import fi.iki.elonen.NanoHTTPD.Method
import fi.iki.elonen.NanoHTTPD.Response
import fi.iki.elonen.NanoHTTPD.Response.IStatus
import fi.iki.elonen.NanoHTTPD.Response.Status
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val SYNC_COOKIE_NAME = "gs_sync_token"
private const val SYNC_TOKEN_HEADER = "x-sync-token"
private const val SYNC_TOKEN_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
internal const val SYNC_TOKEN_LENGTH = 8
internal const val MAX_IMPORT_BODY_BYTES = 10 * 1024 * 1024 // 10 MiB

private val tokenRandom = SecureRandom()

internal fun generateSyncToken(length: Int = SYNC_TOKEN_LENGTH): String =
    buildString(length) {
        repeat(length) {
            append(SYNC_TOKEN_ALPHABET[tokenRandom.nextInt(SYNC_TOKEN_ALPHABET.length)])
        }
    }

private object PayloadTooLargeStatus : IStatus {
    override fun getDescription(): String = "413 Payload Too Large"
    override fun getRequestStatus(): Int = 413
}

/**
 * Embedded HTTP server that lets a computer on the same LAN view/export, and
 * import data back into the phone. The phone remains the source of truth.
 */
class LanSyncServer(
    private val port: Int,
    private val dataProvider: () -> WorkoutData,
    private val importHandler: (BackupBundle, ImportMode, Boolean) -> ImportResult,
    private val dashboardHtml: String,
    val authToken: String = generateSyncToken(),
    private val extrasProvider: () -> BackupExtras = { BackupExtras() },
) : NanoHTTPD("0.0.0.0", port) {

    constructor(
        port: Int,
        dataProvider: () -> WorkoutData,
        importHandler: (List<SessionRecord>, ImportMode, Boolean, TrainingPlan?, BodyData?) -> ImportResult,
        dashboardHtml: String,
        authToken: String = generateSyncToken(),
    ) : this(
        port = port,
        dataProvider = dataProvider,
        importHandler = { bundle, mode, overwrite ->
            importHandler(bundle.sessions, mode, overwrite, bundle.trainingPlan, bundle.bodyData)
        },
        dashboardHtml = dashboardHtml,
        authToken = authToken,
    )

    constructor(
        context: Context,
        port: Int,
        dataProvider: () -> WorkoutData,
        importHandler: (BackupBundle, ImportMode, Boolean) -> ImportResult,
        authToken: String = generateSyncToken(),
        extrasProvider: () -> BackupExtras = { BackupExtras() },
    ) : this(
        port = port,
        dataProvider = dataProvider,
        importHandler = importHandler,
        dashboardHtml = try {
            context.assets.open("dashboard.html").readBytes().toString(Charsets.UTF_8)
        } catch (_: Exception) {
            "<html><body><h3>dashboard.html missing</h3></body></html>"
        },
        authToken = authToken,
        extrasProvider = extrasProvider,
    )

    private fun nowIso(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date())

    private fun fileStamp(): String =
        SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())

    private fun attachmentName(ext: String): String = "gymstatistics_${fileStamp()}.$ext"

    private fun tokensEqual(candidate: String?): Boolean {
        val trimmed = candidate?.trim()
        if (trimmed.isNullOrEmpty()) return false
        return MessageDigest.isEqual(
            trimmed.toByteArray(Charsets.UTF_8),
            authToken.toByteArray(Charsets.UTF_8),
        )
    }

    private fun queryToken(session: IHTTPSession): String? =
        session.parameters["token"]?.firstOrNull()

    private fun headerToken(session: IHTTPSession): String? =
        session.headers[SYNC_TOKEN_HEADER]

    private fun cookieToken(session: IHTTPSession): String? {
        val raw = session.headers["cookie"] ?: return null
        return raw.split(';')
            .asSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("$SYNC_COOKIE_NAME=") }
            ?.substringAfter("$SYNC_COOKIE_NAME=")
            ?.trim()
    }

    private fun isAuthorized(session: IHTTPSession): Boolean =
        tokensEqual(cookieToken(session)) ||
            tokensEqual(headerToken(session)) ||
            tokensEqual(queryToken(session))

    override fun serve(session: IHTTPSession): Response {
        return when (session.uri) {
            "/", "/index.html", "/dashboard" -> serveDashboard(session)

            "/api/health" ->
                respond(Status.OK, "application/json; charset=utf-8", """{"status":"ok"}""")

            "/api/workouts" -> {
                if (!isAuthorized(session)) return unauthorizedJson()
                val payload = buildSyncPayload(dataProvider(), extrasProvider(), nowIso())
                respond(Status.OK, "application/json; charset=utf-8", AppJson.json.encodeToString(SyncPayload.serializer(), payload))
            }

            "/api/export.json" -> {
                if (!isAuthorized(session)) return unauthorizedJson()
                val payload = buildSyncPayload(dataProvider(), extrasProvider(), nowIso())
                respond(Status.OK, "application/json; charset=utf-8", AppJson.json.encodeToString(SyncPayload.serializer(), payload), attachmentName("json"))
            }

            "/api/export.csv" -> {
                if (!isAuthorized(session)) return unauthorizedJson()
                respond(Status.OK, "text/csv; charset=utf-8", "\uFEFF" + buildWorkoutsCsv(dataProvider()), attachmentName("csv"))
            }

            "/api/import" -> {
                if (!isAuthorized(session)) return unauthorizedJson()
                serveImport(session)
            }

            else ->
                respond(Status.NOT_FOUND, "text/plain", "Not found")
        }
    }

    private fun serveDashboard(session: IHTTPSession): Response {
        val providedQuery = queryToken(session)
        if (tokensEqual(providedQuery)) {
            return respond(Status.OK, "text/html; charset=utf-8", dashboardHtml).apply {
                addHeader("Set-Cookie", "$SYNC_COOKIE_NAME=$authToken; HttpOnly; SameSite=Strict; Path=/")
            }
        }
        if (tokensEqual(cookieToken(session)) || tokensEqual(headerToken(session))) {
            return respond(Status.OK, "text/html; charset=utf-8", dashboardHtml)
        }
        return respond(
            Status.UNAUTHORIZED,
            "text/html; charset=utf-8",
            pairingPageHtml(invalid = !providedQuery.isNullOrBlank()),
        )
    }

    private fun unauthorizedJson(): Response =
        respond(Status.UNAUTHORIZED, "application/json; charset=utf-8", """{"error":"unauthorized"}""")

    private fun pairingPageHtml(invalid: Boolean): String {
        val errorBlock = if (invalid) """<div class="err">配对码无效，请核对手机上的当前配对码。</div>""" else ""
        return """<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>GymStatistics 局域网配对</title>
<style>
  body { margin:0; font-family:system-ui,-apple-system,"Segoe UI",Roboto,"PingFang SC","Microsoft YaHei",sans-serif; background:#f4f6fb; color:#1c1e21; display:flex; align-items:center; justify-content:center; min-height:100vh; padding:16px; }
  .box { background:#fff; border:1px solid #e2e6ef; border-radius:14px; padding:24px; max-width:380px; width:100%; box-shadow:0 2px 8px rgba(0,0,0,.05); }
  h1 { margin:0 0 8px; font-size:20px; }
  p { margin:0 0 16px; color:#6b7280; font-size:13px; line-height:1.5; }
  input { width:100%; padding:10px 12px; font-size:16px; letter-spacing:2px; border:1px solid #d6dbe6; border-radius:8px; box-sizing:border-box; margin-bottom:12px; }
  button { width:100%; border:none; padding:10px 16px; border-radius:8px; font-size:15px; font-weight:600; background:#1e88e5; color:#fff; cursor:pointer; }
  .err { color:#c62828; font-size:13px; margin-bottom:12px; }
</style>
</head>
<body>
<div class="box">
  <h1>GymStatistics 局域网同步</h1>
  <p>请输入手机“局域网同步”页面显示的配对码，或直接访问手机复制的完整链接。</p>
  $errorBlock
  <form method="GET" action="/">
    <input name="token" type="text" placeholder="输入配对码" autocomplete="off" required autofocus>
    <button type="submit">验证并进入</button>
  </form>
</div>
</body>
</html>"""
    }

    private fun serveImport(session: IHTTPSession): Response {
        if (session.method != Method.POST) {
            return respond(Status.METHOD_NOT_ALLOWED, "application/json; charset=utf-8", """{"error":"method not allowed"}""")
        }
        val contentLength = session.headers["content-length"]?.trim()?.toLongOrNull()
        if (contentLength != null && contentLength > MAX_IMPORT_BODY_BYTES) {
            return respond(PayloadTooLargeStatus, "application/json; charset=utf-8", """{"error":"payload too large"}""")
        }
        return try {
            val map = HashMap<String, String>()
            session.parseBody(map)
            val body = map["postData"] ?: ""
            if (body.isBlank()) return respond(Status.BAD_REQUEST, "application/json; charset=utf-8", """{"error":"empty body"}""")
            if (body.toByteArray(Charsets.UTF_8).size > MAX_IMPORT_BODY_BYTES) {
                return respond(PayloadTooLargeStatus, "application/json; charset=utf-8", """{"error":"payload too large"}""")
            }
            val req = AppJson.json.decodeFromString(ImportRequest.serializer(), body)
            val mode = if (req.mode == "date" && req.date != null) ImportMode.DATE(req.date) else ImportMode.ALL
            val bundle = BackupBundle(
                sessions = req.sessions,
                suppressedFatigue = req.suppressedFatigue,
                trainingPlan = req.trainingPlan,
                bodyData = req.bodyData,
                nutritionFavorites = req.nutritionFavorites,
                foodAnalyses = req.foodAnalyses,
            )
            val r = importHandler(bundle, mode, req.overwriteDuplicates)
            val resp = ImportResponse(r.added, r.duplicates, r.skipped, r.overwritten)
            respond(Status.OK, "application/json; charset=utf-8", AppJson.json.encodeToString(ImportResponse.serializer(), resp))
        } catch (e: Exception) {
            respond(Status.BAD_REQUEST, "application/json; charset=utf-8", buildJsonObject { put("error", e.message ?: "bad request") }.toString())
        }
    }

    private fun respond(status: IStatus, mime: String, body: String, attachment: String? = null): Response =
        newFixedLengthResponse(status, mime, body)
            .apply {
                addHeader("Cache-Control", "no-store")
                if (attachment != null) {
                    addHeader("Content-Disposition", "attachment; filename=\"$attachment\"")
                }
            }
}
