package com.vangeaux.lagrange

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
internal fun EpubTtsControls(
    settings: EpubTtsSettings,
    isPlaying: Boolean,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    voiceLanguageTag: String? = null,
    voices: List<EpubTtsVoice> = emptyList(),
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSettingsChange: (EpubTtsSettings) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** A PDF has no image descriptions to read, so its settings leave those options out. */
    forPdf: Boolean = false
) {
    var settingsVisible by remember { mutableStateOf(false) }
    val settingsDescription = stringResource(R.string.tts_settings_cd)
    Box(modifier = modifier.fillMaxWidth()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .testTag("epub-tts-controls-panel"),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            border = epubReaderOledPanelBorder()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.tts_controls_title),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    style = MaterialTheme.typography.labelLarge
                )
                IconButton(
                    onClick = { settingsVisible = true },
                    modifier = Modifier
                        .testTag("epub-tts-settings")
                        .semantics { contentDescription = settingsDescription }
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null)
                }
                IconButton(onClick = onPrevious, enabled = canGoPrevious) {
                    Icon(
                        Icons.Default.SkipPrevious,
                        contentDescription = stringResource(R.string.tts_previous_sentence_cd)
                    )
                }
                IconButton(
                    onClick = onPlayPause,
                    modifier = Modifier.testTag("epub-tts-play-pause")
                ) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) {
                            stringResource(R.string.tts_pause_cd)
                        } else {
                            stringResource(R.string.tts_play_cd)
                        }
                    )
                }
                IconButton(onClick = onNext, enabled = canGoNext) {
                    Icon(
                        Icons.Default.SkipNext,
                        contentDescription = stringResource(R.string.tts_next_sentence_cd)
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.testTag("epub-tts-close")) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(R.string.tts_close_cd)
                    )
                }
            }
        }
        if (settingsVisible) {
            EpubTtsSettingsDialog(
                settings = settings,
                voiceLanguageTag = voiceLanguageTag,
                voices = voices,
                onApply = onSettingsChange,
                onDismiss = { settingsVisible = false },
                forPdf = forPdf
            )
        }
    }
}

