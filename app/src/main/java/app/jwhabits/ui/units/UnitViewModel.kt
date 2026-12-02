package app.jwhabits.ui.units

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.jwhabits.JwHabitsApp
import app.jwhabits.data.MaterialEntity
import app.jwhabits.data.NoteRepository
import app.jwhabits.data.NoteTarget
import app.jwhabits.domain.NoteList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import app.jwhabits.data.UnitRecordEntity
import app.jwhabits.data.UnitRepository
import app.jwhabits.domain.BibleBook
import app.jwhabits.domain.ReadMark
import app.jwhabits.domain.ReadingProgress
import app.jwhabits.domain.StudyTemplates
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class UnitUiState(
    val loaded: Boolean = false,
    val material: MaterialEntity? = null,
    val round: Int = 1,
    /** 単位の数。数を決めない資料は 0 */
    val total: Int = 0,
    /** 単位の番号（0始まり） → 記録 */
    val read: Map<Int, UnitRecordEntity> = emptyMap(),
    /** 数を決めない資料の記録（新しい順） */
    val log: List<UnitRecordEntity> = emptyList(),
    val nextIndex: Int? = null,
    val todayCount: Int = 0,
    val today: LocalDate = LocalDate.now(),
    /** 今の周でメモのある単位の番号（数のある資料） */
    val notes: Set<Int> = emptySet(),
    /** メモのある日（数を決めない資料） */
    val noteDates: Set<LocalDate> = emptySet(),
) {
    val countless: Boolean get() = material != null && material.unitCount == null
    val readCount: Int get() = read.keys.count { it < total }
    val allDone: Boolean get() = loaded && !countless && total > 0 && readCount >= total
    fun readIn(book: BibleBook): Int = (book.firstIndex until book.firstIndex + book.chapters).count { it in read }

    fun nameOf(index: Int): String =
        StudyTemplates.unitName(material?.template, material?.unitLabel.orEmpty(), index)

    /** 単位（0始まり）にメモを付けるときの行き先。 */
    fun noteTargetFor(index: Int, date: LocalDate): NoteTarget? =
        material?.let { NoteTarget(it.id, round, index, date, nameOf(index)) }

    /** 数を決めない資料の、日ごとのメモの行き先。 */
    fun countlessNoteTarget(date: LocalDate): NoteTarget? =
        material?.let { NoteTarget(it.id, round, null, date, "${it.title} ${NoteList.shortJa(date)}") }

    fun linkFor(index: Int?): String? = material?.let {
        StudyTemplates.linkFor(it.template, it.link, it.issue, index, index?.let(read::get)?.link)
    }
}

typealias OfferUndo = (String, suspend () -> Unit) -> Unit

/** 記録のあとの知らせ。target があれば「ひとこと」ボタンも出る。 */
typealias OfferNote = (String, NoteTarget?, suspend () -> Unit) -> Unit

@OptIn(ExperimentalCoroutinesApi::class)
class UnitViewModel(private val repo: UnitRepository, private val notes: NoteRepository) : ViewModel() {

    val state: StateFlow<UnitUiState> = repo.snapshot.flatMapLatest { s ->
        combine(repo.todayFlow, notes.observeRound(s.material.id, s.material.round)) { today, noteList ->
            val total = s.material.unitCount ?: 0
            UnitUiState(
                loaded = true,
                material = s.material,
                round = s.material.round,
                total = total,
                read = s.records.associateBy { it.unitIndex },
                log = if (s.material.unitCount == null) s.records.sortedWith(compareByDescending<UnitRecordEntity> { it.date }.thenByDescending { it.unitIndex }) else emptyList(),
                nextIndex = ReadingProgress.nextUnread(s.records.map { ReadMark(it.id, it.unitIndex) }, total),
                todayCount = s.records.count { it.date == today },
                today = today,
                notes = noteList.mapNotNullTo(HashSet()) { it.unitIndex },
                noteDates = noteList.filter { it.unitIndex == null }.mapTo(HashSet()) { it.date },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UnitUiState())

    /** 記録して、元に戻す処理を onUndo に渡す。記録したときは「ひとこと」の行き先も渡す。 */
    fun toggle(index: Int, onUndo: OfferNote) = viewModelScope.launch {
        val s = state.value
        val label = s.nameOf(index)
        val undo = repo.toggle(index)
        if (undo.marked > 0) {
            val suffix = NoteList.snackbarSuffix(previousText(s, index)).orEmpty()
            onUndo("$label を記録しました$suffix", s.noteTargetFor(index, repo.today()), undo.run)
        } else {
            onUndo("$label の記録を取り消しました", null, undo.run)
        }
    }

    /** 「読んだ」のON/OFF（シート用）。ONは今日の日付で記録、OFFは記録を消す。ひとことは消さない。 */
    fun setRead(index: Int, read: Boolean) = viewModelScope.launch {
        if (state.value.read.containsKey(index) != read) repo.toggle(index)
    }

    /** まとめて記録。「ひとこと」は範囲の最後の単位に付く。 */
    fun markRange(indices: Collection<Int>, onUndo: OfferNote) = viewModelScope.launch {
        val s = state.value
        val unit = s.material?.unitLabel.orEmpty()
        val undo = repo.markAll(indices)
        if (undo.marked > 0) {
            val last = indices.max()
            val suffix = NoteList.snackbarSuffix(previousText(s, last)).orEmpty()
            onUndo("${undo.marked}${unit}をまとめて記録しました$suffix", s.noteTargetFor(last, repo.today()), undo.run)
        }
    }

    fun addLog(onUndo: OfferNote) = viewModelScope.launch {
        val undo = repo.addLog()
        if (undo.marked > 0) onUndo("今日の記録を追加しました", state.value.countlessNoteTarget(repo.today()), undo.run)
    }

    private suspend fun previousText(s: UnitUiState, index: Int): String? =
        s.material?.let { notes.previous(it.id, index, s.round, 1).firstOrNull()?.text }

    fun removeLog(record: UnitRecordEntity, onUndo: OfferUndo) = viewModelScope.launch {
        val undo = repo.removeLog(record)
        onUndo("記録を削除しました", undo.run)
    }

    fun setDate(index: Int, date: LocalDate) = viewModelScope.launch { repo.setDate(index, date) }

    fun startNextRound() = viewModelScope.launch { repo.startNextRound() }

    fun today(): LocalDate = repo.today()

    companion object {
        fun factory(materialId: Long) = viewModelFactory {
            initializer { (this[APPLICATION_KEY] as JwHabitsApp).let { UnitViewModel(it.unitRepo(materialId), it.notes) } }
        }

        fun key(materialId: Long) = "unit-$materialId"
    }
}
