package com.wasl.owner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val ownerHttp = OkHttpClient()
private val ownerAccent = Color(0xFFFF9F43)
private val ownerPanel = Color(0xFF1B2638)
private val ownerMuted = Color(0xFF9BA9BC)
private val ownerBg = Color(0xFF101827)

private suspend fun ownerAction(token: String, payload: JSONObject): JSONObject = withContext(Dispatchers.IO) {
    val request = Request.Builder()
        .url("${com.wasl.owner.core.config.SupabaseConfig.URL}/functions/v1/wasl-owner-admin")
        .addHeader("apikey", com.wasl.owner.core.config.SupabaseConfig.PUBLISHABLE_KEY)
        .addHeader("Authorization", "Bearer $token")
        .post(payload.toString().toRequestBody("application/json".toMediaType()))
        .build()
    ownerHttp.newCall(request).execute().use { response ->
        val raw = response.body?.string().orEmpty()
        val json = try { JSONObject(raw) } catch (_: Exception) { JSONObject() }
        if (!response.isSuccessful) {
            val detail = json.optString("detail")
            throw IOException(json.optString("error").ifBlank { "تعذر تنفيذ الطلب: ${response.code}" } + if (detail.isNotBlank()) " — $detail" else "")
        }
        json
    }
}

private fun JSONArray.toObjects(): List<JSONObject> =
    (0 until length()).mapNotNull { optJSONObject(it) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerManagementScreen(token: String, stats: DashboardStats, onLogout: () -> Unit) {
    val tabs = listOf(
        "overview" to "الرئيسية", "accounts" to "الحسابات", "verification" to "التوثيق",
        "reports" to "البلاغات", "broadcast" to "رسائل الشركة", "words" to "الكلمات", "audit" to "السجل"
    )
    var tab by remember { mutableStateOf("overview") }
    var query by remember { mutableStateOf("") }
    var accountFilter by remember { mutableStateOf("الكل") }
    var users by remember { mutableStateOf(emptyList<JSONObject>()) }
    var reports by remember { mutableStateOf(emptyList<JSONObject>()) }
    var words by remember { mutableStateOf(emptyList<JSONObject>()) }
    var audit by remember { mutableStateOf(emptyList<JSONObject>()) }
    var broadcasts by remember { mutableStateOf(emptyList<JSONObject>()) }
    var newWord by remember { mutableStateOf("") }
    var broadcastTitle by remember { mutableStateOf("") }
    var broadcastBody by remember { mutableStateOf("") }
    var broadcastKind by remember { mutableStateOf("announcement") }
    var selectedUser by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun perform(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            message = ""
            try { block(); message = "اكتملت العملية بنجاح" }
            catch (e: Exception) { message = e.message ?: "حدث خطأ غير معروف" }
            finally { busy = false }
        }
    }
    fun loadUsers() = perform {
        val result = ownerAction(token, JSONObject().put("action", "users_search").put("query", query.trim()))
        users = result.optJSONArray("users")?.toObjects() ?: emptyList()
    }
    fun loadReports() = perform {
        val result = ownerAction(token, JSONObject().put("action", "reports_list"))
        reports = result.optJSONArray("reports")?.toObjects() ?: emptyList()
    }
    fun loadWords() = perform {
        val result = ownerAction(token, JSONObject().put("action", "banned_words_list"))
        words = result.optJSONArray("words")?.toObjects() ?: emptyList()
    }
    fun loadAudit() = perform {
        val result = ownerAction(token, JSONObject().put("action", "audit_list"))
        audit = result.optJSONArray("audit")?.toObjects() ?: emptyList()
    }
    fun loadBroadcasts() = perform {
        val result = ownerAction(token, JSONObject().put("action", "broadcast_history"))
        broadcasts = result.optJSONArray("broadcasts")?.toObjects() ?: emptyList()
    }

    Scaffold(
        containerColor = ownerBg,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("WASL OWNER", color = Color.White, fontWeight = FontWeight.Black)
                        Text("مركز التحكم والإدارة • متصل بقاعدة البيانات", color = ownerMuted, fontSize = 11.sp)
                    }
                },
                actions = { TextButton(onClick = onLogout) { Text("خروج", color = ownerAccent) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ownerBg)
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ScrollableTabRow(
                selectedTabIndex = tabs.indexOfFirst { it.first == tab }.coerceAtLeast(0),
                containerColor = ownerBg, contentColor = ownerAccent
            ) {
                tabs.forEach { entry ->
                    Tab(selected = tab == entry.first, onClick = { tab = entry.first }, text = { Text(entry.second) })
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = ownerAccent)
            if (message.isNotBlank()) Text(message, color = ownerAccent, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
            when (tab) {
                "overview" -> LazyColumn(
                    Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item { Text("مؤشرات المنصة", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
                    item { Text("بيانات حقيقية من Supabase • يتم تحديث لوحة المؤشرات كل 30 ثانية", color = ownerMuted) }
                    item { MetricCard("إجمالي المستخدمين", stats.users) }
                    item { MetricCard("المتصلون الآن", stats.online) }
                    item { MetricCard("نشطون آخر 24 ساعة", stats.active24h) }
                    item { MetricCard("مستخدمون جدد اليوم", stats.newUsersToday) }
                    item { MetricCard("المحادثات", stats.conversations) }
                    item { MetricCard("الرسائل إجمالاً", stats.messages) }
                    item { MetricCard("رسائل اليوم", stats.messagesToday) }
                    item { MetricCard("البلاغات المفتوحة", stats.reports) }
                    item { MetricCard("المنشورات", stats.posts) }
                    item { MetricCard("القنوات", stats.channels) }
                    item { MetricCard("المجموعات", stats.groups) }
                    item { Text("ميزات الإدارة: البحث المتقدم، الحظر المؤقت والدائم، كتم الحسابات، التوثيق، المشرفون، معالجة البلاغات، الإعلانات، الكلمات المحظورة وسجل التدقيق.", color = ownerMuted) }
                }
                "accounts", "verification" -> {
                    val filtered = users.filter { u ->
                        when (accountFilter) {
                            "موثق" -> u.optBoolean("is_verified")
                            "غير موثق" -> !u.optBoolean("is_verified")
                            "محظور" -> u.optJSONObject("control")?.optBoolean("is_permanently_banned") == true ||
                                !u.optJSONObject("control")?.optString("ban_until").isNullOrBlank()
                            "جديد اليوم" -> u.optString("created_at").take(10) == java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                            else -> true
                        }
                    }
                    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item { Text(if (tab == "verification") "إدارة التوثيق" else "إدارة الحسابات", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold) }
                        item {
                            OutlinedTextField(
                                value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                                singleLine = true, label = { Text("بحث بالاسم أو اليوزر أو البريد أو الهاتف أو ID") }
                            )
                        }
                        item { Button(onClick = { loadUsers() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("بحث وتحميل الحسابات") } }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("الكل", "موثق", "غير موثق", "محظور", "جديد اليوم").forEach { f ->
                                    FilterChip(selected = accountFilter == f, onClick = { accountFilter = f }, label = { Text(f) })
                                }
                            }
                        }
                        items(filtered) { user ->
                            Surface(color = ownerPanel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(user.optString("full_name").ifBlank { user.optString("username", "حساب WASL") }, color = Color.White, fontWeight = FontWeight.Bold)
                                    Text("@${user.optString("username")} • ${user.optString("public_id")}", color = ownerMuted)
                                    Text("${user.optString("email")} • ${user.optString("phone")}", color = ownerMuted, fontSize = 12.sp)
                                    Text(if (user.optBoolean("is_verified")) "موثّق ✓" else "غير موثّق", color = ownerAccent)
                                    val control = user.optJSONObject("control")
                                    Text("الحظر: " + when {
                                        control?.optBoolean("is_permanently_banned") == true -> "دائم"
                                        !control?.optString("ban_until").isNullOrBlank() -> "مؤقت"
                                        else -> "لا يوجد"
                                    } + " • الكتم: " + if (control?.optBoolean("is_muted") == true) "مفعّل" else "غير مفعّل", color = ownerMuted, fontSize = 12.sp)
                                    Text("آخر جهاز: ${user.optJSONObject("device")?.optString("device_name") ?: "غير متاح"}", color = ownerMuted, fontSize = 12.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(onClick = {
                                            perform {
                                                ownerAction(token, JSONObject().put("action", "user_action").put("operation", "verify")
                                                    .put("user_id", user.getString("id")).put("enabled", !user.optBoolean("is_verified")))
                                                val r = ownerAction(token, JSONObject().put("action", "users_search").put("query", query))
                                                users = r.optJSONArray("users")?.toObjects() ?: emptyList()
                                            }
                                        }) { Text(if (user.optBoolean("is_verified")) "إلغاء التوثيق" else "توثيق") }
                                        OutlinedButton(onClick = { selectedUser = user }) { Text("إدارة الحساب") }
                                    }
                                }
                            }
                        }
                        if (filtered.isEmpty()) item { Text("لا توجد نتائج معروضة. نفّذ البحث أولاً أو غيّر الفلتر.", color = ownerMuted) }
                    }
                }
                "reports" -> LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item { Text("مركز البلاغات", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold) }
                    item { Button(onClick = { loadReports() }, modifier = Modifier.fillMaxWidth()) { Text("تحديث البلاغات المفتوحة") } }
                    items(reports) { report ->
                        Surface(color = ownerPanel, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text(report.optString("reason", "بلاغ"), color = Color.White, fontWeight = FontWeight.Bold)
                                Text(report.optString("details"), color = ownerMuted)
                                Text("المعرّف: ${report.optString("id")}", color = ownerMuted, fontSize = 11.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    OutlinedButton(onClick = {
                                        perform { ownerAction(token, JSONObject().put("action", "report_action").put("operation", "resolve").put("report_id", report.getString("id"))) ; reports = reports.filterNot { it.optString("id") == report.optString("id") } }
                                    }) { Text("إغلاق البلاغ") }
                                    OutlinedButton(onClick = {
                                        perform { ownerAction(token, JSONObject().put("action", "report_action").put("operation", "delete_post").put("report_id", report.getString("id"))); reports = reports.filterNot { it.optString("id") == report.optString("id") } }
                                    }) { Text("حذف المنشور") }
                                    OutlinedButton(onClick = {
                                        perform { ownerAction(token, JSONObject().put("action", "report_action").put("operation", "ban_user").put("report_id", report.getString("id")).put("reason", "مخالفة مثبتة عبر بلاغ")); reports = reports.filterNot { it.optString("id") == report.optString("id") } }
                                    }) { Text("حظر الناشر") }
                                }
                            }
                        }
                    }
                    if (reports.isEmpty()) item { Text("اضغط تحديث البلاغات لعرض البلاغات المفتوحة.", color = ownerMuted) }
                }
                "broadcast" -> LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item { Text("رسائل وإعلانات الشركة", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold) }
                    item { Text("إرسال إشعار داخل تطبيق WASL إلى جميع المستخدمين.", color = ownerMuted) }
                    item { OutlinedTextField(broadcastTitle, { broadcastTitle = it }, modifier = Modifier.fillMaxWidth(), label = { Text("عنوان الإعلان") }, singleLine = true) }
                    item { OutlinedTextField(broadcastBody, { broadcastBody = it }, modifier = Modifier.fillMaxWidth(), label = { Text("نص الرسالة") }, minLines = 4) }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("announcement" to "إعلان", "update" to "تحديث", "warning" to "تحذير", "maintenance" to "صيانة").forEach { (v, label) ->
                                FilterChip(selected = broadcastKind == v, onClick = { broadcastKind = v }, label = { Text(label) })
                            }
                        }
                    }
                    item {
                        Button(
                            enabled = !busy && broadcastTitle.isNotBlank() && broadcastBody.isNotBlank(),
                            onClick = {
                                perform {
                                    val result = ownerAction(token, JSONObject().put("action", "broadcast_send")
                                        .put("title", broadcastTitle).put("body", broadcastBody).put("kind", broadcastKind).put("target", "all"))
                                    val count = result.optJSONObject("broadcast")?.optInt("recipients_count") ?: 0
                                    message = "تم إرسال الإعلان إلى $count حساب"
                                    broadcastTitle = ""; broadcastBody = ""
                                }
                            }, modifier = Modifier.fillMaxWidth()
                        ) { Text("إرسال لجميع المستخدمين") }
                    }
                    item { OutlinedButton(onClick = { loadBroadcasts() }, modifier = Modifier.fillMaxWidth()) { Text("سجل الإعلانات السابقة") } }
                    items(broadcasts) { item ->
                        Surface(color = ownerPanel, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(item.optString("title"), color = Color.White, fontWeight = FontWeight.Bold)
                                Text(item.optString("body"), color = ownerMuted)
                                Text("المستلمون: ${item.optInt("recipients_count")} • ${item.optString("created_at")}", color = ownerAccent, fontSize = 11.sp)
                            }
                        }
                    }
                }
                "words" -> LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item { Text("إدارة الكلمات المحظورة", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold) }
                    item { OutlinedTextField(newWord, { newWord = it }, modifier = Modifier.fillMaxWidth(), label = { Text("كلمة جديدة") }) }
                    item {
                        Button(enabled = newWord.isNotBlank(), onClick = {
                            perform {
                                ownerAction(token, JSONObject().put("action", "banned_word_add").put("word", newWord))
                                newWord = ""
                                val r = ownerAction(token, JSONObject().put("action", "banned_words_list"))
                                words = r.optJSONArray("words")?.toObjects() ?: emptyList()
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("إضافة كلمة") }
                    }
                    item { OutlinedButton(onClick = { loadWords() }, modifier = Modifier.fillMaxWidth()) { Text("تحديث القائمة") } }
                    items(words) { word ->
                        Surface(color = ownerPanel, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(word.optString("word"), color = Color.White)
                                TextButton(onClick = {
                                    perform {
                                        ownerAction(token, JSONObject().put("action", "banned_word_remove").put("id", word.getString("id")))
                                        words = words.filterNot { it.optString("id") == word.optString("id") }
                                    }
                                }) { Text("حذف", color = ownerAccent) }
                            }
                        }
                    }
                }
                "audit" -> LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    item { Text("سجل عمليات الإدارة", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold) }
                    item { Button(onClick = { loadAudit() }, modifier = Modifier.fillMaxWidth()) { Text("تحميل سجل التدقيق") } }
                    items(audit) { entry ->
                        Surface(color = ownerPanel, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(entry.optString("action"), color = Color.White, fontWeight = FontWeight.Bold)
                                Text("المنفذ: ${entry.optString("actor_id")} • الهدف: ${entry.optString("target_user_id")}", color = ownerMuted, fontSize = 11.sp)
                                Text(entry.optJSONObject("details")?.toString() ?: "", color = ownerMuted, fontSize = 12.sp)
                                Text(entry.optString("created_at"), color = ownerAccent, fontSize = 11.sp)
                            }
                        }
                    }
                    if (audit.isEmpty()) item { Text("اضغط تحميل سجل التدقيق لعرض آخر العمليات.", color = ownerMuted) }
                }
            }
        }
    }

    selectedUser?.let { user ->
        val control = user.optJSONObject("control")
        AlertDialog(
            onDismissRequest = { selectedUser = null },
            title = { Text("إدارة @${user.optString("username")}") },
            text = { Text("البريد: ${user.optString("email")}\nالمعرّف: ${user.optString("public_id")}\nيمكنك الحظر أو إلغاء الحظر، كتم الحساب، أو إدارة صلاحية المشرف.") },
            confirmButton = {
                Column {
                    TextButton(onClick = {
                        selectedUser = null
                        perform {
                            ownerAction(token, JSONObject().put("action", "user_action").put("operation", "ban")
                                .put("user_id", user.getString("id")).put("duration", "day").put("reason", "إجراء إداري"))
                        }
                    }) { Text("حظر 24 ساعة") }
                    TextButton(onClick = {
                        selectedUser = null
                        perform {
                            ownerAction(token, JSONObject().put("action", "user_action").put("operation", "ban")
                                .put("user_id", user.getString("id")).put("duration", "week").put("reason", "إجراء إداري"))
                        }
                    }) { Text("حظر 7 أيام") }
                    TextButton(onClick = {
                        selectedUser = null
                        perform {
                            ownerAction(token, JSONObject().put("action", "user_action").put("operation", "ban")
                                .put("user_id", user.getString("id")).put("duration", "permanent").put("reason", "إجراء إداري"))
                        }
                    }) { Text("حظر دائم", color = Color(0xFFFF7777)) }
                    TextButton(onClick = {
                        selectedUser = null
                        perform {
                            ownerAction(token, JSONObject().put("action", "user_action")
                                .put("operation", if (control?.optBoolean("is_permanently_banned") == true || !control?.optString("ban_until").isNullOrBlank()) "unban" else "mute")
                                .put("user_id", user.getString("id")).put("duration", "day").put("reason", "إجراء إداري"))
                        }
                    }) { Text(if (control?.optBoolean("is_permanently_banned") == true || !control?.optString("ban_until").isNullOrBlank()) "إلغاء الحظر" else "كتم الحساب") }
                    TextButton(onClick = {
                        selectedUser = null
                        perform {
                            ownerAction(token, JSONObject().put("action", "user_action").put("operation", "moderator")
                                .put("user_id", user.getString("id")).put("enabled", true))
                        }
                    }) { Text("تعيين مشرف") }
                    TextButton(onClick = {
                        selectedUser = null
                        perform {
                            ownerAction(token, JSONObject().put("action", "user_action").put("operation", "moderator")
                                .put("user_id", user.getString("id")).put("enabled", false))
                        }
                    }) { Text("إزالة صلاحية المشرف") }
                }
            },
            dismissButton = { TextButton(onClick = { selectedUser = null }) { Text("إغلاق") } }
        )
    }
}

@Composable
private fun MetricCard(label: String, value: Int) {
    Surface(color = ownerPanel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = ownerMuted)
            Text(value.toString(), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
    }
}
