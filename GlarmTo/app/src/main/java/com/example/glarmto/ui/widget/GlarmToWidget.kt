package com.example.glarmto.ui.widget

import android.app.Application
import android.content.Context
import com.example.glarmto.R
import com.example.glarmto.data.util.ResourceTexts
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.action.actionStartActivity
import com.example.glarmto.GlarmToApplication
import com.example.glarmto.MainActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider

/**
 * Home-screen widget: today's sets, calories, water and streak for the logged-in user.
 * Refreshed when the app goes to the background (MainActivity.onStop) and hourly by the system,
 * so a new day shows up without opening the app. Tapping it opens the app.
 */
class GlarmToWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Looked up here (not in the composable) so it follows the language picked in the app.
        val app = context.applicationContext as Application
        val texts = ResourceTexts(app)
        val title = texts.get(R.string.widget_title)
        val summary = (app as? GlarmToApplication)?.repository?.getTodaySummary()
        val lines = if (summary == null) {
            listOf(texts.get(R.string.widget_subtitle))
        } else {
            listOf(
                texts.get(R.string.f_widget_sets_streak, summary.sets, summary.streakDays),
                texts.get(R.string.f_widget_kcal, summary.caloriesEaten, summary.calorieGoal),
                texts.get(R.string.f_widget_water, summary.waterMl, summary.waterGoalMl)
            )
        }
        provideContent {
            WidgetContent(title, lines)
        }
    }

    @Composable
    private fun WidgetContent(title: String, lines: List<String>) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(Color(0xFF1E1E1E))
                .padding(16.dp)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = TextStyle(
                    color = ColorProvider(Color(0xFFE53935)),
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
            )
            Spacer(modifier = GlanceModifier.height(8.dp))
            lines.forEach { line ->
                Text(
                    text = line,
                    style = TextStyle(
                        color = ColorProvider(Color.White),
                        fontSize = 14.sp
                    )
                )
            }
        }
    }
}
