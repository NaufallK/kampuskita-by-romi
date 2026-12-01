package dev.ellis.kampuzzz.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** An error response from the Kampus Kita API. The message is ready to show to the user. */
class ApiException(
    message: String,
    val status: Int = 0,
) : Exception(message)

/** The server rejected the token, or the token is absent. The app must go to the login screen. */
class AuthExpired : Exception("Sesi berakhir")

object Api {
    const val BASE = "https://apikampuskita-mahasiswa.unair.ac.id"
    private const val CYBER = "https://apicybercampus.unair.ac.id/api"

    val DAYS = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")

    /** KampusApp installs this handler. The handler runs on the calling thread when the server rejects a token. */
    @Volatile
    var onAuthFailure: (() -> Unit)? = null

    internal val client: OkHttpClient =
        OkHttpClient
            .Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

    /**
     * @param authSensitive Set to true for Kampus Kita endpoints that use the student JWT. A 401
     * response from these endpoints ends the session. Set to false for Cybercampus and login
     * endpoints. These endpoints use their own credentials.
     */
    private fun execute(
        request: Request,
        authSensitive: Boolean = true,
    ): String {
        val response =
            try {
                client.newCall(request).execute()
            } catch (e: IOException) {
                throw ApiException("Tidak bisa terhubung ke server. Periksa koneksi.")
            }
        response.use { r ->
            val body = r.body.string()
            if (r.code == 401 && authSensitive) {
                onAuthFailure?.invoke()
                throw AuthExpired()
            }
            if (!r.isSuccessful) throw ApiException(errorMessage(body, r.code), r.code)
            return body
        }
    }

    private fun errorMessage(
        body: String,
        code: Int,
    ): String {
        val parsed = runCatching { JSONObject(body) }.getOrNull()
        val message = parsed?.optString("message").orEmpty()
        if (message.isNotBlank()) return message
        val error = parsed?.optJSONArray("error")
        if (error != null) {
            val joined =
                (0 until error.length())
                    .map { error.optString(it) }
                    .filter { it.isNotBlank() }
                    .joinToString(", ")
            if (joined.isNotBlank()) return joined
        }
        return "Permintaan gagal (HTTP $code)"
    }

    private fun objectOf(body: String): JSONObject =
        try {
            JSONObject(body)
        } catch (e: JSONException) {
            throw ApiException("Respons server tidak dikenali")
        }

    private fun get(
        path: String,
        token: String,
    ): JSONObject =
        objectOf(
            execute(
                Request
                    .Builder()
                    .url(BASE + path)
                    .header("Accept", "application/json")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build(),
            ),
        )

    private fun post(
        path: String,
        token: String,
        params: Map<String, String>,
    ): JSONObject {
        val form = FormBody.Builder().apply { params.forEach { (k, v) -> add(k, v) } }.build()
        return objectOf(
            execute(
                Request
                    .Builder()
                    .url(BASE + path)
                    .header("Accept", "application/json")
                    .header("Authorization", "Bearer $token")
                    .post(form)
                    .build(),
            ),
        )
    }

    fun dataArray(json: JSONObject): JSONArray = json.optJSONArray("data") ?: JSONArray()

    fun dataObject(json: JSONObject): JSONObject = json.optJSONObject("data") ?: JSONObject()

    fun login(
        email: String,
        password: String,
    ): SessionData {
        val body =
            execute(
                Request
                    .Builder()
                    .url("$BASE/auth/login")
                    .header("Accept", "application/json")
                    .post(
                        FormBody
                            .Builder()
                            .add("email", email)
                            .add("password", password)
                            .build(),
                    ).build(),
                authSensitive = false,
            )
        val json = objectOf(body)
        if (!json.optBoolean("success")) {
            throw ApiException(json.optString("message").ifBlank { "Email atau password salah" })
        }
        val token = json.optString("token")
        if (token.isBlank()) throw ApiException("Token login tidak diterima")
        val data = json.optJSONObject("data") ?: JSONObject()
        val mhs = data.optJSONObject("mahasiswa") ?: JSONObject()
        return SessionData(
            token = token,
            idMhs = mhs.optString("ID_MHS"),
            name = data.optString("name"),
            nim = data.optString("username").ifBlank { mhs.optString("NIM_MHS") },
            prodi = mhs.optString("programStudi"),
        )
    }

    /**
     * This cold-start check does not start the global logout. Only a 401 response shows that the
     * token is dead. A network or server failure returns true. The app then opens, and the
     * dashboard shows the error.
     */
    fun isTokenValid(token: String): Boolean =
        try {
            execute(
                Request
                    .Builder()
                    .url("$BASE/auth/profile")
                    .header("Accept", "application/json")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build(),
                authSensitive = false,
            )
            true
        } catch (e: ApiException) {
            e.status != 401
        }

