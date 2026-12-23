package it.kore.training

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import it.kore.training.data.Repository
import it.kore.training.data.coach.CoachRepository
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Da eseguire dopo CoachFlowTest e dopo aver chiuso a forza l'app: i dati devono esserci ancora. */
@RunWith(AndroidJUnit4::class)
class CoachAfterRestartTest {
    @Test fun data_survive_force_stop() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val repo = Repository(ctx); val coach = CoachRepository(ctx, repo)
        assertEquals(43, repo.data.value.history.size); assertTrue(repo.data.value.profile.onboarded)
        assertEquals(1, coach.store.value.goals.size); assertEquals(71, coach.store.value.diary.size); assertNull(coach.store.value.diary.last().stress)
    }
}
