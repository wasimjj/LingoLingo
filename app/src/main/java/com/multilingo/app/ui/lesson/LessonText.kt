package com.multilingo.app.ui.lesson

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.multilingo.app.R
import com.multilingo.app.domain.Exercise
import com.multilingo.app.domain.Grade
import com.multilingo.app.domain.GradeNote
import com.multilingo.app.domain.Instruction

/** The exercise instruction in the interface language. */
@Composable
fun instructionText(e: Exercise): String = when (e.instruction) {
    Instruction.PICTURE_SELECT -> stringResource(R.string.ex_picture_select, (e as Exercise.PictureSelect).prompt)
    Instruction.MEANING -> stringResource(R.string.ex_meaning)
    Instruction.SAY_IN_TARGET -> stringResource(R.string.ex_say_in_target)
    Instruction.SPEAK -> stringResource(R.string.ex_speak)
    Instruction.MATCH_PAIRS -> stringResource(R.string.ex_match_pairs)
    Instruction.TRANSLATE -> stringResource(R.string.ex_translate)
    Instruction.WRITE_TRANSLATION -> stringResource(R.string.ex_write_translation)
    Instruction.LISTEN_TAP -> stringResource(R.string.ex_listen_tap)
    Instruction.FILL_BLANK -> stringResource(R.string.ex_fill_blank)
}

/** Extra feedback for a grade note; [answer] is the accepted answer the note refers to. Null when there is nothing to add. */
@Composable
fun gradeNoteText(note: GradeNote?, answer: String): String? = when (note) {
    GradeNote.ACCENTS -> stringResource(R.string.grade_accents, answer)
    GradeNote.TYPO -> stringResource(R.string.grade_typo, answer)
    GradeNote.ALMOST -> stringResource(R.string.grade_almost, answer)
    GradeNote.PAIRS -> stringResource(R.string.grade_pairs)
    GradeNote.SKIPPED, null -> null
}

@Composable
fun gradeNoteText(grade: Grade): String? = gradeNoteText(grade.note, grade.correctAnswer)
