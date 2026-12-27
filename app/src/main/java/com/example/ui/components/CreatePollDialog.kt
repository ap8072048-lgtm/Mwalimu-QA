package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.i18n.LocalAppStrings

@Composable
fun CreatePollDialog(
    onCreate: (
        question: String,
        options: List<String>,
        correctIndex: Int?,
        explanation: String?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    var question by remember { mutableStateOf("") }
    val options = remember { mutableStateListOf("", "") }
    var isQuiz by remember { mutableStateOf(false) }
    var correctIndex by remember { mutableIntStateOf(0) }
    var explanation by remember { mutableStateOf("") }

    val cleanedOptions = options.map { it.trim() }.filter { it.isNotEmpty() }
    val isValid = question.trim().isNotEmpty() && cleanedOptions.size >= 2

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Poll,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(strings.createPoll) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { if (it.length <= 240) question = it },
                    label = { Text(strings.pollQuestionHint) },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("poll_question_input")
                )

                Text(
                    text = if (isQuiz) strings.correctAnswerHint else "Options (2–5)",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                options.forEachIndexed { index, value ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isQuiz) {
                            IconButton(
                                onClick = { correctIndex = index },
                                modifier = Modifier.testTag("poll_correct_option_$index")
                            ) {
                                Icon(
                                    imageVector = if (correctIndex == index) {
                                        Icons.Rounded.CheckCircle
                                    } else {
                                        Icons.Rounded.RadioButtonUnchecked
                                    },
                                    contentDescription = "Mark option ${index + 1} as correct",
                                    tint = if (correctIndex == index) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = value,
                            onValueChange = { if (it.length <= 120) options[index] = it },
                            placeholder = { Text("${strings.pollOptionHint} ${index + 1}") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("poll_option_input_$index")
                        )

                        if (options.size > 2) {
                            IconButton(
                                onClick = {
                                    options.removeAt(index)
                                    if (correctIndex >= options.size) {
                                        correctIndex = (options.size - 1).coerceAtLeast(0)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove option",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (options.size < 5) {
                    OutlinedButton(
                        onClick = { options.add("") },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("poll_add_option_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.addOption)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(
                        1.dp,
                        if (isQuiz) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = isQuiz,
                            role = Role.Switch,
                            onValueChange = { isQuiz = it }
                        )
                        .testTag("poll_quiz_mode_switch")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.quizModeLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = isQuiz,
                            onCheckedChange = null
                        )
                    }
                }

                AnimatedVisibility(visible = isQuiz) {
                    OutlinedTextField(
                        value = explanation,
                        onValueChange = { if (it.length <= 320) explanation = it },
                        label = { Text(strings.explanationHint) },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("poll_explanation_input")
                    )
                }
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedOptions = mutableListOf<String>()
                    var mappedCorrect: Int? = null
                    options.forEachIndexed { idx, raw ->
                        val cleaned = raw.trim()
                        if (cleaned.isNotEmpty()) {
                            if (isQuiz && idx == correctIndex) {
                                mappedCorrect = trimmedOptions.size
                            }
                            trimmedOptions.add(cleaned)
                        }
                    }
                    val finalCorrect = if (isQuiz) (mappedCorrect ?: 0).coerceIn(0, trimmedOptions.lastIndex) else null
                    onCreate(
                        question.trim(),
                        trimmedOptions,
                        finalCorrect,
                        if (isQuiz) explanation.trim().takeIf { it.isNotEmpty() } else null
                    )
                },
                enabled = isValid,
                modifier = Modifier.testTag("poll_send_button")
            ) {
                Text(strings.sendPoll)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )
}
