package com.example.data.service

import android.util.Log
import com.example.data.model.WebSourceCitation
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ProxyToolCall(
    val id: String?,
    val name: String,
    val args: JSONObject
)

data class ProxyCopilotTurnResult(
    val text: String,
    val functionCalls: List<ProxyToolCall>,
    val modelContent: JSONObject,
    val promptTokens: Int,
    val outputTokens: Int
)

data class ProxyWebSearchResult(
    val summary: String,
    val searchQueries: List<String>,
    val sources: List<WebSourceCitation>,
    val promptTokens: Int,
    val outputTokens: Int
)

/**
 * Routes Quick Map AI requests through the user's Vercel backend proxy
 * (https://android-map.vercel.app/api/ai) so GEMINI_API_KEY stays strictly
 * on the server and is never bundled in the public Android APK.
 *
 * Every request is authenticated with the signed-in user's Firebase Auth ID token.
 */
object VercelAiProxyClient {

    private const val TAG = "VercelAiProxy"
    private const val PROXY_ENDPOINT = "https://android-map.vercel.app/api/ai"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(58, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    suspend fun enhanceLocation(payload: JSONObject): JSONObject {
        return postAction("enhance_location", payload)
    }

    suspend fun computeOptimalMeetup(payload: JSONObject): JSONObject {
        return postAction("optimal_meetup", payload)
    }

    suspend fun runTripCopilotTurn(contents: JSONArray): ProxyCopilotTurnResult {
        val payload = JSONObject().put("contents", contents)
        val data = postAction("trip_copilot", payload)

        val text = data.optString("text", "")
        val modelContent = data.optJSONObject("modelContent")
            ?: JSONObject().put("role", "model").put("parts", JSONArray())

        val callsJson = data.optJSONArray("functionCalls")
        val functionCalls = mutableListOf<ProxyToolCall>()
        if (callsJson != null) {
            for (i in 0 until callsJson.length()) {
                val item = callsJson.optJSONObject(i) ?: continue
                val name = item.optString("name", "").trim()
                if (name.isBlank()) continue
                val id = if (item.isNull("id")) null else item.optString("id", "").takeIf { it.isNotBlank() }
                val args = item.optJSONObject("args") ?: JSONObject()
                functionCalls.add(ProxyToolCall(id = id, name = name, args = args))
            }
        }

        val usage = data.optJSONObject("usageMetadata")
        return ProxyCopilotTurnResult(
            text = text,
            functionCalls = functionCalls,
            modelContent = modelContent,
            promptTokens = usage?.optInt("promptTokenCount", 0) ?: 0,
            outputTokens = usage?.optInt("candidatesTokenCount", 0) ?: 0
        )
    }

    suspend fun searchLiveWeb(query: String): ProxyWebSearchResult {
        val payload = JSONObject().put("query", query)
        val data = postAction("web_search", payload)

        val summary = data.optString("summary", "")
        val queriesJson = data.optJSONArray("searchQueries")
        val queries = mutableListOf<String>()
        if (queriesJson != null) {
            for (i in 0 until queriesJson.length()) {
                val q = queriesJson.optString(i, "").trim()
                if (q.isNotBlank()) queries.add(q)
            }
        }

        val sourcesJson = data.optJSONArray("sources")
        val sources = mutableListOf<WebSourceCitation>()
        if (sourcesJson != null) {
            for (i in 0 until sourcesJson.length()) {
                val item = sourcesJson.optJSONObject(i) ?: continue
                val url = item.optString("url", "").trim()
                if (!url.startsWith("https://") && !url.startsWith("http://")) continue
                val title = item.optString("title", "").trim()
                    .ifBlank { url.substringAfter("://").substringBefore("/") }
                sources.add(WebSourceCitation(title = title.take(56), url = url))
            }
        }

        val usage = data.optJSONObject("usageMetadata")
        return ProxyWebSearchResult(
            summary = summary,
            searchQueries = queries,
            sources = sources,
            promptTokens = usage?.optInt("promptTokenCount", 0) ?: 0,
            outputTokens = usage?.optInt("candidatesTokenCount", 0) ?: 0
        )
    }

    private suspend fun fetchFirebaseIdToken(): String {
        val user = runCatching { Firebase.auth.currentUser }.getOrNull()
            ?: throw IllegalStateException("Please sign in with Google to use AI features.")
        val tokenResult = user.getIdToken(false).await()
        return tokenResult.token?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Unable to verify your Google sign-in session. Please try again.")
    }

    private suspend fun postAction(action: String, payload: JSONObject): JSONObject {
        val idToken = fetchFirebaseIdToken()
        val requestJson = JSONObject()
            .put("action", action)
            .put("payload", payload)
            .toString()

        return withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(PROXY_ENDPOINT)
                .header("Authorization", "Bearer $idToken")
                .header("Accept", "application/json")
                .header("X-QuickMap-Client", "android")
                .post(requestJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            try {
                httpClient.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    val parsed = runCatching { JSONObject(rawBody) }.getOrNull()

                    if (!response.isSuccessful) {
                        val serverError = parsed?.optString("error", "")?.takeIf { it.isNotBlank() }
                        val message = when (response.code) {
                            401 -> serverError ?: "Please sign in with Google to use AI features."
                            403 -> serverError ?: "Your account is not authorized for this AI endpoint."
                            404 -> "AI endpoint not deployed yet on android-map.vercel.app. Push and redeploy Vercel."
                            429 -> serverError ?: "Too many AI requests right now. Wait a minute and try again."
                            503 -> serverError ?: "AI server is not configured yet. Add GEMINI_API_KEY in Vercel Environment Variables."
                            else -> serverError ?: "AI server returned HTTP ${response.code}."
                        }
                        Log.e(TAG, "Proxy action=$action failed with HTTP ${response.code}: $message")
                        throw IOException(message)
                    }

                    parsed?.optJSONObject("data")
                        ?: throw IOException("AI server returned an empty payload.")
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }
}
