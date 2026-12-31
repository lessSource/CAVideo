package com.account.cavideo.data.model

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup

/** Translate the wire protocol once on import. The existing HTML/API engines keep their execution models. */
internal object SiteSourceV3 {
    private val requestKeys = setOf("method", "contentType", "accept", "userAgent", "executeJs", "waitSeconds")
    private val jsonDefaults = setOf("detailUrlTemplate")
    private val modes = setOf("firstNonEmpty", "firstMatch", "all")
    private fun bad(p: String, text: String): Nothing = throw IllegalArgumentException("$p：$text")
    private fun JSONObject.obj(k: String, p: String): JSONObject = if (!has(k)) JSONObject() else optJSONObject(k) ?: bad("$p.$k", "应为对象")
    private fun JSONObject.array(k: String, p: String): JSONArray = if (!has(k)) JSONArray() else optJSONArray(k) ?: bad("$p.$k", "应为数组")
    private fun JSONObject.only(keys: Set<String>, p: String) { keys().forEach { if (it !in keys) bad("$p.$it", "未知配置项") } }
    private fun merge(vararg sources: JSONObject): JSONObject = JSONObject().apply { sources.forEach { o -> o.keys().forEach { k -> put(k, o.get(k)) } } }
    private fun JSONObject.move(from: String, to: String) { if (has(from)) put(to, remove(from)) }
    private fun JSONArray.objects(p: String, map: (JSONObject, String) -> JSONObject): JSONArray = JSONArray().also { out ->
        for (i in 0 until length()) out.put(map(optJSONObject(i) ?: bad("$p[$i]", "应为对象"), "$p[$i]"))
    }
    private fun JSONObject.mapObj(p: String, map: (JSONObject, String) -> JSONObject) = JSONObject().also { out -> keys().forEach { k -> out.put(k, map(optJSONObject(k) ?: bad("$p.$k", "应为对象"), "$p.$k")) } }
    private fun mergeFields(a: JSONObject, b: JSONObject): JSONObject = merge(a).apply {
        b.keys().forEach { k ->
            val inherited = a.optJSONObject(k) ?: JSONObject(); val local = b.optJSONObject(k) ?: bad("fields.$k", "应为对象")
            val field = merge(inherited, local)
            for (prop in listOf("validate", "position")) if (local.optJSONObject(prop) != null && inherited.optJSONObject(prop) != null) field.put(prop, merge(inherited.getJSONObject(prop), local.getJSONObject(prop)))
            put(k, field)
        }
    }
    private fun requiredKey(o: JSONObject, k: String, p: String): String = (o.opt(k) as? String)?.takeIf { it.isNotBlank() && it == it.trim() } ?: bad("$p.$k", "缺少有效标识")


    private fun jsonTree(n: JSONObject, p: String, depth: Int) {
        if (depth > 20) bad(p, "节点树超过 20 层")
        n.only(setOf("model", "path", "multiple", "attachKey", "fields", "children"), p)
        if (n.has("model") && n.optString("model") !in V3Models.ModelKey.keys) bad("$p.model", "未知数据模型")
        if (n.has("path") && n.opt("path") !is String) bad("$p.path", "应为字符串")
        if (n.has("attachKey") && n.opt("attachKey") !is String) bad("$p.attachKey", "应为字符串")
        if (n.has("multiple") && !n.isNull("multiple") && n.opt("multiple") !is Boolean) bad("$p.multiple", "应为布尔值")
        if (n.has("fields")) {
            val fields = n.optJSONObject("fields") ?: bad("$p.fields", "应为对象")
            fields.keys().forEach { k ->
                if (fields.opt(k) !is String) bad("$p.fields.$k", "应为字符串")
            }
        }
        if (n.has("children")) {
            val children = n.optJSONArray("children") ?: bad("$p.children", "应为数组")
            for (i in 0 until children.length()) {
                jsonTree(children.optJSONObject(i) ?: bad("$p.children[$i]", "应为对象"), "$p.children[$i]", depth + 1)
            }
        }
    }


    // ===== 首页筛选：站点级筛选池 filterPool、"@池名" 引用、选项字符串简写 =====
    private fun text(v: Any?): String = when (v) {
        null, JSONObject.NULL -> ""
        is String -> v.trim()
        is Number, is Boolean -> v.toString()
        else -> ""
    }

