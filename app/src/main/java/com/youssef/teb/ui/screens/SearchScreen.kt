package com.youssef.teb.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youssef.teb.ui.AppViewModel
import com.youssef.teb.ui.components.ChipRow
import com.youssef.teb.ui.components.ErrorBox
import com.youssef.teb.ui.components.LoadingBox
import com.youssef.teb.ui.components.Pressable
import com.youssef.teb.ui.components.VideoRow
import com.youssef.teb.ui.theme.LocalYt

private val SEARCH_CHIPS = listOf(
    "all" to "الكل",
    "videos" to "فيديوهات",
    "shorts" to "Shorts",
    "channels" to "قنوات",
    "films" to "أفلام",
    "live" to "مباشر"
)

@Composable
fun SearchScreen(vm: AppViewModel, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val p = LocalYt.current
    val state = vm.search
    var filtersOpen by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize().background(p.bg)) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(start = 12.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Pressable(onClick = onBack, scale = 0.9f) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = null, tint = p.text, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(10.dp))
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(p.field)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (state.query.isEmpty()) {
                            Text("ابحث في YouTube", color = p.dim, fontSize = 15.sp)
                        }
                        BasicTextField(
                            value = state.query,
                            onValueChange = { vm.setQuery(it) },
                            singleLine = true,
                            textStyle = TextStyle(color = p.text, fontSize = 15.sp),
                            cursorBrush = SolidColor(p.red),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { vm.runSearch() }),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (state.query.isNotEmpty()) {
                        Pressable(onClick = { vm.setQuery("") }, scale = 0.9f) {
                            Icon(Icons.Filled.Close, contentDescription = null, tint = p.dim, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Filled.Mic, contentDescription = null, tint = p.text, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(p.chip),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Person, contentDescription = null, tint = p.dim, modifier = Modifier.size(16.dp))
                }
            }

            ChipRow(
                items = SEARCH_CHIPS,
                selected = "all",
                onSelect = { },
                onFilters = { filtersOpen = true }
            )

            when {
                state.loading -> LoadingBox()
                state.submitted && state.items.isEmpty() -> ErrorBox("لا نتائج") { vm.runSearch() }
                !state.submitted -> Box(modifier = Modifier.fillMaxSize())
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(state.items, key = { it.id }) { item ->
                        VideoRow(item) { onOpen(item.id) }
                    }
                }
            }
        }

        if (filtersOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                        .background(p.surface)
                        .padding(bottom = 24.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 8.dp, bottom = 10.dp)
                            .width(36.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(p.dim)
                            .align(Alignment.CenterHorizontally)
                    )
                    Text(
                        "الفلاتر",
                        color = p.text,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp)
                    )
                    FilterLabel("الترتيب حسب")
                    FilterRow("الصلة", !state.newest) {
                        filtersOpen = false
                        vm.runSearch(false)
                    }
                    FilterRow("الأحدث", state.newest) {
                        filtersOpen = false
                        vm.runSearch(true)
                    }
                    FilterLabel("النوع")
                    FilterRow("الكل", true) { filtersOpen = false }
                    FilterRow("فيديوهات", false) { filtersOpen = false }
                }
            }
        }
    }
}

@Composable
private fun FilterLabel(text: String) {
    val p = LocalYt.current
    Text(
        text = text,
        color = p.dim,
        fontSize = 12.sp,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)
    )
}

@Composable
private fun FilterRow(text: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalYt.current
    Pressable(onClick = onClick, scale = 0.99f) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text, color = p.text, fontSize = 14.sp)
            if (selected) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = p.red, modifier = Modifier.size(20.dp))
            }
        }
    }
}
