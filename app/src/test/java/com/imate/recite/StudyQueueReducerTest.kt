package com.imate.recite

import com.imate.recite.core.domain.*
import com.imate.recite.feature.study.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class StudyQueueReducerTest {
    @Test fun fixedQueueRemovalUndoAndCompletion() {
        var round = StudyQueueFactory.create(listOf("A", "B", "C", "D"), null, StudyMode.ORDERED)
        assertEquals(setOf("A"), round.visitedIds)
        round = StudyQueueReducer.reduce(round, StudyAction.Next("A"))
        round = StudyQueueReducer.reduce(round, StudyAction.Master("B", 10L))
        assertEquals(listOf("A", "C", "D"), round.activeIds); assertEquals("C", round.currentId)
        assertEquals(round, StudyQueueReducer.reduce(round, StudyAction.Master("B", 11L)))
        round = StudyQueueReducer.reduce(round, StudyAction.Previous("C")); assertEquals("A", round.currentId)
        round = StudyQueueReducer.reduce(round, StudyAction.Next("A")); assertEquals("C", round.currentId)
        round = StudyQueueReducer.reduce(round, StudyAction.Undo("B", 10L)); assertEquals("B", round.currentId)
        assertEquals(listOf("A", "B", "C", "D"), round.activeIds)
        round = StudyQueueReducer.reduce(round, StudyAction.Next("B")); round = StudyQueueReducer.reduce(round, StudyAction.Next("C"))
        round = StudyQueueReducer.reduce(round, StudyAction.Master("D", 20L)); assertEquals(RoundState.COMPLETED, round.state)
        round = StudyQueueReducer.reduce(round, StudyAction.Undo("D", 20L)); assertEquals("D", round.currentId)
    }
    @Test fun reconcileDropsButNeverInsertsAndRandomIsStable() {
        val original = StudyQueueFactory.create(listOf("A", "B", "C", "D"), null, StudyMode.RANDOM, Random(8))
        val repeat = StudyQueueFactory.create(listOf("A", "B", "C", "D"), null, StudyMode.RANDOM, Random(8))
        assertEquals(original.originalIds, repeat.originalIds)
        val first = original.currentId!!
        val result = StudyQueueReducer.reconcile(original, (original.activeIds - first + "E").toSet(), false)
        assertEquals(original.activeIds - first, result.activeIds)
        assertEquals(original.activeIds[1], result.currentId)
        assertEquals(RoundState.EMPTY, StudyQueueFactory.create(emptyList(), null, StudyMode.ORDERED).state)
    }
}
