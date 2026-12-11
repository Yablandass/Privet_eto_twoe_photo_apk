package app.planner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.planner.AppViewModel
import app.planner.data.ProductEntity
import app.planner.data.ProductRepo
import app.planner.data.ShopItemEntity
import app.planner.data.ShopListEntity
import app.planner.data.ShopRepo
import app.planner.data.StoreEntity
import app.planner.logic.Money
import kotlinx.coroutines.launch

private const val NO_DEPT = "Без отдела"

/** Закупки: список покупок в магазин, позиции по отделам, галочки. */
@Composable
fun ShoppingScreen(app: AppViewModel, onBack: () -> Unit, onHome: () -> Unit) {
    val c = LocalPanel.current
    val ctx = LocalContext.current.applicationContext
    val repo = remember { ShopRepo(ctx) }
    val products = remember { ProductRepo(ctx) }
    val scope = rememberCoroutineScope()
    val lists by remember { repo.observeLists() }.collectAsStateWithLifecycle(emptyList())
    val allItems by remember { repo.observeItems() }.collectAsStateWithLifecycle(emptyList())
    val stores by remember { products.observeStores() }.collectAsStateWithLifecycle(emptyList())
    val catalog by remember { products.observeProducts() }.collectAsStateWithLifecycle(emptyList())
    val byList = remember(allItems) { allItems.groupBy { it.listId } }
    val storeName = remember(stores) { stores.associate { it.id to it.name } }

    var openId by remember { mutableStateOf<Long?>(null) }
    var creating by remember { mutableStateOf(false) }
    val open = lists.firstOrNull { it.id == openId }

    if (open != null) {
        BackHandler { openId = null }
        ShopListView(open, byList[open.id] ?: emptyList(), storeName[open.storeId], catalog, repo, app, { openId = null }, onHome)
        return
    }

    if (creating) {
        var name by remember { mutableStateOf("") }
        var store by remember { mutableLongStateOf(0L) }
        AlertDialog(
            onDismissRequest = { creating = false },
            title = { Text("Новая закупка") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Название (например, «Продукты на неделю»)") })
                    Text("Магазин", fontWeight = FontWeight.SemiBold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(store == 0L, { store = 0L }, label = { Text("Любой") })
                        stores.forEach { s: StoreEntity -> FilterChip(store == s.id, { store = s.id }, label = { Text(s.name) }) }
                    }
                    if (stores.isEmpty()) Text("Магазины добавляются в разделе «Продукты».", fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val n = name.trim()
                    if (n.isEmpty()) return@TextButton
                    creating = false
                    scope.launch {
                        val id = repo.saveList(ShopListEntity(title = n, storeId = store))
                        app.pushUndo { repo.deleteList(id) }
                        openId = id
                    }
                }) { Text("Создать", color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { creating = false }) { Text("Отмена") } }
        )
    }

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar("Закупки", onBack, onHome)
        Button(
            onClick = { creating = true }, modifier = Modifier.fillMaxWidth().padding(12.dp, 4.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
        ) { Text("+ Новая закупка") }
        if (lists.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text("Закупок пока нет.", color = c.text.copy(alpha = .7f))
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 96.dp)) {
                lists.forEach { l ->
                    item(key = l.id) {
                        val its = byList[l.id] ?: emptyList()
                        Surface(
                            Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable { openId = l.id },
                            color = c.surface, shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(l.title, color = c.text, fontWeight = FontWeight.Bold)
                                    Text(storeName[l.storeId] ?: "любой магазин", color = c.text.copy(alpha = .7f), fontSize = 12.sp)
                                }
                                Text("${its.count { it.checked }}/${its.size}", color = c.accent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShopListView(
    l: ShopListEntity, items: List<ShopItemEntity>, store: String?, catalog: List<ProductEntity>,
    repo: ShopRepo, app: AppViewModel, onBack: () -> Unit, onHome: () -> Unit
) {
    val c = LocalPanel.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<ShopItemEntity?>(null) }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val departments = remember(items) { items.map { it.department }.filter { it.isNotBlank() }.distinct() }

    editing?.let { it0 ->
        ItemDialog(it0, departments, catalog, onDismiss = { editing = null }) { saved ->
            editing = null
            scope.launch {
                val old = if (saved.id != 0L) it0 else null
                val id = repo.saveItem(saved)
                if (old == null) app.pushUndo { repo.deleteItem(saved.copy(id = id)) } else app.pushUndo { repo.restoreItem(old) }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить закупку?") },
            text = { Text("«${l.title}» и все позиции будут удалены. Сразу после удаления это можно отменить.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { val snap = repo.deleteList(l.id); if (snap != null) app.pushUndo { repo.restoreList(snap) } }
                    onBack()
                }) { Text("Удалить", color = c.accent) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } }
        )
    }

    // Группы по отделам: сначала отделы по алфавиту, «Без отдела» в конце
    val groups = items.groupBy { it.department.ifBlank { NO_DEPT } }
        .toList().sortedWith(compareBy({ it.first == NO_DEPT }, { it.first.lowercase() }))

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar(l.title, onBack, onHome)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Куплено: ${items.count { it.checked }}/${items.size}", color = c.accent, fontWeight = FontWeight.Bold)
                Text(store ?: "любой магазин", color = c.text.copy(alpha = .7f), fontSize = 12.sp)
            }
            Box {
                TextButton(onClick = { menu = true }) { Text("Меню ⋮", color = c.accent) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Снять все галочки") }, onClick = {
                        menu = false
                        val old = items.filter { it.checked }
                        scope.launch { repo.putAll(old.map { it.copy(checked = false) }); app.pushUndo { repo.putAll(old) } }
                    })
                    DropdownMenuItem(text = { Text("Удалить закупку") }, onClick = { menu = false; confirmDelete = true })
                }
            }
        }
        Button(
            onClick = { editing = ShopItemEntity(listId = l.id, name = "") },
            modifier = Modifier.fillMaxWidth().padding(12.dp, 4.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
        ) { Text("+ Добавить позицию") }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp, 0.dp, 12.dp, 96.dp)) {
            groups.forEach { (dept, list) ->
                item(key = "h$dept") {
                    Text(dept, color = c.accent, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                }
                list.forEach { i ->
                    item(key = i.id) {
                        Row(Modifier.fillMaxWidth().clickable { editing = i }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(i.checked, { v -> scope.launch { repo.setChecked(i, v) } },
                                colors = CheckboxDefaults.colors(checkedColor = c.accent, uncheckedColor = c.text.copy(alpha = .6f)))
                            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                                Text(i.name, color = c.text.copy(alpha = if (i.checked) .5f else 1f), fontSize = 17.sp,
                                    textDecoration = if (i.checked) TextDecoration.LineThrough else null)
                                val sub = listOfNotNull(
                                    Money.qty(i.qty) + if (i.unit.isNotBlank()) " ${i.unit}" else "",
                                    if (i.priceKop > 0) Money.format(i.priceKop) else null
                                ).joinToString(" · ")
                                Text(sub, color = c.text.copy(alpha = .6f), fontSize = 12.sp)
                            }
                            TextButton(onClick = {
                                scope.launch { repo.deleteItem(i); app.pushUndo { repo.restoreItem(i) } }
                            }) { Text("✕", color = c.text.copy(alpha = .6f)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemDialog(
    i: ShopItemEntity, departments: List<String>, catalog: List<ProductEntity>,
    onDismiss: () -> Unit, onSave: (ShopItemEntity) -> Unit
) {
    val c = LocalPanel.current
    var name by remember { mutableStateOf(i.name) }
    var qty by remember { mutableStateOf(Money.qty(i.qty)) }
    var unit by remember { mutableStateOf(i.unit) }
    var price by remember { mutableStateOf(if (i.priceKop > 0) Money.format(i.priceKop).removeSuffix(" ₽") else "") }
    var dept by remember { mutableStateOf(i.department) }
    var productId by remember { mutableLongStateOf(i.productId) }
    var error by remember { mutableStateOf<String?>(null) }
    val hints = if (name.isBlank() || i.id != 0L) emptyList()
    else catalog.filter { it.name.contains(name.trim(), true) && !it.name.equals(name.trim(), true) }.take(4)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (i.id == 0L) "Новая позиция" else "Изменить позицию") },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        confirmButton = {
            TextButton(onClick = {
                if (name.isBlank()) { error = "Впиши название"; return@TextButton }
                val q = Money.parseQty(qty) ?: run { error = "Количество должно быть больше нуля"; return@TextButton }
                val kop = Money.parseKop(price) ?: run { error = "Цена записана неверно"; return@TextButton }
                onSave(i.copy(name = name.trim(), qty = q, unit = unit.trim(), priceKop = kop, department = dept.trim(), productId = productId))
            }) { Text("Сохранить", color = c.accent) }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it; error = null }, label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (hints.isNotEmpty()) {
                    Text("Из каталога продуктов:", fontSize = 11.sp, color = c.text.copy(alpha = .6f))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        hints.forEach { p ->
                            AssistChip(onClick = {
                                name = p.name; productId = p.id; unit = p.unit
                                if (p.priceKop > 0) price = Money.format(p.priceKop).removeSuffix(" ₽")
                                qty = Money.qty(p.qty)
                            }, label = { Text(p.name) })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(qty, { qty = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' }.take(8) }, label = { Text("Сколько") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(unit, { unit = it.take(8) }, label = { Text("Ед.") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(price, { price = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' }.take(10) }, label = { Text("Цена за единицу, ₽ (можно пусто)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(dept, { dept = it }, label = { Text("Отдел (например, «Молочное»)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (departments.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        departments.forEach { d -> AssistChip(onClick = { dept = d }, label = { Text(d) }) }
                    }
                }
                error?.let { Text(it, color = Color(0xFFD32F2F), fontSize = 13.sp) }
            }
        }
    )
}