    /** 选项合法条件：id 或 name 至少一个非空（允许 { "id": "", "name": "全部" }） */
    private fun optionObject(item: Any?, p: String): JSONObject? = when (item) {
        is String, is Number -> text(item).takeIf { it.isNotEmpty() }?.let { JSONObject().put("id", it).put("name", it) }
        is JSONObject -> {
            item.only(setOf("id", "name"), p)
            val id = text(item.opt("id")); val name = text(item.opt("name")).ifBlank { id }
            if (id.isEmpty() && name.isEmpty()) null else JSONObject().put("id", id).put("name", name)
        }
        else -> bad(p, "筛选选项应为字符串或 { id, name } 对象")
    }

    private fun optionList(raw: Any?, p: String): JSONArray {
        val arr = raw as? JSONArray ?: bad(p, "筛选选项应为数组")
        return JSONArray().also { out -> for (i in 0 until arr.length()) optionObject(arr.opt(i), "$p[$i]")?.let(out::put) }
    }

    private fun idList(raw: Any?, p: String): Set<String> {
        val arr = raw as? JSONArray ?: bad(p, "应为字符串数组")
        return buildSet { for (i in 0 until arr.length()) { val item = arr.opt(i); if (item !is String && item !is Number) bad("$p[$i]", "应为字符串"); add(text(item)) } }
    }

    /**
     * 自定义显示顺序 order：池选项写成其 id，追加项写成 { "add": 追加项在 add 中的序号 }。
     * 未列出的选项按默认顺序接在后面；无效或重复的项忽略。
     */
    private fun applyFilterOrder(selected: List<JSONObject>, adds: List<JSONObject>, order: JSONArray): List<Any> {
        data class Row(val pool: Boolean, val id: String, val index: Int, val option: JSONObject)
        val rows = selected.map { Row(true, text(it.opt("id")), -1, it) } + adds.mapIndexed { i, o -> Row(false, "", i, o) }
        val used = mutableSetOf<Int>()
        val out = mutableListOf<Any>()
        for (t in 0 until order.length()) {
            val token = order.opt(t)
            val idx = when (token) {
                is String, is Number -> rows.indexOfFirstIndexed { i, r -> i !in used && r.pool && r.id == text(token) }
                is JSONObject -> {
                    val n = token.opt("add")
                    if (n is Number) rows.indexOfFirstIndexed { i, r -> i !in used && !r.pool && r.index == n.toInt() } else -1
                }
                else -> -1
            }
            if (idx < 0) continue
            used.add(idx)
            out.add(rows[idx].option)
        }
        rows.forEachIndexed { i, r -> if (i !in used) out.add(r.option) }
        return out
    }

    private inline fun <T> List<T>.indexOfFirstIndexed(pred: (Int, T) -> Boolean): Int {
        forEachIndexed { i, item -> if (pred(i, item)) return i }
        return -1
    }

    /** 子集引用 { ref, pick, exclude, add, order }：先按 pick 取，再按 exclude 去掉（保持池内顺序），最后追加 add；有 order 时按 order 排列 */
    private fun resolveSubsetRef(v: JSONObject, pool: Map<String, JSONArray>, p: String): JSONArray {
        v.only(setOf("ref", "pick", "exclude", "add", "order"), p)
        val key = (v.opt("ref") as? String)?.trim()?.trimStart('@')?.trim().orEmpty()
        if (key.isEmpty()) bad("$p.ref", "缺少有效的筛选池名称 ref")
        val base = pool[key] ?: bad("$p.ref", "找不到筛选池定义：$key")
        val pick = if (v.has("pick")) idList(v.opt("pick"), "$p.pick") else null
        val exclude = if (v.has("exclude")) idList(v.opt("exclude"), "$p.exclude") else null
        val add = if (v.has("add")) optionList(v.opt("add"), "$p.add") else JSONArray()
        val selected = mutableListOf<JSONObject>()
        for (i in 0 until base.length()) {
            val o = base.optJSONObject(i) ?: continue
            val id = text(o.opt("id"))
            if (pick != null && id !in pick) continue
            if (exclude != null && id in exclude) continue
            selected.add(o)
        }
        val extras = (0 until add.length()).mapNotNull { add.optJSONObject(it) }
        val order = if (v.has("order")) v.optJSONArray("order") ?: bad("$p.order", "order 应为数组") else null
        return JSONArray().also { out ->
            if (order == null) {
                selected.forEach(out::put)
                extras.forEach(out::put)
            } else {
                applyFilterOrder(selected, extras, order).forEach(out::put)
            }
        }
    }

