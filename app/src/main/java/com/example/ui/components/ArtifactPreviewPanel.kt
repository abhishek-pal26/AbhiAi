package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.files.ArtifactExporter
import com.example.data.files.AttachedFile
import com.example.data.files.FileCategory
import com.example.model.ArtifactItem
import com.example.model.ArtifactType
import com.example.ui.PanelContent
import com.example.ui.theme.CodeBgDark
import com.example.ui.theme.CodeBgLight
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.RoyalBlue
import kotlinx.coroutines.delay

@Composable
fun PanelContentView(
    panelContent: PanelContent,
    onClose: () -> Unit,
    onAnalyzeFile: (AttachedFile) -> Unit,
    onRemoveFile: (String) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    when (panelContent) {
        is PanelContent.Artifact -> ArtifactDetailPane(
            artifact = panelContent.item,
            onClose = onClose,
            onNotify = onNotify,
            modifier = modifier
        )
        is PanelContent.FilePreview -> FilePreviewPane(
            file = panelContent.file,
            onClose = onClose,
            onAnalyze = { onAnalyzeFile(panelContent.file) },
            onRemove = { onRemoveFile(panelContent.file.id) },
            modifier = modifier
        )
    }
}

@Composable
private fun ArtifactDetailPane(
    artifact: ArtifactItem,
    onClose: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val codeBg = if (isDark) CodeBgDark else CodeBgLight

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800L)
            copied = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = listOf(artifact.type.displayLabel, artifact.language)
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")
                        .uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = artifact.title,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("close_artifact_panel_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_close)
                )
            }
        }

        // Action export row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    val payload = if (artifact.type == ArtifactType.TABLE) {
                        ArtifactExporter.toCsv(artifact)
                    } else {
                        ArtifactExporter.toPlainText(artifact)
                    }
                    ArtifactExporter.copyText(context, artifact.title, payload)
                    copied = true
                    onNotify(if (artifact.type == ArtifactType.TABLE) "Copied as CSV" else "Copied to clipboard")
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (copied) EmeraldSuccess else RoyalBlue
                ),
                modifier = Modifier.testTag("artifact_copy_button")
            ) {
                Icon(
                    imageVector = if (copied) Icons.Rounded.Check else Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(stringResource(if (copied) R.string.action_copied else R.string.action_copy))
            }

            OutlinedButton(
                onClick = {
                    runCatching { ArtifactExporter.exportAndShareTxt(context, artifact) }
                        .onFailure { onNotify("Export failed: ${it.message}") }
                },
                modifier = Modifier.testTag("artifact_export_txt_button")
            ) {
                Text(stringResource(R.string.action_export_txt))
            }

            OutlinedButton(
                onClick = {
                    runCatching { ArtifactExporter.exportAndShareCsv(context, artifact) }
                        .onFailure { onNotify("CSV export failed: ${it.message}") }
                },
                modifier = Modifier.testTag("artifact_export_csv_button")
            ) {
                Text(stringResource(R.string.action_export_csv))
            }

            OutlinedButton(
                onClick = {
                    runCatching { ArtifactExporter.exportAndSharePdf(context, artifact) }
                        .onFailure { onNotify("PDF export failed: ${it.message}") }
                },
                modifier = Modifier.testTag("artifact_export_pdf_button")
            ) {
                Text(stringResource(R.string.action_export_pdf))
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Scrollable Content Area
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 160.dp, max = 440.dp)
                .verticalScroll(rememberScrollState())
        ) {
            when {
                artifact.type == ArtifactType.TABLE && artifact.tableHeaders.isNotEmpty() -> {
                    ZebraTableView(
                        headers = artifact.tableHeaders,
                        rows = artifact.tableRows
                    )
                }
                artifact.type == ArtifactType.CHECKLIST && artifact.checklistItems.isNotEmpty() -> {
                    val checked = remember(artifact.id) { mutableStateMapOf<Int, Boolean>() }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        artifact.checklistItems.forEachIndexed { idx, item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked[idx] ?: false,
                                    onCheckedChange = { checked[idx] = it }
                                )
                                Text(
                                    text = item,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
                artifact.type == ArtifactType.FORMULA || artifact.type == ArtifactType.CODE -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = codeBg,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(14.dp)
                        ) {
                            Text(
                                text = artifact.content,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = JetBrainsMono
                                )
                            )
                        }
                    }
                }
                else -> {
                    Text(
                        text = artifact.content,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun FilePreviewPane(
    file: AttachedFile,
    onClose: () -> Unit,
    onAnalyze: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val codeBg = if (isDark) CodeBgDark else CodeBgLight

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = when (file.category) {
                    FileCategory.SPREADSHEET -> Icons.Outlined.TableChart
                    FileCategory.PDF -> Icons.Outlined.PictureAsPdf
                    else -> Icons.Outlined.Description
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.size(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${file.category.label} · ${file.formattedSize()}" +
                        if (file.pageCount > 0) " · ${file.pageCount} pages" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.action_close)
                )
            }
        }

        // Security Assurance Strip
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Stored in device memory only — removed when cleared.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        // Preview body
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 140.dp, max = 380.dp)
                .verticalScroll(rememberScrollState())
        ) {
            when {
                file.tableHeaders.isNotEmpty() -> {
                    ZebraTableView(
                        headers = file.tableHeaders,
                        rows = file.tableRows.take(15)
                    )
                }
                file.previewBitmap != null -> {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Image(
                            bitmap = file.previewBitmap.asImageBitmap(),
                            contentDescription = "Preview of ${file.displayName}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(codeBg)
                        )
                        if (file.extractedText.isNotBlank()) {
                            Text(
                                text = file.extractedText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                else -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = codeBg,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = file.extractedText.take(2500).ifBlank { "No text preview available." },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onRemove,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text("Remove")
            }
            Button(
                onClick = onAnalyze,
                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                modifier = Modifier
                    .weight(1.6f)
                    .testTag("analyze_file_now_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(stringResource(R.string.action_analyze_file))
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
    }
}
