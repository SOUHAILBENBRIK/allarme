package com.allarme.app.mission

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.TextUnit
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

data class MathProblem(val text: String, val answer: Int)

/** Randomized multi-step arithmetic, always with a positive integer answer. */
object MathGenerator {
    fun generate(random: Random = Random.Default): MathProblem = when (random.nextInt(4)) {
        0 -> {
            val a = random.nextInt(6, 20)
            val b = random.nextInt(3, 10)
            val c = random.nextInt(10, 100)
            MathProblem("($a × $b) + $c", a * b + c)
        }
        1 -> {
            val a = random.nextInt(8, 20)
            val b = random.nextInt(4, 10)
            val c = random.nextInt(5, a * b)
            MathProblem("($a × $b) − $c", a * b - c)
        }
        2 -> {
            val a = random.nextInt(2, 16)
            val b = random.nextInt(2, 16)
            val c = random.nextInt(3, 10)
            MathProblem("($a + $b) × $c", (a + b) * c)
        }
        else -> {
            val a = random.nextInt(100, 500)
            val b = random.nextInt(100, 500)
            val c = random.nextInt(10, 100)
            MathProblem("$a + $b − $c", a + b - c)
        }
    }
}

@Composable
fun MathMissionView(
    problemCount: Int,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = problemCount.coerceAtLeast(1)
    var solved by remember { mutableIntStateOf(0) }
    var problem by remember { mutableStateOf(MathGenerator.generate()) }
    var input by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            "Problem ${minOf(solved + 1, total)} of $total",
            style = MaterialTheme.typography.titleMedium,
        )
        LinearProgressIndicator(
            progress = { solved / total.toFloat() },
            modifier = Modifier.fillMaxWidth().height(8.dp),
        )
        AutoFitText(
            text = "${problem.text} = ?",
            maxFontSize = 40.sp,
            modifier = Modifier.fillMaxWidth(),
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth().height(72.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = when {
                        wrong -> "Wrong — try again"
                        input.isEmpty() -> "—"
                        else -> input
                    },
                    fontSize = if (wrong) 22.sp else 36.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (wrong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        NumericKeypad(
            onDigit = { digit ->
                if (input.length < 6) input += digit
                wrong = false
            },
            onClear = {
                input = ""
                wrong = false
            },
            onSubmit = {
                if (finished || input.isEmpty()) return@NumericKeypad
                if (input.toIntOrNull() == problem.answer) {
                    solved += 1
                    input = ""
                    if (solved >= total) {
                        finished = true
                        onCompleted()
                    } else {
                        problem = MathGenerator.generate()
                    }
                } else {
                    wrong = true
                    input = ""
                }
            },
        )
    }
}

/** One line of text that shrinks its font until it fits the width, instead of wrapping. */
@Composable
private fun AutoFitText(text: String, maxFontSize: TextUnit, modifier: Modifier = Modifier) {
    var fontSize by remember(text) { mutableStateOf(maxFontSize) }
    var ready by remember(text) { mutableStateOf(false) }
    Text(
        text = text,
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        modifier = modifier.drawWithContent { if (ready) drawContent() },
        onTextLayout = { result ->
            if (result.didOverflowWidth && fontSize.value > 14f) {
                fontSize = (fontSize.value * 0.9f).sp
            } else {
                ready = true
            }
        },
    )
}

/** Large in-app keypad so the soft keyboard is never needed inside Lock Task Mode. */
@Composable
fun NumericKeypad(
    onDigit: (Char) -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyHeight = 68.dp
    val shape = RoundedCornerShape(18.dp)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("123", "456", "789").forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { digit ->
                    FilledTonalButton(
                        onClick = { onDigit(digit) },
                        shape = shape,
                        modifier = Modifier.weight(1f).height(keyHeight),
                    ) { Text(digit.toString(), fontSize = 28.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onClear,
                shape = shape,
                modifier = Modifier.weight(1f).height(keyHeight),
            ) { Text("Clear", fontSize = 18.sp) }
            FilledTonalButton(
                onClick = { onDigit('0') },
                shape = shape,
                modifier = Modifier.weight(1f).height(keyHeight),
            ) { Text("0", fontSize = 28.sp, fontWeight = FontWeight.Bold) }
            Button(
                onClick = onSubmit,
                shape = shape,
                modifier = Modifier.weight(1f).height(keyHeight),
            ) { Icon(Icons.Filled.Check, contentDescription = "Submit", modifier = Modifier.size(34.dp)) }
        }
    }
}
