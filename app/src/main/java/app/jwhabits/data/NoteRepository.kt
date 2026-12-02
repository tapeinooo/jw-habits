package app.jwhabits.data

import app.jwhabits.domain.NoteItem
import app.jwhabits.domain.NoteList
import app.jwhabits.domain.StudyTemplates
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate

/** メモを付ける先。unitIndex が null なら数を決めない資料（date が決め手）。 */
data class NoteTarget(
    val materialId: Long,
    val round: Int,
    val unitIndex: Int?,
    val date: LocalDate,
    val title: String,
    /** 開いたらすぐ入力欄にキーボードを出す（長押しで開いたときは出さない：「読んだ」だけ切り替えたいこともあるので）。 */
    val autoFocus: Boolean = true,
)

/** 「ひとこと」。記録（UnitRepository）とは独立で、記録を元に戻してもメモは残る。 */
class NoteRepository(db: AppDatabase) {
    private val notes = db.noteDao()
    private val materials = db.materialDao()

    fun observeRound(materialId: Long, round: Int): Flow<List<NoteEntity>> = notes.observeRound(materialId, round)

    /** 一覧用：全メモ（新しい順）に資料の情報を付ける。 */
    val items: Flow<List<NoteItem>> = combine(notes.observeAll(), materials.observeAll()) { list, ms ->
        val byId = ms.associateBy { it.id }
        list.mapNotNull { n ->
            val m = byId[n.materialId] ?: return@mapNotNull null
            NoteItem(
                id = n.id, materialId = n.materialId, habitId = m.habitId, round = n.round, unitIndex = n.unitIndex,
                date = n.date,
                title = n.unitIndex?.let { StudyTemplates.unitName(m.template, m.unitLabel, it) } ?: m.title,
                text = n.text, updatedAt = n.updatedAt,
            )
        }
    }

    suspend fun get(t: NoteTarget): NoteEntity? =
        if (t.unitIndex != null) notes.getUnit(t.materialId, t.round, t.unitIndex) else notes.getByDate(t.materialId, t.date)

    /** 前の周までの同じ単位のメモ（新しい周が先）。 */
    suspend fun previous(t: NoteTarget, limit: Int = 3): List<NoteEntity> =
        t.unitIndex?.let { notes.getPrevious(t.materialId, it, t.round, limit) }.orEmpty()

    suspend fun previous(materialId: Long, unitIndex: Int, round: Int, limit: Int = 3): List<NoteEntity> =
        notes.getPrevious(materialId, unitIndex, round, limit)

    /** 空なら削除。60字・前後の空白は整える。 */
    suspend fun save(t: NoteTarget, text: String) {
        val clean = NoteList.normalize(text)
        val existing = get(t)
        if (clean.isEmpty()) {
            existing?.let { notes.delete(it.id) }
        } else {
            val now = System.currentTimeMillis()
            notes.upsert(
                existing?.copy(text = clean, updatedAt = now)
                    ?: NoteEntity(materialId = t.materialId, round = t.round, unitIndex = t.unitIndex, date = t.date, text = clean, updatedAt = now)
            )
        }
    }

    suspend fun delete(t: NoteTarget) {
        get(t)?.let { notes.delete(it.id) }
    }
}
