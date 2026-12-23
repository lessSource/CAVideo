package com.account.cavideo.ui.screens.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.account.cavideo.data.engine.SearchRuleCapabilities
import com.account.cavideo.data.model.AppRuleMode
import com.account.cavideo.data.model.SiteRuleGroup

@Composable
fun SearchScopeButton(
    text: String,
    detail: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "搜索范围",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (detail.isNotBlank()) {
            Text(
                detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Spacer(Modifier.width(6.dp))
        }
        Icon(
            Icons.Rounded.KeyboardArrowDown,
            contentDescription = "选择规则",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchRulePickerSheet(
    groups: List<SiteRuleGroup>,
    selectedRuleId: String,
    selectedGroupLabel: String,
    onSelectAll: () -> Unit,
    onSelectGroup: (String) -> Unit,
    onSelectRule: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var filter by remember { mutableStateOf("") }
    val query = filter.trim()
    val allSelected = selectedRuleId.isBlank() && selectedGroupLabel.isBlank()

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("选择搜索范围", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                placeholder = { Text("筛选规则或分组") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val allMatches = query.isEmpty() || "全部搜索规则".contains(query, ignoreCase = true)
                if (allMatches) {
                    item {
                        ScopeRow(
                            text = "全部搜索规则",
                            detail = "",
                            selected = allSelected,
                            emphasized = true,
                            onClick = onSelectAll,
                        )
                    }
                }
                var anyMatch = allMatches
                groups.forEach { group ->
                    val enabled = group.rules.filter { it.enabled && !it.isHomeRule }
                    if (enabled.isEmpty()) return@forEach
                    val groupMatches = query.isEmpty() || group.label.contains(query, ignoreCase = true)
                    val visible = if (groupMatches) enabled else enabled.filter { it.name.contains(query, ignoreCase = true) }
                    if (visible.isEmpty()) return@forEach
                    anyMatch = true
                    item(key = "group-" + group.label) {
                        ScopeRow(
                            text = group.label,
                            detail = enabled.size.toString() + " 条 · " + AppRuleMode.fromPrefix(group.label).label,
                            selected = selectedGroupLabel == group.label && selectedRuleId.isBlank(),
                            emphasized = true,
                            onClick = { onSelectGroup(group.label) },
                        )
                    }
                    visible.forEach { rule ->
                        item(key = rule.id) {
                            val searchable = SearchRuleCapabilities.hasSearchField(rule)
                            val paged = SearchRuleCapabilities.supportsPaging(rule)
                            ScopeRow(
                                text = rule.name,
                                detail = (if (searchable) "搜索" else "列表") + (if (paged) " · 分页" else "") + " · " + rule.ruleMode.label,
                                selected = selectedRuleId == rule.id,
                                emphasized = false,
                                onClick = { onSelectRule(rule.id) },
                            )
                        }
                    }
                }
                if (!anyMatch) {
                    item {
                        Text(
                            "没有匹配的规则",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScopeRow(
    text: String,
    detail: String,
    selected: Boolean,
    emphasized: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(start = if (emphasized) 12.dp else 28.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            modifier = Modifier.weight(1f),
            style = if (emphasized) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
            fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (detail.isNotBlank()) {
            Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
        }
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = "已选择", tint = MaterialTheme.colorScheme.primary)
        }
    }
}
