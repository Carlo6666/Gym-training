package it.kore.training.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MachinesTest {

    @Test
    fun everyLinkedExerciseExists() {
        Machines.all.forEach { m ->
            m.exerciseIds.forEach { id -> assertNotNull("${m.id} -> $id non è nel catalogo", Exercises.find(id)) }
        }
    }

    @Test
    fun idsAreUnique() {
        assertEquals(Machines.all.size, Machines.all.map { it.id }.toSet().size)
    }

    @Test
    fun everyMachineOrCableExerciseHasAMachine() {
        val linked = Machines.all.flatMap { it.exerciseIds }.toSet()
        Exercises.all.filter { it.equipment == Equipment.MACCHINA || it.equipment == Equipment.CAVI }
            .forEach { assertTrue("${it.id} non è collegato a nessun macchinario", it.id in linked) }
    }

    @Test
    fun machinesWithoutOwnExercisesStillSuggestSomething() {
        Machines.all.filter { !Machines.hasOwnExercises(it) && it.muscle != null }
            .forEach { assertTrue("${it.id} non propone esercizi", Machines.exercisesFor(it).isNotEmpty()) }
    }
}
