package app.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.planner.AppViewModel
import app.planner.data.PricePointEntity
import app.planner.data.ProductEntity
import app.planner.data.ProductRepo
import app.planner.data.StoreEntity
import app.planner.logic.Money
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DAY = SimpleDateFormat("dd.MM.yyyy", Locale("ru"))

/** Каталог продуктов: поиск, избранное, магазины, цена и история цены. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductsScreen(app: AppViewModel, onBack: () -> Unit, onHome: () -> Unit, onShopping: () -> Unit = {}) {
    val c = LocalPanel.current
    val ctx = LocalContext.current.applicationContext
    val repo = remember { ProductRepo(ctx) }
    val scope = rememberCoroutineScope()

    val products by remember { repo.observeProducts() }.collectAsStateWithLifecycle(emptyList())
    val stores by remember { repo.observeStores() }.collectAsStateWithLifecycle(emptyList())
    val points by remember { repo.observePoints() }.collectAsStateWithLifecycle(emptyList())
    val storeName = remember(stores) { stores.associate { it.id to it.name } }

    var query by remember { mutableStateOf("") }
    var onlyFav by remember { mutableStateOf(false) }
    var storeFilter by remember { mutableLongStateOf(-1L) }   // -1 — любой магазин, 0 — без магазина
    var editing by remember { mutableStateOf<ProductEntity?>(null) }
    var storesDialog by remember { mutableStateOf(false) }

    val shown = products.filter {
        (query.isBlank() || it.name.contains(query.trim(), true) || it.category.contains(query.trim(), true)) &&
            (!onlyFav || it.favorite) && (storeFilter == -1L || it.storeId == storeFilter)
    }

    editing?.let { p ->
        ProductEditor(
            p, stores, points.filter { it.productId == p.id && p.id != 0L }, storeName,
            onDismiss = { editing = null },
            onSave = { np ->
                editing = null
                scope.launch {
                    val before = if (np.id != 0L) repo.snapshot(np.id) else null
                    val id = repo.save(np)
                    if (before == null) app.pushUndo { repo.delete(id) }
                    else app.pushUndo { repo.restore(before) }
                }
            }
        )
    }

    if (storesDialog) {
        StoresDialog(
            stores, onDismiss = { storesDialog = false },
            onAdd = { name -> scope.launch { val id = repo.saveStore(StoreEntity(name = name)); app.pushUndo { repo.deleteStore(id) } } },
            onRename = { s, name -> scope.launch { repo.saveStore(s.copy(name = name)); app.pushUndo { repo.saveStore(s) } } },
            onDelete = { s -> scope.launch { val snap = repo.deleteStore(s.id); if (snap != null) app.pushUndo { repo.restoreStore(snap) } } }
        )
    }

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar("Продукты", onBack, onHome)
        OutlinedTextField(
            query, { query = it }, singleLine = true, placeholder = { Text("Поиск по названию и категории") },
            modifier = Modifier.fillMaxWidth().padding(12.dp, 0.dp)
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(12.dp, 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(onlyFav, { onlyFav = !onlyFav }, label = { Text("★ Избранное") })
            FilterChip(storeFilter == -1L, { storeFilter = -1L }, label = { Text("Все магазины") })
            stores.forEach { s -> FilterChip(storeFilter == s.id, { storeFilter = s.id }, label = { Text(s.name) }) }
            FilterChip(storeFilter == 0L, { storeFilter = 0L }, label = { Text("Без магазина") })
        }
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { editing = ProductEntity(name = "") },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
            ) { Text("+ Продукт") }
            OutlinedButton(onClick = { storesDialog = true }) { Text("Магазины", color = c.accent) }
            OutlinedButton(onClick = onShopping) { Text("🛒 Закупки", color = c.accent) }
        }
        if (shown.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (products.isEmpty()) "Каталог пуст. Нажми «+ Продукт»." else "Ничего не найдено.",
                    color = c.text.copy(alpha = .7f)
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, 8.dp, 12.dp, 96.dp)) {
                items(shown, key = { it.id }) { p ->
                    ProductRow(
                        p, storeName[p.storeId],
                        onEdit = { editing = p },
                        onFav = { scope.launch { repo.setFavorite(p, !p.favorite) } },
                        onDelete = { scope.launch { val snap = repo.delete(p.id); if (snap != null) app.pushUndo { repo.restore(snap) } } }
                    )
                }
            }
        }
    }
}

@Composable
private fun ProductRow(p: ProductEntity, store: String?, onEdit: () -> Unit, onFav: () -> Unit, onDelete: () -> Unit) {
    val c = LocalPanel.current
    var menu by remember { mutableStateOf(false) }
    Surface(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable(onClick = onEdit),
        color = c.surface, shape = RoundedCornerShape(14.dp)
    ) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onFav) {
                Text(if (p.favorite) "★" else "☆", color = if (p.favorite) c.accent else c.text.copy(alpha = .6f), fontSize = 22.sp)
            }
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(p.name, color = c.text, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val qty = Money.qty(p.qty) + if (p.unit.isNotBlank()) " ${p.unit}" else ""
                val line = listOfNotNull(Money.format(p.priceKop), store, p.category.takeIf { it.isNotBlank() }, qty).joinToString(" · ")
                Text(line, color = c.text.copy(alpha = .7f), fontSize = 12.sp)
            }
            Box {
                TextButton(onClick = { menu = true }) { Text("⋮", color = c.text, fontSize = 20.sp) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Изменить") }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text("Удалить") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

@Composable
private fun ProductEditor(
    p: ProductEntity, stores: List<StoreEntity>, history: List<PricePointEntity>, storeName: Map<Long, String>,
    onDismiss: () -> Unit, onSave: (ProductEntity) -> Unit
) {
    val c = LocalPanel.current
    var name by remember { mutableStateOf(p.name) }
    var price by remember { mutableStateOf(if (p.priceKop > 0) Money.format(p.priceKop).removeSuffix(" ₽") else "") }
    var store by remember { mutableLongStateOf(p.storeId) }
    var category by remember { mutableStateOf(p.category) }
    var qty by remember { mutableStateOf(Money.qty(p.qty)) }
    var unit by remember { mutableStateOf(p.unit) }
    var fav by remember { mutableStateOf(p.favorite) }
    var error by remember { mutableStateOf<String?>(null) }
    var showChart by remember { mutableStateOf(false) }
    if (showChart) PriceChartDialog(p.name, history, storeName) { showChart = false }

    fun trySave() {
        if (name.isBlank()) { error = "Впиши название"; return }
        val kop = Money.parseKop(price) ?: run { error = "Цена записана неверно. Пример: 89,90"; return }
        val q = Money.parseQty(qty) ?: run { error = "Количество должно быть больше нуля"; return }
        onSave(p.copy(name = name.trim(), priceKop = kop, storeId = store, category = category.trim(), qty = q, unit = unit.trim(), favorite = fav))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (p.id == 0L) "Новый продукт" else "Изменить продукт") },
        confirmButton = { TextButton(onClick = { trySave() }) { Text("Сохранить", color = c.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it; error = null }, label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(price, { price = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' }.take(10); error = null },
                    label = { Text("Цена, ₽ (можно пусто)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Магазин", fontWeight = FontWeight.SemiBold)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(store == 0L, { store = 0L }, label = { Text("Без магазина") })
                    stores.forEach { s -> FilterChip(store == s.id, { store = s.id }, label = { Text(s.name) }) }
                }
                OutlinedTextField(category, { category = it }, label = { Text("Категория (необязательно)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(qty, { qty = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' }.take(8); error = null },
                        label = { Text("Сколько") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(unit, { unit = it.take(8) }, label = { Text("Ед. (шт, кг)") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("★ Избранное", modifier = Modifier.weight(1f))
                    Switch(fav, { fav = it })
                }
                if (history.isNotEmpty()) {
                    OutlinedButton(onClick = { showChart = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("📈 График и сравнение магазинов", color = c.accent)
                    }
                    Text("История цены", fontWeight = FontWeight.SemiBold)
                    history.sortedByDescending { it.atMillis }.take(8).forEach { h ->
                        Text(
                            "${DAY.format(Date(h.atMillis))} · ${Money.format(h.priceKop)}" + (storeName[h.storeId]?.let { " · $it" } ?: ""),
                            fontSize = 12.sp, color = c.text.copy(alpha = .75f)
                        )
                    }
                }
                error?.let { Text(it, color = Color(0xFFD32F2F), fontSize = 13.sp) }
            }
        }
    )
}

@Composable
private fun StoresDialog(
    stores: List<StoreEntity>, onDismiss: () -> Unit,
    onAdd: (String) -> Unit, onRename: (StoreEntity, String) -> Unit, onDelete: (StoreEntity) -> Unit
) {
    val c = LocalPanel.current
    var newName by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<StoreEntity?>(null) }
    var renameText by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Магазины") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть", color = c.accent) } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(newName, { newName = it }, label = { Text("Новый магазин") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = { if (newName.isNotBlank()) { onAdd(newName.trim()); newName = "" } },
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)) { Text("+") }
                }
                stores.forEach { s ->
                    if (renaming?.id == s.id) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(renameText, { renameText = it }, singleLine = true, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                if (renameText.isNotBlank()) onRename(s, renameText.trim())
                                renaming = null
                            }) { Text("OK", color = c.accent) }
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(s.name, modifier = Modifier.weight(1f))
                            TextButton(onClick = { renaming = s; renameText = s.name }) { Text("Имя", color = c.accent) }
                            TextButton(onClick = { onDelete(s) }) { Text("✕", color = c.text) }
                        }
                    }
                }
                if (stores.isEmpty()) Text("Магазинов пока нет.", color = c.text.copy(alpha = .7f))
                Text("Удаление магазина не удаляет продукты: они станут «Без магазина».", fontSize = 11.sp, color = c.text.copy(alpha = .6f))
            }
        }
    )
}
