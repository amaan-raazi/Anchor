package dev.amaan.anchor.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dev.amaan.anchor.data.WidgetColour
import dev.amaan.anchor.ui.AnchorAccent
import dev.amaan.anchor.ui.AnchorBg
import dev.amaan.anchor.ui.AnchorDim
import dev.amaan.anchor.ui.AnchorFg
import dev.amaan.anchor.ui.AnchorTheme
import kotlinx.coroutines.launch

class WidgetConfigActivity : ComponentActivity() {

    private val appWidgetId: Int
        get() = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        enableEdgeToEdge()
        setContent {
            AnchorTheme {
                WidgetColourPicker(
                    selected = WidgetPreferences.get(this, appWidgetId),
                    onSelect = ::save,
                )
            }
        }
    }

    private fun save(colour: WidgetColour) {
        WidgetPreferences.set(this, appWidgetId, colour)
        lifecycleScope.launch {
            AnchorWidgetProvider.refreshWidget(this@WidgetConfigActivity, appWidgetId)
            setResult(
                Activity.RESULT_OK,
                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
            )
            finish()
        }
    }
}

@Composable
private fun WidgetColourPicker(
    selected: WidgetColour,
    onSelect: (WidgetColour) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AnchorBg)
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("widget text", color = AnchorFg, fontSize = 24.sp, fontWeight = FontWeight.Light)
        Spacer(Modifier.height(22.dp))
        WidgetColour.entries.forEach { colour ->
            if (colour == selected) {
                Button(
                    onClick = { onSelect(colour) },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(11.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AnchorAccent,
                        contentColor = AnchorBg,
                    ),
                ) { Text(colour.label()) }
            } else {
                OutlinedButton(
                    onClick = { onSelect(colour) },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(11.dp),
                ) { Text(colour.label(), color = AnchorDim) }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

private fun WidgetColour.label(): String = name.lowercase()