    fun ipk(token: String): String = dataArray(get("/akademik/ipk", token)).optJSONObject(0)?.optString("IPK_MHS").orEmpty()

    fun skorSkp(token: String): Int = dataArray(get("/akademik/skor-skp", token)).optJSONObject(0)?.optInt("SKOR_SKP") ?: 0

    fun sksAktif(token: String): Pair<Int, Int> {
        val row = dataArray(get("/akademik/sks-aktif", token)).optJSONObject(0) ?: JSONObject()
        return row.optInt("SKS_TEMPUH") to row.optInt("JUM_MK")
    }

    fun sksLulus(token: String): Pair<Int, Int> {
        val row = dataArray(get("/akademik/sks-lulus", token)).optJSONObject(0) ?: JSONObject()
        return row.optInt("SKS_LULUS") to row.optInt("JUM_MK")
    }

    fun statusMhs(token: String): JSONObject = dataArray(get("/akademik/status-mhs", token)).optJSONObject(0) ?: JSONObject()

    fun profile(token: String): JSONObject = dataObject(get("/auth/profile", token))

    fun jadwal(token: String): List<ScheduleItem> {
        val data =
            dataArray(post("/akademik/jadwal-kuliah", token, emptyMap()))
                .let { if (it.length() > 0) it.optJSONObject(0) else null }
                ?: return emptyList()
        val out = ArrayList<ScheduleItem>()
        val days = data.keys()
        while (days.hasNext()) {
            val day = days.next()
            val entries = data.optJSONArray(day) ?: continue
            for (i in 0 until entries.length()) {
                val row = entries.optJSONObject(i) ?: continue
                out +=
                    ScheduleItem(
                        day = row.optString("NM_JADWAL_HARI").ifBlank { day },
                        name = row.optString("NM_MATA_KULIAH"),
                        className = row.optString("NAMA_KELAS"),
                        time = row.optString("JAM"),
                        room = row.optString("NM_RUANGAN"),
                        building = row.optString("NM_GEDUNG"),
                        lecturer = row.optString("NM_DOSEN").trim(),
                    )
            }
        }
        return out.sortedWith(compareBy({ dayRank(it.day) }, { it.time }))
    }

    private fun dayRank(day: String): Int = DAYS.indexOf(day).let { if (it < 0) DAYS.size else it }

    fun semesterKhs(token: String): List<Semester> {
        val arr = dataArray(get("/akademik/semester-khs", token))
        val rows =
            (0 until arr.length()).mapNotNull { i ->
                val row = arr.optJSONObject(i) ?: return@mapNotNull null
                val name = row.optString("NM_SEMESTER")
                Semester(
                    id = row.optInt("ID_SEMESTER"),
                    label = "${row.optString("TAHUN_AJARAN")} $name".trim(),
                    year = row.optString("TAHUN_AJARAN").substringBefore('/').toIntOrNull() ?: 0,
                    isGenap = name.contains("Genap", ignoreCase = true),
                )
            }
        // The endpoint sends the oldest year first. In each year, Genap follows Ganjil.
        // The picker must open on the current term. Sort from newest to oldest.
        // For example, 2026/2027 Ganjil comes before 2025/2026 Genap.
        return rows.sortedWith(
            compareByDescending<Semester> { it.year }
                .thenByDescending { if (it.isGenap) 2 else 1 }
                .thenByDescending { it.id },
        )
    }

