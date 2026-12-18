package com.imate.recite.feature.study

import com.imate.recite.core.domain.*
import kotlin.random.Random

object StudyQueueFactory {
    fun create(sortedIds: List<String>, scope: String?, mode: StudyMode, random: Random = Random.Default,
        kind: BankKind = BankKind.GENERAL_CATEGORY): StudyRound {
        require(kind != BankKind.PROJECT || scope != null)
        val ids = if (mode == StudyMode.RANDOM) sortedIds.shuffled(random) else sortedIds
        val scopeType = when { kind == BankKind.PROJECT -> StudyScopeType.PROJECT_BANK; scope != null -> StudyScopeType.GENERAL_CATEGORY; else -> StudyScopeType.GENERAL_ALL }
        return present(StudyRound(categoryId = scope, mode = mode, originalIds = ids, scopeType = scopeType))
    }
}

internal fun present(round: StudyRound): StudyRound = round.currentId?.let {
    round.copy(visitedIds = round.visitedIds + it)
} ?: round

object StudyQueueReducer {
    fun reduce(round: StudyRound, action: StudyAction): StudyRound {
        val current = round.currentId
        val result = when (action) {
            is StudyAction.Next -> if (current == action.currentId) move(round, round.cursor + 1) else round
            is StudyAction.Previous -> if (current == action.currentId) move(round, (round.cursor - 1).coerceAtLeast(0)) else round
            is StudyAction.Master -> if (current == action.currentId) {
                val updated = round.copy(activeIds = round.activeIds - current,
                    masteredIds = round.masteredIds + current, undo = UndoRecord(current, action.time))
                move(updated, round.cursor)
            } else round
            is StudyAction.Undo -> if (round.undo == UndoRecord(action.questionId, action.time)) {
                val ids = round.originalIds.filter { it in round.activeIds || it == action.questionId }
                round.copy(activeIds = ids, cursor = ids.indexOf(action.questionId),
                    masteredIds = round.masteredIds - action.questionId, undo = null, state = RoundState.ACTIVE)
            } else round
        }
        return present(result)
    }

    fun reconcile(round: StudyRound, eligible: Set<String>, undoValid: Boolean): StudyRound {
        val ids = round.activeIds.filter { it in eligible }
        val remaining = round.copy(activeIds = ids, undo = round.undo.takeIf { undoValid })
        if (round.state != RoundState.ACTIVE) return remaining
        val next = round.activeIds.drop(round.cursor).firstOrNull { it in eligible }
        return move(remaining, next?.let(ids::indexOf) ?: ids.size)
    }

    private fun move(round: StudyRound, cursor: Int): StudyRound = round.copy(
        cursor = cursor.coerceAtMost(round.activeIds.size),
        state = if (cursor >= round.activeIds.size) RoundState.COMPLETED else RoundState.ACTIVE
    )
}
