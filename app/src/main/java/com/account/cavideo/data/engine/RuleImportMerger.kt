package com.account.cavideo.data.engine

import com.account.cavideo.data.model.SavedWebParserRule

data class RuleMergeResult(
    val rules: List<SavedWebParserRule>,
    val added: Int,
    val updated: Int,
    val unchanged: Int,
)

data class RuleReplaceResult(
    val rules: List<SavedWebParserRule>,
    /** 旧规则 id -> 新规则 id（同 id，或同名同分组） */
    val idMapping: Map<String, String>,
)

/** 规则导入的合并（新增）与覆盖逻辑，纯函数，便于测试 */
object RuleImportMerger {

    private fun key(rule: SavedWebParserRule): String =
        rule.name.trim().lowercase() + "\u0000" + rule.groupLabel.trim().lowercase()

    private fun sameContent(a: SavedWebParserRule, b: SavedWebParserRule): Boolean =
        a.copy(updatedAt = 0L, createdAt = 0L) == b.copy(updatedAt = 0L, createdAt = 0L)

    /**
     * 新增导入：合并进现有规则库。
     * 重复判定：id 相同，或名称与分组都相同（忽略大小写和首尾空格）。
     * 重复时用导入内容更新，但保留现有规则的 id，这样首页数据源、列数、转换模型等按 id 保存的设置继续有效。
     * 内容完全相同的计为未变化。
     */
    fun merge(existing: List<SavedWebParserRule>, imported: List<SavedWebParserRule>): RuleMergeResult {
        val result = existing.toMutableList()
        var added = 0
        var updated = 0
        var unchanged = 0
        val seenInImport = mutableSetOf<String>()
        for (raw in imported) {
            val incoming = if (raw.id.isBlank()) raw.copy(id = java.util.UUID.randomUUID().toString()) else raw
            val importKey = incoming.id + "\u0000" + key(incoming)
            if (!seenInImport.add(importKey)) {
                unchanged++
                continue
            }
            var index = result.indexOfFirst { it.id == incoming.id }
            if (index < 0) index = result.indexOfFirst { key(it) == key(incoming) }
            if (index < 0) {
                // 导入文件内部同名同分组但 id 不同：视为同一条，更新刚加入的那条
                result += incoming
                added++
            } else {
                val current = result[index]
                val replacement = incoming.copy(id = current.id, createdAt = current.createdAt)
                if (sameContent(current, replacement)) {
                    unchanged++
                } else {
                    result[index] = replacement
                    updated++
                }
            }
        }
        return RuleMergeResult(result, added, updated, unchanged)
    }

    /** 覆盖导入：用文件中的规则替换全部规则，并给出旧 id 到新 id 的对应关系 */
    fun replace(existing: List<SavedWebParserRule>, imported: List<SavedWebParserRule>): RuleReplaceResult {
        val newRules = imported.map { if (it.id.isBlank()) it.copy(id = java.util.UUID.randomUUID().toString()) else it }
            .distinctBy { it.id }
        val newIds = newRules.map { it.id }.toSet()
        val byKey = newRules.associateBy { key(it) }
        val mapping = mutableMapOf<String, String>()
        for (old in existing) {
            when {
                old.id in newIds -> mapping[old.id] = old.id
                byKey.containsKey(key(old)) -> mapping[old.id] = byKey.getValue(key(old)).id
            }
        }
        return RuleReplaceResult(newRules, mapping)
    }

    /** 按 id 对应关系迁移按规则保存的设置；没有对应规则的条目保留原样，不会误用到别的规则 */
    fun <T> remapKeys(map: Map<String, T>, mapping: Map<String, String>): Map<String, T> {
        val out = linkedMapOf<String, T>()
        // 先放未迁移的，再放迁移后的，保证迁移结果优先
        map.forEach { (k, v) -> if (mapping[k] == null || mapping[k] == k) out[k] = v }
        map.forEach { (k, v) ->
            val target = mapping[k]
            if (target != null && target != k) out[target] = v
        }
        return out
    }
}
