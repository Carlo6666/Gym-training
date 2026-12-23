package it.kore.training

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import it.kore.training.data.*
import it.kore.training.data.coach.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** File veri nella memoria privata dell'emulatore, solo dati inventati, in una cartella isolata. */
@RunWith(AndroidJUnit4::class)
class CoachDeviceTest {
    private val target = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var dir: File
    private lateinit var ctx: Context

    @Before fun setUp() {
        dir = File(target.cacheDir, "test-${System.nanoTime()}").apply { mkdirs() }
        ctx = object : ContextWrapper(target) { override fun getFilesDir() = dir }
    }
    @After fun tearDown() { dir.setWritable(true); dir.deleteRecursively() }

    private fun open() = Repository(ctx).let { it to CoachRepository(ctx, it) }
    private fun parsed(t: String) = (HistoryImport.parse(t) as ParseResult.Ok).data

    @Test fun repeated_import_with_backup_and_reopen() = runBlocking {
        val (repo, coach) = open()
        val local = FakeData.session(FakeData.today.minusDays(400), 55.0)
        assertTrue(repo.updateNow { it.copy(history = listOf(local)) })
        val file = parsed(CoachBackup.encode(FakeData.app(), CoachStore(diary = FakeData.diary())))
        repeat(3) { assertTrue(coach.confirmImport(file, false) is CoachRepository.Outcome.Done) }
        assertEquals(43, repo.data.value.history.size); assertTrue(local in repo.data.value.history)
        assertEquals(3, coach.backups().size); assertEquals(1, coach.backups().last().sessions)
        val (r2, c2) = open()
        assertEquals(repo.data.value, r2.data.value); assertEquals(coach.store.value, c2.store.value); assertEquals(70, c2.store.value.diary.size)
    }

    @Test fun restore_is_exact_and_reversible() = runBlocking {
        val (repo, coach) = open()
        repo.updateNow { FakeData.app(FakeData.history(2)) }; coach.saveEntry(DiaryEntry(FakeData.today.toEpochDay(), energy = 2))
        val a0 = repo.data.value; val c0 = coach.store.value
        coach.confirmImport(parsed(FakeData.stableJson()), false)
        val a1 = repo.data.value; assertNotEquals(a0, a1)
        assertTrue(coach.restore(coach.backups().first()) is CoachRepository.Outcome.Done)
        assertEquals(a0, repo.data.value); assertEquals(c0, coach.store.value)
        coach.restore(coach.backups().first()); assertEquals(a1, repo.data.value)
    }

    @Test fun no_backup_means_no_import() = runBlocking {
        val (repo, coach) = open()
        repo.updateNow { FakeData.app(FakeData.history(1)) }
        val before = File(dir, "kore_data.json").readText()
        coach.backupDir.writeText("occupato") // la cartella delle copie non si può creare
        assertTrue(coach.confirmImport(parsed(FakeData.stableJson()), false) is CoachRepository.Outcome.Failed)
        assertEquals(before, File(dir, "kore_data.json").readText()); assertEquals(3, repo.data.value.history.size)
    }

    @Test fun failed_save_keeps_previous_data() = runBlocking {
        val (repo, coach) = open()
        repo.updateNow { FakeData.app(FakeData.history(1)) }
        val before = File(dir, "kore_data.json").readText()
        File(dir, "kore_data.json.tmp").mkdirs() // la scrittura fallisce
        assertTrue(coach.confirmImport(parsed(FakeData.stableJson()), false) is CoachRepository.Outcome.Failed)
        assertEquals(3, repo.data.value.history.size); assertEquals(before, File(dir, "kore_data.json").readText())
    }

    @Test fun unreadable_file_is_set_aside() {
        File(dir, "kore_data.json").writeText("{rotto"); File(dir, "kore_coach.json").writeText("{rotto")
        val (repo, _) = open()
        repo.update { it.copy(swaps = mapOf("a" to "b")) }
        assertEquals(2, dir.listFiles()!!.count { it.name.contains("illeggibile") && it.readText() == "{rotto" })
    }

    @Test fun suggestion_changes_the_session_only_after_accept() = runBlocking {
        val (repo, coach) = open()
        repo.updateNow { FakeData.app() }
        val day = FakeData.today.toEpochDay()
        coach.saveEntry(DiaryEntry(day, energy = 1, sleepHours = 4.0))
        val s = CoachAdvisor.suggest(repo.data.value, coach.store.value.entry(day))
        assertNull(repo.data.value.oneOff)
        coach.decline(s, day); assertNull(repo.data.value.oneOff)
        assertTrue(coach.accept(s, day)); assertEquals(s.oneOff, repo.data.value.oneOff)
        assertTrue(coach.undo(coach.store.value.decisions.last())); assertNull(repo.data.value.oneOff)
        repo.updateNow { it.copy(active = FakeData.session(FakeData.today)) }
        assertFalse("mai durante una seduta", coach.accept(s, day))
    }

    @Test fun controller_reads_a_file_and_waits_for_confirm() = runBlocking {
        val (repo, coach) = open()
        val f = File(dir, "storico.json").apply { writeText(FakeData.stableJson()) }
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default)
        val ui = CoachController(target.applicationContext as android.app.Application, coach, scope)
        suspend fun wait(c: (ImportUi) -> Boolean) { repeat(200) { if (c(ui.import.value)) return; kotlinx.coroutines.delay(50) }; fail("fermo su ${ui.import.value::class}") }
        ui.open(Uri.fromFile(f)); wait { it is ImportUi.Preview }
        assertTrue("l'anteprima non salva", repo.data.value.history.isEmpty()); assertTrue(coach.backups().isEmpty())
        ui.confirm(); wait { it is ImportUi.Done }; assertEquals(42, repo.data.value.history.size)
        f.writeText("{\"history\":[{"); ui.open(Uri.fromFile(f)); wait { it is ImportUi.Problem }
        assertEquals(42, repo.data.value.history.size)
    }

    @Test fun large_history() = runBlocking {
        val (repo, coach) = open()
        val h = (0L until 1500L).map { FakeData.session(FakeData.today.minusDays(it + 1)) }
        assertTrue(coach.confirmImport(parsed(FakeData.stableJson(FakeData.app(h))), false) is CoachRepository.Outcome.Done)
        assertEquals(1500, repo.data.value.history.size)
    }

    @Test fun app_is_offline_and_separate() {
        val p = target.packageManager.getPackageInfo(target.packageName, PackageManager.GET_PERMISSIONS)
        assertEquals("it.kore.training.coach", target.packageName)
        assertFalse(p.requestedPermissions!!.contains("android.permission.INTERNET"))
        assertThrows(Exception::class.java) { java.net.Socket().use { it.connect(java.net.InetSocketAddress("1.1.1.1", 443), 3000) } }
        assertEquals(0, p.applicationInfo!!.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
    }
}
