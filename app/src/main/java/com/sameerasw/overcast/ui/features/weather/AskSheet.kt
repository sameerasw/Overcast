package com.sameerasw.overcast.ui.features.weather

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.repgem.pixelglow.PixelGlowShape
import com.repgem.pixelglow.pixelGlowLoading
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.core.sheets.OvercastBottomSheet
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.ai.AiException
import com.sameerasw.overcast.weather.ai.AiTurn
import com.sameerasw.overcast.weather.ai.AskOvercast
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val EXAMPLES = listOf(R.string.ask_example_umbrella, R.string.ask_example_wear, R.string.ask_example_outside)

@Composable
internal fun AskSheet(snapshot: WeatherSnapshot, units: WeatherUnits, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val turns = remember { mutableStateListOf<AiTurn>() }
    val list = rememberLazyListState()
    var question by remember { mutableStateOf("") }
    var asking by remember { mutableStateOf(false) }
    var revealed by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<AiException?>(null) }

    fun ask(text: String) {
        val asked = text.trim()
        if (asked.isEmpty() || asking) return
        HapticUtil.performVirtualKeyHaptic(view)
        question = ""
        error = null
        asking = true
        turns += AiTurn(asked, fromUser = true)
        scope.launch {
            try {
                val guidance = guidanceFacts(context, snapshot, units, System.currentTimeMillis())
                val answer = AskOvercast.ask(context, snapshot, units, guidance, turns.toList())
                turns += AiTurn(answer, fromUser = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e as? AiException ?: AiException(AiException.Reason.BAD_RESPONSE, e.message)
                turns.removeAt(turns.lastIndex)
                if (question.isEmpty()) question = asked
            } finally {
                asking = false
            }
        }
    }

    LaunchedEffect(turns.size, asking, error) {
        val last = list.layoutInfo.totalItemsCount - 1
        if (last >= 0) list.animateScrollToItem(last)
    }

    OvercastBottomSheet(
        onDismissRequest = onDismiss,
        contentModifier = Modifier.pixelGlowLoading(
            isActive = asking,
            shape = PixelGlowShape.Custom(BottomSheetDefaults.ExpandedShape),
            darkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f,
        ),
    ) {
        Text(
            stringResource(R.string.ask_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        LazyColumn(
            state = list,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .animateContentSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(turns, key = { index, _ -> index }) { index, turn ->
                TurnBubble(turn, animate = index >= revealed, onRevealed = { revealed = maxOf(revealed, index + 1) }, modifier = Modifier.animateItem())
            }
            if (asking) {
                item(key = "thinking") { ThinkingIndicator(Modifier.animateItem()) }
            }
            error?.let {
                item(key = "error") {
                    Text(
                        aiErrorText(it),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.animateItem().padding(horizontal = 8.dp),
                    )
                }
            }
            if (turns.isEmpty()) {
                items(EXAMPLES, key = { "example-$it" }) { example ->
                    val text = stringResource(example)
                    ExampleQuestion(text, onClick = { ask(text) }, modifier = Modifier.animateItem())
                }
            }
        }
        OutlinedTextField(
            value = question,
            onValueChange = { question = it.take(AskOvercast.MAX_QUESTION_LENGTH) },
            placeholder = { Text(stringResource(R.string.ask_placeholder)) },
            trailingIcon = {
                FilledIconButton(
                    onClick = { ask(question) },
                    enabled = question.isNotBlank() && !asking,
                    modifier = Modifier.padding(end = 4.dp),
                ) {
                    Icon(painterResource(R.drawable.rounded_keyboard_arrow_up_24), contentDescription = stringResource(R.string.ask_send))
                }
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { ask(question) }),
            maxLines = 4,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        AnimatedVisibility(visible = turns.any { !it.fromUser }) {
            Text(
                stringResource(R.string.ask_disclaimer),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ExampleQuestion(text: String, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceBright,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(24.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp))
    }
}

@Composable
private fun TurnBubble(turn: AiTurn, animate: Boolean, onRevealed: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth(), horizontalAlignment = if (turn.fromUser) Alignment.End else Alignment.Start) {
        Surface(
            color = if (turn.fromUser) colors.primaryContainer else colors.surfaceBright,
            contentColor = if (turn.fromUser) colors.onPrimaryContainer else colors.onSurface,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.widthIn(max = 480.dp),
        ) {
            Box(Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                if (turn.fromUser) {
                    Text(turn.text, style = MaterialTheme.typography.bodyLarge)
                } else {
                    RevealingText(remember(turn) { adviceLines(turn.text) }, animate, onRevealed)
                }
            }
        }
    }
}
