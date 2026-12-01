package com.ankiwear.wear.tile

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material.ChipColors
import androidx.wear.protolayout.material.Colors
import androidx.wear.protolayout.material.CompactChip
import androidx.wear.protolayout.material.Text
import androidx.wear.protolayout.material.Typography
import androidx.wear.protolayout.material.layouts.PrimaryLayout
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.ankiwear.wear.AnkiWearApp
import com.ankiwear.wear.MainActivity
import com.ankiwear.wear.data.settings.WearSettings
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future

/**
 * Энергоэффективная плитка Wear OS:
 * читает ТОЛЬКО лёгкий DataStore (без открытия Room DB),
 * показывает остаток карточек на сегодня и открывает повторение в одно нажатие.
 */
class AnkiTileService : TileService() {

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onTileRequest(
        requestParams: RequestBuilders.TileRequest
    ): ListenableFuture<TileBuilders.Tile> = tileScope.future {
        val app = application as AnkiWearApp
        val settings = app.settingsRepository.getSnapshot()
        val root = buildTileLayout(requestParams, settings)

        TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(root))
            .build()
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest
    ): ListenableFuture<ResourceBuilders.Resources> = tileScope.future {
        ResourceBuilders.Resources.Builder()
            .setVersion(RESOURCES_VERSION)
            .build()
    }

    private fun buildTileLayout(
        requestParams: RequestBuilders.TileRequest,
        settings: WearSettings
    ): LayoutElementBuilders.LayoutElement {
        val deviceParams = requestParams.deviceConfiguration
        val colors = Colors(
            /* primary = */ 0xFFA8C7FA.toInt(),
            /* onPrimary = */ 0xFF062E6F.toInt(),
            /* surface = */ 0xFF1F2329.toInt(),
            /* onSurface = */ 0xFFE3E3E3.toInt()
        )

        val due = settings.cachedTotalDue
        val reviewed = settings.todayReviewed
        val goal = settings.dailyGoal

        val bigNumber = if (due > 0) "$due" else "✓"
        val subtitle = if (due > 0) {
            "к повторению · $reviewed/$goal"
        } else {
            "Все повторено · $reviewed/$goal"
        }

        val launchActivity = ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName(MainActivity::class.java.name)
                    .build()
            )
            .build()

        val clickable = ModifiersBuilders.Clickable.Builder()
            .setId("open_ankiwear")
            .setOnClick(launchActivity)
            .build()

        val centerContent = LayoutElementBuilders.Column.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(
                Text.Builder(this, bigNumber)
                    .setTypography(Typography.TYPOGRAPHY_DISPLAY1)
                    .setColor(argb(if (due > 0) 0xFFA8C7FA.toInt() else 0xFF81C995.toInt()))
                    .build()
            )
            .addContent(
                LayoutElementBuilders.Spacer.Builder().setHeight(dp(4f)).build()
            )
            .addContent(
                Text.Builder(this, subtitle)
                    .setTypography(Typography.TYPOGRAPHY_CAPTION1)
                    .setColor(argb(0xFFB0BEC5.toInt()))
                    .setMaxLines(1)
                    .build()
            )
            .build()

        return PrimaryLayout.Builder(deviceParams)
            .setResponsiveContentInsetEnabled(true)
            .setPrimaryLabelTextContent(
                Text.Builder(this, "AnkiWear")
                    .setTypography(Typography.TYPOGRAPHY_TITLE3)
                    .setColor(argb(0xFFE6F1F8.toInt()))
                    .build()
            )
            .setContent(centerContent)
            .setPrimaryChipContent(
                CompactChip.Builder(this, if (due > 0) "Учить" else "Открыть", clickable, deviceParams)
                    .setChipColors(ChipColors.primaryChipColors(colors))
                    .build()
            )
            .build()
    }

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val RESOURCES_VERSION = "1"
    }
}
