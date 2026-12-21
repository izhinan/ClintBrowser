package com.jhaiian.clint.browser.miniprograms

import android.content.Context
import android.util.Base64
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.mozilla.javascript.ClassShutter
import org.mozilla.javascript.ContextFactory
import org.mozilla.javascript.RhinoException
import org.mozilla.javascript.ScriptableObject
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Runs 海阔视界-style `js:` rules with Rhino, the same engine the original
 * uses, plus a compatibility API implemented for Clint. Only the core APIs
 * needed to turn a website into a list are provided; high-risk originals
 * such as javaContext/javaLoader/loadJavaClass are deliberately not exposed.
 */
class MiniProgramJsRuntime(
    context: Context,
    private val program: MiniProgram,
    private val rule: MiniProgramRule
) {
    private val appContext = context.applicationContext

    fun runHome(
        pageUrl: String,
        category: MiniProgramCategory?,
        page: Int
    ): List<MiniProgramItem> = execute(
        pageUrl = pageUrl,
        categoryName = category?.name.orEmpty(),
        page = page,
        type = "home",
        script = rule.findRule.substring(3)
    ).first

    fun runSearch(
        searchUrl: String,
        keyword: String,
        page: Int,
        script: String
    ): List<MiniProgramItem> = execute(
        pageUrl = searchUrl,
        categoryName = keyword,
        page = page,
        type = "search",
        script = script
    ).first

    /** Runs an @lazyRule script and returns the real address it resolves. */
    fun runLazy(baseUrl: String, script: String): String {
        val code = script.removePrefix("js:").removePrefix("JS:")
        val (_, result) = execute(
            pageUrl = baseUrl,
            categoryName = "",
            page = 1,
            type = "lazy",
            script = code
        )
        return result
    }

    private fun execute(
        pageUrl: String,
        categoryName: String,
        page: Int,
        type: String,
        script: String
    ): Pair<List<MiniProgramItem>, String> {
        // One budget for the whole task: page prefetch, JS execution and
        // any request() calls the rule makes all share the same deadline.
        val deadline = System.currentTimeMillis() + TIMEOUT_MS
        val bridge = Bridge(appContext, program, rule, pageUrl, deadline)
        // 海阔 fetches the list page first and lets the rule read it via
        // getResCode()/getCode(); rules may also request pages themselves.
        bridge.pageCode = runCatching {
            MiniProgramHttp.fetch(
                pageUrl,
                rule.headers,
                rule.userAgent,
                timeoutMs = remainingMs(deadline)
            )
        }.getOrDefault("")

        var lastValue = ""
        RhinoSupport.deadline.set(deadline)
        val rhino = RhinoSupport.factory.enterContext()
        try {
            val scope = rhino.initStandardObjects()
            org.mozilla.javascript.ImporterTopLevel.init(rhino, scope, false)
            ScriptableObject.putProperty(
                scope,
                "__bridge",
                org.mozilla.javascript.Context.javaToJS(bridge, scope)
            )
            rhino.evaluateString(
                scope,
                prelude(pageUrl, categoryName, page, type),
                "env",
                1,
                null
            )
            val preRule = rule.preRule
            if (preRule.startsWith("js:", ignoreCase = true)) {
                rhino.evaluateString(scope, preRule.substring(3), program.name, 1, null)
            }
            val value = rhino.evaluateString(scope, script, program.name, 1, null)
            if (value is String) lastValue = value
        } catch (e: StackOverflowError) {
            throw IllegalStateException("规则递归太深了")
        } catch (e: RhinoException) {
            throw IllegalStateException(
                "规则运行出错：${e.details() ?: e.message}（第 ${e.lineNumber()} 行）"
            )
        } finally {
            org.mozilla.javascript.Context.exit()
            RhinoSupport.deadline.remove()
        }
        if (bridge.items.isEmpty() && bridge.errorMessage.isNotBlank()) {
            throw IllegalStateException(bridge.errorMessage)
        }
        return bridge.items to bridge.resultString.ifBlank { lastValue }
    }

    private fun remainingMs(deadline: Long): Long =
        (deadline - System.currentTimeMillis()).coerceAtLeast(1)

    private fun prelude(
        pageUrl: String,
        categoryName: String,
        page: Int,
        type: String
    ): String {
        val home = runCatching {
            val uri = URI(pageUrl)
            "${uri.scheme}://${uri.host}/"
        }.getOrDefault("")
        return """
            var MY_URL = ${JSONObject.quote(pageUrl)};
            var MY_HOME = ${JSONObject.quote(home)};
            var MY_TYPE = ${JSONObject.quote(type)};
            var MY_PAGE = $page;
            var MY_CATEGORY = ${JSONObject.quote(categoryName)};
            const my_rule = ${JSONObject.quote(rule.sourceJson)};
            const MY_RULE = JSON.parse(my_rule);
            var MY_UA = JSON.parse(__bridge.getUaObject());
            var MOBILE_UA = MY_UA.mobileUa;
            var PC_UA = MY_UA.pcUa;
            // Capture the bridge in a closure and remove it from the global
            // scope so rules cannot reach the Java object (and through it,
            // reflection) directly; only the API functions below are exposed.
            (function(__bridge) {
            var __g = this;
            delete __g.__bridge;
            function request(url, options) {
                return __bridge.request(String(url), options ? JSON.stringify(options) : '');
            }
            function fetch(url, options) { return request(url, options); }
            function post(url, options) {
                var o = (typeof options === 'string') ? {body: options} : (options || {});
                o.method = 'POST';
                return request(url, o);
            }
            function postRequest(url, options) { return post(url, options); }
            function buildUrl(url, options) { return String(url); }
            function fetchCookie(url, options) {
                return __bridge.fetchCookie(String(url), options ? JSON.stringify(options) : '');
            }
            function getResCode() { return __bridge.getCode(); }
            function getCode() { return __bridge.getCode(); }
            function getUrl() { return MY_URL; }
            function getRule() { return my_rule; }
            function getHome(url) { return __bridge.getHome(url ? String(url) : MY_URL); }
            function pdfh(html, rule) { return __bridge.pdfh(String(html), String(rule)); }
            function pdfa(html, rule) { return JSON.parse(__bridge.pdfa(String(html), String(rule))); }
            function pd(html, rule, base) {
                return __bridge.pd(String(html), String(rule), base ? String(base) : MY_URL);
            }
            function xpath(html, exp) { return __bridge.xpath(String(html), String(exp)); }
            function xpa(html, exp) { return JSON.parse(__bridge.xpa(String(html), String(exp))); }
            function setResult(data) { __bridge.setResult(JSON.stringify(data || [])); }
            function setHomeResult(data) { setResult(data); }
            function setSearchResult(data) { setResult(data); }
            function setStrResult(data) { __bridge.setError(''); }
            function error(msg) { __bridge.setError(String(msg)); }
            function log(msg) { __bridge.log(String(msg)); }
            function toast(msg) { __bridge.log(String(msg)); }
            function getVar(key, defaultVal) {
                if (key && typeof key === 'object') {
                    return __bridge.getVar(String(key.key), key.defaultValue != null ? String(key.defaultValue) : '');
                }
                return __bridge.getVar(String(key), defaultVal != null ? String(defaultVal) : '');
            }
            function putVar(key, value) {
                if (key && typeof key === 'object') {
                    __bridge.putVar(String(key.key), key.value != null ? String(key.value) : '');
                } else {
                    __bridge.putVar(String(key), value != null ? String(value) : '');
                }
            }
            function putVar2(key, value) { putVar(key, value); }
            function clearVar(key) { __bridge.clearVar(String(key)); }
            function getMyVar(key, defaultVal) { return getVar(key, defaultVal); }
            function putMyVar(key, value) { putVar(key, value); }
            function clearMyVar(key) { clearVar(key); }
            function getItem(key, defaultVal) { return getVar(key, defaultVal); }
            function setItem(key, value) { putVar(key, value); }
            function clearItem(key) { clearVar(key); }
            function md5(str) { return __bridge.md5(String(str)); }
            function base64Encode(str) { return __bridge.base64Encode(String(str)); }
            function base64Decode(str) { return __bridge.base64Decode(String(str)); }
            function encodeStr(str, charset) {
                return __bridge.encodeStr(String(str), charset ? String(charset) : 'UTF-8');
            }
            function decodeStr(str, charset) {
                return __bridge.decodeStr(String(str), charset ? String(charset) : 'UTF-8');
            }
            function require(url) {
                var code = __bridge.requireCode(String(url));
                // Indirect eval so library globals land in the global scope.
                return (0, eval)(code);
            }
            function rc(url) { return require(url); }
            function getUaObject() { return __bridge.getUaObject(); }
            function writeFile(path, content) {
                return __bridge.writeFile(String(path), String(content)) === 'true';
            }
            function readFile(path) { return __bridge.readFile(String(path)); }
            function saveFile(path, content) { return writeFile(path, content); }
            function deleteFile(path) {
                return __bridge.deleteFile(String(path)) === 'true';
            }
            function exist(path) { return __bridge.fileExist(String(path)) === 'true'; }
            function getPath(path) { return __bridge.getPath(String(path || '')); }
            function aesEncode(data, key, iv) {
                return __bridge.aesEncode(String(data), String(key), iv ? String(iv) : '');
            }
            function aesDecode(data, key, iv) {
                return __bridge.aesDecode(String(data), String(key), iv ? String(iv) : '');
            }
            function updateItem(id, data) {
                __bridge.updateItem(String(id), JSON.stringify(data || {}));
            }
            function addItemAfter(id, data) {
                __bridge.addItemAfter(String(id), JSON.stringify(data || []));
            }
            function addItemBefore(id, data) {
                __bridge.addItemBefore(String(id), JSON.stringify(data || []));
            }
            function deleteItem(id) { __bridge.deleteItem(String(id)); }
            function batchFetch(params) {
                var out = [];
                (params || []).forEach(function(p) {
                    if (typeof p === 'string') out.push(request(p));
                    else out.push(request(p.url, p.options || p));
                });
                return out;
            }
            function bf(params) { return batchFetch(params); }
            function fetchCache(url, options) {
                var key = 'fc:' + url;
                var cached = getVar(key, '');
                if (cached) return cached;
                var result = request(url, options);
                putVar(key, result);
                return result;
            }
            function fc(url, options) { return fetchCache(url, options); }
            function confirm(msg) { log(msg); return true; }
            function showLoading(msg) { log(msg || 'loading'); }
            function hideLoading() {}
            function refresh() {}
            function back() {}
            function copy(text) { log(text); }
            function saveImage(url) { log(url); }
            function setPageTitle(title) { log(title); }
            function setPagePicUrl(url) { log(url); }
            function getAppVersion() { return '1.3.0'; }
            function isLogin() { return false; }
            function getIP() { return ''; }
            function getColTypes() {
                return JSON.stringify(['movie_1','movie_2','movie_3','text_1',
                    'text_2','text_3','pic_1','pic_2','pic_3','card_pic_1']);
            }
            function dollar(url) {
                var base = url ? String(url) : 'hiker://empty';
                return {
                    rule: function(fun) { return base + '@rule=js:' + fun.toString(); },
                    lazyRule: function(fun) { return base + '@lazyRule=.js:' + fun.toString(); },
                    x5Rule: function(fun) { return 'x5WebView://' + fun.toString(); },
                    param: function() { return base; }
                };
            }
            __g.request = request; __g.fetch = fetch; __g.post = post;
            __g.postRequest = postRequest; __g.buildUrl = buildUrl;
            __g.fetchCookie = fetchCookie; __g.getResCode = getResCode;
            __g.getCode = getCode; __g.getUrl = getUrl; __g.getRule = getRule;
            __g.getHome = getHome; __g.pdfh = pdfh; __g.pdfa = pdfa;
            __g.pd = pd; __g.xpath = xpath; __g.xpa = xpa;
            __g.setResult = setResult; __g.setHomeResult = setHomeResult;
            __g.setSearchResult = setSearchResult; __g.setStrResult = setStrResult;
            __g.error = error; __g.log = log; __g.toast = toast;
            __g.getVar = getVar; __g.putVar = putVar; __g.putVar2 = putVar2;
            __g.clearVar = clearVar; __g.getMyVar = getMyVar;
            __g.putMyVar = putMyVar; __g.clearMyVar = clearMyVar;
            __g.getItem = getItem; __g.setItem = setItem; __g.clearItem = clearItem;
            __g.md5 = md5; __g.base64Encode = base64Encode;
            __g.base64Decode = base64Decode; __g.encodeStr = encodeStr;
            __g.decodeStr = decodeStr; __g.require = require; __g.rc = rc;
            __g.getUaObject = getUaObject;
            __g.writeFile = writeFile; __g.readFile = readFile;
            __g.saveFile = saveFile; __g.deleteFile = deleteFile;
            __g.exist = exist; __g.getPath = getPath;
            __g.aesEncode = aesEncode; __g.aesDecode = aesDecode;
            __g.updateItem = updateItem; __g.addItemAfter = addItemAfter;
            __g.addItemBefore = addItemBefore; __g.deleteItem = deleteItem;
            __g.batchFetch = batchFetch; __g.bf = bf;
            __g.fetchCache = fetchCache; __g.fc = fc;
            __g.confirm = confirm; __g.showLoading = showLoading;
            __g.hideLoading = hideLoading; __g.refresh = refresh;
            __g.back = back; __g.copy = copy; __g.saveImage = saveImage;
            __g.setPageTitle = setPageTitle; __g.setPagePicUrl = setPagePicUrl;
            __g.getAppVersion = getAppVersion; __g.isLogin = isLogin;
            __g.getIP = getIP; __g.getColTypes = getColTypes;
            __g[String.fromCharCode(36)] = dollar;
            })(__bridge);
        """.trimIndent()
    }

    /** Java side of the compatibility API. Public for Rhino reflection. */
    class Bridge(
        private val context: Context,
        private val program: MiniProgram,
        private val rule: MiniProgramRule,
        private val pageUrl: String,
        private val deadlineMs: Long
    ) {
        private fun remainingMs(): Long =
            (deadlineMs - System.currentTimeMillis()).coerceAtLeast(1)
        var pageCode: String = ""
        var errorMessage: String = ""
        var resultString: String = ""
        val items = mutableListOf<MiniProgramItem>()
        private val requireCache = mutableMapOf<String, String>()

        private val vars by lazy {
            context.getSharedPreferences(
                "clint_mini_program_vars_${program.id}",
                Context.MODE_PRIVATE
            )
        }

        fun getCode(): String = pageCode

        fun getUaObject(): String = JSONObject()
            .put("mobileUa", MiniProgramHttp.MOBILE_USER_AGENT)
            .put("pcUa", MiniProgramHttp.PC_USER_AGENT)
            .toString()

        fun getHome(url: String): String = runCatching {
            val uri = URI(url)
            "${uri.scheme}://${uri.host}/"
        }.getOrDefault("")

        fun request(rawUrl: String, optionsJson: String): String {
            val options = parseOptions(optionsJson)
            val headers = rule.headers.toMutableMap()
            // Rules may append @Headers={...} to the address.
            var url = rawUrl
            val headersAt = url.indexOf("@Headers=", ignoreCase = true)
            if (headersAt > 0) {
                runCatching { JSONObject(url.substring(headersAt + 9)) }.getOrNull()
                    ?.let { obj -> obj.keys().forEach { key -> headers[key] = obj.optString(key) } }
                url = url.substring(0, headersAt)
            }
            val headersObj = options.optJSONObject("headers")
                ?: options.optString("headers").takeIf { it.isNotBlank() }
                    ?.let { runCatching { JSONObject(it) }.getOrNull() }
            headersObj?.let { obj ->
                obj.keys().forEach { key -> headers[key] = obj.optString(key) }
            }
            val userAgent = headers.entries
                .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
                ?: rule.userAgent
            val method = options.optString("method", "GET")
            val body = options.optString("body").ifEmpty { options.optString("data") }
                .takeIf { it.isNotEmpty() }
            val contentType = headers.entries
                .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value
            val result = MiniProgramHttp.fetch(
                url = url,
                headers = headers,
                userAgent = userAgent,
                method = method,
                body = body,
                bodyContentType = contentType,
                charsetName = options.optString("charset").takeIf { it.isNotBlank() },
                timeoutMs = remainingMs()
            )
            return if (options.optBoolean("withHeaders", false)) {
                JSONObject().put("body", result).put("headers", JSONObject()).toString()
            } else {
                result
            }
        }

        fun fetchCookie(url: String, optionsJson: String): String {
            // Cookies are not shared with the browser yet; return empty so
            // rules that only read it keep running.
            return ""
        }

        fun requireCode(url: String): String =
            requireCache.getOrPut(url) {
                MiniProgramHttp.fetch(
                    url,
                    rule.headers,
                    rule.userAgent,
                    timeoutMs = remainingMs()
                )
            }

        fun pdfh(html: String, rule: String): String {
            val document = MiniProgramSelectors.parseDocument(html, pageUrl)
            return MiniProgramSelectors.fieldValue(document, rule)
        }

        fun pdfa(html: String, rule: String): String {
            val document = MiniProgramSelectors.parseDocument(html, pageUrl)
            val elements = MiniProgramSelectors.selectChain(document, rule)
            return JSONArray(elements.map { it.outerHtml() }).toString()
        }

        fun pd(html: String, rule: String, base: String): String {
            val document = MiniProgramSelectors.parseDocument(html, base)
            val value = MiniProgramSelectors.fieldValue(document, rule)
            return MiniProgramSelectors.cleanUrl(value, base)
        }

        fun xpath(html: String, exp: String): String =
            runCatching { evaluateXPath(html, exp).firstOrNull().orEmpty() }
                .getOrDefault("")

        fun xpa(html: String, exp: String): String =
            JSONArray(runCatching { evaluateXPath(html, exp) }.getOrDefault(emptyList()))
                .toString()

        private fun evaluateXPath(html: String, exp: String): List<String> =
            MiniProgramXPath.evaluate(html, exp, pageUrl)

        fun setResult(json: String) {
            // Lazy rules hand back a single address string.
            if (json.startsWith("\"")) {
                resultString = runCatching {
                    JSONArray("[$json]").optString(0)
                }.getOrDefault("")
                return
            }
            // Rules pass either a bare array or an object wrapping it,
            // e.g. setHomeResult({data: [...]}).
            val array = extractResultArray(json)
            if (array == null) {
                errorMessage = "规则返回的数据格式不对，解析不出列表"
                return
            }
            items.clear()
            for (index in 0 until array.length()) {
                val obj = array.optJSONObject(index) ?: continue
                val title = stripTags(firstField(obj, "title", "name"))
                val desc = stripTags(firstField(obj, "desc", "description", "content"))
                val image = firstField(
                    obj, "pic_url", "img", "picUrl", "image", "pic", "cover"
                )
                val url = MiniProgramSelectors.cleanUrl(
                    firstField(obj, "url", "link", "href"),
                    pageUrl
                )
                if (title.isEmpty() && url.isEmpty()) continue
                items += MiniProgramItem(
                    title = title,
                    imageUrl = MiniProgramSelectors.cleanUrl(image, pageUrl),
                    desc = desc,
                    url = url
                )
            }
        }

        private fun extractResultArray(json: String): JSONArray? {
            runCatching { JSONArray(json) }.getOrNull()?.let { return it }
            val obj = runCatching { JSONObject(json) }.getOrNull() ?: return null
            for (key in listOf("data", "list", "items", "result")) {
                obj.optJSONArray(key)?.let { return it }
                obj.optJSONObject(key)?.let { return JSONArray().put(it) }
            }
            // A single item object passed directly.
            if (obj.has("title") || obj.has("url")) return JSONArray().put(obj)
            return null
        }

        private fun firstField(obj: JSONObject, vararg keys: String): String =
            keys.firstNotNullOfOrNull { key ->
                obj.optString(key).takeIf { it.isNotBlank() }
            }.orEmpty()

        fun setError(message: String) {
            errorMessage = message
        }

        fun log(message: String) {
            Log.d("MiniProgramRule", "${program.name}: $message")
        }

        fun getVar(key: String, defaultValue: String): String =
            vars.getString(key, defaultValue) ?: defaultValue

        fun putVar(key: String, value: String) {
            vars.edit().putString(key, value).apply()
        }

        fun clearVar(key: String) {
            vars.edit().remove(key).apply()
        }

        fun md5(str: String): String =
            MessageDigest.getInstance("MD5")
                .digest(str.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }

        fun base64Encode(str: String): String =
            Base64.encodeToString(str.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

        fun base64Decode(str: String): String = runCatching {
            String(Base64.decode(str, Base64.DEFAULT), Charsets.UTF_8)
        }.getOrDefault("")

        fun encodeStr(str: String, charset: String): String =
            runCatching { URLEncoder.encode(str, charset) }.getOrDefault(str)

        fun decodeStr(str: String, charset: String): String =
            runCatching { URLDecoder.decode(str, charset) }.getOrDefault(str)

        // ---- Files, confined to this mini program's private directory ----

        private val filesDir: java.io.File by lazy {
            java.io.File(context.filesDir, "mini_programs/${program.id}")
                .apply { mkdirs() }
        }

        private fun resolveFile(path: String): java.io.File {
            var relative = path.trim()
                .removePrefix("hiker://files/")
                .removePrefix("file://")
                .trimStart('/')
            if (relative.isEmpty()) relative = "data.txt"
            val file = java.io.File(filesDir, relative)
            val canonicalDir = filesDir.canonicalPath
            require(
                file.canonicalPath == canonicalDir ||
                    file.canonicalPath.startsWith(canonicalDir + java.io.File.separator)
            ) { "不允许访问小程序目录以外的文件" }
            return file
        }

        fun writeFile(path: String, content: String): String {
            require(content.length <= 4 * 1024 * 1024) { "文件太大了" }
            val file = resolveFile(path)
            file.parentFile?.mkdirs()
            file.writeText(content)
            return "true"
        }

        fun readFile(path: String): String {
            val file = resolveFile(path)
            if (!file.isFile) return ""
            require(file.length() <= 4 * 1024 * 1024) { "文件太大了" }
            return file.readText()
        }

        fun deleteFile(path: String): String =
            resolveFile(path).delete().toString()

        fun fileExist(path: String): String = resolveFile(path).exists().toString()

        fun getPath(path: String): String = resolveFile(path).absolutePath

        // ---- AES (ECB without IV, CBC with IV), Base64 in/out ----

        fun aesEncode(data: String, key: String, iv: String): String =
            runCatching {
                Base64.encodeToString(
                    aes(data.toByteArray(Charsets.UTF_8), key, iv, encrypt = true),
                    Base64.NO_WRAP
                )
            }.getOrDefault("")

        fun aesDecode(data: String, key: String, iv: String): String =
            runCatching {
                String(
                    aes(Base64.decode(data, Base64.DEFAULT), key, iv, encrypt = false),
                    Charsets.UTF_8
                )
            }.getOrDefault("")

        private fun aes(
            input: ByteArray,
            key: String,
            iv: String,
            encrypt: Boolean
        ): ByteArray {
            val keyBytes = key.toByteArray(Charsets.UTF_8)
            val size = when {
                keyBytes.size <= 16 -> 16
                keyBytes.size <= 24 -> 24
                else -> 32
            }
            val paddedKey = keyBytes.copyOf(size)
            val mode = if (iv.isBlank()) "AES/ECB/PKCS5Padding" else "AES/CBC/PKCS5Padding"
            val cipher = javax.crypto.Cipher.getInstance(mode)
            val keySpec = javax.crypto.spec.SecretKeySpec(paddedKey, "AES")
            val cipherMode = if (encrypt) {
                javax.crypto.Cipher.ENCRYPT_MODE
            } else {
                javax.crypto.Cipher.DECRYPT_MODE
            }
            if (iv.isBlank()) {
                cipher.init(cipherMode, keySpec)
            } else {
                val ivBytes = iv.toByteArray(Charsets.UTF_8).copyOf(16)
                cipher.init(
                    cipherMode,
                    keySpec,
                    javax.crypto.spec.IvParameterSpec(ivBytes)
                )
            }
            return cipher.doFinal(input)
        }

        // ---- Dynamic list updates ----

        fun updateItem(id: String, json: String) {
            val replacement = extractResultArray(json)
                ?.optJSONObject(0) ?: return
            val index = items.indexOfFirst { it.url == id || it.title == id }
            if (index < 0) return
            val old = items[index]
            items[index] = old.copy(
                title = stripTags(firstField(replacement, "title", "name"))
                    .ifEmpty { old.title },
                desc = stripTags(firstField(replacement, "desc", "description"))
                    .ifEmpty { old.desc },
                imageUrl = firstField(replacement, "pic_url", "img", "image")
                    .ifEmpty { old.imageUrl },
                url = firstField(replacement, "url", "link").ifEmpty { old.url }
            )
        }

        fun addItemAfter(id: String, json: String) = addItem(id, json, after = true)

        fun addItemBefore(id: String, json: String) = addItem(id, json, after = false)

        private fun addItem(id: String, json: String, after: Boolean) {
            val array = extractResultArray(json) ?: return
            val index = items.indexOfFirst { it.url == id || it.title == id }
            if (index < 0) return
            val additions = mutableListOf<MiniProgramItem>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                additions += MiniProgramItem(
                    title = stripTags(firstField(obj, "title", "name")),
                    imageUrl = MiniProgramSelectors.cleanUrl(
                        firstField(obj, "pic_url", "img", "image"),
                        pageUrl
                    ),
                    desc = stripTags(firstField(obj, "desc", "description")),
                    url = MiniProgramSelectors.cleanUrl(
                        firstField(obj, "url", "link"),
                        pageUrl
                    )
                )
            }
            items.addAll(if (after) index + 1 else index, additions)
        }

        fun deleteItem(id: String) {
            items.removeAll { it.url == id || it.title == id }
        }

        private fun parseOptions(optionsJson: String): JSONObject {
            if (optionsJson.isBlank()) return JSONObject()
            return runCatching { JSONObject(optionsJson) }.getOrDefault(JSONObject())
        }

        private fun stripTags(raw: String): String =
            Jsoup.parse(raw).text().replace(Regex("\\s+"), " ").trim()
    }

    private object RhinoSupport {
        val deadline = ThreadLocal<Long>()

        // Exact allowlist only. A package wildcard such as java.util.* would
        // also admit zip/jar file access, preferences and logging handlers,
        // letting rules reach the filesystem through reflection.
        val classShutter = ClassShutter { className -> className in ALLOWED_CLASSES }

        private val ALLOWED_CLASSES = setOf(
            // The bridge object itself, exposed to rules as __bridge.
            "com.jhaiian.clint.browser.miniprograms.MiniProgramJsRuntime\$Bridge",
            "java.lang.String",
            "java.lang.Boolean",
            "java.lang.Byte",
            "java.lang.Character",
            "java.lang.Double",
            "java.lang.Float",
            "java.lang.Integer",
            "java.lang.Long",
            "java.lang.Math",
            "java.lang.Number",
            "java.lang.Short",
            "java.lang.StringBuffer",
            "java.lang.StringBuilder",
            // Common safe helpers rules reach for directly.
            "java.math.BigDecimal",
            "java.math.BigInteger",
            "java.net.URLDecoder",
            "java.net.URLEncoder",
            "java.security.MessageDigest",
            "java.text.SimpleDateFormat",
            "java.util.ArrayList",
            "java.util.Arrays",
            "java.util.Base64",
            "java.util.Base64\$Decoder",
            "java.util.Base64\$Encoder",
            "java.util.Calendar",
            "java.util.Collections",
            "java.util.Date",
            "java.util.GregorianCalendar",
            "java.util.HashMap",
            "java.util.HashSet",
            "java.util.LinkedHashMap",
            "java.util.LinkedHashSet",
                        "java.util.Objects",
            "java.util.Optional",
            "java.util.Random",
            "java.util.StringTokenizer",
                        "java.util.UUID",
            "java.util.concurrent.TimeUnit",
            "java.util.regex.Matcher",
            "java.util.regex.Pattern"
        )

        /**
         * Dedicated factory instead of ContextFactory.initGlobal(), which can
         * only be set once per process and would silently fail if anything
         * else initialized Rhino first.
         */
        val factory: ContextFactory = object : ContextFactory() {
            override fun makeContext(): org.mozilla.javascript.Context {
                val cx = super.makeContext()
                cx.optimizationLevel = -1
                cx.languageVersion = org.mozilla.javascript.Context.VERSION_ES6
                cx.setClassShutter(classShutter)
                cx.instructionObserverThreshold = 10_000
                cx.maximumInterpreterStackDepth = 500
                return cx
            }

            override fun observeInstructionCount(
                cx: org.mozilla.javascript.Context,
                instructionCount: Int
            ) {
                val limit = deadline.get() ?: return
                if (System.currentTimeMillis() > limit) {
                    throw object : Error("规则运行超时了") {}
                }
            }
        }
    }

    private companion object {
        const val TIMEOUT_MS = 60_000L
    }
}