    private fun decodeSourceFilters(s: JSONObject, out: JSONObject, p: String) {
        val pool = linkedMapOf<String, JSONArray>()
        if (s.has("filterPool")) {
            val fp = s.optJSONObject("filterPool") ?: bad("$p.filterPool", "筛选池应为对象")
            fp.keys().forEach { k ->
                if (k.isBlank()) bad("$p.filterPool", "筛选池名称不能为空")
                pool[k] = optionList(fp.opt(k), "$p.filterPool.$k")
            }
        }
        out.remove("filterPool")
        if (!s.has("filters")) return
        val filters = s.optJSONArray("filters") ?: return
        out.put("filters", JSONArray().also { arr ->
            for (j in 0 until filters.length()) {
                val cat = filters.optJSONObject(j) ?: run { arr.put(filters.opt(j)); return@also }
                val copy = merge(cat)
                val f = cat.optJSONObject("filter")
                if (f != null) {
                    val nf = JSONObject()
                    f.keys().forEach { dim ->
                        val v = f.opt(dim); val dp = "$p.filters[$j].filter.$dim"
                        when {
                            v is String && v.startsWith("@") -> {
                                val key = v.removePrefix("@").trim()
                                nf.put(dim, pool[key] ?: bad(dp, "找不到筛选池定义：$key"))
                            }
                            v is String -> bad(dp, "筛选维度应为选项数组或 \"@筛选池名称\" 引用")
                            v is JSONArray -> nf.put(dim, optionList(v, dp))
                            v is JSONObject -> nf.put(dim, resolveSubsetRef(v, pool, dp))
                            else -> bad(dp, "筛选维度应为选项数组、\"@筛选池名称\" 或 { ref, pick, exclude, add } 引用")
                        }
                    }
                    copy.put("filter", nf)
                }
                arr.put(copy)
            }
        })
    }

    private fun compactOption(o: JSONObject): Any {
        val id = text(o.opt("id")); val name = text(o.opt("name")).ifBlank { id }
        return if (id.isNotEmpty() && id == name) id else JSONObject().put("id", id).put("name", name)
    }

    private fun compactOptions(a: JSONArray): JSONArray = JSONArray().also { out -> for (i in 0 until a.length()) (a.opt(i) as? JSONObject)?.let { out.put(compactOption(it)) } }

    private fun signature(a: JSONArray): String = buildString {
        for (k in 0 until a.length()) {
            val item = a.opt(k); val o = item as? JSONObject
            val id = if (o != null) text(o.opt("id")) else text(item)
            val name = if (o != null) text(o.opt("name")).ifBlank { id } else id
            append(id.length).append(':').append(id).append(':').append(name.length).append(':').append(name).append(';')
        }
    }

    /** 保存时：选项 id == name 写成字符串；在 2 个以上分类中完全相同的维度抽进 filterPool 并用 "@池名" 引用 */
    private fun encodeSourceFilters(s: JSONObject) {
        val filters = s.optJSONArray("filters") ?: return
        class Slot(val f: JSONObject, val dim: String)
        val slots = mutableListOf<Slot>()
        for (j in 0 until filters.length()) {
            val f = filters.optJSONObject(j)?.optJSONObject("filter") ?: continue
            f.keys().forEach { dim ->
                val v = f.opt(dim)
                if (v is JSONArray) { f.put(dim, compactOptions(v)); slots.add(Slot(f, dim)) }
            }
        }
        data class Group(val dim: String, val options: JSONArray, var n: Int)
        val groups = linkedMapOf<String, Group>()
        for (slot in slots) {
            val v = slot.f.optJSONArray(slot.dim) ?: continue
            if (v.length() == 0) continue
            val sig = signature(v)
            val g = groups[sig]
            if (g == null) groups[sig] = Group(slot.dim, v, 1) else g.n++
        }
        val pool = JSONObject(); val keyBySig = mutableMapOf<String, String>()
        for ((sig, g) in groups) {
            if (g.n < 2) continue
            val base = g.dim.trim().ifBlank { "filter" }
            var key = base; var i = 2
            while (pool.has(key)) key = base + "_" + i++
            pool.put(key, g.options); keyBySig[sig] = key
        }
        if (pool.length() == 0) { s.remove("filterPool"); return }
        for (slot in slots) {
            val v = slot.f.optJSONArray(slot.dim) ?: continue
            keyBySig[signature(v)]?.let { slot.f.put(slot.dim, "@$it") }
        }
        s.put("filterPool", pool)
    }

