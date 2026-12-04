package br.teentendo.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * A button. A card whose [children] is not null is a folder: its children are slots,
 * where a null slot is an empty place on the grid (positions never shift).
 */
data class Card(
    val id: String = UUID.randomUUID().toString(),
    var label: String,
    var phrase: String = "",
    var emoji: String = "",
    var color: Int,
    var children: MutableList<Card?>? = null,
) {
    /** What gets spoken: the custom phrase, or the button text when no phrase is set. */
    val spokenText: String get() = phrase.ifBlank { label }
    val isFolder: Boolean get() = children != null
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
    // Cores por tipo de palavra (chave de Fitzgerald simplificada)
    val PESSOA = 0xFFFFF59D.toInt()
    val ACAO = 0xFFC8E6C9.toInt()
    val COISA = 0xFFFFE0B2.toInt()
    val SOCIAL = 0xFFF8BBD0.toInt()
    val DESCR = 0xFFBBDEFB.toInt()
    val NAO = 0xFFFFCDD2.toInt()
    val PASTA = 0xFFE1BEE7.toInt()
}

/** A default button: label, emoji fallback, bundled ARASAAC pictogram id (0 = none). */
private class Def(
    val label: String,
    val emoji: String,
    val picto: Int,
    val color: Int,
    val phrase: String = "",
    val children: List<Def>? = null,
) {
    fun toCard(): Card = Card(label = label, phrase = phrase, emoji = emoji, color = color, children = children?.map { it.toCard() }?.toMutableList<Card?>())
}

