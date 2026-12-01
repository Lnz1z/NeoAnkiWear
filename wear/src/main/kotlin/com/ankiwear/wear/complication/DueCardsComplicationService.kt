package com.ankiwear.wear.complication

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.ankiwear.wear.AnkiWearApp
import com.ankiwear.wear.MainActivity
import com.ankiwear.wear.R

/**
 * Компликация для циферблата Galaxy Watch 6:
 * показывает сколько карточек Anki осталось повторить сегодня (SHORT_TEXT или RANGED_VALUE).
 * Обновляется только по событиям (UPDATE_PERIOD_SECONDS = 0) — не расходует батарею.
 */
class DueCardsComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? = when (type) {
        ComplicationType.SHORT_TEXT -> buildShortText(due = 18, tapAction = null)
        ComplicationType.RANGED_VALUE -> buildRanged(reviewed = 12, goal = 30, tapAction = null)
        else -> null
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val app = application as AnkiWearApp
        val settings = app.settingsRepository.getSnapshot()
        val tapAction = createLaunchPendingIntent()

        return when (request.complicationType) {
            ComplicationType.SHORT_TEXT -> buildShortText(settings.cachedTotalDue, tapAction)
            ComplicationType.RANGED_VALUE -> buildRanged(
                reviewed = settings.todayReviewed,
                goal = settings.dailyGoal,
                tapAction = tapAction
            )
            else -> null
        }
    }

    private fun buildShortText(due: Int, tapAction: PendingIntent?): ShortTextComplicationData {
        val text = if (due > 0) due.toString() else "✓"
        val icon = MonochromaticImage.Builder(
            Icon.createWithResource(this, R.drawable.ic_anki_tile)
        ).build()

        return ShortTextComplicationData.Builder(
            text = PlainComplicationText.Builder(text).build(),
            contentDescription = PlainComplicationText.Builder("Карточек Anki: $due").build()
        )
            .setTitle(PlainComplicationText.Builder("Anki").build())
            .setMonochromaticImage(icon)
            .setTapAction(tapAction)
            .build()
    }

    private fun buildRanged(
        reviewed: Int,
        goal: Int,
        tapAction: PendingIntent?
    ): RangedValueComplicationData {
        val safeGoal = goal.coerceAtLeast(1).toFloat()
        val value = reviewed.toFloat().coerceIn(0f, safeGoal)
        val icon = MonochromaticImage.Builder(
            Icon.createWithResource(this, R.drawable.ic_anki_tile)
        ).build()

        return RangedValueComplicationData.Builder(
            value = value,
            min = 0f,
            max = safeGoal,
            contentDescription = PlainComplicationText.Builder("Повторено $reviewed из $goal").build()
        )
            .setText(PlainComplicationText.Builder("$reviewed/$goal").build())
            .setTitle(PlainComplicationText.Builder("Anki").build())
            .setMonochromaticImage(icon)
            .setTapAction(tapAction)
            .build()
    }

    private fun createLaunchPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            1001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
