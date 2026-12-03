package it.kore.training.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceParserTest {

    private fun log(text: String, prefer: List<String> = emptyList()): VoiceCommand.Log {
        val c = VoiceParser.parse(text, prefer)
        assertTrue("atteso Log per \"$text\" ma è $c", c is VoiceCommand.Log)
        return c as VoiceCommand.Log
    }

    private fun sets(c: VoiceCommand.Log) = c.sets.map { (it.weight ?: -1.0) to it.reps }

    @Test fun esempioDiCarlo() {
        val c = log("Fatto panca piana, 100 kg bilanciere, 6 ripetizioni, poi 4, poi 3, poi 2 con 110")
        assertEquals("panca_piana", c.exerciseId)
        assertTrue(c.done)
        assertEquals(listOf(100.0 to 6, 100.0 to 4, 100.0 to 3, 110.0 to 2), sets(c))
    }

    @Test fun esempioSenzaVirgole() {
        val c = log("fatto panca piana 100 kg bilanciere 6 ripetizioni poi 4 poi 3 poi 2 con 110")
        assertEquals("panca_piana", c.exerciseId)
        assertEquals(listOf(100.0 to 6, 100.0 to 4, 100.0 to 3, 110.0 to 2), sets(c))
    }

    @Test fun numeriInLettere() {
        val c = log("panca piana cento chili sei ripetizioni poi quattro poi tre poi due con centodieci")
        assertEquals(listOf(100.0 to 6, 100.0 to 4, 100.0 to 3, 110.0 to 2), sets(c))
        assertTrue(!c.done)
    }

    @Test fun attrezzoSceglieLaVariante() {
        assertEquals("panca_piana_man", log("panca piana manubri 30 kg 10 ripetizioni").exerciseId)
        assertEquals("panca_piana", log("panca piana bilanciere 80 kg 8 ripetizioni").exerciseId)
        assertEquals("panca_inclinata_man", log("panca inclinata con i manubri 28 chili 10").exerciseId)
    }

    @Test fun serieDa() {
        val c = log("squat 3 serie da 8 a 120 kg")
        assertEquals("squat", c.exerciseId)
        assertEquals(listOf(120.0 to 8, 120.0 to 8, 120.0 to 8), sets(c))
    }

    @Test fun formatoPer() {
        assertEquals(listOf(60.0 to 10, 60.0 to 10, 60.0 to 10, 60.0 to 10), sets(log("lat machine 4x10 con 60 kg")))
        assertEquals(listOf(100.0 to 6), sets(log("panca piana 100 per 6")))
    }

    @Test fun decimali() {
        assertEquals(listOf(102.5 to 5), sets(log("panca 102,5 kg 5 ripetizioni")))
        assertEquals(listOf(102.5 to 5), sets(log("panca 102 e mezzo chili 5 ripetizioni")))
    }

    @Test fun caricoDettoDopo() {
        assertEquals(listOf(100.0 to 6, 100.0 to 4, 100.0 to 3), sets(log("fatto squat 6, 4 e 3 con 100")))
        assertEquals(listOf(80.0 to 8, 90.0 to 6), sets(log("rematore 8 ripetizioni con 80 poi 6 con 90")))
    }

    @Test fun fattoSullaSerieCorrente() {
        assertEquals(VoiceCommand.Done(), VoiceParser.parse("fatto"))
        assertEquals(VoiceCommand.Done(), VoiceParser.parse("Ok"))
        assertEquals(VoiceCommand.Done(100.0, 8), VoiceParser.parse("fatto, 8 ripetizioni con 100"))
        assertEquals(VoiceCommand.Done(null, 5), VoiceParser.parse("fatta 5"))
    }

    @Test fun soloCarico() {
        val c = log("metti 100 chili")
        assertEquals(null, c.exerciseId)
        assertEquals(100.0, c.weight)
        assertTrue(c.sets.isEmpty())
    }

    @Test fun soloEsercizio() {
        val c = log("passiamo allo stacco da terra")
        assertEquals("stacco", c.exerciseId)
        assertTrue(c.sets.isEmpty())
    }

    @Test fun comandi() {
        assertEquals(VoiceCommand.Stop, VoiceParser.parse("stop"))
        assertEquals(VoiceCommand.Repeat, VoiceParser.parse("ripeti"))
        assertEquals(VoiceCommand.SkipRest, VoiceParser.parse("salta il recupero"))
        assertEquals(VoiceCommand.RestLeft, VoiceParser.parse("quanto manca?"))
        assertEquals(VoiceCommand.NextExercise, VoiceParser.parse("prossimo esercizio"))
        assertEquals(VoiceCommand.AddSet, VoiceParser.parse("aggiungi una serie"))
        assertEquals(VoiceCommand.Undo, VoiceParser.parse("annulla"))
        assertEquals(VoiceCommand.Help, VoiceParser.parse("aiuto"))
        assertEquals(VoiceCommand.Finish, VoiceParser.parse("termina allenamento"))
        assertTrue(VoiceParser.parse("che bella giornata") is VoiceCommand.Unknown)
    }

    @Test fun preferisceEserciziDellaSeduta() {
        assertEquals("curl_man", log("curl 14 chili 10", listOf("curl_man")).exerciseId)
    }

    @Test fun rir() {
        val c = log("panca 100 kg 6 ripetizioni rir 2")
        assertEquals(2, c.sets.single().rir)
    }

    @Test fun numeriInParole() {
        assertEquals(22, VoiceParser.wordToNumber("ventidue"))
        assertEquals(28, VoiceParser.wordToNumber("ventotto"))
        assertEquals(31, VoiceParser.wordToNumber("trentuno"))
        assertEquals(110, VoiceParser.wordToNumber("centodieci"))
        assertEquals(225, VoiceParser.wordToNumber("duecentoventicinque"))
        assertEquals(108, VoiceParser.wordToNumber("centotto"))
    }
}
