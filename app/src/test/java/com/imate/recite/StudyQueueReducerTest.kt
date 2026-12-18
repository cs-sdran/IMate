package com.imate.recite

import com.imate.recite.core.domain.*
import com.imate.recite.feature.study.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random
import kotlinx.serialization.json.Json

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

    @Test fun legacySessionsDecodeAsGeneralAndProjectScopeSurvivesSerialization() {
        val old = """{"id":"old","categoryId":"A","mode":"ORDERED","originalIds":["1","2"],"activeIds":["1","2"],"cursor":1,"visitedIds":["1","2"]}"""
        val legacy = Json.decodeFromString<StudyRound>(old)
        assertEquals(StudyScopeType.GENERAL_CATEGORY, legacy.scopeType)
        assertEquals("2", legacy.currentId)
        assertEquals(StudyScopeType.GENERAL_ALL, Json.decodeFromString<StudyRound>(old.replace("\"categoryId\":\"A\",", "")).scopeType)
        val project = StudyQueueFactory.create(listOf("p1", "p2"), "project", StudyMode.ORDERED, kind = BankKind.PROJECT)
        assertEquals(StudyScopeType.PROJECT_BANK, project.scopeType)
        assertEquals(project, Json.decodeFromString<StudyRound>(Json.encodeToString(StudyRound.serializer(), project)))
    }
}
