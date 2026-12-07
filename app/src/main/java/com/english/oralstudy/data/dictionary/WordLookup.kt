package com.english.oralstudy.data.dictionary

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class WordExample(
    val en: String = "",
    val zh: String = ""
)

data class WordEntry(
    val word: String = "",
    val phonetic: String = "",
    val meaning: String = "",
    val examples: List<WordExample> = emptyList()
)

sealed interface WordLookupState {
    data class Loading(val word: String) : WordLookupState
    data class Success(val entry: WordEntry) : WordLookupState
    data class Error(val word: String, val message: String) : WordLookupState
}

/** 单词解释本地缓存：同一单词只查一次，避免重复消耗 AI 请求 */
object WordLookupCache {
    private const val PREFS = "word_lookup_cache"
    private const val KEY = "entries"
    private const val MAX_ENTRIES = 300

    private val gson = Gson()
    private val type = object : TypeToken<MutableMap<String, WordEntry>>() {}.type

    fun get(context: Context, word: String): WordEntry? {
        val map = read(context)
        return map[word.lowercase()]
    }

    fun put(context: Context, word: String, entry: WordEntry) {
        val map = read(context)
        map[word.lowercase()] = entry
        val trimmed = if (map.size <= MAX_ENTRIES) {
            map
        } else {
            map.entries.toList().takeLast(MAX_ENTRIES).associate { it.key to it.value }.toMutableMap()
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, gson.toJson(trimmed))
            .apply()
    }

    private fun read(context: Context): MutableMap<String, WordEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return mutableMapOf()
        return runCatching {
            gson.fromJson<MutableMap<String, WordEntry>>(raw, type) ?: mutableMapOf()
        }.getOrDefault(mutableMapOf())
    }
}
