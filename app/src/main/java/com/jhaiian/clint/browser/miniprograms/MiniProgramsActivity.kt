package com.jhaiian.clint.browser.miniprograms

import android.content.Intent
import com.jhaiian.clint.browser.MainActivity

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhaiian.clint.R
import com.jhaiian.clint.settings.common.SettingsRow
import com.jhaiian.clint.ui.ClintDialog
import com.jhaiian.clint.ui.ClintDialogActionFooter
import com.jhaiian.clint.ui.ClintDropdownMenu
import com.jhaiian.clint.ui.ClintOutlinedTextField
import com.jhaiian.clint.ui.ClintSwitch
import com.jhaiian.clint.ui.listscreen.ClintSearchField
import com.jhaiian.clint.ui.listscreen.ListSortKey
import com.jhaiian.clint.ui.listscreen.ListSortOrder
import com.jhaiian.clint.ui.listscreen.SortMenu
import com.jhaiian.clint.ui.theme.ClintComposeTheme
import com.jhaiian.clint.ui.theme.LocalClintColors
import org.json.JSONObject
import java.net.URI

class MiniProgramsActivity : ComponentActivity() {
    private val store by lazy { MiniProgramStore(this) }
    private val openRule = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching { contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }
                .getOrNull()?.takeIf { it.isNotBlank() }?.let { source ->
                    runCatching { store.importSource(source) }
                    recreate()
                }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ClintComposeTheme {
                MiniProgramsScreen(
                    store = store,
                    masterEnabledInitially = MiniProgramSettings.isEnabled(this),
                    onMasterEnabledChange = { MiniProgramSettings.setEnabled(this, it) },
                    onImportFile = { openRule.launch(arrayOf("text/*", "application/json")) },
                    onRunProgram = { program ->
                        startActivity(
                            Intent(this, MainActivity::class.java)
                                .putExtra(
                                    MainActivity.EXTRA_OPEN_MINI_PROGRAM_ID,
                                    program.id
                                )
                        )
                        finish()
                    },
                    onExit = { finish() }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiniProgramsScreen(
    store: MiniProgramStore,
    masterEnabledInitially: Boolean,
    onMasterEnabledChange: (Boolean) -> Unit,
    onImportFile: () -> Unit,
    onRunProgram: (MiniProgram) -> Unit,
    onExit: () -> Unit
) {
    val colors = LocalClintColors.current
    var refresh by remember { mutableStateOf(0) }
    var masterEnabled by remember { mutableStateOf(masterEnabledInitially) }
    var isSearchMode by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var sortKey by remember { mutableStateOf(ListSortKey.DATE_ADDED) }
    var sortOrder by remember { mutableStateOf(ListSortOrder.DESCENDING) }
    var isFabMenuOpen by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }
    var editingProgram by remember { mutableStateOf<MiniProgram?>(null) }
    var name by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("") }

    val programs = remember(refresh) { store.getAll() }
    val displayed = remember(programs, searchQuery, sortKey, sortOrder) {
        val filtered = if (searchQuery.isBlank()) programs else programs.filter { program ->
            program.name.contains(searchQuery, ignoreCase = true) ||
                miniProgramSubtitle(program).contains(searchQuery, ignoreCase = true)
        }
        val sorted = when (sortKey) {
            ListSortKey.TITLE -> filtered.sortedBy { it.name.lowercase() }
            ListSortKey.DATE_ADDED -> filtered.sortedBy { it.updatedAt }
        }
        if (sortOrder == ListSortOrder.DESCENDING) sorted.reversed() else sorted
    }

    fun openEditor(program: MiniProgram?) {
        editingProgram = program
        name = program?.name ?: ""
        source = program?.source ?: ""
        showEditor = true
    }

    Surface(color = colors.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Surface(color = colors.surface, shadowElevation = 4.dp, modifier = Modifier.statusBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        when {
                            isFabMenuOpen -> isFabMenuOpen = false
                            isSearchMode -> { isSearchMode = false; searchQuery = "" }
                            else -> onExit()
                        }
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            tint = colors.onSurface
                        )
                    }
                    if (isSearchMode) {
                        ClintSearchField(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            hint = stringResource(R.string.mini_programs_search_hint),
                            onClose = { isSearchMode = false; searchQuery = "" }
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.mini_programs_title),
                            color = colors.onSurface,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(start = 4.dp)
                        )
                        IconButton(onClick = { isSearchMode = true }) {
                            Icon(
                                Icons.Filled.Search,
                                contentDescription = stringResource(R.string.history_search),
                                tint = colors.iconTint
                            )
                        }
                        Box {
                            IconButton(onClick = { sortMenuOpen = true }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Sort,
                                    contentDescription = null,
                                    tint = colors.iconTint
                                )
                            }
                            SortMenu(
                                expanded = sortMenuOpen,
                                onDismiss = { sortMenuOpen = false },
                                sortKey = sortKey,
                                sortOrder = sortOrder,
                                onSortByTitle = {
                                    sortKey = ListSortKey.TITLE
                                    sortOrder = ListSortOrder.ASCENDING
                                },
                                onSortByDateAdded = {
                                    sortKey = ListSortKey.DATE_ADDED
                                    sortOrder = ListSortOrder.DESCENDING
                                },
                                onSortAscending = { sortOrder = ListSortOrder.ASCENDING },
                                onSortDescending = { sortOrder = ListSortOrder.DESCENDING },
                                secondarySortLabel = stringResource(R.string.mini_programs_sort_by_updated)
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = colors.divider, thickness = 1.dp)

            SettingsRow(
                icon = Icons.Filled.Apps,
                title = stringResource(R.string.mini_programs_master_switch_title),
                summary = stringResource(R.string.mini_programs_master_switch_summary),
                colors = colors,
                onClick = {
                    masterEnabled = !masterEnabled
                    onMasterEnabledChange(masterEnabled)
                },
                trailing = { ClintSwitch(checked = masterEnabled) }
            )

            Text(
                stringResource(R.string.mini_programs_section),
                color = colors.primary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)
                    .alpha(if (masterEnabled) 1f else 0.38f)
            )

            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (displayed.isEmpty()) {
                    Text(
                        stringResource(
                            if (programs.isEmpty()) R.string.mini_programs_empty
                            else R.string.mini_programs_no_results
                        ),
                        color = colors.secondaryText,
                        fontSize = 14.sp,
                        modifier = Modifier.align(Alignment.Center).padding(32.dp)
                            .alpha(if (masterEnabled) 1f else 0.38f)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 2.dp, bottom = 100.dp)
                    ) {
                        items(displayed, key = { it.id }) { program ->
                            MiniProgramRow(
                                program = program,
                                masterEnabled = masterEnabled,
                                onClick = { onRunProgram(program) },
                                onToggleEnabled = { enabled ->
                                    store.setEnabled(program.id, enabled)
                                    refresh++
                                },
                                onEdit = { openEditor(program) },
                                onDelete = {
                                    store.delete(program.id)
                                    refresh++
                                }
                            )
                        }
                    }
                }

                MiniProgramsFabMenu(
                    isOpen = isFabMenuOpen,
                    enabled = masterEnabled,
                    onScrimClick = { isFabMenuOpen = false },
                    onToggleMenu = { if (masterEnabled) isFabMenuOpen = !isFabMenuOpen },
                    onPasteClick = {
                        isFabMenuOpen = false
                        openEditor(null)
                    },
                    onUploadClick = {
                        isFabMenuOpen = false
                        onImportFile()
                    }
                )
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
                        refresh++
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
private fun MiniProgramRow(
    program: MiniProgram,
    masterEnabled: Boolean,
    onClick: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var optionsMenuOpen by remember { mutableStateOf(false) }
    val colors = LocalClintColors.current
    val rowAlpha = when {
        !masterEnabled -> 0.38f
        !program.enabled -> 0.6f
        else -> 1f
    }

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 3.dp)
            .alpha(rowAlpha)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.cardBackground)
            .combinedClickable(enabled = masterEnabled, onClick = onClick, onLongClick = onEdit)
            .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(colors.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Apps,
                contentDescription = null,
                tint = colors.iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp)) {
            Text(
                program.name,
                color = colors.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                miniProgramSubtitle(program),
                color = colors.secondaryText,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        Box(
            Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = masterEnabled
            ) { onToggleEnabled(!program.enabled) },
            contentAlignment = Alignment.Center
        ) {
            ClintSwitch(checked = program.enabled)
        }
        Box {
            IconButton(onClick = { optionsMenuOpen = true }, enabled = masterEnabled) {
                Icon(Icons.Filled.MoreVert, contentDescription = null, tint = colors.iconTint)
            }
            ClintDropdownMenu(
                expanded = optionsMenuOpen,
                onDismissRequest = { optionsMenuOpen = false }
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.mini_programs_edit)) },
                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                    onClick = {
                        optionsMenuOpen = false
                        onEdit()
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.mini_programs_delete)) },
                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                    onClick = {
                        optionsMenuOpen = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
private fun BoxScope.MiniProgramsFabMenu(
    isOpen: Boolean,
    enabled: Boolean,
    onScrimClick: () -> Unit,
    onToggleMenu: () -> Unit,
    onPasteClick: () -> Unit,
    onUploadClick: () -> Unit
) {
    val colors = LocalClintColors.current
    val rotation by animateFloatAsState(if (isOpen) 45f else 0f, label = "miniProgramsFabRotation")

    if (isOpen) {
        Box(
            Modifier.fillMaxSize().background(colors.background.copy(alpha = 0.6f))
                .clickable(onClick = onScrimClick)
        )
    }

    AnimatedVisibility(
        visible = isOpen,
        modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding()
            .padding(bottom = 96.dp, end = 20.dp),
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Column(horizontalAlignment = Alignment.End) {
            FabMenuPill(
                text = stringResource(R.string.mini_programs_paste),
                icon = Icons.Filled.Code,
                onClick = onPasteClick
            )
            Spacer(Modifier.height(10.dp))
            FabMenuPill(
                text = stringResource(R.string.mini_programs_import),
                icon = Icons.Filled.UploadFile,
                onClick = onUploadClick
            )
        }
    }

    FloatingActionButton(
        onClick = onToggleMenu,
        containerColor = colors.buttonBackground,
        contentColor = colors.buttonIconTint,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .navigationBarsPadding()
            .padding(bottom = 24.dp, end = 20.dp)
            .alpha(if (enabled) 1f else 0.38f)
    ) {
        Icon(
            Icons.Filled.Add,
            contentDescription = stringResource(
                if (isOpen) R.string.action_close else R.string.mini_programs_add
            ),
            modifier = Modifier.rotate(rotation)
        )
    }
}

@Composable
private fun FabMenuPill(text: String, icon: ImageVector, onClick: () -> Unit) {
    val colors = LocalClintColors.current
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(colors.buttonBackground)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, color = colors.buttonIconTint, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Icon(
            icon,
            contentDescription = null,
            tint = colors.buttonIconTint,
            modifier = Modifier.padding(start = 10.dp).size(20.dp)
        )
    }
}

private fun miniProgramSubtitle(program: MiniProgram): String {
    val json = runCatching { JSONObject(program.source) }.getOrNull() ?: return "JSON 规则"
    val author = sequenceOf("author", "作者")
        .map { json.optString(it).trim() }
        .firstOrNull { it.isNotEmpty() }
    val type = json.optString("type").trim().takeIf { it.isNotEmpty() }
    val host = json.optString("url").trim()
        .substringBefore('[')
        .substringBefore('#')
        .let { url -> runCatching { URI(url).host }.getOrNull() }
        ?.takeIf { it.isNotBlank() }
    return listOfNotNull(author, type, host).joinToString(" · ").ifBlank { "JSON 规则" }
}
