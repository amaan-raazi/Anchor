package dev.amaan.anchor.ui

import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap

data class LaunchableApp(val packageName: String, val label: String, val icon: ImageBitmap?)

/** Every launcher app with its icon, resolved once off the main thread; empty until loaded. */
@Composable
fun rememberLaunchableApps(): List<LaunchableApp> {
    val context = LocalContext.current.applicationContext
    val apps by produceState(emptyList<LaunchableApp>()) {
        value = withContext(Dispatchers.IO) {
            val pm: PackageManager = context.packageManager
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .filter { it.activityInfo.applicationInfo.packageName != context.packageName }
                .distinctBy { it.activityInfo.applicationInfo.packageName }
                .map { info ->
                    LaunchableApp(
                        info.activityInfo.applicationInfo.packageName,
                        info.loadLabel(pm).toString(),
                        runCatching { info.loadIcon(pm).toBitmap(96, 96).asImageBitmap() }.getOrNull(),
                    )
                }
                .sortedBy { it.label.lowercase() }
        }
    }
    return apps
}

/** Full-height sheet: search on top, chosen apps first, one tap toggles. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppPicker(apps: List<LaunchableApp>, chosen: Set<String>, onToggle: (String) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val shown = remember(apps, chosen, query) {
        val matching = if (query.isBlank()) apps else apps.filter { it.label.contains(query, ignoreCase = true) }
        matching.sortedWith(compareByDescending<LaunchableApp> { it.packageName in chosen }.thenBy { it.label.lowercase() })
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = AnchorBg, dragHandle = null) {
        Column(Modifier.fillMaxHeight(0.92f).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${chosen.size} chosen", color = AnchorAccent, fontSize = 11.sp, letterSpacing = 1.6.sp)
                TextButton(onClick = onDismiss) { Text("done", color = AnchorAccent, fontSize = 13.sp) }
            }
            OutlinedTextField(
                query, { query = it.take(40) },
                placeholder = { Text("search", color = AnchorDimmer) }, singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = AnchorAccent, unfocusedBorderColor = AnchorLine, cursorColor = AnchorAccent, focusedTextColor = AnchorFg, unfocusedTextColor = AnchorFg),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
            LazyColumn(Modifier.fillMaxWidth()) {
                items(shown, key = { it.packageName }) { app ->
                    val checked = app.packageName in chosen
                    Row(
                        Modifier.fillMaxWidth().clickable { onToggle(app.packageName) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        app.icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(36.dp).clip(RoundedCornerShape(9.dp))) }
                            ?: Spacer(Modifier.size(36.dp))
                        Text(app.label, color = AnchorFg, fontSize = 15.sp, modifier = Modifier.weight(1f).padding(start = 14.dp))
                        Checkbox(checked = checked, onCheckedChange = { onToggle(app.packageName) }, colors = CheckboxDefaults.colors(checkedColor = AnchorAccent, uncheckedColor = AnchorDim))
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}
