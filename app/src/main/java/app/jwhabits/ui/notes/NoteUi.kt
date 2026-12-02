package app.jwhabits.ui.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.jwhabits.JwHabitsApp
import app.jwhabits.data.AppDatabase
import app.jwhabits.data.NoteEntity
import app.jwhabits.data.NoteRepository
import app.jwhabits.data.NoteTarget
import app.jwhabits.domain.NoteFilter
import app.jwhabits.domain.NoteItem
import app.jwhabits.domain.NoteList
import app.jwhabits.ui.LocalUndoer
import app.jwhabits.ui.units.OfferNote
import app.jwhabits.ui.units.UnitDatePickerDialog
import app.jwhabits.ui.units.UnitViewModel
import app.jwhabits.ui.units.openLink
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 「ひとこと」の入力シートを開く入口。AppRoot が1つだけ持つ。 */
class NoteEditor(val open: (NoteTarget) -> Unit)

val LocalNoteEditor = staticCompositionLocalOf<NoteEditor> { error("NoteEditor not provided") }

/** 記録のあとのスナックバー用。「ひとこと」を押すと入力シートが開く。 */
@Composable
fun rememberOfferNote(): OfferNote {
    val undoer = LocalUndoer.current
    val editor = LocalNoteEditor.current
    return remember(undoer, editor) {
        { message, target, undo -> undoer.offer(message, undo, target?.let { t -> { editor.open(t) } }) }
    }
}

@Composable
private fun noteRepo(): NoteRepository = (LocalContext.current.applicationContext as JwHabitsApp).notes

/** 小さな点（メモあり）の色：読んだマス（濃い色）と未読のマスのどちらでも見えるように。 */
@Composable
fun NoteDot(onFilled: Boolean, modifier: Modifier = Modifier, size: Int = 7) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier.size(size.dp).background(if (onFilled) scheme.onPrimary else scheme.tertiary, CircleShape))
}

/**
 * 単位のシート：「読んだ」のON/OFF（今の周の単位のときだけ）と、ひとこと（1行・60字）。
 * 保存で閉じる。空で保存すると削除。閉じるだけなら文字は保存しない（スイッチはすぐ反映）。
 * vm があり、今の周の数あり資料の単位なら「読んだ」の行を出す。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteSheet(target: NoteTarget, vm: UnitViewModel?, onDismiss: () -> Unit) {
    val repo = noteRepo()
    val context = LocalContext.current
    val unitState = vm?.state?.collectAsStateWithLifecycle()?.value
    val index = target.unitIndex
    val showRead = vm != null && unitState != null && unitState.loaded && index != null &&
        !unitState.countless && unitState.round == target.round
    val record = if (showRead && index != null) unitState?.read?.get(index) else null
    val link = if (showRead && index != null) unitState?.linkFor(index) else null
    val subtitle = if (showRead && target.materialId != AppDatabase.MATERIAL_BIBLE_READING) unitState?.material?.title else null
    var pickDate by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var existing by remember(target) { mutableStateOf<NoteEntity?>(null) }
    var previous by remember(target) { mutableStateOf<List<NoteEntity>>(emptyList()) }
    var loaded by remember(target) { mutableStateOf(false) }
    var text by remember(target) { mutableStateOf(TextFieldValue("")) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(target) {
        val e = repo.get(target)
        existing = e
        previous = repo.previous(target)
        text = TextFieldValue(e?.text.orEmpty(), TextRange((e?.text ?: "").length))
        loaded = true
    }
    LaunchedEffect(loaded) {
        if (!loaded || !target.autoFocus) return@LaunchedEffect
        delay(100)
        try { focus.requestFocus() } catch (_: IllegalStateException) { }
        keyboard?.show()
    }

    fun save() {
        val value = text.text
        scope.launch { repo.save(target, value); onDismiss() }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(target.title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (showRead && index != null && vm != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("読んだ", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = record != null, onCheckedChange = { vm.setRead(index, it) })
                }
                if (record != null) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${NoteList.shortJa(record.date)}に読んだ", Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { pickDate = true }) { Text("日を直す") }
                    }
                }
            }
            previous.forEach { p ->
                Text(
                    "前回（${NoteList.slashDate(p.date)}）：${p.text}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = text,
                onValueChange = { v -> if (loaded) text = if (v.text.length > NoteList.MAX_LENGTH) v.copy(text = v.text.take(NoteList.MAX_LENGTH)) else v },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                singleLine = true,
                label = { Text("ひとこと") },
                supportingText = { Text("${text.text.length}/${NoteList.MAX_LENGTH}", Modifier.fillMaxWidth(), textAlign = TextAlign.End) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (link != null) {
                    OutlinedButton(onClick = { openLink(context, link) }) { Text("JW Libraryで開く") }
                }
                Box(Modifier.weight(1f))
                if (existing != null) {
                    TextButton(onClick = { scope.launch { repo.delete(target); onDismiss() } }) { Text("削除") }
                }
                Button(onClick = { save() }) { Text("保存") }
            }
        }
    }

    if (pickDate && record != null && index != null && vm != null) {
        UnitDatePickerDialog(
            title = target.title,
            initial = record.date,
            today = vm.today(),
            onSave = { vm.setDate(index, it) },
            onDismiss = { pickDate = false },
        )
    }
}

/** 一覧の行から編集するときの行き先。 */
fun NoteItem.toTarget() = NoteTarget(
    materialId, round, unitIndex, date,
    if (unitIndex == null) "$title ${NoteList.shortJa(date)}" else title,
)

/** 「ひとこと」の一覧。アプリの上に全画面で重ねる（Dialog は使わない）。 */
@Composable
fun NoteListScreen(onBack: () -> Unit) {
    val repo = noteRepo()
    val editor = LocalNoteEditor.current
    val all by repo.items.collectAsStateWithLifecycle(initialValue = emptyList())
    var filter by rememberSaveable { mutableStateOf(NoteFilter.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    val months = remember(all, filter, query) { NoteList.groupByMonth(NoteList.filter(all, filter, query)) }

    BackHandler(onBack = onBack)
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "今日の画面へ") }
                Text("ひとこと", style = MaterialTheme.typography.titleLarge)
            }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NoteFilter.entries.forEach { f ->
                    FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
                }
            }
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("さがす") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (months.isEmpty()) {
                Text(
                    if (all.isEmpty()) "まだひとことはありません。記録のあとの「ひとこと」や、マスの長押しから書けます。" else "見つかりませんでした。",
                    Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(Modifier.weight(1f)) {
                months.forEach { m ->
                    item(key = "month-${m.month}") {
                        Text(
                            NoteList.monthLabel(m.month),
                            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 16.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    items(m.items, key = { it.id }) { n ->
                        Column(
                            Modifier.fillMaxWidth().clickable { editor.open(n.toTarget()) }.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(NoteList.dayLabel(n.date), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(n.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(n.text, style = MaterialTheme.typography.bodyMedium)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
