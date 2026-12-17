package com.example.screenshot.ui

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.screenshot.model.RecentScreenshotItem
import com.example.ui.components.GlassHeaderMetrics
import com.example.ui.components.glassBarContainerColor
import com.example.ui.components.glassBarHairlineColor
import com.example.ui.components.liquidGlassSurface

@Composable
fun ScreenshotSourcePickerScreen(
    isDark: Boolean,
    reduceTransparency: Boolean,
    hasDraftToResume: Boolean,
    storagePermissionGranted: Boolean,
    recentScreenshots: List<RecentScreenshotItem>,
    recentScreenshotsLoading: Boolean,
    onNavigateBack: () -> Unit,
    onOpenPaperlyHome: (() -> Unit)?,
    onPickFromPhotoPicker: () -> Unit,
    onCaptureWithCamera: () -> Unit,
    onPasteFromClipboard: () -> Unit,
    onOpenRecentRowRequested: () -> Unit,
    onRequestFolderAccess: () -> Unit,
    onSelectRecentScreenshot: (RecentScreenshotItem) -> Unit,
    onResumeDraft: () -> Unit,
    onDiscardDraft: () -> Unit
) {
    var recentSectionExpanded by remember { mutableStateOf(false) }
    var showDiscardDraftDialog by remember { mutableStateOf(false) }

    LaunchedEffect(recentSectionExpanded, storagePermissionGranted) {
        if (recentSectionExpanded && storagePermissionGranted) {
            onOpenRecentRowRequested()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= 600.dp
        val isLandscapeCompact = maxHeight < 480.dp && maxWidth > maxHeight
        val topGapDp = GlassHeaderMetrics.compactTopGapDp(isTablet, isLandscapeCompact)
        val topSafeInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)

        Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassBarContainerColor(isDark, reduceTransparency))
                    .windowInsetsPadding(topSafeInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(top = topGapDp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("screenshot_picker_back")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = "Screenshot Editor",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (onOpenPaperlyHome != null) {
                        IconButton(
                            onClick = onOpenPaperlyHome,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Home, contentDescription = "Open Dakhale Home")
                        }
                    }
                }
                HorizontalDivider(color = glassBarHairlineColor(isDark))
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (hasDraftToResume) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlassSurface(
                                isDark = isDark,
                                reduceTransparency = reduceTransparency,
                                cornerRadius = 22.dp,
                                tintColor = Color(0xFFC4501B).copy(alpha = 0.14f)
                            )
                            .padding(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Default.Restore,
                                    contentDescription = null,
                                    tint = Color(0xFFC4501B)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Resume editing",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "Pick up where you left off in your unsaved screenshot project.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onResumeDraft,
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("screenshot_resume_draft_button")
                                ) {
                                    Text("Resume")
                                }
                                OutlinedButton(
                                    onClick = { showDiscardDraftDialog = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("screenshot_discard_draft_button")
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Discard")
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassSurface(
                            isDark = isDark,
                            reduceTransparency = reduceTransparency,
                            cornerRadius = 24.dp,
                            tintColor = Color(0xFFC4501B).copy(alpha = 0.08f)
                        )
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Default.EditNote,
                                contentDescription = null,
                                tint = Color(0xFFC4501B),
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Edit text & mark up screenshots",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "100% on-device OCR, clean text replacement, privacy blur, stitching, and markup — zero uploads.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Button(
                            onClick = onPickFromPhotoPicker,
                            shape = MaterialTheme.shapes.large,
                            contentPadding = PaddingValues(vertical = 14.dp, horizontal = 16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("screenshot_pick_photos_button")
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Choose Screenshots (Photo Picker)")
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onCaptureWithCamera,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("screenshot_camera_button")
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Camera")
                            }
                            OutlinedButton(
                                onClick = onPasteFromClipboard,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("screenshot_clipboard_button")
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Paste clipboard")
                            }
                        }
                    }
                }

                // On-demand "Recent screenshots" row (only reads Screenshots folder when user expands it)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlassSurface(
                            isDark = isDark,
                            reduceTransparency = reduceTransparency,
                            cornerRadius = 22.dp
                        )
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    recentSectionExpanded = !recentSectionExpanded
                                }
                                .minimumInteractiveComponentSize()
                                .testTag("screenshot_recent_row_header"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Screenshot, contentDescription = null, tint = Color(0xFFC4501B))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Recent screenshots",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    if (recentSectionExpanded) "Latest 12 from Screenshots folder" else "Tap to view recent device screenshots",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = if (recentSectionExpanded) "Hide" else "Open",
                                color = Color(0xFFC4501B),
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        if (recentSectionExpanded) {
                            if (!storagePermissionGranted) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            "Show latest 12 screenshots directly?",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            "Allow device folder access only if you want Dakhale to list your recent Screenshots folder right here. Or use the System Photo Picker without granting storage access.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = onRequestFolderAccess,
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Allow Access")
                                            }
                                            OutlinedButton(
                                                onClick = onPickFromPhotoPicker,
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Text("Photo Picker")
                                            }
                                        }
                                    }
                                }
                            } else if (recentScreenshotsLoading) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text("Loading recent screenshots...", style = MaterialTheme.typography.bodySmall)
                                }
                            } else if (recentScreenshots.isEmpty()) {
                                Text(
                                    "No screenshots found in your Screenshots folder yet. Use Photo Picker above to select any image.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(recentScreenshots, key = { it.uriString }) { item ->
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier
                                                .width(108.dp)
                                                .height(164.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable { onSelectRecentScreenshot(item) }
                                                .testTag("recent_screenshot_thumb")
                                        ) {
                                            Box(modifier = Modifier.fillMaxSize()) {
                                                Image(
                                                    painter = rememberAsyncImagePainter(Uri.parse(item.uriString)),
                                                    contentDescription = item.displayName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                Surface(
                                                    color = Color.Black.copy(alpha = 0.62f),
                                                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                                                ) {
                                                    Text(
                                                        text = item.displayName,
                                                        color = Color.White,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDiscardDraftDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDraftDialog = false },
            title = { Text("Discard saved draft?") },
            text = { Text("This will remove your auto-saved screenshot editing project and temporary edits.") },
            confirmButton = {
                Button(onClick = {
                    showDiscardDraftDialog = false
                    onDiscardDraft()
                }) { Text("Discard") }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDraftDialog = false }) { Text("Cancel") }
            }
        )
    }
}
