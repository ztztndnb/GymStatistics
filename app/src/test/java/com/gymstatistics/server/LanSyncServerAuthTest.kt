package com.gymstatistics.server

import com.gymstatistics.data.BackupExtras
import com.gymstatistics.data.ExerciseRecord
import com.gymstatistics.data.FoodAnalysisRecord
import com.gymstatistics.data.ImportResult
import com.gymstatistics.data.MuscleSelection
import com.gymstatistics.data.SessionRecord
import com.gymstatistics.data.WorkoutData
import fi.iki.elonen.NanoHTTPD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

class LanSyncServerAuthTest {

    private class FakeSession(
        private val owner: NanoHTTPD,
        private val path: String,
        private val httpMethod: NanoHTTPD.Method = NanoHTTPD.Method.GET,
        private val reqHeaders: Map<String, String> = emptyMap(),
        private val reqParams: Map<String, List<String>> = emptyMap(),
        private val postBody: String = "",
    ) : NanoHTTPD.IHTTPSession {
        override fun execute() {}
        override fun getCookies(): NanoHTTPD.CookieHandler = owner.CookieHandler(reqHeaders)
        override fun getHeaders(): Map<String, String> = reqHeaders
        override fun getInputStream(): InputStream = ByteArrayInputStream(postBody.toByteArray(Charsets.UTF_8))
        override fun getMethod(): NanoHTTPD.Method = httpMethod
        @Deprecated("Deprecated in NanoHTTPD")
        override fun getParms(): Map<String, String> = reqParams.mapValues { it.value.firstOrNull().orEmpty() }
        override fun getParameters(): Map<String, List<String>> = reqParams
        override fun getQueryParameterString(): String = ""
        override fun getUri(): String = path
        override fun parseBody(files: MutableMap<String, String>) {
            if (postBody.isNotEmpty()) files["postData"] = postBody
        }
        override fun getRemoteIpAddress(): String = "127.0.0.1"
        override fun getRemoteHostName(): String = "localhost"
    }

    private fun createServer(token: String = "TEST2345"): LanSyncServer = LanSyncServer(
        port = 0,
        dataProvider = { WorkoutData(sessions = listOf(SessionRecord("s1", "2026-12-01"))) },
        importHandler = { sessions, _, _, _, _ -> ImportResult(added = sessions.size) },
        dashboardHtml = "<html><body>DASHBOARD_OK</body></html>",
        authToken = token,
    )

    @Test
    fun generatedTokenUsesUnambiguousEightCharAlphabet() {
        val token = generateSyncToken()
        assertEquals(SYNC_TOKEN_LENGTH, token.length)
        assertTrue(token.all { it in "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" })
    }

    @Test
    fun healthRemainsAccessibleWhileApiRequiresToken() {
        val server = createServer()

        val health = server.serve(FakeSession(server, "/api/health"))
        assertEquals(200, health.status.requestStatus)

        val unauthWorkouts = server.serve(FakeSession(server, "/api/workouts"))
        assertEquals(401, unauthWorkouts.status.requestStatus)

        val unauthExport = server.serve(FakeSession(server, "/api/export.json"))
        assertEquals(401, unauthExport.status.requestStatus)

        val unauthImport = server.serve(FakeSession(server, "/api/import", httpMethod = NanoHTTPD.Method.POST, postBody = "{}"))
        assertEquals(401, unauthImport.status.requestStatus)
    }

    @Test
    fun dashboardSetsHttpOnlyStrictCookieOnValidQueryToken() {
        val server = createServer("ABCD2345")

        val unauth = server.serve(FakeSession(server, "/"))
        assertEquals(401, unauth.status.requestStatus)

        val authed = server.serve(FakeSession(server, "/", reqParams = mapOf("token" to listOf("ABCD2345"))))
        assertEquals(200, authed.status.requestStatus)
        val cookieHeader = authed.getHeader("Set-Cookie")
        assertTrue(cookieHeader != null && cookieHeader.contains("gs_sync_token=ABCD2345"))
        assertTrue(cookieHeader!!.contains("HttpOnly"))
        assertTrue(cookieHeader.contains("SameSite=Strict"))
        assertNull(authed.getHeader("Access-Control-Allow-Origin"))
    }

