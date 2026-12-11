package app.planner.data

import android.content.Context

class ProductSnapshot(val product: ProductEntity, val points: List<PricePointEntity>)
class StoreSnapshot(val store: StoreEntity, val productIds: List<Long>)

/**
 * Каталог продуктов. История цены пополняется только тогда, когда человек сам ввёл цену:
 * при создании товара с ценой и при каждом изменении цены или магазина.
 */
class ProductRepo(c: Context) {
    private val dao = AppDb.get(c).products()

    fun observeProducts() = dao.observeProducts()
    fun observeStores() = dao.observeStores()
    fun observePoints() = dao.observePoints()

    suspend fun snapshot(id: Long): ProductSnapshot? {
        val p = dao.product(id) ?: return null
        return ProductSnapshot(p, dao.pointsOf(id))
    }

    /** Сохранить товар (id = 0 — новый). Возвращает номер товара. */
    suspend fun save(p: ProductEntity): Long {
        val old = if (p.id != 0L) dao.product(p.id) else null
        val id = dao.put(p.copy(updatedAt = System.currentTimeMillis()))
        val changed = old == null || old.priceKop != p.priceKop || old.storeId != p.storeId
        if (p.priceKop > 0L && changed) {
            dao.putPoint(PricePointEntity(productId = id, storeId = p.storeId, priceKop = p.priceKop, atMillis = System.currentTimeMillis()))
        }
        return id
    }

    /** Простая отметка (например, «избранное»): история цены не трогается. */
    suspend fun setFavorite(p: ProductEntity, fav: Boolean) { dao.put(p.copy(favorite = fav)) }

    suspend fun delete(id: Long): ProductSnapshot? {
        val snap = snapshot(id) ?: return null
        dao.deletePointsOf(id)
        dao.delete(id)
        return snap
    }

    /** Вернуть товар и его историю цены ровно такими, какими они были. */
    suspend fun restore(s: ProductSnapshot) {
        dao.deletePointsOf(s.product.id)
        dao.put(s.product)
        dao.putPoints(s.points)
    }

    suspend fun saveStore(s: StoreEntity): Long = dao.putStore(s)

    /** Удалить магазин: товары не удаляются, а становятся «без магазина». */
    suspend fun deleteStore(id: Long): StoreSnapshot? {
        val s = dao.store(id) ?: return null
        val ids = dao.idsInStore(id)
        if (ids.isNotEmpty()) dao.setStore(ids, 0L)
        dao.deleteStore(id)
        return StoreSnapshot(s, ids)
    }

    suspend fun restoreStore(s: StoreSnapshot) {
        dao.putStore(s.store)
        if (s.productIds.isNotEmpty()) dao.setStore(s.productIds, s.store.id)
    }
}