class CardStore(private val context: Context) {
    companion object {
        const val KEY_BUTTONS = "list"
        const val KEY_PHRASES = "phrases"

        private val c = Palette.colors
        private val BUTTONS = listOf(
            Def("Sim", "👍", 5584, c[0]),
            Def("Não", "✋", 5526, c[1]),
            Def("Banheiro", "🚽", 5921, c[2], "Quero ir ao banheiro"),
            Def("Dor", "🤕", 2367, c[5], "Estou com dor"),
            Def("Dormir", "😴", 2369, c[4], "Quero dormir"),
            Def("Sair", "🚪", 2806, c[3], "Quero sair"),
            Def("Entrar", "🏠", 2742, c[6], "Quero entrar"),
        )

        private val P = Palette
        /** 7 columns x 3 rows: core words always in the same place, categories in folders. */
        private val PHRASES = listOf(
            Def("Eu", "🙋", 2617, P.PESSOA), Def("Você", "👉", 2608, P.PESSOA), Def("Quero", "🤲", 5441, P.ACAO),
            Def("Não quero", "🙅", 6156, P.NAO), Def("Gosto", "😍", 11536, P.ACAO), Def("Mais", "➕", 3220, P.DESCR),
            Def("De novo", "🔁", 37163, P.DESCR),

            Def("Comer", "🍽️", 2349, P.ACAO), Def("Beber", "🥤", 2276, P.ACAO), Def("Brincar", "🧸", 2439, P.ACAO),
            Def("Ir", "🚶", 2432, P.ACAO), Def("Parar", "🛑", 7195, P.ACAO), Def("Acabou", "✅", 28429, P.DESCR),
            Def("Ajuda", "🤝", 4570, P.SOCIAL),

            Def("Por favor", "🙏", 8194, P.SOCIAL), Def("Banheiro", "🚽", 5921, P.COISA),
            Def("Comidas", "🍽️", 4611, P.PASTA, children = listOf(
                Def("Água", "💧", 2248, P.COISA), Def("Leite", "🥛", 2445, P.COISA), Def("Suco", "🧃", 4732, P.COISA),
                Def("Pão", "🍞", 2494, P.COISA), Def("Biscoito", "🍪", 8312, P.COISA), Def("Banana", "🍌", 2530, P.COISA),
                Def("Maçã", "🍎", 2462, P.COISA), Def("Arroz", "🍚", 39387, P.COISA), Def("Feijão", "🫘", 3294, P.COISA),
                Def("Frango", "🍗", 24815, P.COISA), Def("Iogurte", "🥣", 2618, P.COISA), Def("Sorvete", "🍦", 39482, P.COISA),
            )),
            Def("Sentimentos", "😊", 11476, P.PASTA, children = listOf(
                Def("Feliz", "😀", 3245, P.DESCR), Def("Triste", "😢", 2606, P.DESCR), Def("Bravo", "😡", 2374, P.DESCR),
                Def("Com medo", "😨", 2261, P.DESCR), Def("Cansado", "😩", 2314, P.DESCR), Def("Com fome", "🍽️", 35559, P.DESCR),
                Def("Com sede", "🥤", 7273, P.DESCR), Def("Calor", "🥵", 35561, P.DESCR), Def("Frio", "🥶", 35557, P.DESCR),
            )),
            Def("Lugares", "📍", 32598, P.PASTA, children = listOf(
                Def("Casa", "🏠", 2317, P.COISA), Def("Escola", "🏫", 3082, P.COISA), Def("Parque", "🌳", 2859, P.COISA),
                Def("Banheiro", "🚽", 5921, P.COISA), Def("Quarto", "🛏️", 5988, P.COISA), Def("Cozinha", "🍳", 33070, P.COISA),
                Def("Carro", "🚗", 2339, P.COISA), Def("Rua", "🛣️", 2299, P.COISA), Def("Mercado", "🛒", 6618, P.COISA),
            )),
            Def("Pessoas", "👨‍👩‍👦", 7116, P.PASTA, children = listOf(
                Def("Mamãe", "👩", 2458, P.PESSOA), Def("Papai", "👨", 2497, P.PESSOA), Def("Vovó", "👵", 2243, P.PESSOA),
                Def("Vovô", "👴", 2244, P.PESSOA), Def("Irmão", "👦", 2423, P.PESSOA), Def("Irmã", "👧", 2422, P.PESSOA),
                Def("Professora", "👩‍🏫", 2456, P.PESSOA), Def("Amigo", "🧒", 8487, P.PESSOA), Def("Médico", "🧑‍⚕️", 2467, P.PESSOA),
            )),
            Def("Brinquedos", "🧸", 9813, P.PASTA, children = listOf(
                Def("Bola", "⚽", 2269, P.COISA), Def("Carrinho", "🚗", 2340, P.COISA), Def("Tablet", "📱", 28099, P.COISA),
                Def("TV", "📺", 25498, P.COISA), Def("Música", "🎵", 24795, P.COISA), Def("Desenhar", "🖍️", 8088, P.ACAO),
                Def("Massinha", "🎨", 0, P.COISA), Def("Blocos", "🧱", 8508, P.COISA), Def("Balanço", "🛝", 39566, P.COISA),
                Def("Livro", "📖", 2450, P.COISA),
            )),
        )

        /** Labels of the 1.4 Frases defaults, to recognise an untouched list and upgrade it. */
        private val OLD_PHRASES = listOf(
            "Eu", "Você", "Mamãe", "Papai", "Quero", "Não quero", "Gosto", "Comer", "Beber", "Brincar",
            "Ir", "Parar", "Mais", "Acabou", "De novo", "Água", "Ajuda", "Por favor",
        )

        /** label -> (default emoji, pictogram id) for every default button. */
        private val PICTOS: Map<String, Pair<String, Int>> = buildMap {
            fun walk(defs: List<Def>) {
                defs.forEach { d -> if (d.picto != 0) put(d.label, d.emoji to d.picto); d.children?.let { walk(it) } }
            }
            walk(BUTTONS); walk(PHRASES)
        }
    }

    private val prefs = context.getSharedPreferences("cards", Context.MODE_PRIVATE)

    val imagesDir: File = File(context.filesDir, "images").apply { mkdirs() }
    val audioDir: File = File(context.filesDir, "audio").apply { mkdirs() }

    fun imageFile(id: String) = File(imagesDir, "$id.jpg")
    fun tempImageFile(id: String) = File(imagesDir, "$id.tmp.jpg")
    fun audioFile(id: String) = File(audioDir, "$id.m4a")
    fun tempAudioFile(id: String) = File(audioDir, "$id.tmp.m4a")

