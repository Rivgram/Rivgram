package com.rivgram.app

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * The model (gpt-6-luna) that works behind sign-up: it checks a phone number and writes the message with the confirmation code.
 * OpenAI protocol first, the Anthropic protocol when the first one fails.
 */
object Ai {
    class Verdict(val ok: Boolean, val reason: String, val fromModel: Boolean)

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun lang(): String = if (Repo.profile.language == "ru") "Russian" else "English"

    /** One question to the model; [cb] gets the answer text, or null when the model could not be reached. Runs on a background thread. */
    fun complete(system: String, user: String, cb: (String?) -> Unit) {
        Thread {
            var text = openAi(system, user)
            if (text.isNullOrBlank()) text = anthropic(system, user)
            cb(if (text.isNullOrBlank()) null else text.trim())
        }.start()
    }

    private fun openAi(system: String, user: String): String? = try {
        val msgs = JSONArray()
            .put(JSONObject().put("role", "system").put("content", system))
            .put(JSONObject().put("role", "user").put("content", user))
        val body = JSONObject().put("model", Config.AI_MODEL).put("messages", msgs).put("temperature", 0.2).toString()
        val req = Request.Builder().url(Config.AI_OPENAI_BASE + "/chat/completions")
            .header("Authorization", "Bearer " + Config.AI_API_KEY)
            .post(body.toRequestBody("application/json".toMediaType())).build()
        http.newCall(req).execute().use { r ->
            val t = r.body?.string() ?: ""
            if (!r.isSuccessful) null
            else JSONObject(t).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content", "")
        }
    } catch (e: Exception) { null }

    private fun anthropic(system: String, user: String): String? = try {
        val msgs = JSONArray().put(JSONObject().put("role", "user").put("content", user))
        val body = JSONObject().put("model", Config.AI_MODEL).put("max_tokens", 400).put("system", system).put("messages", msgs).toString()
        val req = Request.Builder().url(Config.AI_ANTHROPIC_BASE + "/v1/messages")
            .header("x-api-key", Config.AI_API_KEY)
            .header("anthropic-version", "2023-06-01")
            .post(body.toRequestBody("application/json".toMediaType())).build()
        http.newCall(req).execute().use { r ->
            val t = r.body?.string() ?: ""
            if (!r.isSuccessful) null
            else {
                val arr = JSONObject(t).optJSONArray("content")
                val sb = StringBuilder()
                if (arr != null) for (i in 0 until arr.length()) sb.append(arr.optJSONObject(i)?.optString("text", "") ?: "")
                sb.toString()
            }
        }
    } catch (e: Exception) { null }

    /** Rules that need no model: they run first, and also when the model is not reachable. */
    fun localCheck(digits: String): String? {
        if (digits.length != 10 || digits[0] !in "3489") return tr("Enter a valid Russian number: 10 digits after +7")
        if (digits.all { it == digits[0] }) return tr("This number looks fake.")
        val asc = "0123456789"
        if (asc.contains(digits) || asc.reversed().contains(digits)) return tr("This number looks fake.")
        return null
    }

    /** The model checks that this is a plausible real Russian number (it cannot prove who owns it). */
    fun checkPhone(digits: String, cb: (Verdict) -> Unit) {
        localCheck(digits)?.let { cb(Verdict(false, it, false)); return }
        val system = "You are a strict anti-fraud validator of Russian phone numbers (+7). " +
            "Reply with one line of JSON only: {\"ok\":true or false,\"reason\":\"one short sentence in ${lang()}\"}. " +
            "Reject numbers that are not plausible Russian numbers: unused operator or area codes, obviously fake or test patterns " +
            "(repeated digits, sequences, 1234567, 0000), wrong format. Mobile numbers start with 9, city numbers with 3, 4 or 8. " +
            "You cannot verify who owns a number and you must not claim that."
        complete(system, "Number: +7$digits") { text ->
            if (text == null) { cb(Verdict(true, "", false)); return@complete }
            try {
                val m = Regex("\\{[\\s\\S]*\\}").find(text)
                val j = JSONObject(m?.value ?: text)
                cb(Verdict(j.optBoolean("ok", true), j.optString("reason", ""), true))
            } catch (e: Exception) { cb(Verdict(true, "", false)) }
        }
    }

    /** The model writes the confirmation message; the code itself is made by the app with a secure random generator. */
    fun issueCode(code: String, name: String, cb: (String) -> Unit) {
        val fallback = tr("Login code") + ": $code\n" + tr("Do not give this code to anyone, even if they say they are from Rivgram.")
        val system = "You write the confirmation message of the Rivgram messenger. Include the given 5-digit code exactly as it is, " +
            "address the user by name, warn in one short sentence not to share the code with anyone. Maximum 30 words. Language: ${lang()}. No markdown."
        complete(system, "Name: $name. Code: $code") { text ->
            cb(if (text != null && text.contains(code)) text else fallback)
        }
    }
}
