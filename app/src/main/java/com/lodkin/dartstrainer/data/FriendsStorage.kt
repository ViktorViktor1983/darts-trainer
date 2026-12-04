package com.lodkin.dartstrainer.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Friend(
    val nickname: String,
    val note: String,
    val status: String = "offline",
    val timeUpdated: Long = 0
)

object FriendsStorage {
    private const val PREFS_NAME = "friends_prefs"
    private const val KEY_FRIENDS = "friends_list"

    fun getFriends(context: Context): List<Friend> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val jsonStr = prefs.getString(KEY_FRIENDS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(jsonStr)
            val list = mutableListOf<Friend>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    Friend(
                        nickname = obj.getString("nickname"),
                        note = obj.optString("note", ""),
                        status = obj.optString("status", "offline"),
                        timeUpdated = obj.optLong("timeUpdated", 0)
                    )
                )
            }
            list
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveFriends(context: Context, friends: List<Friend>) {
        val arr = JSONArray()
        for (f in friends) {
            val obj = JSONObject().apply {
                put("nickname", f.nickname)
                put("note", f.note)
                put("status", f.status)
                put("timeUpdated", f.timeUpdated)
            }
            arr.put(obj)
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_FRIENDS, arr.toString()).apply()
    }

    fun updateFriendStatus(context: Context, nickname: String, status: String) {
        val friends = getFriends(context).toMutableList()
        val index = friends.indexOfFirst { it.nickname == nickname }
        if (index >= 0) {
            friends[index] = friends[index].copy(status = status, timeUpdated = System.currentTimeMillis())
            saveFriends(context, friends)
        }
    }

    fun addFriend(context: Context, nickname: String, note: String) {
        val friends = getFriends(context).toMutableList()
        if (friends.any { it.nickname == nickname }) return
        friends.add(Friend(nickname = nickname, note = note))
        saveFriends(context, friends)
    }

    fun removeFriend(context: Context, nickname: String) {
        val friends = getFriends(context).toMutableList()
        friends.removeAll { it.nickname == nickname }
        saveFriends(context, friends)
    }
}