    fun ipsBySemester(token: String): Map<Int, String> {
        val arr = dataArray(get("/akademik/ips", token))
        val out = HashMap<Int, String>()
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            out[row.optInt("ID_SEMESTER")] = row.optString("IPS_MHS")
        }
        return out
    }

    fun khs(
        token: String,
        semesterId: Int,
    ): List<KhsRow> {
        val arr =
            dataArray(
                post("/kemahasiswaan/riwayat-khs", token, mapOf("semester" to semesterId.toString())),
            )
        return (0 until arr.length()).mapNotNull { i ->
            val row = arr.optJSONObject(i) ?: return@mapNotNull null
            KhsRow(
                name = row.optString("NAMA"),
                className = row.optString("NAMA_KELAS"),
                sks = row.optInt("SKS"),
                letter = row.optString("NILAI_HURUF"),
                weight = row.optString("BOBOT_TOTAL").toDoubleOrNull() ?: 0.0,
            )
        }
    }

    fun presensiKuliah(token: String): List<CourseAttendance> {
        val arr = dataArray(get("/kemahasiswaan/presensi-kuliah", token))
        return (0 until arr.length()).mapNotNull { i ->
            val row = arr.optJSONObject(i) ?: return@mapNotNull null
            val present = row.optString("HADIR").toIntOrNull() ?: 0
            val percent = row.optString("PROSEN").toFloatOrNull() ?: 0f
            CourseAttendance(
                code = row.optString("KD_MATA_KULIAH"),
                name = row.optString("NM_MATA_KULIAH"),
                present = present,
                // PROSEN uses all scheduled meetings, including meetings that did not occur.
                // As a result, the value is too high. For example, it shows 12/15 for a
                // course that has met 12 times.
                total = if (percent > 0f) (present * 100f / percent).roundToInt() else present,
            )
        }
    }

    /**
     * The list endpoint gives only HADIR and PROSEN. The real class count is in the detail rows
     * of each course. This function sends one call for each course. The calls run in parallel on
     * the caller's IO dispatcher. The list can then show 12/12 and not 12/15.
     */
    suspend fun presensiSummary(token: String): List<CourseAttendance> =
        coroutineScope {
            val base = presensiKuliah(token).sortedBy { it.name.lowercase() }
            val details =
                base
                    .map { course ->
                        async {
                            try {
                                presensiDetail(token, course.code)
                            } catch (e: AuthExpired) {
                                throw e
                            } catch (e: ApiException) {
                                null
                            }
                        }
                    }.awaitAll()

            base.mapIndexed { index, course ->
                val meetings = details[index]
                if (meetings.isNullOrEmpty()) {
                    course
                } else {
                    course.copy(
                        present = meetings.count { it.presence.trim() == "1" },
                        total = meetings.size,
                    )
                }
            }
        }

    fun presensiDetail(
        token: String,
        courseCode: String,
    ): List<AttendanceMeeting> {
        val arr =
            dataArray(
                get("/kemahasiswaan/presensi-kuliah-detail/" + java.net.URLEncoder.encode(courseCode, "UTF-8"), token),
            )
        return (0 until arr.length())
            .mapNotNull { i ->
                val row = arr.optJSONObject(i) ?: return@mapNotNull null
                AttendanceMeeting(
                    date = row.optString("TGL_PRESENSI_KELAS").substringBefore(' '),
                    start = row.optString("WAKTU_MULAI"),
                    end = row.optString("WAKTU_SELESAI"),
                    room = row.optString("NM_RUANGAN"),
                    presence = row.optString("KEHADIRAN"),
                )
            }.sortedBy { it.date }
    }

    fun skpActivities(token: String): List<SkpActivity> {
        val arr = dataArray(get("/kemahasiswaan/tkm", token))
        return (0 until arr.length()).mapNotNull { i ->
            val row = arr.optJSONObject(i) ?: return@mapNotNull null
            SkpActivity(
                semester = "${row.optString("THN_AKADEMIK_SEMESTER")} ${row.optString("NM_SEMESTER")}".trim(),
                name = row.optString("NM_KRP_KHP"),
                date = row.optString("WAKTU_KRP_KHP"),
                score = row.optString("SKOR_KRP_KHP"),
            )
        }
    }

    // Cybercampus receives the QR payload without changes. The lat and lang fields are empty
    // strings on purpose. The endpoint rejects null in these fields. This app never asks for
    // the location.

    private fun cyberToken(): String {
        val body =
            execute(
                Request
                    .Builder()
                    .url("$CYBER/token/ambil-token-v2")
                    .header("Accept", "application/json")
                    .post(
                        FormBody
                            .Builder()
                            .add("user", "apps")
                            .add("key", "aPiUntuKapps@4ndRo!D_20211210")
                            .build(),
                    ).build(),
                authSensitive = false,
            )
        val token = parseCyberToken(body) ?: throw ApiException("Token presensi kosong")
        return token
    }

    /** The endpoint usually sends a bare JSON string. This function also accepts an object that contains the token. */
    private fun parseCyberToken(body: String): String? {
        val text = body.trim()
        if (text.startsWith("\"")) {
            return text.removeSurrounding("\"").ifBlank { null }
        }
        runCatching { JSONObject(text) }.getOrNull()?.let { json ->
            json.optString("token").takeIf { it.isNotBlank() }?.let { return it }
            json
                .optJSONObject("data")
                ?.optString("token")
                ?.takeIf { it.isNotBlank() }
                ?.let { return it }
            json.optString("data").takeIf { it.isNotBlank() }?.let { return it }
        }
        return text.ifBlank { null }
    }

    fun checkIn(
        qrPayload: String,
        idMhs: String,
    ): String {
        val form =
            FormBody
                .Builder()
                .add("token", cyberToken())
                .add("id_mhs", idMhs)
                .add("id_presensi_kelas", qrPayload)
                .add("lang", "")
                .add("lat", "")
                .build()
        val response =
            execute(
                Request
                    .Builder()
                    .url("$CYBER/mahasiswa/presensi")
                    .header("Accept", "application/json")
                    .post(form)
                    .build(),
                authSensitive = false,
            )
        val json = runCatching { JSONObject(response) }.getOrNull()
        val message =
            json
                ?.optString("message")
                .orEmpty()
                .ifBlank { json?.optString("error").orEmpty() }
        return message.ifBlank { response }
    }
}
