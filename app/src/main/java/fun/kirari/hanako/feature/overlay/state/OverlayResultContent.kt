package `fun`.kirari.hanako.feature.overlay.state

import `fun`.kirari.hanako.core.model.latestAnswerText

internal fun OverlayUiState.currentAnswerText(): String =
    if (working && !sendingFollowUp) liveAnswerText
    else result?.latestAnswerText().orEmpty().ifBlank { result?.automationAction?.text.orEmpty() }

/** An empty running task has only the animated controls, never an empty answer card. */
internal fun OverlayUiState.hasAnswerBubbleContent(): Boolean =
    if (waitingForScreenshotAnswer) !error.isNullOrBlank()
    else !result?.typedQuestion.isNullOrBlank() || currentAnswerText().isNotBlank() ||
        !error.isNullOrBlank() || result?.followUpTurns?.isNotEmpty() == true

internal fun OverlayUiState.isSelectingRegion(): Boolean =
    sheetVisible && !settingsMenuVisible && !capturing && sheetMode == OverlaySheetMode.CROP && screenshot != null
