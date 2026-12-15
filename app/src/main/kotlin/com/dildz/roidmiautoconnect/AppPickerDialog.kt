package com.dildz.roidmiautoconnect

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppEntry(val pkg: String, val label: String)

/** Every app with a launcher icon, minus this one. Needs the <queries> block in the manifest. */
fun launchableApps(context: Context): List<AppEntry> {
  val pm = context.packageManager
  val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
  return pm.queryIntentActivities(intent, 0)
    .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
    .filter { it.pkg != context.packageName }
    .distinctBy { it.pkg }
    .sortedBy { it.label.lowercase() }
}

fun appLabel(context: Context, pkg: String): String? = try {
  val pm = context.packageManager
  pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
} catch (e: PackageManager.NameNotFoundException) {
  null
}

@Composable
fun AppIcon(pkg: String, size: Dp) {
  val context = LocalContext.current
  val px = with(androidx.compose.ui.platform.LocalDensity.current) { size.roundToPx() }
  val bitmap = remember(pkg) {
    try {
      context.packageManager.getApplicationIcon(pkg).toBitmap(px, px).asImageBitmap()
    } catch (e: PackageManager.NameNotFoundException) {
      null
    }
  }
  if (bitmap != null) Image(bitmap, contentDescription = null, modifier = Modifier.size(size)) else Spacer(Modifier.size(size))
}

/** The "+" dialog: search box over launchable apps, tick any number. Already-picked apps start ticked. */
@Composable
fun AppPickerDialog(selected: Set<String>, onDismiss: () -> Unit, onConfirm: (Set<String>) -> Unit) {
  val context = LocalContext.current
  var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
  LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { launchableApps(context) } }
  var query by remember { mutableStateOf("") }
  val picked = remember { mutableStateListOf<String>().apply { addAll(selected) } }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Trigger apps") },
    confirmButton = { TextButton(onClick = { onConfirm(picked.toSet()) }) { Text("Done") } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          placeholder = { Text("Search apps") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        val list = apps
        if (list == null) {
          Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
          val shown = list.filter { query.isBlank() || it.label.contains(query.trim(), ignoreCase = true) }
          LazyColumn(Modifier.heightIn(max = 420.dp)) {
            items(shown, key = { it.pkg }) { app ->
              val checked = app.pkg in picked
              Row(
                Modifier
                  .fillMaxWidth()
                  .toggleable(value = checked, role = Role.Checkbox) { on ->
                    if (on) picked.add(app.pkg) else picked.remove(app.pkg)
                  }
                  .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Checkbox(checked = checked, onCheckedChange = null)
                AppIcon(app.pkg, 32.dp)
                Text(app.label)
              }
            }
          }
        }
      }
    },
  )
}
