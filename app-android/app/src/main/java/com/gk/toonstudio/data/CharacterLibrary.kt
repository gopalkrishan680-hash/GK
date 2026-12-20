package com.gk.toonstudio.data

import android.content.Context
import com.gk.toonstudio.model.AppJson
import com.gk.toonstudio.model.CharacterSpec
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/**
 * Saare characters: app ke saath aane wale (assets/characters.json) + aapke banaye hue
 * (files/characters_user.json). Ek baar add kiya character har aane wali video mein milta hai.
 * User wala version same id ke built-in ko override karta hai (jaise voice badalna).
 */
class CharacterLibrary(private val builtInJson: String, private val userFile: File) {
    private val ser = ListSerializer(CharacterSpec.serializer())

    val builtIn: List<CharacterSpec> by lazy {
        AppJson.decodeFromString(ser, builtInJson).map { it.copy(builtIn = true) }
    }

    fun user(): List<CharacterSpec> =
        if (userFile.exists()) runCatching { AppJson.decodeFromString(ser, userFile.readText()) }.getOrDefault(emptyList()) else emptyList()

    fun all(): List<CharacterSpec> {
        val u = user().associateBy { it.id }
        val merged = builtIn.map { u[it.id]?.copy(builtIn = true) ?: it }
        return merged + u.values.filter { uc -> builtIn.none { it.id == uc.id } }
    }

    fun map(): Map<String, CharacterSpec> = all().associateBy { it.id }

    fun save(spec: CharacterSpec) {
        val list = user().filter { it.id != spec.id } + spec.copy(builtIn = false)
        userFile.parentFile?.mkdirs()
        userFile.writeText(AppJson.encodeToString(ser, list))
    }

    fun delete(id: String) {
        userFile.writeText(AppJson.encodeToString(ser, user().filter { it.id != id }))
    }

    fun exportAll(): String = AppJson.encodeToString(ser, all())

    /** Backup JSON ko wapas laata hai. Kitne characters aaye wo lautata hai. */
    fun importAll(json: String): Int {
        val list = AppJson.decodeFromString(ser, extractJsonArray(json))
        list.forEach { save(it) }
        return list.size
    }

    companion object {
        fun from(ctx: Context): CharacterLibrary {
            val json = ctx.assets.open("characters.json").bufferedReader().use { it.readText() }
            return CharacterLibrary(json, File(ctx.filesDir, "characters_user.json"))
        }

        fun extractJsonArray(s: String): String {
            val a = s.indexOf('['); val b = s.lastIndexOf(']')
            return if (a >= 0 && b > a) s.substring(a, b + 1) else s
        }
    }
}
