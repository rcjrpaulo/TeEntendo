package br.minhavoz.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class Card(
    val id: String = UUID.randomUUID().toString(),
    var label: String,
    var phrase: String = "",
    var emoji: String = "",
    var color: Int,
) {
    /** What gets spoken: the custom phrase, or the button text when no phrase is set. */
    val spokenText: String get() = phrase.ifBlank { label }
}

object Palette {
    val colors = intArrayOf(
        0xFFC8E6C9.toInt(), // verde
        0xFFFFCDD2.toInt(), // vermelho
        0xFFBBDEFB.toInt(), // azul
        0xFFFFF9C4.toInt(), // amarelo
        0xFFE1BEE7.toInt(), // roxo
        0xFFFFE0B2.toInt(), // laranja
        0xFFB2EBF2.toInt(), // ciano
        0xFFF8BBD0.toInt(), // rosa
        0xFFD7CCC8.toInt(), // marrom
        0xFFFFFFFF.toInt(), // branco
    )
}

class CardStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("cards", Context.MODE_PRIVATE)

    val imagesDir: File = File(context.filesDir, "images").apply { mkdirs() }
    val audioDir: File = File(context.filesDir, "audio").apply { mkdirs() }

    fun imageFile(id: String) = File(imagesDir, "$id.jpg")
    fun tempImageFile(id: String) = File(imagesDir, "$id.tmp.jpg")
    fun audioFile(id: String) = File(audioDir, "$id.m4a")
    fun tempAudioFile(id: String) = File(audioDir, "$id.tmp.m4a")

    fun load(): MutableList<Card> {
        val raw = prefs.getString("list", null) ?: return defaults()
        return try {
            val arr = JSONArray(raw)
            MutableList(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                Card(
                    id = o.getString("id"),
                    label = o.getString("label"),
                    phrase = o.optString("phrase", ""),
                    emoji = o.optString("emoji", ""),
                    color = o.optInt("color", Palette.colors[0]),
                )
            }
        } catch (e: Exception) {
            defaults()
        }
    }

    fun save(cards: List<Card>) {
        val arr = JSONArray()
        cards.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("label", it.label)
                    .put("phrase", it.phrase)
                    .put("emoji", it.emoji)
                    .put("color", it.color)
            )
        }
        prefs.edit().putString("list", arr.toString()).apply()
    }

    fun deleteFiles(id: String) {
        listOf(imageFile(id), tempImageFile(id), audioFile(id), tempAudioFile(id)).forEach { it.delete() }
    }

    private fun defaults(): MutableList<Card> {
        val c = Palette.colors
        return mutableListOf(
            Card(label = "Sim", emoji = "👍", color = c[0]),
            Card(label = "Não", emoji = "✋", color = c[1]),
            Card(label = "Banheiro", phrase = "Quero ir ao banheiro", emoji = "🚽", color = c[2]),
            Card(label = "Dor", phrase = "Estou com dor", emoji = "🤕", color = c[5]),
            Card(label = "Dormir", phrase = "Quero dormir", emoji = "😴", color = c[4]),
            Card(label = "Sair", phrase = "Quero sair", emoji = "🚪", color = c[3]),
            Card(label = "Entrar", phrase = "Quero entrar", emoji = "🏠", color = c[6]),
        )
    }
}
