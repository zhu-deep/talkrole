package com.english.oralstudy.data.memory

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * 本地陪练记忆：只存用户主动说出的稳定兴趣/习惯，最多 8 条，不上传。
 * 敏感信息不落库，避免把健康、住址、证件、财务等内容带进后续提示词。
 */
object UserMemoryStore {
    private const val PREFS = "user_memory"
    private const val KEY = "facts"
    private const val MAX_FACTS = 40
    private const val MAX_FACT_CHARS = 80

    private val gson = Gson()
    private val type = object : TypeToken<MutableList<String>>() {}.type
    private val sensitive = listOf(
        "身份证", "银行卡", "密码", "住址", "家庭地址", "手机号", "电话号码",
        "passport", "bank card", "password", "home address", "phone number"
    )

    fun facts(context: Context): List<String> = read(context)

    fun add(context: Context, raw: String) {
        val fact = raw.trim().take(MAX_FACT_CHARS)
        if (fact.isBlank()) return
        if (sensitive.any { it in fact.lowercase() }) return
        val current = read(context)
        if (current.any { it.equals(fact, ignoreCase = true) }) return
        val next = (current + fact).takeLast(MAX_FACTS)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, gson.toJson(next))
            .apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }

    private fun read(context: Context): MutableList<String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return mutableListOf()
        return runCatching {
            gson.fromJson<MutableList<String>>(raw, type) ?: mutableListOf()
        }.getOrDefault(mutableListOf())
    }
}
