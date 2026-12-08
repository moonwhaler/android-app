package com.nordinary.hush.ui.alarms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nordinary.hush.R
import com.nordinary.hush.ui.components.skyBackdrop

/**
 * The full screen shown while an alarm rings: its time and label, with snooze and dismiss.
 */
@Composable
fun AlarmRinger(time: String, label: String?, onSnooze: () -> Unit, onDismiss: () -> Unit) {
  Surface(
    modifier = Modifier.fillMaxSize().skyBackdrop(),
    color = Color.Transparent,
    contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Column(
      Modifier.safeDrawingPadding().padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Spacer(Modifier.weight(2F))
      Icon(
        painterResource(R.drawable.sym_alarm_fill),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(48.dp),
      )

      Text(
        text = time,
        style = MaterialTheme.typography.displayLarge,
        textAlign = TextAlign.Center,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(maxFontSize = MaterialTheme.typography.displayLarge.fontSize),
        modifier = Modifier.padding(top = 24.dp),
      )

      if (!label.isNullOrBlank()) {
        Text(
          text = label,
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(top = 16.dp),
        )
      }

      Spacer(Modifier.weight(1F))
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        FilledTonalButton(
          onClick = onSnooze,
          modifier = Modifier.weight(1F).height(ButtonDefaults.LargeContainerHeight),
        ) {
          Icon(painterResource(R.drawable.sym_snooze), contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.snooze), style = MaterialTheme.typography.titleMedium)
        }

        Spacer(Modifier.width(16.dp))
        Button(
          onClick = onDismiss,
          modifier = Modifier.weight(1F).height(ButtonDefaults.LargeContainerHeight),
        ) {
          Text(stringResource(R.string.dismiss), style = MaterialTheme.typography.titleMedium)
        }
      }

      Spacer(Modifier.weight(1F))
    }
  }
}
