```kotlin
package com.lodkin.dartstrainer.data.online

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

data class OnlineInvite(
    val id: String,
    val fromUser: String,
    val matchId: String,
    val inviteType: String
)

data class GameStateRecord(
    val id: String,
    val matchId: String,
    val gameType: String,
    val stateJson: String,
    val player1Id: String,
    val player2Id: String
)

data class GameStateSyncResult(
    val success: Boolean,
    val errorMessage: String? = null
)

data class ChatMessageRecord(
    val id: String,
    val fromUser: String,
    val text: String,
    val created: String
)

data class PlayerRecord(
    val id: String,
    val nickname: String,
    val level: Int,
    val allowGlobal: Boolean,
    val allowPrivate: Boolean,
    val status: String = "offline"
)

object OnlineNetworkManager {
    private const val BASE_URL = "http://179.236.147.116:8090"
    private const val PLAYERS_URL = "$BASE_URL/api/collections/players/records"
    private const val INVITES_URL = "$BASE_URL/api/collections/invites/records"
    private const val GAME_STATES_URL = "$BASE_URL/api/collections/game_states/records"
    private const val MESSAGES_URL = "$BASE_URL/api/collections/messages/records"

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val JSON = "application/json; charset=utf-8".toMediaType()

    suspend fun checkConnection(): Boolean = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url("$BASE_URL/api/health").get().build()
            client.newCall(request).execute().use { response -> response.isSuccessful }
        } catch (e: Exception) {
            false
        }
    }

    suspend fun checkNicknameExists(nickname: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val filter = "(nickname='$nickname')"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val checkUrl = "$PLAYERS_URL?filter=$encodedFilter"

            val request = Request.Builder().url(checkUrl).get().build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (body != null) {
                        val items = JSONObject(body).optJSONArray("items")
                        return@withContext (items != null && items.length() > 0)
                    }
                }
            }
            false
        } catch (e: Exception) {
            false
        }
    }

    suspend fun registerPlayer(nickname: String, level: Int, password: String, allowGlobal: Boolean, allowPrivate: Boolean): String? = withContext(Dispatchers.IO) {
        try {
            val lowerName = nickname.lowercase()
            val checkName = lowerName.replace("_", "")

            if (lowerName != "admin_viktor") {
                if (checkName.contains("adm") || checkName.contains("адм")) {
                    return@withContext "Никнейм содержит запрещенные буквы (adm/адм)"
                }
            }

            val filter = "(nickname='$nickname')"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val checkUrl = "$PLAYERS_URL?filter=$encodedFilter"

            val checkRequest = Request.Builder().url(checkUrl).get().build()
            client.newCall(checkRequest).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (body != null) {
                        val items = JSONObject(body).optJSONArray("items")
                        if (items != null && items.length() > 0) {
                            val existingId = items.getJSONObject(0).optString("id")
                            val updateJson = JSONObject().apply {
                                put("nickname", nickname)
                                put("level", level)
                                put("password", password)
                                put("allow_global", allowGlobal)
                                put("allow_private", allowPrivate)
                                put("status", "online")
                            }
                            val updateRequest = Request.Builder()
                                .url("$PLAYERS_URL/$existingId")
                                .patch(updateJson.toString().toRequestBody(JSON))
                                .build()
                            client.newCall(updateRequest).execute().use { updateResponse ->
                                return@withContext if (updateResponse.isSuccessful) existingId else "Ошибка обновления ${updateResponse.code}"
                            }
                        }
                    }
                }
            }

            val jsonBody = JSONObject().apply {
                put("nickname", nickname)
                put("level", level)
                put("password", password)
                put("allow_global", allowGlobal)
                put("allow_private", allowPrivate)
                put("status", "online")
            }.toString()

            val request = Request.Builder()
                .url(PLAYERS_URL)
                .post(jsonBody.toRequestBody(JSON))
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: ""
                    try {
                        val obj = JSONObject(body)
                        return@withContext obj.optString("id", null)
                    } catch (e: Exception) {
                        return@withContext null
                    }
                } else {
                    val err = response.body?.string() ?: ""
                    return@withContext "Ошибка ${response.code}: $err"
                }
            }
        } catch (e: Exception) {
            "Исключение: ${e.message}"
        }
    }

    suspend fun updatePlayerStatus(nickname: String, status: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val filter = "(nickname='$nickname')"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val checkUrl = "$PLAYERS_URL?filter=$encodedFilter"

            val checkRequest = Request.Builder().url(checkUrl).get().build()
            client.newCall(checkRequest).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (body != null) {
                        val items = JSONObject(body).optJSONArray("items")
                        if (items != null && items.length() > 0) {
                            val playerId = items.getJSONObject(0).optString("id")
                            val updateJson = JSONObject().apply {
                                put("status", status)
                            }
                            val updateRequest = Request.Builder()
                                .url("$PLAYERS_URL/$playerId")
                                .patch(updateJson.toString().toRequestBody(JSON))
                                .build()
                            client.newCall(updateRequest).execute().use { updateResponse ->
                                return@withContext updateResponse.isSuccessful
                            }
                        }
                    }
                }
                return@withContext false
            }
        } catch (e: Exception) {
            false
        }
    }

    suspend fun getPlayerStatus(nickname: String): String = withContext(Dispatchers.IO) {
        try {
            val filter = "(nickname='$nickname')"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val checkUrl = "$PLAYERS_URL?filter=$encodedFilter"

            val request = Request.Builder().url(checkUrl).get().build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (body != null) {
                        val items = JSONObject(body).optJSONArray("items")
                        if (items != null && items.length() > 0) {
                            return@withContext items.getJSONObject(0).optString("status", "offline")
                        }
                    }
                }
                return@withContext "offline"
            }
        } catch (e: Exception) {
            "offline"
        }
    }

    suspend fun sendInvite(fromUser: String, toUser: String, matchId: String, inviteType: String): String? = withContext(Dispatchers.IO) {
        try {
            val jsonBody = JSONObject().apply {
                put("from_user", fromUser)
                put("to_user", toUser)
                put("match_id", matchId)
                put("invite_type", inviteType)
                put("status", "pending")
            }.toString()

            val request = Request.Builder()
                .url(INVITES_URL)
                .post(jsonBody.toRequestBody(JSON))
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: ""
                    try {
                        val obj = JSONObject(body)
                        return@withContext obj.optString("id", null)
                    } catch (e: Exception) {
                        return@withContext null
                    }
                } else {
                    val err = response.body?.string() ?: ""
                    return@withContext "Ошибка ${response.code}: $err"
                }
            }
        } catch (e: Exception) {
            "Исключение: ${e.message}"
        }
    }

    suspend fun acceptInvite(inviteId: String, matchId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val jsonBody = JSONObject().apply {
                put("status", "accepted")
            }.toString()

            val request = Request.Builder()
                .url("$INVITES_URL/$inviteId")
                .patch(jsonBody.toRequestBody(JSON))
                .build()

            client.newCall(request).execute().use { response ->
                return@withContext response.isSuccessful
            }
        } catch (e: Exception) {
            false
        }
    }

    suspend fun deleteInvite(inviteId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$INVITES_URL/$inviteId")
                .delete()
                .build()

            client.newCall(request).execute().use { response ->
                return@withContext response.isSuccessful
            }
        } catch (e: Exception) {
            false
        }
    }

    suspend fun getIncomingInvites(forUser: String): List<OnlineInvite> = withContext(Dispatchers.IO) {
        try {
            val filter = "(to_user='$forUser' && status='pending')"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val url = "$INVITES_URL?filter=$encodedFilter&sort=-created"

            val request = Request.Builder().url(url).get().build()
            val result = mutableListOf<OnlineInvite>()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: return@withContext emptyList()
                    val items = JSONObject(body).optJSONArray("items")
                    if (items != null) {
                        for (i in 0 until items.length()) {
                            val obj = items.getJSONObject(i)
                            result.add(
                                OnlineInvite(
                                    id = obj.getString("id"),
                                    fromUser = obj.getString("from_user"),
                                    matchId = obj.getString("match_id"),
                                    inviteType = obj.optString("invite_type", "private")
                                )
                            )
                        }
                    }
                }
            }
            result
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun getOutgoingInvites(fromUser: String): List<OnlineInvite> = withContext(Dispatchers.IO) {
        try {
            val filter = "(from_user='$fromUser' && status='pending')"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val url = "$INVITES_URL?filter=$encodedFilter&sort=-created"

            val request = Request.Builder().url(url).get().build()
            val result = mutableListOf<OnlineInvite>()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: return@withContext emptyList()
                    val items = JSONObject(body).optJSONArray("items")
                    if (items != null) {
                        for (i in 0 until items.length()) {
                            val obj = items.getJSONObject(i)
                            result.add(
                                OnlineInvite(
                                    id = obj.getString("id"),
                                    fromUser = obj.getString("from_user"),
                                    matchId = obj.getString("match_id"),
                                    inviteType = obj.optString("invite_type", "private")
                                )
                            )
                        }
                    }
                }
            }
            result
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun findMatchingOpponents(currentUser: String, allowGlobal: Boolean, allowPrivate: Boolean): List<PlayerRecord> = withContext(Dispatchers.IO) {
        try {
            val filter = if (allowGlobal && allowPrivate) {
                "(nickname!='$currentUser')"
            } else if (allowGlobal) {
                "(nickname!='$currentUser' && allow_global=true)"
            } else if (allowPrivate) {
                "(nickname!='$currentUser' && allow_private=true)"
            } else {
                "(nickname!='$currentUser' && id='__none__')"
            }

            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val url = "$PLAYERS_URL?filter=$encodedFilter&sort=-level"

            val request = Request.Builder().url(url).get().build()
            val result = mutableListOf<PlayerRecord>()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: return@withContext emptyList()
                    val items = JSONObject(body).optJSONArray("items")
                    if (items != null) {
                        for (i in 0 until items.length()) {
                            val obj = items.getJSONObject(i)
                            result.add(
                                PlayerRecord(
                                    id = obj.getString("id"),
                                    nickname = obj.getString("nickname"),
                                    level = obj.optInt("level", 1),
                                    allowGlobal = obj.optBoolean("allow_global", false),
                                    allowPrivate = obj.optBoolean("allow_private", false),
                                    status = obj.optString("status", "offline")
                                )
                            )
                        }
                    }
                }
            }
            result
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun saveGameState(matchId: String, gameType: String, stateJson: String, player1Id: String, player2Id: String): String? = withContext(Dispatchers.IO) {
        try {
            val filter = "(match_id='$matchId')"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val checkUrl = "$GAME_STATES_URL?filter=$encodedFilter"

            val checkRequest = Request.Builder().url(checkUrl).get().build()
            client.newCall(checkRequest).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (body != null) {
                        val items = JSONObject(body).optJSONArray("items")
                        if (items != null && items.length() > 0) {
                            val existingId = items.getJSONObject(0).optString("id")
                            val updateJson = JSONObject().apply {
                                put("state_json", stateJson)
                                put("last_updated", System.currentTimeMillis())
                            }
                            val updateRequest = Request.Builder()
                                .url("$GAME_STATES_URL/$existingId")
                                .patch(updateJson.toString().toRequestBody(JSON))
                                .build()
                            client.newCall(updateRequest).execute().use { updateResponse ->
                                return@withContext if (updateResponse.isSuccessful) existingId else null
                            }
                        }
                    }
                }
            }

            val jsonBody = JSONObject().apply {
                put("match_id", matchId)
                put("game_type", gameType)
                put("state_json", stateJson)
                put("player1_id", player1Id)
                put("player2_id", player2Id)
                put("last_updated", System.currentTimeMillis())
            }.toString()

            val request = Request.Builder()
                .url(GAME_STATES_URL)
                .post(jsonBody.toRequestBody(JSON))
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: ""
                    try {
                        val obj = JSONObject(body)
                        return@withContext obj.optString("id", null)
                    } catch (e: Exception) {
                        return@withContext null
                    }
                } else {
                    return@withContext null
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    suspend fun getGameState(matchId: String): GameStateRecord? = withContext(Dispatchers.IO) {
        try {
            val filter = "(match_id='$matchId')"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val url = "$GAME_STATES_URL?filter=$encodedFilter"

            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: return@withContext null
                    val items = JSONObject(body).optJSONArray("items")
                    if (items != null && items.length() > 0) {
                        val obj = items.getJSONObject(0)
                        return@withContext GameStateRecord(
                            id = obj.getString("id"),
                            matchId = obj.getString("match_id"),
                            gameType = obj.getString("game_type"),
                            stateJson = obj.getString("state_json"),
                            player1Id = obj.getString("player1_id"),
                            player2Id = obj.getString("player2_id")
                        )
                    }
                }
                return@withContext null
            }
        } catch (e: Exception) {
            null
        }
    }

    suspend fun cancelMatchSearch(matchId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val filter = "(match_id='$matchId')"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val url = "$GAME_STATES_URL?filter=$encodedFilter"

            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (body != null) {
                        val items = JSONObject(body).optJSONArray("items")
                        if (items != null) {
                            for (i in 0 until items.length()) {
                                val id = items.getJSONObject(i).optString("id")
                                val deleteReq = Request.Builder().url("$GAME_STATES_URL/$id").delete().build()
                                client.newCall(deleteReq).execute().close()
                            }
                        }
                    }
                }
                return@withContext true
            }
        } catch (e: Exception) {
            false
        }
    }

    suspend fun cleanupOldGames(): Boolean = withContext(Dispatchers.IO) {
        try {
            val threeHoursAgo = System.currentTimeMillis() - (3 * 60 * 60 * 1000)
            val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            dateFormat.timeZone = TimeZone.getTimeZone("UTC")
            val dateString = dateFormat.format(Date(threeHoursAgo))

            val filter = "(created < '$dateString')"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val url = "$GAME_STATES_URL?filter=$encodedFilter"

            val request = Request.Builder().url(url).get().build()
            var deletedAny = false

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (body != null) {
                        val items = JSONObject(body).optJSONArray("items")
                        if (items != null) {
                            for (i in 0 until items.length()) {
                                val id = items.getJSONObject(i).optString("id")
                                val deleteReq = Request.Builder().url("$GAME_STATES_URL/$id").delete().build()
                                client.newCall(deleteReq).execute().close()
                                deletedAny = true
                            }
                        }
                    }
                }
            }
            deletedAny
        } catch (e: Exception) { false }
    }

    suspend fun sendChatMessage(matchId: String, fromUser: String, text: String): String? = withContext(Dispatchers.IO) {
        try {
            val jsonBody = JSONObject().apply {
                put("match_id", matchId)
                put("from_user", fromUser)
                put("text", text)
            }.toString()

            val request = Request.Builder()
                .url(MESSAGES_URL)
                .post(jsonBody.toRequestBody(JSON))
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) null
                else {
                    val err = response.body?.string() ?: ""
                    "Ошибка ${response.code}: $err"
                }
            }
        } catch (e: Exception) {
            "Исключение: ${e.message}"
        }
    }

    suspend fun getChatMessages(matchId: String): List<ChatMessageRecord> = withContext(Dispatchers.IO) {
        try {
            val filter = "(match_id='$matchId')"
            val encodedFilter = URLEncoder.encode(filter, "UTF-8")
            val url = "$MESSAGES_URL?filter=$encodedFilter&sort=created"

            val request = Request.Builder().url(url).get().build()
            val result = mutableListOf<ChatMessageRecord>()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: return@withContext emptyList()
                    val items = JSONObject(body).optJSONArray("items")
                    if (items != null) {
                        for (i in 0 until items.length()) {
                            val obj = items.getJSONObject(i)
                            result.add(
                                ChatMessageRecord(
                                    id = obj.getString("id"),
                                    fromUser = obj.getString("from_user"),
                                    text = obj.getString("text"),
                                    created = obj.getString("created")
                                )
                            )
                        }
                    }
                }
            }
            result
        } catch (e: Exception) { emptyList() }
    }
}
```
