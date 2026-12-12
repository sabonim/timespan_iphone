package com.sabonim.timespan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sabonim.timespan.resources.Res
import com.sabonim.timespan.resources.play_bold
import com.sabonim.timespan.resources.play_regular
import org.jetbrains.compose.resources.Font

/** Экран проб блока 0: надпись нашим шрифтом и четыре кнопки. */
@Composable
fun App(probes: ProbeActions) {
    // Шрифт — kotlinlang.org/docs/multiplatform/compose-multiplatform-resources-usage.html
    val play = FontFamily(
        Font(Res.font.play_regular, FontWeight.Normal),
        Font(Res.font.play_bold, FontWeight.Bold),
    )
    MaterialTheme {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.safeDrawingPadding().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Timespan", fontFamily = play, fontWeight = FontWeight.Bold, fontSize = 40.sp)
                Text("Проба конвейера · ${formatClock(3725)}", fontFamily = play, fontSize = 18.sp)
                Spacer(Modifier.height(12.dp))
                ProbeButton("1. Уведомление через 10 с", play) { probes.scheduleNotification() }
                ProbeButton("2. Таймер на экране блокировки", play) { probes.startLiveActivity() }
                ProbeButton("3. Будильник через 1 мин", play) { probes.scheduleAlarm() }
                ProbeButton("4. Шум вкл / выкл", play) { probes.toggleNoise() }
                Spacer(Modifier.height(12.dp))
                Text(probeStatus.value, fontFamily = play, fontSize = 18.sp)
            }
        }
    }
}

@Composable
private fun ProbeButton(label: String, font: FontFamily, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(label, fontFamily = font, fontSize = 18.sp)
    }
}