    @Test
    fun authorizedCookieAndHeaderGrantApiAccessWithoutWildcardCors() {
        val server = createServer("ABCD2345")

        val viaCookie = server.serve(FakeSession(server, "/api/workouts", reqHeaders = mapOf("cookie" to "gs_sync_token=ABCD2345")))
        assertEquals(200, viaCookie.status.requestStatus)
        assertNull(viaCookie.getHeader("Access-Control-Allow-Origin"))

        val viaHeader = server.serve(FakeSession(server, "/api/export.csv", reqHeaders = mapOf("x-sync-token" to "ABCD2345")))
        assertEquals(200, viaHeader.status.requestStatus)
        assertNull(viaHeader.getHeader("Access-Control-Allow-Origin"))
    }

    @Test
    fun importRejectsNonPostAndOversizedPayload() {
        val server = createServer("ABCD2345")
        val authHeaders = mapOf("x-sync-token" to "ABCD2345")

        val wrongMethod = server.serve(FakeSession(server, "/api/import", httpMethod = NanoHTTPD.Method.GET, reqHeaders = authHeaders))
        assertEquals(405, wrongMethod.status.requestStatus)

        val tooLarge = server.serve(
            FakeSession(
                owner = server,
                path = "/api/import",
                httpMethod = NanoHTTPD.Method.POST,
                reqHeaders = authHeaders + ("content-length" to (MAX_IMPORT_BODY_BYTES + 1).toString()),
                postBody = "{}",
            ),
        )
        assertEquals(413, tooLarge.status.requestStatus)

        val valid = server.serve(
            FakeSession(
                owner = server,
                path = "/api/import",
                httpMethod = NanoHTTPD.Method.POST,
                reqHeaders = authHeaders,
                postBody = """{"mode":"all","sessions":[{"id":"s2","date":"2026-12-01","exercises":[]}]}""",
            ),
        )
        assertEquals(200, valid.status.requestStatus)
    }

    @Test
    fun exportsIncludeFullBackupFieldsAndCsvMusclesAndNotes() {
        val server = LanSyncServer(
            port = 0,
            dataProvider = {
                WorkoutData(
                    sessions = listOf(
                        SessionRecord(
                            id = "s1",
                            date = "2026-12-01",
                            exercises = listOf(
                                ExerciseRecord(
                                    name = "卧推",
                                    id = "e1",
                                    data = 80.0,
                                    unit = "kg",
                                    count = 8,
                                    sets = 4,
                                    note = "状态不错",
                                    muscles = listOf(MuscleSelection("chest", "胸大肌")),
                                ),
                            ),
                        ),
                    ),
                    suppressedFatigue = setOf("卧推"),
                )
            },
            importHandler = { bundle, _, _ -> ImportResult(added = bundle.sessions.size) },
            dashboardHtml = "<html></html>",
            authToken = "ABCD2345",
            extrasProvider = {
                BackupExtras(
                    nutritionFavorites = setOf("49"),
                    foodAnalyses = listOf(FoodAnalysisRecord(id = "f1", createdAt = "2026-12-01T12:00:00", foodName = "鸡胸肉")),
                )
            },
        )
        val authHeaders = mapOf("x-sync-token" to "ABCD2345")

        val jsonResp = server.serve(FakeSession(server, "/api/export.json", reqHeaders = authHeaders))
        assertEquals(200, jsonResp.status.requestStatus)
        val jsonBody = jsonResp.data.bufferedReader(Charsets.UTF_8).use { it.readText() }
        assertTrue(jsonBody.contains("\"suppressedFatigue\":[\"卧推\"]"))
        assertTrue(jsonBody.contains("\"nutritionFavorites\":[\"49\"]"))
        assertTrue(jsonBody.contains("\"food_name\":\"鸡胸肉\""))

        val csvResp = server.serve(FakeSession(server, "/api/export.csv", reqHeaders = authHeaders))
        assertEquals(200, csvResp.status.requestStatus)
        val csvBody = csvResp.data.bufferedReader(Charsets.UTF_8).use { it.readText() }
        assertTrue(csvBody.contains("date,exercise,data,unit,count,sets,muscles,note"))
        assertTrue(csvBody.contains("胸大肌"))
        assertTrue(csvBody.contains("状态不错"))
    }
}
