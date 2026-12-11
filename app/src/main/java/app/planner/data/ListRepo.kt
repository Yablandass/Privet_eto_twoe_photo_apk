package app.planner.data

import android.content.Context

class ListSnapshot(val list: CheckListEntity, val items: List<CheckItemEntity>)

/** Списки с пунктами. Состояние пунктов хранится в базе, поэтому переживает закрытие приложения. */
class ListRepo(c: Context) {
    private val dao = AppDb.get(c).lists()

    fun observeLists() = dao.observeLists()
    fun observeItems() = dao.observeItems()

    suspend fun saveList(l: CheckListEntity): Long = dao.putList(l.copy(updatedAt = System.currentTimeMillis()))

    suspend fun addItem(listId: Long, text: String): Long {
        val pos = dao.maxPos(listId) + 1
        val id = dao.putItem(CheckItemEntity(listId = listId, text = text, position = pos, updatedAt = System.currentTimeMillis()))
        touch(listId)
        return id
    }

    /** Нажатие на круг: обычный ↔ выполнен. Отменённый пункт сначала возвращается в обычный. */
    suspend fun toggleDone(i: CheckItemEntity) {
        dao.setState(i.id, if (i.state == ItemState.DONE) ItemState.NORMAL else ItemState.DONE, System.currentTimeMillis())
        touch(i.listId)
    }

    /** Нажатие на красный крестик: пункт становится отменённым; повторное нажатие возвращает его. */
    suspend fun toggleCancel(i: CheckItemEntity) {
        dao.setState(i.id, if (i.state == ItemState.CANCELLED) ItemState.NORMAL else ItemState.CANCELLED, System.currentTimeMillis())
        touch(i.listId)
    }

    suspend fun restoreItem(i: CheckItemEntity) { dao.putItem(i) }

    suspend fun deleteList(id: Long): ListSnapshot? {
        val l = dao.list(id) ?: return null
        val items = dao.itemsOf(id)
        dao.deleteItemsOf(id); dao.deleteList(id)
        return ListSnapshot(l, items)
    }

    suspend fun restoreList(s: ListSnapshot) { dao.putList(s.list); dao.putItems(s.items) }

    suspend fun editItem(i: CheckItemEntity, text: String) {
        dao.putItem(i.copy(text = text, updatedAt = System.currentTimeMillis())); touch(i.listId)
    }

    suspend fun deleteItem(i: CheckItemEntity) { dao.deleteItem(i.id); touch(i.listId) }

    /** Поменять пункт местами с соседом (dir = -1 вверх, +1 вниз). Возвращает прежние пункты для отмены. */
    suspend fun move(items: List<CheckItemEntity>, index: Int, dir: Int): List<CheckItemEntity>? {
        val j = index + dir
        if (index !in items.indices || j !in items.indices) return null
        val a = items[index]; val b = items[j]
        // позиции в базе могут совпадать, поэтому записываем явно обновлённый порядок для всего списка
        val reordered = items.toMutableList().also { it[index] = b; it[j] = a }
        dao.putItems(reordered.mapIndexed { n, it -> it.copy(position = n) })
        touch(a.listId)
        return items
    }

    suspend fun putAll(items: List<CheckItemEntity>) { dao.putItems(items) }

    /** Перенести пункт в другой список (в конец). */
    suspend fun moveToList(i: CheckItemEntity, newListId: Long) {
        val pos = dao.maxPos(newListId) + 1
        dao.putItem(i.copy(listId = newListId, position = pos, updatedAt = System.currentTimeMillis()))
        touch(i.listId); touch(newListId)
    }

    suspend fun editList(l: CheckListEntity, title: String, description: String) {
        dao.putList(l.copy(title = title, description = description, updatedAt = System.currentTimeMillis()))
    }

    /** Копия списка с чистыми отметками. Возвращает номер копии. */
    suspend fun duplicate(l: CheckListEntity): Long {
        val id = dao.putList(CheckListEntity(title = l.title + " (копия)", description = l.description, updatedAt = System.currentTimeMillis()))
        dao.putItems(dao.itemsOf(l.id).map { it.copy(id = 0, listId = id, state = ItemState.NORMAL) })
        return id
    }

    /** Снять отметки «выполнено» (отменённые остаются). Возвращает затронутые пункты для Undo. */
    suspend fun clearDone(listId: Long): List<CheckItemEntity> {
        val old = dao.markedOf(listId).filter { it.state == ItemState.DONE }
        dao.resetStates(listId, listOf(ItemState.DONE), System.currentTimeMillis()); touch(listId)
        return old
    }

    /** Сбросить список к исходному состоянию: все пункты снова обычные. */
    suspend fun resetAll(listId: Long): List<CheckItemEntity> {
        val old = dao.markedOf(listId)
        dao.resetStates(listId, listOf(ItemState.DONE, ItemState.CANCELLED), System.currentTimeMillis()); touch(listId)
        return old
    }

    private suspend fun touch(listId: Long) {
        dao.list(listId)?.let { dao.putList(it.copy(updatedAt = System.currentTimeMillis())) }
    }
}
