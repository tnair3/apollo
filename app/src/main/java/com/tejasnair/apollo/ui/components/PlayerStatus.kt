package com.tejasnair.apollo.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.tejasnair.apollo.R
import com.tejasnair.apollo.data.model.ClockFormat
import com.tejasnair.apollo.ui.theme.LocalAppearance
import java.util.Calendar

private data class ClockTime(val hour: Int, val minute: Int)

private data class Battery(val percent: Int, val isPluggedIn: Boolean)

private fun timeNow(): ClockTime =
    Calendar.getInstance().let { ClockTime(it.get(Calendar.HOUR_OF_DAY), it.get(Calendar.MINUTE)) }

private fun batteryFrom(intent: Intent): Battery? = batteryPercent(
    level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
    scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
)?.let { Battery(it, isPluggedIn = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) }

/** The battery as a percentage, or null if Android has not said how full it is. */
internal fun batteryPercent(level: Int, scale: Int): Int? =
    if (level < 0 || scale <= 0) null else (level * 100 / scale).coerceIn(0, 100)

/** Such as "14:05", or "2:05 pm" with a 12-hour clock. [hour] is from 0 to 23. */
internal fun clockText(hour: Int, minute: Int, format: ClockFormat): String {
    val minutes = minute.toString().padStart(2, '0')
    return when (format) {
        ClockFormat.HOURS_24 -> "${hour.toString().padStart(2, '0')}:$minutes"
        ClockFormat.HOURS_12 -> "${if (hour % 12 == 0) 12 else hour % 12}:$minutes ${if (hour < 12) "am" else "pm"}"
    }
}

/** The time and battery in a pill, as the player hides Android's own. It only listens for changes while it is on screen. */
@Composable
internal fun PlayerStatus(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var time by remember { mutableStateOf(timeNow()) }
    var battery by remember { mutableStateOf<Battery?>(null) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                time = timeNow()
                if (intent.action == Intent.ACTION_BATTERY_CHANGED) battery = batteryFrom(intent)
            }
        }
        val changes = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK) // Once a minute
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED) // Android also sends the latest one straight away
        }
        ContextCompat.registerReceiver(context, receiver, changes, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }

    val clock = clockText(time.hour, time.minute, LocalAppearance.current.clockFormat)
    val shownBattery = battery
    val isPluggedIn = shownBattery?.isPluggedIn == true
    val spoken = listOfNotNull(
        clock,
        shownBattery?.let { "battery ${it.percent}%" },
        if (isPluggedIn) "plugged in" else null
    ).joinToString()

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)) // Like the round buttons beside it
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .clearAndSetSemantics { contentDescription = spoken }
    ) {
        Text(
            text = if (shownBattery == null) clock else "$clock • ${shownBattery.percent}%",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 14.sp),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1
        )
        if (isPluggedIn) {
            Icon(
                painter = painterResource(R.drawable.charging),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(14.dp)
            )
        }
    }
}