    /** `list` holds the Botões tab; `phrases` holds the Frases tab. Null entries are empty slots. */
    fun load(key: String): MutableList<Card?> {
        val raw = prefs.getString(key, null)
        if (raw != null) {
            try {
                return migrate(key, parseList(JSONArray(raw)))
            } catch (_: Exception) {
            }
        }
        val fresh = defaults(key)
        seedPictos(fresh)
        save(fresh, key)
        val editor = prefs.edit().putBoolean("pictos_v1_$key", true)
        if (key == KEY_PHRASES) editor.putBoolean("folders_v1", true)
        editor.apply()
        return fresh
    }

    fun save(cards: List<Card?>, key: String) {
        prefs.edit().putString(key, toJson(cards).toString()).apply()
    }

    /** Deletes the card's photo and recording, and those of everything inside it when it's a folder. */
    fun deleteFiles(card: Card) {
        listOf(imageFile(card.id), tempImageFile(card.id), audioFile(card.id), tempAudioFile(card.id)).forEach { it.delete() }
        card.children?.filterNotNull()?.forEach { deleteFiles(it) }
    }

    private fun defaults(key: String): MutableList<Card?> =
        (if (key == KEY_PHRASES) PHRASES else BUTTONS).map { it.toCard() }.toMutableList()

    private fun migrate(key: String, list: MutableList<Card?>): MutableList<Card?> {
        var result = list
        var changed = false
        if (key == KEY_PHRASES && !prefs.getBoolean("folders_v1", false)) {
            val labels = list.filterNotNull().map { it.label }
            if (labels == OLD_PHRASES) {
                // Untouched 1.4 list: switch to the new layout, keeping ids so recordings and photos stay.
                val old = list.filterNotNull().associateBy { it.label }
                val fresh = defaults(key)
                fun reuse(slots: MutableList<Card?>) {
                    for (i in slots.indices) {
                        val c = slots[i] ?: continue
                        val prev = old[c.label]
                        if (prev != null && !c.isFolder) {
                            slots[i] = c.copy(id = prev.id, phrase = prev.phrase)
                        }
                        c.children?.let { reuse(it) }
                    }
                }
                reuse(fresh)
                result = fresh
            } else if (list.filterNotNull().none { it.isFolder }) {
                // Customised list: keep it as is and add the new folders after it.
                result = list.toMutableList()
                result.addAll(defaults(key).filterNotNull().filter { it.isFolder })
            }
            prefs.edit().putBoolean("folders_v1", true).apply()
            changed = true
        }
        val flag = "pictos_v1_$key"
        if (!prefs.getBoolean(flag, false)) {
            seedPictos(result)
            prefs.edit().putBoolean(flag, true).apply()
        }
        if (changed) save(result, key)
        return result
    }

    /** Gives default buttons their ARASAAC pictogram, unless the parent already chose another picture or emoji. */
    private fun seedPictos(slots: List<Card?>) {
        slots.filterNotNull().forEach { card ->
            val (emoji, picto) = PICTOS[card.label] ?: (null to 0)
            if (picto != 0 && card.emoji == emoji && !imageFile(card.id).exists()) {
                runCatching {
                    context.assets.open("arasaac/$picto.png").use { input ->
                        imageFile(card.id).outputStream().use { input.copyTo(it) }
                    }
                }
            }
            card.children?.let { seedPictos(it) }
        }
    }

    private fun parseList(arr: JSONArray): MutableList<Card?> =
        MutableList(arr.length()) { i -> if (arr.isNull(i)) null else parseCard(arr.getJSONObject(i)) }

    private fun parseCard(o: JSONObject) = Card(
        id = o.getString("id"),
        label = o.getString("label"),
        phrase = o.optString("phrase", ""),
        emoji = o.optString("emoji", ""),
        color = o.optInt("color", Palette.colors[0]),
        children = o.optJSONArray("children")?.let { parseList(it) },
    )

    private fun toJson(slots: List<Card?>): JSONArray {
        val arr = JSONArray()
        val last = slots.indexOfLast { it != null }
        for (i in 0..last) {
            val c = slots[i]
            if (c == null) {
                arr.put(JSONObject.NULL)
            } else {
                val o = JSONObject()
                    .put("id", c.id)
                    .put("label", c.label)
                    .put("phrase", c.phrase)
                    .put("emoji", c.emoji)
                    .put("color", c.color)
                c.children?.let { o.put("children", toJson(it)) }
                arr.put(o)
            }
        }
        return arr
    }
}
