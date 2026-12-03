package it.kore.training.data

import kotlin.math.roundToInt

/**
 * Misure corporee e plicometria.
 *
 * Pliche: protocollo Jackson e Pollock (uomini 1978, donne 1980), densità corporea convertita in % di grasso
 * con la formula di Siri (495 / densità − 450). È una stima con errore tipico di ±3-4 punti:
 * conta soprattutto l'andamento tra controlli fatti allo stesso modo.
 */
object Body {
    /** Punto di misura: chiave, nome, come si misura, posizione sulla figura (riquadro 200x350), lato del corpo. */
    data class Point(val key: String, val label: String, val how: String, val x: Float, val y: Float, val rx: Float = 0f, val back: Boolean = false)

    val circ = listOf(
        Point("petto", "Petto", "Torace all'altezza dei capezzoli, a fine espirazione normale.", 100f, 86f, 34f),
        Point("bicipite", "Bicipite", "Braccio rilassato lungo il fianco, nel punto più largo.", 57f, 112f, 11f),
        Point("vita", "Vita", "Punto più stretto del busto, sopra l'ombelico. Metro aderente ma senza stringere.", 100f, 138f, 27f),
        Point("pancia", "Pancia", "All'altezza dell'ombelico, addome rilassato.", 100f, 156f, 30f),
        Point("glutei", "Glutei", "Punto più sporgente dei glutei, piedi uniti.", 100f, 182f, 35f),
        Point("cosciaAlta", "Coscia alta", "Subito sotto la piega del gluteo, vicino all'inguine.", 121f, 196f, 16f),
        Point("cosciaMedia", "Coscia media", "A metà tra inguine e rotula.", 120f, 222f, 14f),
        Point("polpaccio", "Polpaccio", "Punto più largo del polpaccio, in piedi.", 119f, 292f, 11f)
    )

    /** Circonferenze per cui scendere è un miglioramento. */
    val lowerIsBetter = setOf("vita", "pancia", "glutei")

    val skin = listOf(
        Point("pettorale", "Pettorale", "Piega diagonale a metà tra ascella e capezzolo (donne: a un terzo dall'ascella).", 80f, 84f),
        Point("ascellare", "Ascellare media", "Piega verticale sulla linea dell'ascella, all'altezza della punta dello sterno.", 68f, 122f),
        Point("tricipite", "Tricipite", "Piega verticale dietro il braccio, a metà tra spalla e gomito.", 57f, 108f, back = true),
        Point("sottoscapolare", "Sottoscapolare", "Piega diagonale 1-2 cm sotto la punta della scapola.", 82f, 100f, back = true),
        Point("addominale", "Addominale", "Piega verticale 2 cm a lato dell'ombelico.", 110f, 152f),
        Point("soprailiaca", "Soprailiaca", "Piega diagonale appena sopra la cresta dell'anca.", 76f, 166f),
        Point("coscia", "Coscia", "Piega verticale davanti alla coscia, a metà tra inguine e rotula.", 121f, 214f)
    )

    /** Versione rapida a 3 pliche: dipende dal sesso. */
    fun skin3(sex: Sex) = if (sex == Sex.F) listOf("tricipite", "soprailiaca", "coscia") else listOf("pettorale", "addominale", "coscia")

    data class Fat(val pct: Double, val method: String, val sum: Double)

    /** % di grasso: 7 pliche se ci sono tutte, altrimenti 3 pliche, altrimenti null. */
    fun bodyFat(skin: Map<String, Double>, sex: Sex, age: Int): Fat? {
        val all7 = this.skin.map { it.key }
        val s7 = all7.mapNotNull { skin[it] }
        val density: Double; val method: String; val sum: Double
        if (s7.size == 7) {
            sum = s7.sum(); method = "Jackson e Pollock, 7 pliche"
            density = if (sex == Sex.F) 1.097 - 0.00046971 * sum + 0.00000056 * sum * sum - 0.00012828 * age
            else 1.112 - 0.00043499 * sum + 0.00000055 * sum * sum - 0.00028826 * age
        } else {
            val s3 = skin3(sex).mapNotNull { skin[it] }
            if (s3.size < 3) return null
            sum = s3.sum(); method = "Jackson e Pollock, 3 pliche"
            density = if (sex == Sex.F) 1.0994921 - 0.0009929 * sum + 0.0000023 * sum * sum - 0.0001392 * age
            else 1.10938 - 0.0008267 * sum + 0.0000016 * sum * sum - 0.0002574 * age
        }
        if (density <= 0.9) return null
        val pct = 495.0 / density - 450.0
        return Fat((pct * 10).roundToInt() / 10.0, method, sum)
    }
}
