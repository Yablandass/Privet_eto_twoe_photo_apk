package app.planner.data

import android.content.Context

class ShopSnapshot(val list: ShopListEntity, val items: List<ShopItemEntity>)

/** Закупки: списки покупок по магазинам, позиции с отделами и галочками. */
class ShopRepo(c: Context) {
    private val dao = AppDb.get(c).shop()

    fun observeLists() = dao.observeLists()
    fun observeItems() = dao.observeItems()

    suspend fun saveList(l: ShopListEntity): Long =
        dao.putList(if (l.createdAt == 0L) l.copy(createdAt = System.currentTimeMillis()) else l)

    /** Добавить позицию в конец. id = 0 — новая, иначе правка существующей. */
    suspend fun saveItem(i: ShopItemEntity): Long {
        val pos = if (i.id == 0L) dao.maxPos(i.listId) + 1 else i.position
        return dao.putItem(i.copy(position = pos))
    }

    suspend fun setChecked(i: ShopItemEntity, v: Boolean) { dao.putItem(i.copy(checked = v)) }

    suspend fun deleteItem(i: ShopItemEntity) { dao.deleteItem(i.id) }
    suspend fun restoreItem(i: ShopItemEntity) { dao.putItem(i) }
    suspend fun putAll(items: List<ShopItemEntity>) { dao.putItems(items) }

    suspend fun deleteList(id: Long): ShopSnapshot? {
        val l = dao.list(id) ?: return null
        val items = dao.itemsOf(id)
        dao.deleteItemsOf(id); dao.deleteList(id)
        return ShopSnapshot(l, items)
    }

    suspend fun restoreList(s: ShopSnapshot) { dao.putList(s.list); dao.putItems(s.items) }
}
