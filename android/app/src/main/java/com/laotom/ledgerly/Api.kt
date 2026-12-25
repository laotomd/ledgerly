package com.laotom.ledgerly

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

data class User(val id: Int, val username: String, val displayName: String, val isAdmin: Boolean, val hasAvatar: Boolean = false)
data class Record(
    val id: String, val userId: Int, val userName: String, val date: String,
    val cat: String, val amount: Double, val note: String,
    val hasImage: Boolean, val imgCount: Int
)

data class UpdateInfo(val versionCode: Int, val versionName: String, val apkUrl: String, val notes: String, val mandatory: Boolean)

class ApiException(val code: Int, msg: String) : Exception(msg)

object Api {
    const val BASE = "https://your-server.example.com"
    private lateinit var appCtx: Context
    private val cookieStore = mutableListOf<Cookie>()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .cookieJar(object : CookieJar {
                override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                    synchronized(cookieStore) {
                        for (c in cookies) {
                            cookieStore.removeAll { it.name == c.name }
                            if (c.value.isNotEmpty()) cookieStore.add(c)
                        }
                        persist()
                    }
                }
                override fun loadForRequest(url: HttpUrl): List<Cookie> =
                    synchronized(cookieStore) { cookieStore.toList() }
            })
            .build()
    }

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        val prefs = appCtx.getSharedPreferences("session", Context.MODE_PRIVATE)
        prefs.getString("sid", null)?.let { v ->
            synchronized(cookieStore) {
                cookieStore.clear()
                cookieStore.add(
                    Cookie.Builder().name("sid").value(v).domain("your-server.example.com")
                        .path("/").secure().httpOnly().build()
                )
            }
        }
    }

    private fun persist() {
        val sid = cookieStore.firstOrNull { it.name == "sid" }?.value
        appCtx.getSharedPreferences("session", Context.MODE_PRIVATE).edit()
            .apply { if (sid == null) remove("sid") else putString("sid", sid) }.apply()
    }

    fun clearSession() {
        synchronized(cookieStore) { cookieStore.clear(); persist() }
    }

    private fun req(path: String): Request.Builder =
        Request.Builder().url(BASE + path).header("X-CSRF", "1")

    private suspend fun exec(request: Request): String = withContext(Dispatchers.IO) {
        client.newCall(request).execute().use { r ->
            val body = r.body?.string() ?: ""
            if (!r.isSuccessful) {
                val msg = try {
                    val d = JSONObject(body).opt("detail")
                    when (d) {
                        is String -> d
                        is JSONArray -> "输入内容不合法"
                        else -> "请求失败（${r.code}）"
                    }
                } catch (e: Exception) { "请求失败（${r.code}）" }
                throw ApiException(r.code, msg)
            }
            body
        }
    }

    private fun userOf(o: JSONObject) = User(
        o.optInt("id"), o.optString("username"),
        o.optString("display_name"), o.optBoolean("is_admin"), o.optBoolean("has_avatar")
    )

    suspend fun login(username: String, password: String): User {
        val body = JSONObject().put("username", username).put("password", password).toString()
        val s = exec(req("/api/login").post(body.toRequestBody("application/json".toMediaType())).build())
        return userOf(JSONObject(s))
    }

    suspend fun sendCode(email: String) {
        val body = JSONObject().put("email", email).toString()
        exec(req("/api/auth/send-code").post(body.toRequestBody("application/json".toMediaType())).build())
    }

    suspend fun register(email: String, code: String, password: String, displayName: String): User {
        val body = JSONObject().put("email", email).put("code", code)
            .put("password", password).put("display_name", displayName).toString()
        val s = exec(req("/api/auth/register").post(body.toRequestBody("application/json".toMediaType())).build())
        return userOf(JSONObject(s))
    }

    suspend fun resetPassword(email: String, code: String, newPassword: String) {
        val body = JSONObject().put("email", email).put("code", code)
            .put("new_password", newPassword).toString()
        exec(req("/api/auth/reset-password").post(body.toRequestBody("application/json".toMediaType())).build())
    }

    suspend fun me(): User = userOf(JSONObject(exec(req("/api/me").build())))

    suspend fun logout() {
        try { exec(req("/api/logout").post(ByteArray(0).toRequestBody()).build()) } catch (e: Exception) { }
        clearSession()
    }

    suspend fun uploadAvatar(jpeg: ByteArray): User {
        val mb = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("avatar", "avatar.jpg", jpeg.toRequestBody("image/jpeg".toMediaType()))
        return userOf(JSONObject(exec(req("/api/avatar").post(mb.build()).build())))
    }

    suspend fun updateProfile(displayName: String): User {
        val body = JSONObject().put("display_name", displayName).toString()
        return userOf(JSONObject(exec(req("/api/profile")
            .post(body.toRequestBody("application/json".toMediaType())).build())))
    }

    suspend fun changePassword(old: String, new: String) {
        val body = JSONObject().put("old", old).put("new", new).toString()
        exec(req("/api/password").post(body.toRequestBody("application/json".toMediaType())).build())
    }

    suspend fun appVersion(): UpdateInfo {
        val o = JSONObject(exec(req("/api/app-version").build()))
        return UpdateInfo(o.optInt("versionCode"), o.optString("versionName"),
            o.optString("apkUrl"), o.optString("notes"), o.optBoolean("mandatory"))
    }

    suspend fun downloadApk(url: String, dest: File, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        dest.parentFile?.mkdirs()
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw ApiException(r.code, "下载失败（${r.code}）")
            val body = r.body ?: throw ApiException(0, "下载失败")
            val total = body.contentLength()
            body.byteStream().use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024); var done = 0L
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        out.write(buf, 0, n); done += n
                        if (total > 0) withContext(Dispatchers.Main) { onProgress(done.toFloat() / total) }
                    }
                }
            }
        }
    }

    suspend fun users(): List<User> {
        val arr = JSONArray(exec(req("/api/users").build()))
        return (0 until arr.length()).map { userOf(arr.getJSONObject(it)) }
    }

    private fun recOf(o: JSONObject) = Record(
        o.optString("id"), o.optInt("user_id"), o.optString("user_name"),
        o.optString("date"), o.optString("cat"), o.optDouble("amount", 0.0),
        o.optString("note"), o.optBoolean("has_image"),
        o.optInt("img_count", if (o.optBoolean("has_image")) 1 else 0)
    )

    suspend fun records(scope: String): List<Record> {
        val arr = JSONArray(exec(req("/api/records?scope=$scope").build()))
        return (0 until arr.length()).map { recOf(arr.getJSONObject(it)) }
    }

    suspend fun addRecord(
        date: String, cat: String, amount: Double, note: String,
        images: List<Pair<ByteArray, ByteArray>> // full, thumb
    ): Record {
        val mb = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("date", date)
            .addFormDataPart("cat", cat)
            .addFormDataPart("amount", amount.toString())
            .addFormDataPart("note", note)
        images.take(4).forEachIndexed { i, (full, thumb) ->
            val suf = if (i == 0) "" else "${i + 1}"
            mb.addFormDataPart("image$suf", "v.jpg", full.toRequestBody("image/jpeg".toMediaType()))
            mb.addFormDataPart("thumb$suf", "t.jpg", thumb.toRequestBody("image/jpeg".toMediaType()))
        }
        val s = exec(req("/api/records").post(mb.build()).build())
        return recOf(JSONObject(s))
    }

    suspend fun updateRecord(r: Record) {
        val body = JSONObject().put("date", r.date).put("cat", r.cat)
            .put("amount", r.amount).put("note", r.note).toString()
        exec(req("/api/records/${r.id}").put(body.toRequestBody("application/json".toMediaType())).build())
    }

    suspend fun deleteRecord(id: String) {
        exec(req("/api/records/$id").delete().build())
    }

    suspend fun image(path: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            client.newCall(req(path).build()).execute().use { r ->
                if (!r.isSuccessful) null
                else r.body?.bytes()?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            }
        } catch (e: Exception) { null }
    }
}

fun Bitmap.toJpeg(quality: Int): ByteArray {
    val out = ByteArrayOutputStream()
    compress(Bitmap.CompressFormat.JPEG, quality, out)
    return out.toByteArray()
}

fun Bitmap.scaled(maxDim: Int): Bitmap {
    val m = maxOf(width, height)
    if (m <= maxDim) return this
    val s = maxDim.toFloat() / m
    return Bitmap.createScaledBitmap(this, (width * s).toInt().coerceAtLeast(1), (height * s).toInt().coerceAtLeast(1), true)
}