@Composable
private fun EpubTtsSettingsDialog(
    settings: EpubTtsSettings,
    voiceLanguageTag: String?,
    voices: List<EpubTtsVoice>,
    onApply: (EpubTtsSettings) -> Unit,
    onDismiss: () -> Unit,
    forPdf: Boolean = false
) {
    val normalized = settings.normalized()
    var speedText by remember {
        mutableStateOf(formatEpubTtsRate(normalized.speed))
    }
    var pitchText by remember {
        mutableStateOf(formatEpubTtsRate(normalized.pitch))
    }
    var customPausesEnabled by remember {
        mutableStateOf(normalized.pauses.enabled)
    }
    var showBookTitleOnLockScreen by remember {
        mutableStateOf(normalized.showBookTitleOnLockScreen)
    }
    var voiceDialogVisible by remember { mutableStateOf(false) }
    var readImageDescriptions by remember {
        mutableStateOf(normalized.images.readDescriptions)
    }
    var readImageResourceNames by remember {
        mutableStateOf(normalized.images.readResourceNames)
    }
    var commaText by remember {
        mutableStateOf(normalized.pauses.commaMillis.toString())
    }
    var semicolonText by remember {
        mutableStateOf(normalized.pauses.semicolonMillis.toString())
    }
    var colonText by remember {
        mutableStateOf(normalized.pauses.colonMillis.toString())
    }
    var emDashText by remember {
        mutableStateOf(normalized.pauses.emDashMillis.toString())
    }
    var ellipsisText by remember {
        mutableStateOf(normalized.pauses.ellipsisMillis.toString())
    }
    var parenthesesText by remember {
        mutableStateOf(normalized.pauses.parenthesesMillis.toString())
    }
    var showValidationErrors by remember { mutableStateOf(false) }

    val parsedSpeed = parseEpubTtsRate(speedText)
    val parsedPitch = parseEpubTtsRate(pitchText)
    val parsedComma = parseEpubTtsPauseMillis(commaText)
    val parsedSemicolon = parseEpubTtsPauseMillis(semicolonText)
    val parsedColon = parseEpubTtsPauseMillis(colonText)
    val parsedEmDash = parseEpubTtsPauseMillis(emDashText)
    val parsedEllipsis = parseEpubTtsPauseMillis(ellipsisText)
    val parsedParentheses = parseEpubTtsPauseMillis(parenthesesText)
    val localContext = LocalContext.current

    fun applyImmediateRate(speed: Float? = null, pitch: Float? = null) {
        speed?.let { speedText = formatEpubTtsRate(it) }
        pitch?.let { pitchText = formatEpubTtsRate(it) }
        onApply(normalized.copy(speed = speed ?: normalized.speed, pitch = pitch ?: normalized.pitch))
    }

    AlertDialog(
        modifier = Modifier.testTag("epub-tts-settings-dialog"),
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = { Text(stringResource(R.string.tts_settings_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PlaybackRateAdjustmentSetting(
                    title = stringResource(R.string.tts_speed),
                    value = normalized.speed,
                    minHundredths = EPUB_TTS_RATE_MIN_HUNDREDTHS,
                    maxHundredths = EPUB_TTS_RATE_MAX_HUNDREDTHS,
                    rateDescription = stringResource(R.string.tts_speed_description),
                    onValueChange = { applyImmediateRate(speed = it) }
                )
                PlaybackRateAdjustmentSetting(
                    title = stringResource(R.string.tts_pitch),
                    value = normalized.pitch,
                    minHundredths = EPUB_TTS_RATE_MIN_HUNDREDTHS,
                    maxHundredths = EPUB_TTS_RATE_MAX_HUNDREDTHS,
                    rateDescription = stringResource(R.string.tts_pitch_description),
                    onValueChange = { applyImmediateRate(pitch = it) }
                )
                HorizontalDivider()
                Text(stringResource(R.string.tts_voice_section), style = MaterialTheme.typography.titleSmall)
                val selectedVoiceId = voiceLanguageTag?.let(normalized.voiceIds::get)
                val selectedVoice = voices.firstOrNull { it.id == selectedVoiceId }
                TextButton(
                    onClick = { voiceDialogVisible = true },
                    enabled = voices.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("epub-tts-voice-selector")
                ) {
                    Text(
                        when {
                            selectedVoice != null -> selectedVoice.displayName(localContext)
                            voices.isNotEmpty() -> stringResource(R.string.tts_default_android_voice)
                            else -> stringResource(R.string.tts_no_compatible_voices)
                        }
                    )
                }
                Text(
                    stringResource(
                        if (forPdf) {
                            R.string.tts_voices_filtered_hint_pdf
                        } else {
                            R.string.tts_voices_filtered_hint
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
                HorizontalDivider()
                Text(
                    stringResource(R.string.tts_apply_immediately_hint),
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    stringResource(R.string.tts_punctuation_pauses),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.tts_use_custom_pauses),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Switch(
                        checked = customPausesEnabled,
                        onCheckedChange = { customPausesEnabled = it },
                        modifier = Modifier.testTag("tts-custom-pauses")
                    )
                }
                if (customPausesEnabled) {
                    Text(
                        stringResource(R.string.tts_pauses_hint),
                        style = MaterialTheme.typography.bodySmall
                    )
                    TtsPauseSetting(
                        label = stringResource(R.string.tts_pause_comma),
                        value = commaText,
                        isError = showValidationErrors && parsedComma == null,
                        enabled = true,
                        onValueChange = { commaText = it },
                        supportingText = stringResource(R.string.tts_pause_zero_hint)
                    )
                    TtsPauseSetting(
                        label = stringResource(R.string.tts_pause_semicolon),
                        value = semicolonText,
                        isError = showValidationErrors && parsedSemicolon == null,
                        enabled = true,
                        onValueChange = { semicolonText = it }
                    )
                    TtsPauseSetting(
                        label = stringResource(R.string.tts_pause_colon),
                        value = colonText,
                        isError = showValidationErrors && parsedColon == null,
                        enabled = true,
                        onValueChange = { colonText = it }
                    )
                    TtsPauseSetting(
                        label = stringResource(R.string.tts_pause_em_dash),
                        value = emDashText,
                        isError = showValidationErrors && parsedEmDash == null,
                        enabled = true,
                        onValueChange = { emDashText = it }
                    )
                    TtsPauseSetting(
                        label = stringResource(R.string.tts_pause_ellipsis),
                        value = ellipsisText,
                        isError = showValidationErrors && parsedEllipsis == null,
                        enabled = true,
                        onValueChange = { ellipsisText = it }
                    )
                    Text(
                        stringResource(R.string.tts_pause_grouping_hint),
                        style = MaterialTheme.typography.bodySmall
                    )
                    TtsPauseSetting(
                        label = stringResource(R.string.tts_pause_grouping),
                        value = parenthesesText,
                        isError = showValidationErrors && parsedParentheses == null,
                        enabled = true,
                        onValueChange = { parenthesesText = it }
                    )
                }
                HorizontalDivider()
                if (!forPdf) {
                    Text(
                        stringResource(R.string.tts_images_section),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.tts_read_image_descriptions),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Switch(
                            checked = readImageDescriptions,
                            onCheckedChange = { readImageDescriptions = it },
                            modifier = Modifier.testTag("tts-read-image-descriptions")
                        )
                    }
                    Text(
                        stringResource(R.string.tts_read_image_descriptions_hint),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.tts_read_image_resource_names),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Switch(
                            checked = readImageResourceNames,
                            onCheckedChange = { readImageResourceNames = it },
                            modifier = Modifier.testTag("tts-read-image-resource-names")
                        )
                    }
                    Text(
                        stringResource(R.string.tts_read_image_resource_names_hint),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    stringResource(R.string.tts_lockscreen_privacy),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.tts_show_book_title_lockscreen),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Switch(
                        checked = showBookTitleOnLockScreen,
                        onCheckedChange = { showBookTitleOnLockScreen = it }
                    )
                }
                Text(
                    stringResource(R.string.tts_show_book_title_hint),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val invalidPauses = customPausesEnabled && (
                        parsedComma == null || parsedSemicolon == null || parsedColon == null ||
                            parsedEmDash == null || parsedEllipsis == null ||
                            parsedParentheses == null
                        )
                    if (parsedSpeed == null || parsedPitch == null || invalidPauses
                    ) {
                        showValidationErrors = true
                    } else {
                        onApply(
                            EpubTtsSettings(
                                speed = parsedSpeed,
                                pitch = parsedPitch,
                                pauses = EpubTtsPauseSettings(
                                    enabled = customPausesEnabled,
                                    commaMillis = parsedComma ?: normalized.pauses.commaMillis,
                                    semicolonMillis = parsedSemicolon
                                        ?: normalized.pauses.semicolonMillis,
                                    colonMillis = parsedColon ?: normalized.pauses.colonMillis,
                                    emDashMillis = parsedEmDash ?: normalized.pauses.emDashMillis,
                                    ellipsisMillis = parsedEllipsis
                                        ?: normalized.pauses.ellipsisMillis,
                                    parenthesesMillis = parsedParentheses
                                        ?: normalized.pauses.parenthesesMillis
                                ),
                                images = EpubTtsImageSettings(
                                    readDescriptions = readImageDescriptions,
                                    readResourceNames = readImageResourceNames
                                ),
                                showBookTitleOnLockScreen = showBookTitleOnLockScreen,
                                voiceIds = normalized.voiceIds
                            )
                        )
                        onDismiss()
                    }
                }
            ) { Text(stringResource(R.string.tts_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        }
    )
    if (voiceDialogVisible) {
        AlertDialog(
            modifier = Modifier.testTag("epub-tts-voice-dialog"),
            onDismissRequest = { voiceDialogVisible = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text(stringResource(R.string.tts_voice_dialog_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(
                        onClick = {
                            onApply(normalized.copy(voiceIds = voiceLanguageTag?.let {
                                normalized.voiceIds - it
                            } ?: normalized.voiceIds))
                            voiceDialogVisible = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.tts_default_android_voice)) }
                    voices.forEach { voice ->
                        TextButton(
                            onClick = {
                                onApply(normalized.copy(voiceIds = voiceLanguageTag?.let {
                                    normalized.voiceIds + (it to voice.id)
                                } ?: normalized.voiceIds))
                                voiceDialogVisible = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(voice.displayName(localContext)) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { voiceDialogVisible = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

internal fun EpubTtsVoice.displayName(context: Context): String = buildString {
    val displayLocale = context.resources.configuration.locales[0]
    val localeName = Locale.forLanguageTag(languageTag)
        .getDisplayName(displayLocale)
        .takeIf(String::isNotBlank)
        ?: languageTag
    append(localeName)
    append(" · ")
    append(
        context.getString(
            if (requiresNetwork) R.string.tts_voice_network else R.string.tts_voice_local
        )
    )
    append(" · ")
    append(quality.lowercase().replaceFirstChar(Char::uppercase))
    append(" · ")
    append(voiceVariantLabel(context))
}

private fun EpubTtsVoice.voiceVariantLabel(context: Context): String {
    val normalizedId = id.lowercase(Locale.ROOT)
    val variantStart = normalizedId.indexOf("-x-")
    val variantEnd = listOf("-local", "-network")
        .mapNotNull { suffix -> normalizedId.indexOf(suffix, variantStart + 3).takeIf { it >= 0 } }
        .minOrNull()
    if (variantStart >= 0 && variantEnd != null && variantEnd > variantStart + 3) {
        return context.getString(
            R.string.tts_voice_variant,
            id.substring(variantStart + 3, variantEnd).uppercase(Locale.ROOT)
        )
    }
    return context.getString(R.string.tts_voice_name, id.substringAfterLast('-').ifBlank { id })
}

@Composable
private fun TtsPauseSetting(
    label: String,
    value: String,
    isError: Boolean,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    supportingText: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        suffix = { Text(stringResource(R.string.tts_pause_unit)) },
        singleLine = true,
        enabled = enabled,
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        supportingText = {
            Text(
                when {
                    isError -> stringResource(R.string.tts_pause_range_error)
                    supportingText != null -> supportingText
                    else -> stringResource(R.string.tts_pause_range)
                }
            )
        }
    )
}

internal fun formatEpubTtsPlaybackSpeed(speed: Float): String = formatEpubTtsRate(speed)

internal fun formatEpubTtsRate(value: Float): String =
    formatEditablePlaybackRate(value)

internal enum class EpubListenChoice {
    PUBLISHER_NARRATION,
    TTS_FROM_HERE,
    TTS_KEEP_LISTENING
}

internal fun epubListenChoices(
    hasPublisherNarration: Boolean,
    hasTextToSpeech: Boolean,
    canKeepListening: Boolean
): List<EpubListenChoice> = buildList {
    if (hasPublisherNarration) add(EpubListenChoice.PUBLISHER_NARRATION)
    if (hasTextToSpeech) add(EpubListenChoice.TTS_FROM_HERE)
    if (hasTextToSpeech && canKeepListening) add(EpubListenChoice.TTS_KEEP_LISTENING)
}