    fun decode(root: JSONObject): JSONObject {
        val defaults = root.obj("defaults", "$"); val fieldDefaults = defaults.obj("field", "defaults")
        val requestDefaults = defaults.obj("request", "defaults"); val pd = defaults.obj("parse", "defaults")
        val hd = pd.obj("html", "defaults.parse"); val jd = pd.obj("json", "defaults.parse")
        defaults.only(setOf("request", "field", "parse"), "defaults"); fieldDefaults.only(setOf("trim", "selectorMode"), "defaults.field")
        requestDefaults.only(requestKeys, "defaults.request"); pd.only(setOf("html", "json"), "defaults.parse"); hd.only(setOf("multiple"), "defaults.parse.html"); jd.only(jsonDefaults, "defaults.parse.json")
        val templates = root.obj("templates", "$"); val cache = mutableMapOf<String, JSONObject>(); val visiting = linkedSetOf<String>()
        fun resolve(name: String, path: String): JSONObject {
            cache[name]?.let { return it }
            val t = templates.optJSONObject(name) ?: bad(path, "模板不存在：$name")
            if (!visiting.add(name) || visiting.size > 64) bad(path, "模板继承循环或超过 64 层：$name")
            val tp = "templates.$name"; t.only(setOf("fields", "extends"), tp)
            val base = if (t.has("extends")) resolve(requiredKey(t, "extends", tp), "$tp.extends") else JSONObject()
            val merged = mergeFields(base, t.obj("fields", tp)); visiting.remove(name); cache[name] = merged; return merged
        }
        templates.keys().forEach { resolve(it, "templates.$it") }
        val checkedCss = mutableSetOf<String>(); val doc = Jsoup.parse("<html><body></body></html>")
        fun css(v: Any?, p: String) {
            val s = v as? String ?: bad(p, "CSS 选择器应为字符串")
            if (s.isNotBlank() && s != ":root" && checkedCss.add(s)) try { doc.select(s) } catch (_: IllegalArgumentException) { bad(p, "无效 CSS 选择器：$s") }
        }
        fun regex(v: Any?, p: String) { if (v is String && v.isNotBlank()) try { Regex(v.replace("\\/", "/").replace("\\\"", "\"").replace("&quot;", "\"")) } catch (_: IllegalArgumentException) { bad(p, "无效正则表达式") } }
        fun tree(n: JSONObject, p: String, depth: Int): JSONObject {
            if (depth > 20) bad(p, "规则树超过 20 层")
            n.only(setOf("model", "extends", "attach", "children", "requiredFields", "multiple", "fields", "containers", "itemSelectors", "positionScopes"), p)
            if (n.has("model") && n.optString("model") !in V3Models.ModelKey.keys) bad("$p.model", "未知数据模型")
            val out = merge(n); out.remove("model"); out.remove("extends"); out.remove("attach")
            val attach = n.obj("attach", p); attach.only(setOf("key", "containers", "scope", "matchMode"), "$p.attach")
            for ((from,to) in listOf("key" to "attachKey", "containers" to "attachContainers", "scope" to "scope", "matchMode" to "matchMode")) if (attach.has(from)) out.put(to, attach.get(from))
            if (depth > 0 && attach.optString("key").isBlank()) bad("$p.attach.key", "子节点缺少挂载名称")
            if (attach.has("scope") && attach.optString("scope") !in setOf("root", "document", "current")) bad("$p.attach.scope", "无效范围")
            if (attach.has("matchMode") && attach.optString("matchMode") !in setOf("first", "index", "nested")) bad("$p.attach.matchMode", "无效匹配方式")
            for (k in listOf("containers", "itemSelectors", "attachContainers")) out.optJSONArray(k)?.let { a -> for (i in 0 until a.length()) css(a.opt(i), "$p.${if (k=="attachContainers") "attach.containers" else k}[$i]") }
            val base = if (n.has("extends")) resolve(requiredKey(n, "extends", p), "$p.extends") else JSONObject()
            val fields = mergeFields(base, n.obj("fields", p)).mapObj("$p.fields") { f, fp ->
                val r = merge(fieldDefaults, f); r.only(setOf("selectors","selectorMode","trim","regex","replace","postProcessor","defaultValue","remark","validate","position"), fp)
                if (r.has("trim") && r.opt("trim") !is Boolean) bad("$fp.trim", "应为布尔值")
                if (r.optString("selectorMode", "firstNonEmpty") !in modes) bad("$fp.selectorMode", "未知选择模式")
                if (r.optString("postProcessor") !in setOf("", "metaLine", "unescape", "json")) bad("$fp.postProcessor", "未知后处理")
                regex(r.opt("regex"), "$fp.regex"); regex(r.optJSONObject("validate")?.opt("regex"), "$fp.validate.regex"); r.optJSONObject("replace")?.keys()?.forEach { regex(it, "$fp.replace[$it]") }
                if (r.has("selectors")) r.put("selectors", r.array("selectors", fp).objects("$fp.selectors") { s, sp ->
                    val data = merge(s); data.only(setOf("selector","extract","attribute","index","validate"), sp)
                    val type = s.optString("extract", "text"); if (type !in setOf("text","ownText","html","outerHtml","attr")) bad("$sp.extract", "未知提取类型")
                    if (type == "attr" && s.optString("attribute").isBlank()) bad("$sp.attribute", "缺少属性名")
                    css(s.opt("selector") ?: "", "$sp.selector"); regex(s.optJSONObject("validate")?.opt("regex"), "$sp.validate.regex")
                    data.move("extract","extractType"); if (type=="html") data.put("extractType","innerHtml"); data.move("attribute","attr"); data
                }); r
            }
            out.put("fields", fields); val required = n.array("requiredFields", p)
            for (i in 0 until required.length()) { val k = required.optString(i); val f = fields.optJSONObject(k) ?: bad("$p.requiredFields[$i]", "找不到字段：$k"); if ((f.optJSONArray("selectors")?.length() ?: 0)==0 && !f.has("position") && f.optString("defaultValue").isEmpty()) bad("$p.fields.$k.selectors", "必填字段缺少值来源") }
            if (!out.has("multiple") && hd.has("multiple")) out.put("multiple", hd.get("multiple")); if (out.has("multiple") && out.opt("multiple") !is Boolean) bad("$p.multiple", "应为布尔值")
            out.move("multiple","isArr"); out.move("requiredFields","requireds")
            if (n.has("children")) { out.remove("children"); out.put("childrens", n.array("children", p).objects("$p.children") { c, cp -> tree(c,cp,depth+1) }) }; return out
        }
        fun parse(v: JSONObject, p: String): JSONObject {
            val type = requiredKey(v, "type", p); v.only(if (type=="maccms") setOf("type") else setOf("type","config"), p)
            val out = JSONObject().put("type", type)
            return when(type) {
                "html" -> out.put("rule", tree(v.optJSONObject("config") ?: bad("$p.config", "缺少 HTML 规则"), "$p.config", 0))
                "json" -> {
                    val c = v.optJSONObject("config") ?: bad("$p.config", "缺少 JSON 配置")
                    c.only(jsonDefaults + setOf("tree"), "$p.config")
                    val treeObj = c.optJSONObject("tree") ?: bad("$p.config.tree", "缺少 JSON 节点树 tree")
                    jsonTree(treeObj, "$p.config.tree", 0)
                    if (c.has("detailUrlTemplate") && c.opt("detailUrlTemplate") !is String) bad("$p.config.detailUrlTemplate", "应为字符串")
                    out.put("json", merge(jd, c))
                }
                "maccms" -> out
                else -> bad("$p.type", "未知解析器：$type")
            }
        }
        val keys = mutableMapOf<String,String>(); val ids = mutableSetOf<String>()
        val rules = (root.optJSONArray("rules") ?: bad("rules", "缺少规则数组")).objects("rules") { r, p ->
            val k=requiredKey(r,"key",p); val parsed=parse(r.optJSONObject("parse") ?: bad("$p.parse", "缺少规则"), "$p.parse")
            if(keys.put(k, parsed.getString("type"))!=null) bad("$p.key", "重复规则：$k"); merge(r).put("parse",parsed)
        }
        val sources = (root.optJSONArray("sources") ?: bad("sources", "缺少站点数组")).objects("sources") { s, p ->
            val id=requiredKey(s,"id",p); if(!ids.add(id)) bad("$p.id", "重复站点：$id")
            val rd=s.obj("requestDefaults",p); rd.only(requestKeys,"$p.requestDefaults"); val d=merge(requestDefaults,rd)
            fun ep(e: JSONObject, at: String, endpointKey: String? = null): JSONObject {
                val out=merge(e); val k=e.optString("ruleKey", ""); if(k.isNotEmpty() && k !in keys) bad("$at.ruleKey", "规则不存在：$k")
                if(e.has("parse")) out.put("parse",parse(e.obj("parse",at),"$at.parse")) else if(k.isEmpty()) bad(at,"缺少 ruleKey 或内联 parse")
                val type=keys[k] ?: out.optJSONObject("parse")?.optString("type"); if(endpointKey in setOf("userDetail","makerDetail","player") && type!="html") bad(at,"此端点只支持 HTML")
                out.put("request",merge(d,e.obj("request",at))); if(e.has("extraRequest")){val x=e.obj("extraRequest",at); out.put("extraRequest",merge(x).put("request",merge(d,x.obj("request","$at.extraRequest"))))}; return out
            }
            val out=merge(s); out.remove("requestDefaults"); if(s.has("endpoints")) out.put("endpoints",s.obj("endpoints",p).mapObj("$p.endpoints"){e,at -> ep(e,at,at.substringAfterLast('.'))}); if(s.has("lists")) out.put("lists",s.array("lists",p).objects("$p.lists"){e,at -> ep(e,at)}); decodeSourceFilters(s, out, p); out
        }
        return JSONObject().put("version",3).put("rules",rules).put("sources",sources)
    }

