package com.jhaiian.clint.browser.home

import android.content.Intent

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhaiian.clint.R
import com.jhaiian.clint.browser.miniprograms.MiniProgram
import com.jhaiian.clint.browser.MainActivity
import com.jhaiian.clint.browser.delegates.openMiniProgramInCurrentTab
import com.jhaiian.clint.browser.delegates.openMiniProgramTab
import com.jhaiian.clint.browser.miniprograms.MiniProgramStore
import com.jhaiian.clint.browser.miniprograms.MiniProgramsActivity
import com.jhaiian.clint.ui.ClintDialog
import com.jhaiian.clint.ui.ClintDialogActionFooter
import com.jhaiian.clint.ui.ClintOutlinedTextField
import com.jhaiian.clint.ui.listscreen.ListMenuItem
import com.jhaiian.clint.ui.rememberClintFavicon
import com.jhaiian.clint.ui.theme.LocalClintColors
import org.json.JSONObject

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeMiniProgramsSection(
    programs: List<MiniProgram>,
    columns: Int,
    desktop: Boolean,
    onChanged: () -> Unit
) {
    val context = LocalContext.current
    val store = remember(context) { MiniProgramStore(context) }
    var menuId by remember { mutableStateOf<String?>(null) }
    var showAddChoice by remember { mutableStateOf(false) }
    var editingProgram by remember { mutableStateOf<MiniProgram?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("") }
    val editLabel = stringResource(R.string.action_edit)
    val removeLabel = stringResource(R.string.home_tile_remove)

    val openRule = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!text.isNullOrBlank()) {
                runCatching { store.importSource(text) }
                onChanged()
            }
        }
    }

    fun openEditor(program: MiniProgram?) {
        editingProgram = program
        name = program?.name ?: ""
        source = program?.source ?: ""
        showEditor = true
    }

    HomeSectionTitle(stringResource(R.string.mini_programs_title))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val cells: List<MiniProgram?> = programs + null
        cells.chunked(columns.coerceAtLeast(1)).forEach { rowCells ->
            Row(Modifier.fillMaxWidth()) {
                rowCells.forEach { program ->
                    Box(Modifier.weight(1f)) {
                        if (program == null) {
                            HomeMiniProgramAddCell(
                                desktop = desktop,
                                onClick = { showAddChoice = true },
                                onLongClick = {
                                    context.startActivity(
                                        Intent(context, MiniProgramsActivity::class.java)
                                    )
                                }
                            )
                        } else {
                            HomeMiniProgramCell(
                                program = program,
                                desktop = desktop,
                                onClick = {
                                    (context as? MainActivity)?.openMiniProgramInCurrentTab(program.id)
                                },
                                onLongClick = { menuId = program.id }
                            ) {
                                if (menuId == program.id) {
                                    HomeTileMenu(
                                        entries = listOf(
                                            HomeMenuEntry(
                                                Icons.AutoMirrored.Filled.OpenInNew,
                                                stringResource(
                                                    com.jhaiian.clint.R.string.link_open_in_new_tab
                                                )
                                            ) {
                                                (context as? MainActivity)
                                                    ?.openMiniProgramTab(program.id)
                                            },
                                            HomeMenuEntry(Icons.Filled.Edit, editLabel) { openEditor(program) },
                                            HomeMenuEntry(Icons.Filled.Delete, removeLabel) {
                                                store.delete(program.id)
                                                onChanged()
                                            }
                                        ),
                                        onDismiss = { menuId = null }
                                    )
                                }
                            }
                        }
                    }
                }
                repeat(columns - rowCells.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }

    if (showAddChoice) {
        ClintDialog(
            title = stringResource(R.string.mini_programs_add),
            onDismiss = { showAddChoice = false }
        ) {
            ListMenuItem(
                Icons.Filled.Code,
                stringResource(R.string.mini_programs_paste),
                checked = false
            ) {
                showAddChoice = false
                openEditor(null)
            }
            ListMenuItem(
                Icons.Filled.UploadFile,
                stringResource(R.string.mini_programs_import),
                checked = false
            ) {
                showAddChoice = false
                openRule.launch(arrayOf("text/*", "application/json"))
            }
        }
    }

    if (showEditor) {
        ClintDialog(
            title = stringResource(
                if (editingProgram != null) R.string.mini_programs_edit
                else R.string.mini_programs_paste
            ),
            onDismiss = { showEditor = false; editingProgram = null },
            footer = {
                ClintDialogActionFooter(
                    onCancel = { showEditor = false; editingProgram = null },
                    positiveLabel = stringResource(R.string.mini_programs_save),
                    onPositive = {
                        val editing = editingProgram
                        runCatching {
                            if (editing != null) {
                                store.update(editing.id, name.takeIf { it.isNotBlank() }, source)
                            } else {
                                store.importSource(source, name.takeIf { it.isNotBlank() })
                            }
                        }
                        source = ""
                        name = ""
                        editingProgram = null
                        showEditor = false
                        onChanged()
                    },
                    positiveEnabled = source.isNotBlank()
                )
            }
        ) {
            ClintOutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                label = { Text(stringResource(R.string.mini_programs_name)) },
                singleLine = true
            )
            ClintOutlinedTextField(
                value = source,
                onValueChange = { source = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                label = { Text(stringResource(R.string.mini_programs_source)) },
                minLines = 8,
                maxLines = 16
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeMiniProgramCell(
    program: MiniProgram,
    desktop: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    menuSlot: @Composable () -> Unit
) {
    val colors = LocalClintColors.current
    val cardAlpha = LocalHomeCardAlpha.current
    val style = LocalHomeTileStyle.current
    val size = (if (desktop) 52.dp else 56.dp) * style.scale
    val shape = RoundedCornerShape(homeTileCorner(style.shape, size))
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (desktop) 20.dp else 16.dp))
            .then(
                if (desktop) Modifier.background(colors.cardBackground.copy(alpha = cardAlpha))
                else Modifier
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = if (desktop) 16.dp else 8.dp, horizontal = if (desktop) 8.dp else 0.dp)
    ) {
        Box {
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(shape)
                    .background(
                        if (desktop) colors.surfaceVariant
                        else colors.cardBackground.copy(alpha = cardAlpha)
                    ),
                contentAlignment = Alignment.Center
            ) {
                val iconUrl = remember(program.source) { miniProgramIconUrl(program.source) }
                val favicon = rememberClintFavicon("", iconUrl ?: "")
                if (favicon != null) {
                    Image(
                        bitmap = favicon.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.size(size * 0.55f).clip(RoundedCornerShape(size * 0.12f))
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Apps,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(size * 0.45f)
                    )
                }
            }
            menuSlot()
        }
        if (style.showLabels) {
            Text(
                text = program.name,
                color = colors.onSurface,
                fontSize = if (desktop) 13.sp else 12.sp,
                fontWeight = if (desktop) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(
                    top = if (desktop) 10.dp else 6.dp,
                    start = 4.dp,
                    end = 4.dp
                )
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeMiniProgramAddCell(
    desktop: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = LocalClintColors.current
    val cardAlpha = LocalHomeCardAlpha.current
    val style = LocalHomeTileStyle.current
    val iconSize = (if (desktop) 52.dp else 56.dp) * style.scale
    val shape = RoundedCornerShape(homeTileCorner(style.shape, iconSize))
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (desktop) 20.dp else 16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = if (desktop) 16.dp else 8.dp, horizontal = if (desktop) 8.dp else 0.dp)
    ) {
        Box(
            modifier = Modifier
                .size(iconSize)
                .clip(shape)
                .background(colors.cardBackground.copy(alpha = cardAlpha * 0.6f))
                .border(1.dp, colors.primary.copy(alpha = 0.35f), shape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(26.dp)
            )
        }
        if (style.showLabels) {
            Text(
                text = stringResource(R.string.action_add),
                color = colors.secondaryText,
                fontSize = if (desktop) 13.sp else 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = if (desktop) 10.dp else 6.dp)
            )
        }
    }
}

private fun miniProgramIconUrl(source: String): String? {
    val json = runCatching { JSONObject(source) }.getOrNull() ?: return null
    return sequenceOf("icon", "icon_url", "logo")
        .map { json.optString(it).trim() }
        .firstOrNull { it.startsWith("http://") || it.startsWith("https://") }
}
