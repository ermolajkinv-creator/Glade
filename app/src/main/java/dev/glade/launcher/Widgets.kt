package dev.glade.launcher

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WidgetPicker(controller: WidgetController, dismiss: () -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    val choices by produceState<List<WidgetChoice>?>(null, controller, controller.revision) {
        value = controller.choices()
    }
    val results = remember(search, choices) {
        val query = search.trim()
        choices.orEmpty().filter {
            it.title.contains(query, ignoreCase = true) || it.app.contains(query, ignoreCase = true)
        }
    }
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(Modifier.fillMaxHeight(.9f).imePadding().padding(horizontal = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.widget_heading), Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineSmall)
                IconButton(onClick = dismiss) {
                    Icon(Icons.Default.Close, stringResource(R.string.widget_close))
                }
            }
            Text(stringResource(R.string.widget_tip), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = search, onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                shape = RoundedCornerShape(24.dp),
                placeholder = { Text(stringResource(R.string.widget_search)) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (search.isNotEmpty()) IconButton(onClick = { search = "" }) {
                        Icon(Icons.Default.Close, stringResource(R.string.clear))
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            when {
                choices == null -> Box(Modifier.fillMaxWidth().padding(28.dp),
                    contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                results.isEmpty() -> Text(stringResource(
                    if (choices.isNullOrEmpty()) R.string.widget_empty else R.string.widget_no_match
                ), Modifier.padding(vertical = 18.dp))
                else -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(results, key = { it.info.provider.flattenToString() }) { choice ->
                        ListItem(
                            headlineContent = {
                                Text(choice.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = {
                                Text(if (choice.app == choice.title) choice.info.provider.packageName
                                    else choice.app, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            leadingContent = { WidgetThumbnail(choice) },
                            trailingContent = { Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.primary) },
                            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                            modifier = Modifier.clickable {
                                dismiss()
                                controller.add(choice)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetThumbnail(choice: WidgetChoice) {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(null, choice.info) {
        value = withContext(Dispatchers.IO) {
            val info = choice.info
            val dpi = context.resources.displayMetrics.densityDpi
            try {
                val icon = info.loadPreviewImage(context, dpi) ?: info.loadIcon(context, dpi)
                    ?: context.packageManager.getApplicationIcon(info.provider.packageName)
                val width = icon.intrinsicWidth.coerceAtLeast(1)
                val height = icon.intrinsicHeight.coerceAtLeast(1)
                val scale = minOf(192f / width, 144f / height)
                icon.toBitmap((width * scale).roundToInt().coerceIn(1, 192),
                    (height * scale).roundToInt().coerceIn(1, 144), Bitmap.Config.ARGB_8888)
                    .asImageBitmap()
            } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
                null
            } catch (_: RuntimeException) {
                null
            }
        }
    }
    Surface(Modifier.size(72.dp, 56.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = RoundedCornerShape(16.dp)) {
        Box(Modifier.padding(6.dp), contentAlignment = Alignment.Center) {
            val bitmap = image
            if (bitmap == null) Text(choice.title.take(1), style = MaterialTheme.typography.titleLarge)
            else Image(bitmap, null, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
internal fun HostedWidget(controller: WidgetController, id: Int, modifier: Modifier = Modifier) {
    key(controller, id, controller.revision) {
        val view = remember { controller.create(id) }
        if (view == null) {
            Box(modifier, contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.widget_missing), Modifier.padding(12.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            AndroidView(factory = { view }, modifier = modifier)
        }
    }
}
