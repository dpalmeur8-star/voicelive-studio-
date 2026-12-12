package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.LanguageCatalog
import com.example.domain.model.SupportedLanguage
import com.example.ui.theme.LocalVocaLiveColors
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun LanguagePairBar(
    sourceLanguage: SupportedLanguage,
    targetLanguage: SupportedLanguage,
    onSourceClick: () -> Unit,
    onTargetClick: () -> Unit,
    onSwapClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalVocaLiveColors.current

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            LanguagePill(
                language = sourceLanguage,
                accentColor = extended.sourceAccent,
                onClick = onSourceClick,
                modifier = Modifier
                    .weight(1f)
                    .testTag("source_language_pill")
            )

            IconButton(
                onClick = onSwapClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("swap_languages_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = stringResource(R.string.cd_swap_languages),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp)
                )
            }

            LanguagePill(
                language = targetLanguage,
                accentColor = extended.targetAccent,
                onClick = onTargetClick,
                modifier = Modifier
                    .weight(1f)
                    .testTag("target_language_pill")
            )
        }
    }
}

@Composable
private fun LanguagePill(
    language: SupportedLanguage,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = language.flagEmoji,
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = language.frenchName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(2.dp))
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(18.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguagePickerSheet(
    title: String,
    selectedLanguage: SupportedLanguage,
    onSelect: (SupportedLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    val extended = LocalVocaLiveColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 14.dp)
            )
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(LanguageCatalog.all, key = { it.code }) { language ->
                    val isSelected = language.code == selectedLanguage.code
                    Surface(
                        color = if (isSelected) {
                            extended.sourceContainer.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) extended.sourceAccent else extended.cardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                onSelect(language)
                                onDismiss()
                            }
                            .testTag("language_option_${language.code}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = language.flagEmoji,
                                    style = MaterialTheme.typography.headlineSmall
                                )
                                Column {
                                    Text(
                                        text = language.frenchName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = language.nativeName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = extended.sourceAccent
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LiveAcousticWaveform(
    isListening: Boolean,
    isSpeaking: Boolean,
    rmsNormalized: Float,
    modifier: Modifier = Modifier
) {
    val extended = LocalVocaLiveColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "waveform")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )
    val smoothRms by animateFloatAsState(
        targetValue = when {
            isListening -> rmsNormalized.coerceIn(0.15f, 1f)
            isSpeaking -> 0.65f
            else -> 0.08f
        },
        animationSpec = tween(durationMillis = 110),
        label = "smoothRms"
    )

    val activeColor = when {
        isListening -> extended.sourceAccent
        isSpeaking -> extended.targetAccent
        else -> MaterialTheme.colorScheme.outline
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
    ) {
        val barCount = 28
        val totalWidth = size.width
        val centerY = size.height / 2f
        val barWidth = (totalWidth / (barCount * 1.9f)).coerceIn(4f, 12f)
        val spacing = (totalWidth - barCount * barWidth) / (barCount - 1).coerceAtLeast(1)

        for (i in 0 until barCount) {
            val normIndex = i / (barCount - 1f)
            val envelope = sin(normIndex * PI).toFloat()
            val harmonic = if (isListening || isSpeaking) {
                (sin(phase + i * 0.55f) * 0.5f + 0.5f)
            } else {
                0.25f
            }
            val barHeight = (size.height * (0.14f + 0.82f * smoothRms * envelope * (0.4f + 0.6f * harmonic)))
                .coerceIn(6f, size.height)
            val left = i * (barWidth + spacing)
            val top = centerY - barHeight / 2f

            drawRoundRect(
                color = activeColor.copy(alpha = if (isListening || isSpeaking) 0.9f else 0.4f),
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun LiveMicButton(
    isListening: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalVocaLiveColors.current
    val infiniteTransition = rememberInfiniteTransition(label = "micPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "micPulseScale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(84.dp)
    ) {
        if (isListening) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(extended.sourceAccent.copy(alpha = 0.22f))
            )
        }

        val buttonBrush = if (isListening) {
            Brush.linearGradient(listOf(extended.targetAccent, extended.targetAccent.copy(alpha = 0.85f)))
        } else {
            Brush.linearGradient(listOf(extended.sourceAccent, extended.livePulse))
        }

        Surface(
            shape = CircleShape,
            shadowElevation = if (isListening) 12.dp else 6.dp,
            color = Color.Transparent,
            modifier = Modifier
                .size(66.dp)
                .clip(CircleShape)
                .background(buttonBrush)
                .clickable(onClick = onClick)
                .testTag("live_mic_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = stringResource(
                        if (isListening) R.string.cd_stop_listening else R.string.cd_start_listening
                    ),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
    }
}
