package com.darkvoidz.tunetable.visualiser

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkvoidz.tunetable.R
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** How the lock screen's visualiser shows the time. */
enum class LockClockStyle(val id: String, @param:StringRes val nameRes: Int) {
    CLASSIC("classic", R.string.lock_clock_classic),
    BIG("big", R.string.lock_clock_big),
    STACKED("stacked", R.string.lock_clock_stacked),
    CORNER("corner", R.string.lock_clock_corner),
    WORDS("words", R.string.lock_clock_words),
    FROSTED("frosted", R.string.lock_clock_frosted),
    OFF("off", R.string.lock_clock_off),
    ;

    companion object {
        /** The saved choice; nothing saved means Big in Minimal and Classic elsewhere. */
        fun of(id: String, minimal: Boolean): LockClockStyle =
            entries.firstOrNull { it.id == id } ?: if (minimal) BIG else CLASSIC
    }
}

private val NUMBERS = listOf(
    "twelve", "one", "two", "three", "four", "five", "six",
    "seven", "eight", "nine", "ten", "eleven",
)

/**
 * The time in words, to the nearest five minutes: "twenty-five to eight",
 * "quarter past three", "nine o'clock". English only; see [LockClock].
 */
fun timeInWords(hour24: Int, minute: Int): String {
    val rounded = ((minute + 2) / 5) * 5
    val hourNow = hour24 % 12
    val hourNext = (hour24 + 1) % 12
    return when (rounded) {
        0 -> "${NUMBERS[hourNow]} o'clock"
        60 -> "${NUMBERS[hourNext]} o'clock"
        15 -> "quarter past ${NUMBERS[hourNow]}"
        30 -> "half past ${NUMBERS[hourNow]}"
        45 -> "quarter to ${NUMBERS[hourNext]}"
        in 5..25 -> "${minutesWord(rounded)} past ${NUMBERS[hourNow]}"
        else -> "${minutesWord(60 - rounded)} to ${NUMBERS[hourNext]}"
    }
}

private fun minutesWord(m: Int): String = when (m) {
    5 -> "five"
    10 -> "ten"
    20 -> "twenty"
    25 -> "twenty-five"
    else -> m.toString()
}

/** The clock and date at the top of the lock screen visualiser, in the chosen style. */
@Composable
fun LockClock(style: LockClockStyle, now: Long, accent: Color) {
    if (style == LockClockStyle.OFF) return
    val context = LocalContext.current
    val font = MaterialTheme.typography.bodyLarge.fontFamily
    val locale = Locale.getDefault()
    val is24 = android.text.format.DateFormat.is24HourFormat(context)
    val cal = remember(now) { Calendar.getInstance().apply { timeInMillis = now } }
    val time = remember(now, is24) { android.text.format.DateFormat.getTimeFormat(context).format(Date(now)) }
    // Words is English only; other languages get Big.
    val shown = if (style == LockClockStyle.WORDS && locale.language != "en") LockClockStyle.BIG else style
    // The time without "AM"/"PM", for the styles drawn as bare numbers.
    val bare = remember(now, is24) {
        SimpleDateFormat(if (is24) "H:mm" else "h:mm", locale).format(Date(now))
    }
    val dateShort = remember(now) { SimpleDateFormat("EEEE d MMMM", locale).format(Date(now)).lowercase(locale) }
    when (shown) {
        LockClockStyle.CLASSIC -> Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(top = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(time, color = Color.White, fontSize = 72.sp, fontWeight = FontWeight.W200, fontFamily = font)
            Text(
                remember(now) { DateFormat.getDateInstance(DateFormat.FULL).format(Date(now)) },
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 15.sp,
                fontFamily = font,
            )
        }
        LockClockStyle.BIG -> Column(Modifier.statusBarsPadding().padding(top = 6.dp)) {
            // Runs off the right edge on purpose, as Minimal's page titles do.
            Text(
                bare,
                color = Color.White,
                fontSize = 168.sp,
                lineHeight = 168.sp,
                fontWeight = FontWeight.W200,
                fontFamily = font,
                softWrap = false,
                maxLines = 1,
                modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true).offset(x = (-8).dp),
            )
            Text(dateShort, color = Color.White.copy(alpha = 0.8f), fontSize = 17.sp, fontFamily = font, modifier = Modifier.padding(start = 22.dp))
        }
        LockClockStyle.STACKED -> Column(Modifier.statusBarsPadding().padding(start = 22.dp, top = 24.dp)) {
            val hour = cal.get(Calendar.HOUR_OF_DAY).let { if (is24) it else (it % 12).let { h -> if (h == 0) 12 else h } }
            Text(
                "%02d".format(hour),
                color = Color.White,
                fontSize = 120.sp,
                lineHeight = 104.sp,
                fontWeight = FontWeight.W600,
                fontFamily = font,
            )
            Text(
                "%02d".format(cal.get(Calendar.MINUTE)),
                color = accent,
                fontSize = 120.sp,
                lineHeight = 104.sp,
                fontWeight = FontWeight.W600,
                fontFamily = font,
            )
            Text(
                remember(now) { SimpleDateFormat("EEE d MMM", locale).format(Date(now)).uppercase(locale) },
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 13.sp,
                letterSpacing = 2.sp,
                fontFamily = font,
                modifier = Modifier.padding(top = 10.dp, start = 2.dp),
            )
        }
        LockClockStyle.CORNER -> Column(Modifier.statusBarsPadding().padding(start = 22.dp, top = 18.dp)) {
            Text(time, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.W300, fontFamily = font)
            Text(
                remember(now) { SimpleDateFormat("EEE d MMM", locale).format(Date(now)).lowercase(locale) },
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 13.sp,
                fontFamily = font,
            )
        }
        LockClockStyle.WORDS -> Column(Modifier.statusBarsPadding().padding(start = 22.dp, end = 22.dp, top = 30.dp)) {
            Text(
                timeInWords(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)),
                color = Color.White,
                fontSize = 46.sp,
                lineHeight = 50.sp,
                fontWeight = FontWeight.W300,
                fontFamily = font,
            )
            Text(dateShort, color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp, fontFamily = font, modifier = Modifier.padding(top = 12.dp))
        }
        // Big, centred and see-through, frosted with a soft glow.
        LockClockStyle.FROSTED -> Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(top = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                remember(now) { SimpleDateFormat("EEEE d MMMM", locale).format(Date(now)) },
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = font,
            )
            Text(
                bare,
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 100.sp,
                lineHeight = 104.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-3).sp,
                fontFamily = font,
                style = androidx.compose.ui.text.TextStyle(
                    shadow = androidx.compose.ui.graphics.Shadow(Color.White.copy(alpha = 0.35f), blurRadius = 28f),
                ),
            )
        }
        LockClockStyle.OFF -> Box(Modifier)
    }
}
