package com.account.cavideo.data.model

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup

/** Translate the wire protocol once on import. The existing HTML/API engines keep their execution models. */
internal object SiteSourceV3 {
    private val requestKeys = setOf("method", "contentType", "accept", "userAgent", "executeJs", "waitSeconds")
    private val jsonDefaults = setOf("list", "categories", "categoryName", "categoryId", "categoryWorks", "detailUrlTemplate")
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
            n.only(setOf("extends", "attach", "children", "requiredFields", "multiple", "fields", "containers", "itemSelectors", "positionScopes"), p)
            val out = merge(n); out.remove("extends"); out.remove("attach")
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
                "json" -> { val c = v.optJSONObject("config") ?: bad("$p.config", "缺少 JSON 配置"); c.only(jsonDefaults + "fields", "$p.config"); out.put("json", merge(jd,c)) }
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
            val out=merge(s); out.remove("requestDefaults"); if(s.has("endpoints")) out.put("endpoints",s.obj("endpoints",p).mapObj("$p.endpoints"){e,at -> ep(e,at,at.substringAfterLast('.'))}); if(s.has("lists")) out.put("lists",s.array("lists",p).objects("$p.lists"){e,at -> ep(e,at)}); out
        }
        return JSONObject().put("version",2).put("rules",rules).put("sources",sources)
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
        return JSONObject().put("version",3).put("rules",(flat.optJSONArray("rules") ?: JSONArray()).objects("rules"){r,_->merge(r).put("parse",parse(r.getJSONObject("parse"))) }).put("sources",flat.getJSONArray("sources").objects("sources"){s,_->merge(s).apply { s.optJSONObject("endpoints")?.let { put("endpoints",it.mapObj("endpoints"){e,_->endpoint(e)}) }; s.optJSONArray("lists")?.let { put("lists",it.objects("lists"){e,_->endpoint(e)}) } }})
    }
}
