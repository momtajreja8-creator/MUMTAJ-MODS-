package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.PrivateNoteRepository
import com.example.model.NoteCategories
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.VaultViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorScreen(
    noteId: String?,
    viewModel: VaultViewModel,
    onNavigateBack: () -> Unit,
) {
    val existingNote = remember(noteId) {
        if (noteId.isNullOrBlank()) null else viewModel.findNoteById(noteId)
    }

    val availableCategories by viewModel.availableCategories.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var title by remember(existingNote?.id) { mutableStateOf(existingNote?.title.orEmpty()) }
    var body by remember(existingNote?.id) { mutableStateOf(existingNote?.body.orEmpty()) }
    var category by remember(existingNote?.id) {
        mutableStateOf(NoteCategories.normalize(existingNote?.category))
    }
    var pinned by remember(existingNote?.id) { mutableStateOf(existingNote?.pinned ?: false) }
    var monoFont by remember(existingNote?.id) { mutableStateOf(existingNote?.monoFont ?: false) }

    var isSaving by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showCustomCategoryDialog by remember { mutableStateOf(false) }
    var customCategoryInput by remember { mutableStateOf("") }

    val chipCategories = remember(availableCategories, category) {
        (availableCategories + category).distinct()
    }

    val hasContent = title.trim().isNotEmpty() || body.isNotBlank()
    val hasChanges = existingNote == null ||
        title != existingNote.title ||
        body != existingNote.body ||
        category != NoteCategories.normalize(existingNote.category) ||
        pinned != existingNote.pinned ||
        monoFont != existingNote.monoFont

    fun handleSaveAndClose(navigateAfterSave: Boolean = true) {
        if (!hasContent) {
            if (navigateAfterSave) onNavigateBack()
            return
        }
        if (isSaving) return
        isSaving = true
        viewModel.saveNote(
            existingNoteId = existingNote?.id,
            title = title,
            body = body,
            category = category,
            pinned = pinned,
            monoFont = monoFont,
        ) { success ->
            isSaving = false
            if (success && navigateAfterSave) {
                onNavigateBack()
            }
        }
    }

    BackHandler {
        if (hasContent && hasChanges && !isSaving) {
            handleSaveAndClose(navigateAfterSave = true)
        } else {
            onNavigateBack()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (hasContent && hasChanges && !isSaving) {
                                handleSaveAndClose(navigateAfterSave = true)
                            } else {
                                onNavigateBack()
                            }
                        },
                        modifier = Modifier.testTag("editor_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                title = {},
                actions = {
                    IconButton(
                        onClick = { monoFont = !monoFont },
                        modifier = Modifier.testTag("editor_mono_toggle"),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_code),
                            contentDescription = "Toggle monospace font",
                            tint = if (monoFont) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    IconButton(
                        onClick = { pinned = !pinned },
                        modifier = Modifier.testTag("editor_pin_toggle"),
                    ) {
                        Icon(
                            painter = painterResource(
                                if (pinned) R.drawable.ic_push_pin_filled else R.drawable.ic_push_pin_outlined
                            ),
                            contentDescription = if (pinned) "Unpin note" else "Pin note",
                            tint = if (pinned) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    if (body.isNotBlank()) {
                        IconButton(
                            onClick = {
                                copyText(context, "Private note", body)
                                scope.launch { snackbarHostState.showSnackbar("Note text copied") }
                            },
                            modifier = Modifier.testTag("editor_copy_button"),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_content_copy),
                                contentDescription = "Copy private text",
                            )
                        }
                    }
                    if (existingNote != null) {
                        IconButton(
                            onClick = { showDeleteDialog = true },
                            modifier = Modifier.testTag("editor_delete_button"),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_delete_outline),
                                contentDescription = stringResource(R.string.action_delete_note),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    Button(
                        onClick = { handleSaveAndClose(navigateAfterSave = true) },
                        enabled = hasContent && !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("editor_save_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSaving) "Saving..." else stringResource(R.string.action_save_note))
                    }
                },
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.navigationBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val wordCount = remember(body) {
                        body.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
                    }
                    Text(
                        text = "$wordCount words  •  ${body.length}/${PrivateNoteRepository.MAX_BODY_LENGTH} chars",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (monoFont) "MONO" else "SERIF/SANS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(chipCategories) { item ->
                    FilterChip(
                        selected = category.equals(item, ignoreCase = true),
                        onClick = { category = item },
                        label = { Text(item) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        modifier = Modifier.testTag("editor_category_${item.lowercase()}"),
                    )
                }
                item {
                    AssistChip(
                        onClick = {
                            customCategoryInput = ""
                            showCustomCategoryDialog = true
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text("Custom Tag") },
                        modifier = Modifier.testTag("editor_add_custom_category"),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            BasicTextField(
                value = title,
                onValueChange = { value ->
                    if (value.length <= PrivateNoteRepository.MAX_TITLE_LENGTH) {
                        title = value
                    }
                },
                textStyle = MaterialTheme.typography.headlineMedium.copy(
                    color = MaterialTheme.colorScheme.onBackground,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_title_input"),
                decorationBox = { innerTextField ->
                    if (title.isEmpty()) {
                        Text(
                            text = "Note title...",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        )
                    }
                    innerTextField()
                },
            )

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(14.dp))

            val bodyStyle = if (monoFont) {
                MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            } else {
                MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            BasicTextField(
                value = body,
                onValueChange = { value ->
                    if (value.length <= PrivateNoteRepository.MAX_BODY_LENGTH) {
                        body = value
                    }
                },
                textStyle = bodyStyle,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .testTag("editor_body_input"),
                decorationBox = { innerTextField ->
                    if (body.isEmpty()) {
                        Text(
                            text = "Write anything private here...",
                            style = bodyStyle.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            ),
                        )
                    }
                    innerTextField()
                },
            )
        }
    }

    if (showCustomCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showCustomCategoryDialog = false },
            title = { Text("Add Custom Category") },
            text = {
                OutlinedTextField(
                    value = customCategoryInput,
                    onValueChange = { value ->
                        if (value.length <= NoteCategories.MAX_LENGTH) {
                            customCategoryInput = value
                        }
                    },
                    label = { Text("Category name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_category_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = customCategoryInput.trim()
                        if (trimmed.isNotEmpty()) {
                            category = NoteCategories.normalize(trimmed)
                        }
                        showCustomCategoryDialog = false
                    },
                    enabled = customCategoryInput.trim().isNotEmpty(),
                    modifier = Modifier.testTag("confirm_custom_category_button"),
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomCategoryDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showDeleteDialog && existingNote != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete private note?") },
            text = { Text("This note will be permanently removed from your vault.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.deleteNote(existingNote.id) { deleted ->
                            if (deleted) onNavigateBack()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_delete_note_button"),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
