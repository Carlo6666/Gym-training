package it.kore.training

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import it.kore.training.data.coach.CoachBackup
import it.kore.training.data.coach.CoachStore
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Percorso completo dell'utente sull'app installata, con dati inventati. */
@RunWith(AndroidJUnit4::class)
class CoachFlowTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(n: String) {
        rule.waitForIdle()
        Thread.sleep(900) // la cattura è del sistema: aspetta che il fotogramma sia a schermo
        val i = InstrumentationRegistry.getInstrumentation()
        val f = File(i.targetContext.getExternalFilesDir(null), "$n.png")
        i.uiAutomation.takeScreenshot()?.let { b -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    }

    private fun text(t: String, sub: Boolean = true) = rule.onAllNodesWithText(t, substring = sub).onFirst()
    private fun await(t: String) = rule.waitUntil(20_000) { rule.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(t: String) { await(t); text(t).performScrollTo().performClick() }

    @Test fun import_diary_suggestion() {
        val vm = ViewModelProvider(rule.activity)[AppViewModel::class.java]
        await("Ho già un backup di KORE")
        Thread.sleep(5000) // animazione iniziale
        rule.onNodeWithText("Ho già un backup di KORE").performClick()
        await("Scegli un backup JSON"); shot("01-importa")
        vm.coachUi.openText("{\"history\": [ rotto"); await("File non importato"); shot("02-errore")
        vm.coachUi.openText(CoachBackup.encode(FakeData.app(), CoachStore(diary = FakeData.diary())))
        await("Anteprima"); shot("03-anteprima")
        assertTrue(vm.data.value.history.isEmpty())
        tap("CONFERMA IMPORTAZIONE"); await("Importazione completata"); shot("04-fatto")
        tap("FATTO"); await("Strumenti")
        rule.onNodeWithText("Strumenti").performClick(); tap("Personal Coach"); await("Ultimi 14 giorni".uppercase()); shot("05-coach")

        tap("Diario di oggi"); await("Ore di sonno")
        rule.onNodeWithText("Ore di sonno").performTextInput("5")
        rule.onNodeWithContentDescription("Energia: Basso").performScrollTo().performClick()
        shot("06-diario")
        tap("SALVA DIARIO"); await("Compilato")
        val e = vm.coach.store.value.entry(FakeData.today.toEpochDay())!!
        assertEquals(5.0, e.sleepHours!!, 0.0); assertEquals(2, e.energy); assertNull(e.stress); assertNull(e.mood); assertNull(e.trained); assertNull(e.notes)

        tap("Suggerimento per la seduta"); await("Seduta alleggerita"); shot("07-suggerimento")
        assertNull("nessuna modifica senza conferma", vm.data.value.oneOff)
        tap("APPLICA SOLO A QUESTA SEDUTA"); await("Applicare a questa seduta?"); shot("08-conferma")
        assertNull(vm.data.value.oneOff)
        rule.onNodeWithText("Conferma").performClick(); await("Adattamento attivo"); shot("09-attivo"); assertNotNull(vm.data.value.oneOff)
        tap("Annulla adattamento"); await("Cosa cambierebbe".uppercase()); assertNull(vm.data.value.oneOff)
        rule.onNodeWithContentDescription("Indietro").performClick()

        tap("Le tue settimane"); await("Settimana del"); shot("10-settimane-dati")
        text("Sonno e prestazione").performScrollTo(); shot("11-settimane-ipotesi")
        rule.onNodeWithContentDescription("Indietro").performClick()
        tap("Storico e copie"); await("Ripristina"); shot("12-copie")
        rule.onNodeWithContentDescription("Indietro").performClick()

        // allenamento: ultima volta, confronto dal vivo, stripping, confronto finale, obiettivo
        rule.onNodeWithContentDescription("Indietro").performClick()
        await("Programma"); rule.onNodeWithText("Oggi").performClick(); rule.waitForIdle()
        rule.runOnUiThread { vm.startSession(0) }
        tap("Riprendi"); await("Ultima volta, "); shot("13-ultima-volta")
        val ei = 0
        rule.runOnUiThread {
            val e = vm.data.value.active!!.exercises[ei]
            e.sets.forEachIndexed { i, x -> if (x.type == it.kore.training.data.SetType.WORK) { vm.updateSet(ei, i, x.copy(weight = 92.0, reps = 7)) } }
            var work = 0 // riscaldamento e prime due serie: tante quante ne ha la volta precedente
            e.sets.forEachIndexed { i, x -> if (x.type != it.kore.training.data.SetType.WORK || work++ < 2) vm.toggleDone(ei, i) }
            vm.skipRest()
        }
        await("serie: volume"); text("serie: volume").performScrollTo(); shot("14-dal-vivo")
        tap("Aggiungi stripping"); await("Ripetizioni fatte")
        rule.onNodeWithText("Ripetizioni fatte").performTextInput("6"); rule.onNodeWithText("Aggiungi").performClick()
        await("Stripping: "); shot("15-stripping")
        rule.runOnUiThread {
            vm.data.value.active!!.exercises[ei].sets.forEachIndexed { i, x -> if (!x.done) vm.toggleDone(ei, i) }
            vm.skipRest()
        }
        await("di volume")
        val id = vm.data.value.active!!.id
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("TERMINA ALLENAMENTO"))
        rule.onNodeWithText("TERMINA ALLENAMENTO").performClick(); await("Concludere la seduta?")
        rule.onNodeWithText("Salva").performClick()
        await("Ripetizioni a parità di carico"); shot("16-confronto")
        val done = vm.data.value.history.first { it.id == id }
        assertEquals(1, done.exercises[ei].sets.sumOf { it.drops.size }); assertTrue(done.exercises[ei].sets.all { it.doneAt != null })
        assertTrue(vm.coach.store.value.goals.isEmpty())
        tap("Conferma obiettivo"); await("Obiettivo confermato"); shot("17-obiettivo")
        assertEquals(1, vm.coach.store.value.goals.size)
    }
}
