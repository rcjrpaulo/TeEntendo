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
    companion object {
        const val KEY_BUTTONS = "list"
        const val KEY_PHRASES = "phrases"
    }

    private val prefs = context.getSharedPreferences("cards", Context.MODE_PRIVATE)

    val imagesDir: File = File(context.filesDir, "images").apply { mkdirs() }
    val audioDir: File = File(context.filesDir, "audio").apply { mkdirs() }

    fun imageFile(id: String) = File(imagesDir, "$id.jpg")
    fun tempImageFile(id: String) = File(imagesDir, "$id.tmp.jpg")
    fun audioFile(id: String) = File(audioDir, "$id.m4a")
    fun tempAudioFile(id: String) = File(audioDir, "$id.tmp.m4a")

    /** `list` holds the single buttons tab (kept for compatibility); `phrases` holds the words of the Frases tab. */
    fun load(key: String = KEY_BUTTONS): MutableList<Card> {
        val fallback = { if (key == KEY_PHRASES) phraseDefaults() else defaults() }
        val raw = prefs.getString(key, null) ?: return fallback()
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
            fallback()
        }
    }

    fun save(cards: List<Card>, key: String = KEY_BUTTONS) {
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
        prefs.edit().putString(key, arr.toString()).apply()
    }

    fun deleteFiles(id: String) {
        listOf(imageFile(id), tempImageFile(id), audioFile(id), tempAudioFile(id)).forEach { it.delete() }
    }

    /** Core words for building sentences; colours follow a Fitzgerald-style key (people yellow, actions green, things orange, social pink, "no" red). */
    private fun phraseDefaults(): MutableList<Card> {
        val pessoa = 0xFFFFF59D.toInt()
        val acao = 0xFFC8E6C9.toInt()
        val coisa = 0xFFFFE0B2.toInt()
        val social = 0xFFF8BBD0.toInt()
        val descr = 0xFFBBDEFB.toInt()
        val nao = 0xFFFFCDD2.toInt()
        return mutableListOf(
            Card(label = "Eu", emoji = "🙋", color = pessoa),
            Card(label = "Você", emoji = "👉", color = pessoa),
            Card(label = "Mamãe", emoji = "👩", color = pessoa),
            Card(label = "Papai", emoji = "👨", color = pessoa),
            Card(label = "Quero", emoji = "🤲", color = acao),
            Card(label = "Não quero", emoji = "🙅", color = nao),
            Card(label = "Gosto", emoji = "😍", color = acao),
            Card(label = "Comer", emoji = "🍽️", color = acao),
            Card(label = "Beber", emoji = "🥤", color = acao),
            Card(label = "Brincar", emoji = "🧸", color = acao),
            Card(label = "Ir", emoji = "🚶", color = acao),
            Card(label = "Parar", emoji = "🛑", color = acao),
            Card(label = "Mais", emoji = "➕", color = descr),
            Card(label = "Acabou", emoji = "✅", color = descr),
            Card(label = "De novo", emoji = "🔁", color = descr),
            Card(label = "Água", emoji = "💧", color = coisa),
            Card(label = "Ajuda", emoji = "🤝", color = social),
            Card(label = "Por favor", emoji = "🙏", color = social),
        )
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
