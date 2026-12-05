package com.csorca.orcaaitu.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.csorca.orcaaitu.data.local.SharedNoteEntity
import com.csorca.orcaaitu.domain.filter.NotificationFilter
import com.csorca.orcaaitu.domain.notes.SharedNoteRepositoryImpl
import com.csorca.orcaaitu.ui.components.AituIconKind
import com.csorca.orcaaitu.ui.components.AituVectorIcon
import com.csorca.orcaaitu.ui.components.pixelPanelFrame
import com.csorca.orcaaitu.ui.locale.LocalAppStrings
import com.csorca.orcaaitu.ui.theme.AppThemePreset
import com.csorca.orcaaitu.ui.theme.LocalAituColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class NoteFilterMode {
    ALL,
    PRIVATE,
    NORMAL,
    TRASH
}

@Composable
fun NotesScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { SharedNoteRepositoryImpl.getInstance(context) }

    val activeNotes by repository.getActiveNotesFlow().collectAsState(initial = emptyList())
    val trashNotes by repository.getTrashNotesFlow().collectAsState(initial = emptyList())

    var filterModeName by rememberSaveable { mutableStateOf(NoteFilterMode.ALL.name) }
    val filterMode = runCatching { NoteFilterMode.valueOf(filterModeName) }.getOrDefault(NoteFilterMode.ALL)
    val setFilterMode: (NoteFilterMode) -> Unit = { filterModeName = it.name }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }

    var editingNote by remember { mutableStateOf<SharedNoteEntity?>(null) }
    var showEditDialog by remember { mutableStateOf(false) }
    var previewTrashNote by remember { mutableStateOf<SharedNoteEntity?>(null) }

    var permanentDeleteTarget by remember { mutableStateOf<SharedNoteEntity?>(null) }
    var showClearTrashDialog by remember { mutableStateOf(false) }

    val strings = LocalAppStrings.current
    val palette = LocalAituColors.current
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(isSearchExpanded) {
        if (isSearchExpanded) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    // Accent-insensitive Filter calculation
    val normQuery = remember(searchQuery) { NotificationFilter.normalize(searchQuery) }
    val displayedNotes = remember(filterMode, normQuery, activeNotes, trashNotes) {
        val baseList = if (filterMode == NoteFilterMode.TRASH) trashNotes else activeNotes
        val categoryFiltered = when (filterMode) {
            NoteFilterMode.ALL -> baseList
            NoteFilterMode.PRIVATE -> baseList.filter { it.isPrivate }
            NoteFilterMode.NORMAL -> baseList.filter { !it.isPrivate }
            NoteFilterMode.TRASH -> baseList
        }
        if (normQuery.isBlank()) {
            categoryFiltered
        } else {
            categoryFiltered.filter { note ->
                NotificationFilter.normalize(note.title).contains(normQuery) ||
                    NotificationFilter.normalize(note.content).contains(normQuery)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Header Bar
            NotesHeader(
                trashCount = trashNotes.size,
                isTrashMode = filterMode == NoteFilterMode.TRASH,
                isSearchExpanded = isSearchExpanded,
                onToggleSearch = {
                    isSearchExpanded = !isSearchExpanded
                    if (!isSearchExpanded) searchQuery = ""
                },
                onToggleTrash = {
                    if (filterMode == NoteFilterMode.TRASH) {
                        setFilterMode(NoteFilterMode.ALL)
                    } else {
                        setFilterMode(NoteFilterMode.TRASH)
                    }
                }
            )

            // Collapsible Search Bar
            AnimatedVisibility(
                visible = isSearchExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                val isPixelNatureSearch = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = strings.notesSearchPlaceholder,
                            color = palette.textMuted,
                            fontSize = 14.sp
                        )
                    },
                    leadingIcon = {
                        AituVectorIcon(
                            kind = AituIconKind.SEARCH,
                            tint = palette.accent,
                            size = 18.dp
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                AituVectorIcon(
                                    kind = AituIconKind.CLOSE,
                                    tint = palette.textSecondary,
                                    size = 16.dp
                                )
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedContainerColor = palette.glassSurfaceInner,
                        unfocusedContainerColor = palette.glassSurfaceInner,
                        focusedBorderColor = if (isPixelNatureSearch) Color.Transparent else palette.accent,
                        unfocusedBorderColor = if (isPixelNatureSearch) Color.Transparent else palette.glassBorderSubtle
                    ),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 4.dp)
                        .then(
                            if (isPixelNatureSearch) {
                                Modifier.pixelPanelFrame(
                                    accentColor = palette.accent,
                                    cornerRadiusDp = 14.dp,
                                    subtle = true
                                )
                            } else {
                                Modifier
                            }
                        )
                        .focusRequester(searchFocusRequester)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Filter Chips
            val (privateCount, normalCount) = androidx.compose.runtime.remember(activeNotes) {
                val priv = activeNotes.count { it.isPrivate }
                priv to (activeNotes.size - priv)
            }
            NotesFilterChipsRow(
                currentMode = filterMode,
                allCount = activeNotes.size,
                privateCount = privateCount,
                normalCount = normalCount,
                onModeSelected = { setFilterMode(it) }
            )

            // Trash Mode Banner
            if (filterMode == NoteFilterMode.TRASH) {
                Spacer(modifier = Modifier.height(10.dp))
                TrashModeBanner(
                    trashCount = trashNotes.size,
                    onClearTrash = { showClearTrashDialog = true }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Note List
            if (displayedNotes.isEmpty()) {
                EmptyNotesView(
                    filterMode = filterMode,
                    searchQuery = searchQuery,
                    onCreateClick = {
                        editingNote = null
                        showEditDialog = true
                    }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    items(
                        items = displayedNotes,
                        key = { it.id }
                    ) { note ->
                        NoteCardItem(
                            note = note,
                            isTrash = filterMode == NoteFilterMode.TRASH,
                            onClick = {
                                if (filterMode == NoteFilterMode.TRASH) {
                                    previewTrashNote = note
                                } else {
                                    editingNote = note
                                    showEditDialog = true
                                }
                            },
                            onCopy = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("AItu Note", "${note.title}\n\n${note.content}"))
                                Toast.makeText(context, "Đã sao chép ghi chú", Toast.LENGTH_SHORT).show()
                            },
                            onTogglePin = {
                                scope.launch {
                                    repository.togglePinNote(note.id)
                                }
                            },
                            onSoftDelete = {
                                scope.launch {
                                    repository.softDeleteNote(note.id)
                                    Toast.makeText(context, "Đã chuyển vào thùng rác", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onRestore = {
                                scope.launch {
                                    repository.restoreNote(note.id)
                                    Toast.makeText(context, "Đã khôi phục ghi chú", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onPermanentDelete = {
                                permanentDeleteTarget = note
                            }
                        )
                    }
                }
            }
        }

        // Floating Action Button for creating new note (Only in active mode)
        if (filterMode != NoteFilterMode.TRASH) {
            val isPixelNatureFab = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
            FloatingActionButton(
                onClick = {
                    editingNote = null
                    showEditDialog = true
                },
                containerColor = palette.primary,
                contentColor = palette.onPrimary,
                shape = if (isPixelNatureFab) RoundedCornerShape(4.dp) else CircleShape,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(24.dp)
                    .then(
                        if (isPixelNatureFab) {
                            Modifier.pixelPanelFrame(
                                accentColor = palette.accent,
                                cornerRadiusDp = 4.dp,
                                subtle = false
                            )
                        } else {
                            Modifier
                        }
                    )
            ) {
                AituVectorIcon(
                    kind = AituIconKind.PLUS,
                    tint = palette.onPrimary,
                    size = 22.dp
                )
            }
        }
    }

    // Note Edit Dialog
    if (showEditDialog) {
        NoteEditDialog(
            note = editingNote,
            onDismiss = { showEditDialog = false },
            onSave = { title, content, isPrivate ->
                scope.launch {
                    if (editingNote == null) {
                        repository.createNote(
                            title = title,
                            content = content,
                            isPrivate = isPrivate,
                            isPinned = false
                        )
                        Toast.makeText(context, "Đã tạo ghi chú mới", Toast.LENGTH_SHORT).show()
                    } else {
                        val current = editingNote!!
                        repository.updateNote(
                            id = current.id,
                            title = title,
                            content = content,
                            isPrivate = isPrivate,
                            isPinned = current.isPinned
                        )
                        Toast.makeText(context, "Đã lưu cập nhật ghi chú", Toast.LENGTH_SHORT).show()
                    }
                    showEditDialog = false
                }
            }
        )
    }

    // Trash Note Read-Only Preview Dialog
    if (previewTrashNote != null) {
        val target = previewTrashNote!!
        AlertDialog(
            onDismissRequest = { previewTrashNote = null },
            containerColor = palette.surface,
            shape = RoundedCornerShape(20.dp),
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = target.title,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { previewTrashNote = null }, modifier = Modifier.size(28.dp)) {
                        AituVectorIcon(
                            kind = AituIconKind.CLOSE,
                            tint = palette.textSecondary,
                            size = 18.dp
                        )
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = target.content.ifBlank { "(Chưa có nội dung)" },
                        color = if (target.content.isBlank()) palette.textMuted else palette.textSecondary,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            repository.restoreNote(target.id)
                            previewTrashNote = null
                            Toast.makeText(context, "Đã khôi phục ghi chú", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.onPrimary)
                ) {
                    Text("Khôi phục", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val toDelete = target
                        previewTrashNote = null
                        permanentDeleteTarget = toDelete
                    }
                ) {
                    Text("Xóa vĩnh viễn", color = palette.rose, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    // Permanent Delete Confirmation Dialog
    if (permanentDeleteTarget != null) {
        val target = permanentDeleteTarget!!
        AlertDialog(
            onDismissRequest = { permanentDeleteTarget = null },
            containerColor = palette.surface,
            title = {
                Text(
                    text = "Xóa vĩnh viễn ghi chú?",
                    color = palette.rose,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Ghi chú \"${target.title}\" sẽ bị xóa vĩnh viễn khỏi thiết bị và không thể khôi phục lại. Bạn có chắc chắn không?",
                    color = palette.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            repository.permanentDeleteNote(target.id)
                            permanentDeleteTarget = null
                            Toast.makeText(context, "Đã xóa vĩnh viễn ghi chú", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.rose)
                ) {
                    Text("Xóa vĩnh viễn", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { permanentDeleteTarget = null }) {
                    Text("Hủy", color = palette.textSecondary)
                }
            }
        )
    }

    // Clear Trash Confirmation Dialog
    if (showClearTrashDialog) {
        AlertDialog(
            onDismissRequest = { showClearTrashDialog = false },
            containerColor = palette.surface,
            title = {
                Text(
                    text = "Dọn sạch thùng rác?",
                    color = palette.rose,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Tất cả các ghi chú trong thùng rác (${trashNotes.size} ghi chú) sẽ bị xóa vĩnh viễn. Hành động này không thể hoàn tác.",
                    color = palette.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            repository.clearTrash()
                            showClearTrashDialog = false
                            Toast.makeText(context, "Đã dọn sạch thùng rác", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.rose)
                ) {
                    Text("Dọn sạch", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearTrashDialog = false }) {
                    Text("Hủy", color = palette.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun NotesHeader(
    trashCount: Int,
    isTrashMode: Boolean,
    isSearchExpanded: Boolean,
    onToggleSearch: () -> Unit,
    onToggleTrash: () -> Unit
) {
    val strings = LocalAppStrings.current
    val palette = LocalAituColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = strings.notesTitle,
            color = palette.textPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onToggleSearch) {
                AituVectorIcon(
                    kind = AituIconKind.SEARCH,
                    tint = if (isSearchExpanded) palette.accent else palette.textSecondary,
                    active = isSearchExpanded,
                    size = 20.dp
                )
            }

            IconButton(onClick = onToggleTrash) {
                Box {
                    AituVectorIcon(
                        kind = if (isTrashMode) AituIconKind.RESTORE else AituIconKind.TRASH,
                        tint = if (isTrashMode) palette.rose else palette.textSecondary,
                        size = 20.dp
                    )
                    if (!isTrashMode && trashCount > 0) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(palette.rose)
                                .align(Alignment.TopEnd)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotesFilterChipsRow(
    currentMode: NoteFilterMode,
    allCount: Int,
    privateCount: Int,
    normalCount: Int,
    onModeSelected: (NoteFilterMode) -> Unit
) {
    val strings = LocalAppStrings.current
    val palette = LocalAituColors.current
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FilterChipItem(
                label = "${strings.notesFilterAll} ($allCount)",
                selected = currentMode == NoteFilterMode.ALL,
                highlightColor = palette.primary,
                onClick = { onModeSelected(NoteFilterMode.ALL) }
            )
        }
        item {
            FilterChipItem(
                label = "${strings.notesFilterPrivate} ($privateCount)",
                selected = currentMode == NoteFilterMode.PRIVATE,
                leadingIcon = AituIconKind.LOCK,
                highlightColor = palette.accent,
                onClick = { onModeSelected(NoteFilterMode.PRIVATE) }
            )
        }
        item {
            FilterChipItem(
                label = "${strings.notesFilterNormal} ($normalCount)",
                selected = currentMode == NoteFilterMode.NORMAL,
                highlightColor = palette.primary,
                onClick = { onModeSelected(NoteFilterMode.NORMAL) }
            )
        }
    }
}

@Composable
private fun FilterChipItem(
    label: String,
    selected: Boolean,
    leadingIcon: AituIconKind? = null,
    highlightColor: Color,
    onClick: () -> Unit
) {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    val containerBg = if (selected) highlightColor.copy(alpha = 0.16f) else palette.glassSurface
    val borderCol = if (selected) highlightColor else palette.glassBorderSubtle
    val textCol = if (selected) highlightColor else palette.textSecondary

    Box(
        modifier = Modifier
            .then(
                if (isPixelNature) {
                    Modifier.pixelPanelFrame(
                        accentColor = highlightColor,
                        cornerRadiusDp = 10.dp,
                        subtle = !selected
                    )
                } else {
                    Modifier.border(1.dp, borderCol, RoundedCornerShape(10.dp))
                }
            )
            .clip(RoundedCornerShape(10.dp))
            .background(containerBg)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (leadingIcon != null) {
                AituVectorIcon(
                    kind = leadingIcon,
                    tint = textCol,
                    active = selected,
                    secondaryFill = highlightColor.copy(alpha = 0.18f),
                    size = 13.dp
                )
            }
            Text(
                text = label,
                color = textCol,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}

@Composable
private fun TrashModeBanner(
    trashCount: Int,
    onClearTrash: () -> Unit
) {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = palette.rose.copy(alpha = 0.12f)),
        border = if (isPixelNature) null else BorderStroke(1.dp, palette.rose.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isPixelNature) {
                    Modifier.pixelPanelFrame(
                        accentColor = palette.rose,
                        cornerRadiusDp = 12.dp,
                        subtle = true
                    )
                } else {
                    Modifier
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AituVectorIcon(
                    kind = AituIconKind.DELETE_SWEEP,
                    tint = palette.rose,
                    size = 18.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Đang xem Thùng rác ($trashCount)",
                    color = palette.rose,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (trashCount > 0) {
                TextButton(
                    onClick = onClearTrash,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "Dọn sạch",
                        color = palette.rose,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun NoteCardItem(
    note: SharedNoteEntity,
    isTrash: Boolean,
    onClick: () -> Unit,
    onCopy: () -> Unit = {},
    onTogglePin: () -> Unit,
    onSoftDelete: () -> Unit,
    onRestore: () -> Unit,
    onPermanentDelete: () -> Unit
) {
    val palette = LocalAituColors.current
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    val formattedDate = remember(note.updatedAt) {
        try {
            dateFormat.format(Date(note.updatedAt))
        } catch (e: Exception) {
            "${note.updatedAt}"
        }
    }

    val cardBorder = if (note.isPrivate) {
        BorderStroke(1.dp, palette.accent.copy(alpha = 0.4f))
    } else {
        BorderStroke(1.dp, palette.glassBorderSubtle)
    }

    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = palette.glassSurface),
        border = if (isPixelNature) null else cardBorder,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isPixelNature) {
                    Modifier.pixelPanelFrame(
                        accentColor = if (note.isPrivate) palette.accent else palette.primary,
                        cornerRadiusDp = 16.dp,
                        subtle = !note.isPrivate
                    )
                } else {
                    Modifier
                }
            )
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (note.isPrivate) {
                        AituVectorIcon(
                            kind = AituIconKind.LOCK,
                            tint = palette.accent,
                            active = true,
                            secondaryFill = palette.accent.copy(alpha = 0.16f),
                            size = 14.dp
                        )
                    }
                }

                if (!isTrash) {
                    IconButton(
                        onClick = onTogglePin,
                        modifier = Modifier.size(28.dp)
                    ) {
                        AituVectorIcon(
                            kind = AituIconKind.BOOKMARK,
                            tint = if (note.isPinned) palette.emerald else palette.textMuted,
                            active = note.isPinned,
                            secondaryFill = palette.emerald.copy(alpha = 0.25f),
                            size = 18.dp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = note.title,
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = note.content.ifBlank { "(Chưa có nội dung)" },
                color = if (note.content.isBlank()) palette.textMuted else palette.textSecondary,
                fontSize = 13.5.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 18.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cập nhật: $formattedDate",
                    color = palette.textMuted,
                    fontSize = 11.5.sp
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isTrash) {
                        IconButton(
                            onClick = onRestore,
                            modifier = Modifier.size(32.dp)
                        ) {
                            AituVectorIcon(
                                kind = AituIconKind.RESTORE,
                                tint = palette.accent,
                                size = 18.dp
                            )
                        }
                        IconButton(
                            onClick = onPermanentDelete,
                            modifier = Modifier.size(32.dp)
                        ) {
                            AituVectorIcon(
                                kind = AituIconKind.DELETE_FOREVER,
                                tint = palette.rose,
                                size = 18.dp
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onCopy,
                            modifier = Modifier.size(32.dp)
                        ) {
                            AituVectorIcon(
                                kind = AituIconKind.COPY,
                                tint = palette.textSecondary,
                                size = 16.dp
                            )
                        }
                        IconButton(
                            onClick = onSoftDelete,
                            modifier = Modifier.size(32.dp)
                        ) {
                            AituVectorIcon(
                                kind = AituIconKind.TRASH,
                                tint = palette.textMuted,
                                size = 16.dp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyNotesView(
    filterMode: NoteFilterMode,
    searchQuery: String,
    onCreateClick: () -> Unit
) {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        val (iconKind, title, desc) = when {
            searchQuery.isNotBlank() -> Triple(
                AituIconKind.SEARCH,
                "Không tìm thấy kết quả",
                "Không có ghi chú nào khớp với từ khóa \"$searchQuery\"."
            )
            filterMode == NoteFilterMode.TRASH -> Triple(
                AituIconKind.DELETE_SWEEP,
                "Thùng rác trống",
                "Chưa có ghi chú nào bị xóa tạm thời."
            )
            filterMode == NoteFilterMode.PRIVATE -> Triple(
                AituIconKind.LOCK,
                "Chưa có ghi chú riêng tư",
                "Tạo ghi chú và bật cờ riêng tư để bảo vệ bằng Sealed Pointer (0 byte gửi ra mạng)."
            )
            else -> Triple(
                AituIconKind.NOTES,
                "Kho ghi chú đang trống",
                "Tạo ghi chú mới hoặc để Trợ lý AI tự động lưu lại các thông tin quan trọng."
            )
        }

        val badgeColor = if (filterMode == NoteFilterMode.TRASH) palette.rose else palette.accent
        Box(
            modifier = Modifier
                .size(64.dp)
                .then(
                    if (isPixelNature) {
                        Modifier
                            .background(palette.glassSurfaceInner, RoundedCornerShape(4.dp))
                            .pixelPanelFrame(accentColor = badgeColor, cornerRadiusDp = 4.dp, subtle = false)
                    } else {
                        Modifier
                            .clip(CircleShape)
                            .background(palette.glassSurfaceInner)
                            .border(1.dp, palette.glassBorderSubtle, CircleShape)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            AituVectorIcon(
                kind = iconKind,
                tint = badgeColor,
                active = true,
                size = 28.dp
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = title,
            color = palette.textPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = desc,
            color = palette.textSecondary,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 32.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )

        if (filterMode != NoteFilterMode.TRASH && searchQuery.isBlank()) {
            Spacer(modifier = Modifier.height(20.dp))
            OutlinedButton(
                onClick = onCreateClick,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, palette.accent),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.accent)
            ) {
                AituVectorIcon(
                    kind = AituIconKind.PLUS,
                    tint = palette.accent,
                    size = 16.dp
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Tạo Ghi Chú Mới", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun NoteEditDialog(
    note: SharedNoteEntity?,
    onDismiss: () -> Unit,
    onSave: (title: String, content: String, isPrivate: Boolean) -> Unit
) {
    val palette = LocalAituColors.current
    var title by remember { mutableStateOf(note?.title.orEmpty()) }
    var content by remember { mutableStateOf(note?.content.orEmpty()) }
    var isPrivate by remember { mutableStateOf(note?.isPrivate ?: false) }
    var showExplanation by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        shape = RoundedCornerShape(20.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (note == null) "Tạo Ghi Chú Mới" else "Chỉnh Sửa Ghi Chú #${note.id}",
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    AituVectorIcon(
                        kind = AituIconKind.CLOSE,
                        tint = palette.textSecondary,
                        size = 18.dp
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Tiêu đề", color = palette.textSecondary) },
                    placeholder = { Text("Nhập tiêu đề ghi chú...", color = palette.textMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.glassBorderSubtle,
                        focusedContainerColor = palette.glassSurfaceInner,
                        unfocusedContainerColor = palette.glassSurfaceInner
                    ),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Nội dung", color = palette.textSecondary) },
                    placeholder = { Text("Nhập nội dung chi tiết...", color = palette.textMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.glassBorderSubtle,
                        focusedContainerColor = palette.glassSurfaceInner,
                        unfocusedContainerColor = palette.glassSurfaceInner
                    ),
                    shape = RoundedCornerShape(12.dp),
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth()
                )

                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isPrivate) palette.accent.copy(alpha = 0.12f) else palette.glassSurfaceInner
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isPrivate) palette.accent.copy(alpha = 0.4f) else palette.glassBorderSubtle
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isPrivate) {
                                    AituVectorIcon(
                                        kind = AituIconKind.LOCK,
                                        tint = palette.accent,
                                        active = true,
                                        size = 18.dp
                                    )
                                } else {
                                    AituVectorIcon(
                                        kind = AituIconKind.LOCK_OPEN,
                                        tint = palette.textSecondary,
                                        size = 18.dp
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Ghi chú riêng tư",
                                        color = if (isPrivate) palette.accent else palette.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = "AI không thể đọc nội dung cũ",
                                        color = palette.textMuted,
                                        fontSize = 11.sp
                                    )
                                }
                            }

                            Switch(
                                checked = isPrivate,
                                onCheckedChange = { isPrivate = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = palette.onPrimary,
                                    checkedTrackColor = palette.primary,
                                    uncheckedThumbColor = palette.textMuted,
                                    uncheckedTrackColor = palette.surfaceVariant
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clickable { showExplanation = !showExplanation }
                                .padding(vertical = 2.dp)
                        ) {
                            AituVectorIcon(
                                kind = AituIconKind.HELP,
                                tint = palette.accent,
                                size = 14.dp
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (showExplanation) "Thu gọn giải thích" else "Cách bảo vệ ghi chú riêng tư",
                                color = palette.accent,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        if (showExplanation || isPrivate) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.background.copy(alpha = 0.5f))
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = "Bảo vệ quyền riêng tư trên thiết bị:\n" +
                                        "• Nội dung ghi chú riêng tư không bao giờ bị gửi lên AI.\n" +
                                        "• AI chỉ thấy tên ghi chú để mở thẻ cho bạn tự xem hoặc nối thêm ghi chú mới ở cuối.\n" +
                                        "• AI bị chặn hoàn toàn việc sửa đè hoặc xóa ghi chú riêng tư.",
                                    color = palette.textSecondary,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalTitle = title.trim().ifBlank { "Ghi chú không tên" }
                    onSave(finalTitle, content.trim(), isPrivate)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.primary,
                    contentColor = palette.onPrimary
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "Lưu Ghi Chú",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy", color = palette.textSecondary)
            }
        }
    )
}
