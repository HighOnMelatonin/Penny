package com.penny.later

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.penny.core.Cents
import com.penny.core.LaterPool
import com.penny.eventStore
import kotlinx.coroutines.flow.map

/**
 * Home-screen widget: "Later: $300 left" with −$100 and Undo buttons. Tapping the text opens
 * [LaterDialogActivity] for a custom amount or a reset.
 *
 * The content is always computed from the event log, so after a reboot the widget shows the
 * right number as soon as the system asks it to redraw.
 */
class LaterWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = context.eventStore
        val initial = store.current().laterPool()
        provideContent {
            val poolFlow = remember { store.projection.map { it.laterPool() } }
            val pool by poolFlow.collectAsState(initial)
            GlanceTheme {
                LaterWidgetContent(pool)
            }
        }
    }
}

@Composable
private fun LaterWidgetContent(pool: LaterPool) {
    val remaining = pool.remaining
    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(16.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (remaining == null) "Later: tap to start" else "Later: ${remaining.format()} left",
            style = TextStyle(
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = if (remaining?.isNegative == true) GlanceTheme.colors.error else GlanceTheme.colors.onSurface,
            ),
            maxLines = 1,
            modifier = GlanceModifier
                .defaultWeight()
                .clickable(actionStartActivity<LaterDialogActivity>()),
        )
        if (remaining != null) {
            Spacer(GlanceModifier.width(8.dp))
            Button(text = "−$100", onClick = actionRunCallback<WithdrawHundredAction>())
            Spacer(GlanceModifier.width(6.dp))
            Button(text = "Undo", onClick = actionRunCallback<UndoAction>())
        }
    }
}

/** −$100 button. Must stay a class with a no-arg constructor: Glance creates it by reflection. */
class WithdrawHundredAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        LaterActions.withdraw(context, Cents.ofDollars(100))
    }
}

/** Undo button: cancels the most recent later-pool action. */
class UndoAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        LaterActions.undo(context)
    }
}

class LaterWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LaterWidget()
}