    /** A normalized device export has no authoring templates: it is self contained. */
    fun encode(flat: JSONObject): JSONObject {
        fun tree(n: JSONObject): JSONObject {
            val out=merge(n); val a=JSONObject(); for ((k,v) in listOf("attachKey" to "key","attachContainers" to "containers","scope" to "scope","matchMode" to "matchMode")) if(out.has(k)) a.put(v,out.remove(k)); if(a.length()>0) out.put("attach",a)
            out.move("requireds","requiredFields"); out.move("isArr","multiple"); if(out.has("childrens")) out.put("children",(out.remove("childrens") as JSONArray).objects("children"){c,_->tree(c)})
            if(n.has("fields")) out.put("fields",n.getJSONObject("fields").mapObj("fields"){f,_-> merge(f).apply {
                if(f.has("selectors")) put("selectors",f.getJSONArray("selectors").objects("selectors"){s,_->merge(s).apply { move("extractType","extract"); move("attr","attribute"); if(optString("extract")=="innerHtml") put("extract","html"); if(optString("extract")=="attr" && optString("selector").isEmpty() && optString("attribute").isEmpty()) put("extract","outerHtml") }})
            }}); return out
        }
        fun parse(p: JSONObject): JSONObject = when (p.optString("type")) { "html" -> JSONObject().put("type","html").put("config",tree(p.optJSONObject("rule") ?: JSONObject())); "json" -> JSONObject().put("type","json").put("config",p.optJSONObject("json") ?: JSONObject()); else -> merge(p) }
        fun endpoint(e: JSONObject): JSONObject = merge(e).apply { e.optJSONObject("parse")?.let { put("parse",parse(it)) } }
        return JSONObject().put("version",3).put("rules",(flat.optJSONArray("rules") ?: JSONArray()).objects("rules"){r,_->merge(r).put("parse",parse(r.getJSONObject("parse"))) }).put("sources",flat.getJSONArray("sources").objects("sources"){s,_->merge(s).apply { s.optJSONObject("endpoints")?.let { put("endpoints",it.mapObj("endpoints"){e,_->endpoint(e)}) }; s.optJSONArray("lists")?.let { put("lists",it.objects("lists"){e,_->endpoint(e)}) }; encodeSourceFilters(this) }})
    }
}
