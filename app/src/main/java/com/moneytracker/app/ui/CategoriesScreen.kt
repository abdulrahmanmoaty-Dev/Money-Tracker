package com.moneytracker.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moneytracker.app.data.Category
import com.moneytracker.app.data.CategoryLook
import com.moneytracker.app.data.MoneyDao
import kotlinx.coroutines.launch

/** What the add / change dialog is for. */
private data class CatEdit(val existing: Category?, val parent: Category?)

@Composable
fun CategoriesScreen(dao: MoneyDao, onBack: () -> Unit) {
    val cats by remember { dao.categories() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<CatEdit?>(null) }
    var removing by remember { mutableStateOf<Category?>(null) }
    var open by remember { mutableStateOf(setOf<Long>()) }
    val mains = cats.filter { it.parentId == null }
    val subsOf = cats.filter { it.parentId != null }.groupBy { it.parentId!! }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("Categories", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = C.text)
        }
        Text(
            "Tap a category to see its subcategories. Spending in a subcategory counts under its main category in budgets and charts.",
            fontSize = 12.sp, color = C.grey, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(mains, key = { it.id }) { c ->
                val subs = subsOf[c.id].orEmpty()
                val isOpen = c.id in open
                Card {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { open = if (isOpen) open - c.id else open + c.id },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategoryIcon(c, size = 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = C.text)
                            Text(
                                if (subs.isEmpty()) "No subcategories" else subs.joinToString(", ") { it.name },
                                fontSize = 12.sp, color = C.grey, maxLines = 1,
                            )
                        }
                        IconButton(onClick = { editing = CatEdit(c, null) }) { Icon(Icons.Filled.Edit, contentDescription = "Change ${c.name}", tint = C.grey) }
                        Icon(if (isOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = C.grey)
                    }
                    if (isOpen) {
                        subs.forEach { s ->
                            HorizontalDivider(color = C.line)
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                                CategoryIcon(s, size = 30.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(s.name, fontSize = 14.sp, color = C.text, modifier = Modifier.weight(1f))
                                IconButton(onClick = { editing = CatEdit(s, c) }) { Icon(Icons.Filled.Edit, contentDescription = "Change ${s.name}", tint = C.grey) }
                                IconButton(onClick = { removing = s }) { Icon(Icons.Filled.Delete, contentDescription = "Remove ${s.name}", tint = C.owed) }
                            }
                        }
                        HorizontalDivider(color = C.line)
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(onClick = { editing = CatEdit(null, c) }) {
                                Icon(Icons.Filled.Add, contentDescription = null, tint = C.teal)
                                Text(" Add subcategory", color = C.teal)
                            }
                            TextButton(onClick = { removing = c }) { Text("Remove category", color = C.owed) }
                        }
                    }
                }
            }
        }
        Button(
            onClick = { editing = CatEdit(null, null) },
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = C.teal),
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(54.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text("  Add category", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    editing?.let { e ->
        val ex = e.existing
        val isSub = e.parent != null
        CategoryDialog(
            title = when {
                ex != null -> "Change ${ex.name}"
                isSub -> "New subcategory of ${e.parent!!.name}"
                else -> "New category"
            },
            initialName = ex?.name ?: "",
            initialIcon = ex?.icon?.ifBlank { null } ?: e.parent?.icon ?: "🏷️",
            initialColor = ex?.color?.takeIf { it != 0L } ?: e.parent?.color
                ?: CategoryLook.nextColor(mains.map { it.color }),
            pickColor = !isSub,
        ) { r ->
            editing = null
            if (r != null) scope.launch {
                if (ex == null) {
                    val parent = e.parent
                    dao.insertCategory(
                        Category(
                            name = r.name, icon = r.icon, sortOrder = dao.maxCategoryOrder() + 1,
                            color = parent?.color ?: r.color, parentId = parent?.id,
                        ),
                    )
                } else {
                    dao.updateCategory(ex.copy(name = r.name, icon = r.icon, color = if (isSub) ex.color else r.color))
                    if (!isSub && r.color != ex.color) dao.setSubColors(ex.id, r.color)
                }
            }
        }
    }
    removing?.let { c ->
        val hasSubs = c.parentId == null && subsOf[c.id].orEmpty().isNotEmpty()
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove ${c.name}?") },
            text = {
                Text(
                    "Past spending keeps this category. It just won't be offered for new spending." +
                        if (hasSubs) " Its subcategories are removed too." else "",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    removing = null
                    scope.launch { dao.archiveCategory(c.id) }
                }) { Text("Remove", color = C.owed) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}

private data class CatResult(val name: String, val icon: String, val color: Long)

/** Name, icon and colour. Calls back with the result, or null if cancelled. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryDialog(
    title: String,
    initialName: String,
    initialIcon: String,
    initialColor: Long,
    pickColor: Boolean,
    onResult: (CatResult?) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var icon by remember { mutableStateOf(initialIcon) }
    var color by remember { mutableStateOf(initialColor) }
    AlertDialog(
        onDismissRequest = { onResult(null) },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(icon, Color(color.toInt()), size = 48.dp)
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Name") })
                }
                if (pickColor) {
                    Text("Colour", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.grey)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CategoryLook.PALETTE.forEach { p ->
                            val sel = p == color
                            Spacer(
                                Modifier.size(32.dp).clip(CircleShape).background(Color(p.toInt()))
                                    .border(if (sel) 3.dp else 0.dp, if (sel) C.text else Color.Transparent, CircleShape)
                                    .clickable { color = p },
                            )
                        }
                    }
                }
                Text("Icon", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = C.grey)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CategoryLook.ICONS.forEach { i ->
                        val sel = i == icon
                        Text(
                            i, fontSize = 22.sp,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp))
                                .background(if (sel) Color(color.toInt()).copy(alpha = 0.25f) else Color.Transparent)
                                .clickable { icon = i }.padding(6.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onResult(CatResult(name.trim(), icon, color)) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { onResult(null) }) { Text("Cancel") } },
    )
}
