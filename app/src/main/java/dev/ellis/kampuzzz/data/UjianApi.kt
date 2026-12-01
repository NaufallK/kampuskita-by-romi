package dev.ellis.kampuzzz.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.util.concurrent.TimeUnit

data class ExamEntry(
    val name: String,
    val kind: String,
    val rawDate: String,
    val date: String,
    val time: String,
    val room: String,
    val examiner: String = "",
)

data class ExamSchedule(
    val uts: List<ExamEntry>,
    val uas: List<ExamEntry>,
    val ta: List<ExamEntry>,
)

class UjianException(
    message: String,
) : Exception(message)

object UjianApi {
    private const val BASE = "https://mahasiswa.unair.ac.id"
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:160.0) Gecko/20100101 Firefox/160.0"

    class LoginChallenge(
        val csrf: String,
        val captcha: ByteArray,
    )

    private val cookieStore = HashMap<String, List<Cookie>>()
    private val cookieJar =
        object : CookieJar {
            override fun saveFromResponse(
                url: HttpUrl,
                cookies: List<Cookie>,
            ) {
                synchronized(cookieStore) {
                    val merged = cookieStore[url.host].orEmpty().associateBy { it.name }.toMutableMap()
                    val now = System.currentTimeMillis()
                    cookies.forEach { cookie ->
                        if (cookie.expiresAt <= now) merged.remove(cookie.name) else merged[cookie.name] = cookie
                    }
                    cookieStore[url.host] = merged.values.toList()
                }
            }

            override fun loadForRequest(url: HttpUrl): List<Cookie> {
                val now = System.currentTimeMillis()
                return synchronized(cookieStore) {
                    cookieStore[url.host].orEmpty().filter { it.expiresAt > now }
                }
            }
        }

    private val client =
        OkHttpClient
            .Builder()
            .cookieJar(cookieJar)
            .followRedirects(false)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

    suspend fun challenge(): LoginChallenge =
        withContext(Dispatchers.IO) {
            synchronized(cookieStore) { cookieStore.clear() }
            val html = get("/")
            val csrf =
                Jsoup
                    .parse(html)
                    .selectFirst("input[name=csrf_token]")
                    ?.attr("value")
                    .orEmpty()
            if (csrf.isBlank()) throw UjianException("Token login tidak ditemukan")
            LoginChallenge(csrf, getBytes("/index.php?captcha=1"))
        }

    suspend fun login(
        challenge: LoginChallenge,
        nim: String,
        password: String,
        captcha: String,
    ): Boolean =
        withContext(Dispatchers.IO) {
            val form =
                FormBody
                    .Builder()
                    .add("mode", "login")
                    .add("username", nim)
                    .add("csrf_token", challenge.csrf)
                    .add("password", password)
                    .add("captcha", captcha)
                    .build()
            val request =
                Request
                    .Builder()
                    .url("$BASE/login.php")
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "id-ID,id;q=0.9,en;q=0.8")
                    .header("Referer", "$BASE/")
                    .header("Origin", BASE)
                    .post(form)
                    .build()
            client.newCall(request).execute().use { response ->
                val location = response.header("Location").orEmpty()
                (response.code == 302 || response.code == 303) && location.startsWith("/modul/mhs")
            }
        }

    suspend fun exams(): ExamSchedule =
        withContext(Dispatchers.IO) {
            val request =
                Request
                    .Builder()
                    .url("$BASE/modul/mhs/akademik-ujian.php")
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "text/html, */*; q=0.01")
                    .header("Accept-Language", "id-ID,id;q=0.9,en;q=0.8")
                    .header("Referer", "$BASE/modul/mhs/")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .get()
                    .build()
            client.newCall(request).execute().use { response ->
                if (response.code == 302 || response.code == 303) throw UjianException("Sesi login berakhir")
                if (!response.isSuccessful) throw UjianException("Tidak bisa memuat jadwal ujian")
                val body = response.body.string()
                if (body.isBlank() || body.contains("id=\"formLogin\"")) throw UjianException("Sesi login berakhir")
                val doc = Jsoup.parse(body)
                val ta = parseTaTable(doc.selectFirst("table#ta"))
                ExamSchedule(
                    uts = parseExamTable(doc.selectFirst("table#uts")).sortedByDateTime(),
                    uas = parseExamTable(doc.selectFirst("table#uas")).sortedByDateTime(),
                    ta = ta.sortedByDateTime(),
                )
            }
        }

    private fun get(path: String): String {
        val request =
            Request
                .Builder()
                .url(BASE + path)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "id-ID,id;q=0.9,en;q=0.8")
                .get()
                .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw UjianException("Tidak bisa terhubung ke server")
            return response.body.string()
        }
    }

    private fun getBytes(path: String): ByteArray {
        val request =
            Request
                .Builder()
                .url(BASE + path)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "image/avif,image/webp,image/png,*/*;q=0.8")
                .header("Accept-Language", "id-ID,id;q=0.9,en;q=0.8")
                .header("Referer", "$BASE/")
                .get()
                .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw UjianException("Tidak bisa memuat captcha")
            val bytes = response.body.bytes()
            if (bytes.isEmpty()) throw UjianException("Captcha kosong")
            return bytes
        }
    }

    private fun List<ExamEntry>.sortedByDateTime(): List<ExamEntry> =
        sortedWith(compareBy<ExamEntry>({ Dates.sortKey(it.rawDate) }, { it.time }))

    private fun parseExamTable(table: Element?): List<ExamEntry> {
        if (table == null) return emptyList()
        return table.select("tbody tr").mapNotNull { row ->
            val cells = row.select("td")
            if (cells.size < 6 || cells.any { it.hasAttr("colspan") }) return@mapNotNull null
            val rawDate = cells[3].text().trim()
            ExamEntry(
                name = cells[1].text().trim(),
                kind = cells[2].text().trim(),
                rawDate = rawDate,
                date = Dates.display(rawDate),
                time = cells[4].text().trim(),
                room = cells[5].text().trim(),
            )
        }
    }

    private fun parseTaTable(table: Element?): List<ExamEntry> {
        if (table == null) return emptyList()
        val rows = table.select("tbody tr")
        if (rows.isEmpty()) return emptyList()
        val firstCells = rows[0].select("td")
        if (firstCells.size == 1 || firstCells.any { it.hasAttr("colspan") }) return emptyList()
        return rows.mapNotNull { row ->
            val cells = row.select("td")
            if (cells.size < 6) return@mapNotNull null
            val rawDate = cells[2].text().trim()
            ExamEntry(
                name = cells[1].text().trim(),
                kind = cells[0].text().trim(),
                rawDate = rawDate,
                date = Dates.display(rawDate),
                time = cells[3].text().trim(),
                room = cells[4].text().trim(),
                examiner = cells[5].text().trim(),
            )
        }
    }
}
