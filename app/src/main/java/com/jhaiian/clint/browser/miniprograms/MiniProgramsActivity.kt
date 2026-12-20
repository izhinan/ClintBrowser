package com.jhaiian.clint.browser.miniprograms

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jhaiian.clint.R
import com.jhaiian.clint.ui.theme.ClintComposeTheme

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

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ClintComposeTheme {
                var refresh by remember { mutableStateOf(0) }
                var showEditor by remember { mutableStateOf(false) }
                var editingProgram by remember { mutableStateOf<MiniProgram?>(null) }
                var name by remember { mutableStateOf("") }
                var source by remember { mutableStateOf("") }
                val programs = remember(refresh) { store.getAll() }
                Scaffold(topBar = {
                    TopAppBar(
                        title = { Text(getString(R.string.mini_programs_title)) },
                        navigationIcon = { IconButton(onClick = { finish() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) } },
                        actions = { IconButton(onClick = { openRule.launch(arrayOf("text/*", "application/json")) }) { Icon(Icons.Filled.Add, contentDescription = getString(R.string.mini_programs_import)) } }
                    )
                }) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                        Text(getString(R.string.mini_programs_import_hint), style = MaterialTheme.typography.bodySmall)
                        Button(onClick = {
                            editingProgram = null
                            name = ""
                            source = ""
                            showEditor = true
                        }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                            Text(getString(R.string.mini_programs_paste))
                        }
                        if (programs.isEmpty()) {
                            Text(getString(R.string.mini_programs_empty), modifier = Modifier.padding(top = 24.dp))
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
                                items(programs, key = { it.id }) { program ->
                                    Card(
                                        Modifier.fillMaxWidth().combinedClickable(
                                            onClick = {},
                                            onLongClick = {
                                                editingProgram = program
                                                name = program.name
                                                source = program.source
                                                showEditor = true
                                            }
                                        )
                                    ) {
                                        Column(Modifier.padding(12.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(program.name, style = MaterialTheme.typography.titleMedium)
                                                Switch(checked = program.enabled, onCheckedChange = { store.setEnabled(program.id, it); refresh++ })
                                            }
                                            Text(if (program.source.length > 160) program.source.take(160) + "…" else program.source, style = MaterialTheme.typography.bodySmall)
                                            TextButton(onClick = { store.delete(program.id); refresh++ }) { Text(getString(R.string.mini_programs_delete)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (showEditor) {
                    AlertDialog(
                        onDismissRequest = { showEditor = false; editingProgram = null },
                        title = {
                            Text(
                                getString(
                                    if (editingProgram != null) R.string.mini_programs_edit
                                    else R.string.mini_programs_paste
                                )
                            )
                        },
                        text = {
                            Column {
                                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(getString(R.string.mini_programs_name)) }, singleLine = true)
                                OutlinedTextField(value = source, onValueChange = { source = it }, label = { Text(getString(R.string.mini_programs_source)) }, minLines = 8, maxLines = 16)
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val editing = editingProgram
                                runCatching {
                                    if (editing != null) {
                                        store.update(editing.id, name.takeIf { it.isNotBlank() }, source)
                                    } else {
                                        store.importSource(source, name.takeIf { it.isNotBlank() })
                                    }
                                }
                                source = ""; name = ""; editingProgram = null
                                showEditor = false; refresh++
                            }, enabled = source.isNotBlank()) { Text(getString(R.string.mini_programs_save)) }
                        },
                        dismissButton = { TextButton(onClick = { showEditor = false; editingProgram = null }) { Text(getString(android.R.string.cancel)) } }
                    )
                }
            }
        }
    }
}
