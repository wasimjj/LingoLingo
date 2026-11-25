package com.multilingo.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.multilingo.app.data.Course
import com.multilingo.app.data.Sentence
import com.multilingo.app.data.Word
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.components.ButtonStyle
import com.multilingo.app.ui.components.Centered
import com.multilingo.app.ui.components.ChunkyButton
import com.multilingo.app.ui.components.MessageState
import com.multilingo.app.ui.components.SpeakerButton

@Composable
fun ReviewTab(vm: AppViewModel, course: Course) {
    val mistakes = vm.profile.mistakesFor(course.id).filter { course.resolve(it.ref) != null }
    val learned = vm.learnedItems(course)
    Centered {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Practice", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                        Text(
                            if (learned.isEmpty()) "Finish your first lesson to unlock practice."
                            else "A quick mixed session from the ${learned.size} words and sentences you've learned.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        ChunkyButton("Practice learned words", { vm.startPractice() }, Modifier.fillMaxWidth(), enabled = learned.isNotEmpty(), style = ButtonStyle.SECONDARY)
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Mistakes (${mistakes.size})", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                        Text(
                            "Anything you miss in a lesson is saved here. Get it right in any session and it's cleared.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        ChunkyButton("Review mistakes", { vm.startMistakesReview() }, Modifier.fillMaxWidth(), enabled = mistakes.isNotEmpty())
                    }
                }
            }
            if (mistakes.isEmpty()) {
                item {
                    MessageState(
                        emoji = "✨",
                        title = "No mistakes to review",
                        body = if (learned.isEmpty()) "Start a lesson from the Learn tab. Anything you miss will show up here." else "Nice work! Keep practicing to stay sharp.",
                    )
                }
            } else {
                items(mistakes, key = { it.ref.key }) { m ->
                    val (target, native) = when (val item = course.resolve(m.ref)) {
                        is Word -> item.target to item.native
                        is Sentence -> item.target to item.native
                        else -> "" to ""
                    }
                    Card(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            SpeakerButton({ vm.speak(target) }, label = "Hear $target", enabled = vm.speaker.canSpeak)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(target, style = MaterialTheme.typography.titleMedium)
                                Text(native, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Missed ${m.count}×", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                            }
                            IconButton(onClick = { vm.removeMistake(m) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove $target from mistakes")
                            }
                        }
                    }
                }
            }
        }
    }
}
