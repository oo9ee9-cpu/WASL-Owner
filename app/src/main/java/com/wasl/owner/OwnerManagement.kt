package com.wasl.owner

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
private val ownerAccent = Color(0xFFFFA12B)
private val ownerPanel = Color(0xFF1B2638)
private val ownerPanel2 = Color(0xFF202D42)
private val ownerMuted = Color(0xFF9BA9BC)
private val ownerBg = Color(0xFF101827)
private val ownerRed = Color(0xFFFF6575)
private val ownerGreen = Color(0xFF42C99A)
private val ownerBlue = Color(0xFF65A9F4)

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
            throw IOException(json.optString("error").ifBlank { "تعذر تنفيذ الطلب: ${response.code}" } +
                if (detail.isNotBlank()) " — $detail" else "")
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
        "reports" to "البلاغات", "broadcast" to "رسائل الشركة", "words" to "الكلمات",
        "audit" to "السجل", "security" to "الأمان"
    )
    var tab by remember { mutableStateOf("overview") }
    var query by remember { mutableStateOf("") }
    var auditQuery by remember { mutableStateOf("") }
    var accountFilter by remember { mutableStateOf("الكل") }
    var reportFilter by remember { mutableStateOf("الكل") }
    var users by remember { mutableStateOf(emptyList<JSONObject>()) }
    var reports by remember { mutableStateOf(emptyList<JSONObject>()) }
    var words by remember { mutableStateOf(emptyList<JSONObject>()) }
    var audit by remember { mutableStateOf(emptyList<JSONObject>()) }
    var broadcasts by remember { mutableStateOf(emptyList<JSONObject>()) }
    var verification by remember { mutableStateOf(emptyList<JSONObject>()) }
    var securityEvents by remember { mutableStateOf(emptyList<JSONObject>()) }
    var newWord by remember { mutableStateOf("") }
    var broadcastTitle by remember { mutableStateOf("") }
    var broadcastBody by remember { mutableStateOf("") }
    var broadcastKind by remember { mutableStateOf("announcement") }
    var selectedUser by remember { mutableStateOf<JSONObject?>(null) }
    var selectedVerification by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun perform(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            message = ""
            try { block(); if (message.isBlank()) message = "اكتملت العملية بنجاح" }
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
    fun loadVerification() = perform {
        val result = ownerAction(token, JSONObject().put("action", "verification_list"))
        verification = result.optJSONArray("requests")?.toObjects() ?: emptyList()
    }
    fun loadSecurity() = perform {
        val result = ownerAction(token, JSONObject().put("action", "security_events"))
        securityEvents = result.optJSONArray("events")?.toObjects() ?: emptyList()
    }

    LaunchedEffect(tab) {
        when (tab) {
            "reports" -> if (reports.isEmpty()) loadReports()
            "words" -> if (words.isEmpty()) loadWords()
            "audit" -> if (audit.isEmpty()) loadAudit()
            "verification" -> if (verification.isEmpty()) loadVerification()
            "security" -> if (securityEvents.isEmpty()) loadSecurity()
        }
    }

    Scaffold(
        containerColor = ownerBg,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("WASL OWNER", color = Color.White, fontWeight = FontWeight.Black, fontSize = 21.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(color = ownerGreen.copy(alpha = .16f), shape = RoundedCornerShape(20.dp)) {
                                Text("● متصل بقاعدة البيانات", color = ownerGreen, fontSize = 10.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                            Text("  مركز التحكم والإدارة", color = ownerMuted, fontSize = 11.sp)
                        }
                    }
                },
                actions = { TextButton(onClick = onLogout) { Text("خروج", color = ownerAccent) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ownerBg)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = ownerPanel, contentColor = ownerAccent) {
                listOf("overview" to Icons.Rounded.Home, "accounts" to Icons.Rounded.People,
                    "reports" to Icons.Rounded.Flag, "verification" to Icons.Rounded.Verified,
                    "security" to Icons.Rounded.Security).forEach { (key, icon) ->
                    NavigationBarItem(
                        selected = tab == key,
                        onClick = { tab = key },
                        icon = { Icon(icon, contentDescription = null) },
                        label = { Text(tabs.first { it.first == key }.second, fontSize = 10.sp) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = ownerAccent,
                            selectedTextColor = ownerAccent, indicatorColor = ownerAccent.copy(alpha = .13f),
                            unselectedIconColor = ownerMuted, unselectedTextColor = ownerMuted)
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ScrollableTabRow(
                selectedTabIndex = tabs.indexOfFirst { it.first == tab }.coerceAtLeast(0),
                containerColor = ownerBg, contentColor = ownerAccent, edgePadding = 8.dp
            ) {
                tabs.forEach { entry ->
                    Tab(selected = tab == entry.first, onClick = { tab = entry.first },
                        text = { Text(entry.second, fontSize = 13.sp, fontWeight = if (tab == entry.first) FontWeight.Bold else FontWeight.Normal) })
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = ownerAccent, trackColor = ownerPanel)
            if (message.isNotBlank()) {
                Text(message, color = if (message.contains("تعذر") || message.contains("خطأ")) ownerRed else ownerAccent,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp), fontSize = 12.sp)
            }

            when (tab) {
                "overview" -> LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { Text("لوحة التحكم الحية", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold) }
                    item { Text("ملخص مباشر لأداء منصة WASL", color = ownerMuted) }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DashboardTile("المستخدمون", stats.users.toString(), Icons.Rounded.People, ownerBlue, Modifier.weight(1f))
                            DashboardTile("المتصلون", stats.online.toString(), Icons.Rounded.Wifi, ownerGreen, Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DashboardTile("بلاغات مفتوحة", stats.reports.toString(), Icons.Rounded.Warning, ownerRed, Modifier.weight(1f))
                            DashboardTile("نشطون اليوم", stats.active24h.toString(), Icons.Rounded.TrendingUp, ownerAccent, Modifier.weight(1f))
                        }
                    }
                    item {
                        Surface(color = ownerPanel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("نشاط المنصة", color = Color.White, fontWeight = FontWeight.Bold)
                                MetricLine("المحادثات", stats.conversations)
                                MetricLine("إجمالي الرسائل", stats.messages)
                                MetricLine("رسائل اليوم", stats.messagesToday)
                                MetricLine("مستخدمون جدد اليوم", stats.newUsersToday)
                                MetricLine("المنشورات", stats.posts)
                                MetricLine("القنوات", stats.channels)
                                MetricLine("المجموعات", stats.groups)
                            }
                        }
                    }
                    item {
                        Surface(color = ownerPanel, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("مركز الإجراءات السريعة", color = Color.White, fontWeight = FontWeight.Bold)
                                QuickAction("إدارة الحسابات", "بحث، توثيق، حظر وكتم", Icons.Rounded.ManageAccounts) { tab = "accounts" }
                                QuickAction("مراجعة البلاغات", "فحص المحتوى واتخاذ إجراء", Icons.Rounded.Flag) { tab = "reports" }
                                QuickAction("طلبات التوثيق", "قبول أو رفض الطلبات", Icons.Rounded.Verified) { tab = "verification" }
                                QuickAction("السجل والأمان", "مراجعة العمليات والأحداث", Icons.Rounded.Security) { tab = "security" }
                            }
                        }
                    }
                }
                "accounts" -> {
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
                    LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item { Text("إدارة الحسابات", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
                        item { OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(),
                            singleLine = true, label = { Text("بحث بالاسم أو اليوزر أو البريد أو الهاتف أو ID") }) }
                        item { Button(onClick = { loadUsers() }, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = ownerAccent, contentColor = ownerBg)) {
                            Icon(Icons.Rounded.Search, null); Spacer(Modifier.width(6.dp)); Text("بحث وتحميل الحسابات")
                        } }
                        item {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("الكل", "موثق", "غير موثق", "محظور", "جديد اليوم").forEach { f ->
                                    FilterChip(selected = accountFilter == f, onClick = { accountFilter = f }, label = { Text(f) })
                                }
                            }
                        }
                        items(filtered) { user -> UserCard(user) { selectedUser = user } }
                        if (filtered.isEmpty()) item { EmptyState("لا توجد نتائج", "نفّذ البحث أولاً أو غيّر الفلتر.") }
                    }
                }
                "verification" -> LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item { SectionHeader("التوثيق والصلاحيات", "طلبات التوثيق المعلقة ومراجعتها") }
                    item { ActionButton("تحديث طلبات التوثيق", Icons.Rounded.Refresh, !busy) { loadVerification() } }
                    items(verification) { req ->
                        Surface(color = ownerPanel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text(req.optString("full_name", "طلب توثيق"), color = Color.White, fontWeight = FontWeight.Bold)
                                Text("@${req.optString("username")} • ${req.optString("status")}", color = ownerAccent)
                                Text(req.optString("reason"), color = ownerMuted)
                                if (req.optString("link").isNotBlank()) Text("الرابط: ${req.optString("link")}", color = ownerBlue, fontSize = 12.sp)
                                Text("رقم الطلب: ${req.optString("id")}", color = ownerMuted, fontSize = 10.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { selectedVerification = req }, colors = ButtonDefaults.buttonColors(containerColor = ownerAccent, contentColor = ownerBg)) { Text("مراجعة الطلب") }
                                }
                            }
                        }
                    }
                    if (verification.isEmpty()) item { EmptyState("لا توجد طلبات ظاهرة", "اضغط تحديث طلبات التوثيق لتحميل القائمة من الخادم.") }
                    item { Text("تغيير أدوار المشرفين وصلاحياتهم التفصيلية يحتاج سياسة صلاحيات منفصلة على الخادم؛ لا يتم منحها من الواجهة وحدها.", color = ownerMuted, fontSize = 11.sp) }
                }
                "reports" -> {
                    val filteredReports = reports.filter {
                        when (reportFilter) {
                            "عاجل جداً" -> it.optString("reason").contains("عاجل") || it.optString("reason").contains("تهديد")
                            "إساءة" -> it.optString("reason").contains("إساءة") || it.optString("reason").contains("تحرش")
                            "احتيال" -> it.optString("reason").contains("احتيال") || it.optString("reason").contains("spam", true)
                            else -> true
                        }
                    }
                    LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item { SectionHeader("مركز البلاغات والرقابة", "البلاغات المفتوحة • فرز ومراجعة آمنة") }
                        item {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("الكل", "عاجل جداً", "إساءة", "احتيال").forEach { f ->
                                    FilterChip(selected = reportFilter == f, onClick = { reportFilter = f }, label = { Text(f) })
                                }
                            }
                        }
                        item { ActionButton("تحديث البلاغات", Icons.Rounded.Refresh, !busy) { loadReports() } }
                        items(filteredReports) { report ->
                            Surface(color = ownerPanel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(report.optString("reason", "بلاغ"), color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                        Text("مفتوح", color = ownerRed, fontSize = 11.sp)
                                    }
                                    Text(report.optString("details"), color = ownerMuted)
                                    val post = report.optJSONObject("posts")
                                    if (post != null) Text("معاينة المحتوى: ${post.optString("content")}", color = ownerMuted, fontSize = 12.sp)
                                    Text("المعرّف: ${report.optString("id")}", color = ownerMuted, fontSize = 10.sp)
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        OutlinedButton(onClick = { reportAction(report, "resolve", token, { task -> perform(task) }) { reports = reports.filterNot { it.optString("id") == report.optString("id") } } }) { Text("إغلاق") }
                                        OutlinedButton(onClick = { reportAction(report, "delete_post", token, { task -> perform(task) }) { reports = reports.filterNot { it.optString("id") == report.optString("id") } } }) { Text("حذف المحتوى") }
                                        OutlinedButton(onClick = { reportAction(report, "ban_user", token, { task -> perform(task) }) { reports = reports.filterNot { it.optString("id") == report.optString("id") } } }) { Text("حظر الناشر") }
                                        OutlinedButton(onClick = { reportAction(report, "warn_user", token, { task -> perform(task) }) { } }) { Text("تحذير") }
                                    }
                                }
                            }
                        }
                        if (filteredReports.isEmpty()) item { EmptyState("لا توجد بلاغات مطابقة", "جرّب فلترًا آخر أو حدّث القائمة.") }
                    }
                }
                "broadcast" -> LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item { SectionHeader("رسائل وإعلانات الشركة", "إرسال إشعار داخل تطبيق WASL") }
                    item { OutlinedTextField(broadcastTitle, { broadcastTitle = it }, modifier = Modifier.fillMaxWidth(), label = { Text("عنوان الإعلان") }, singleLine = true) }
                    item { OutlinedTextField(broadcastBody, { broadcastBody = it }, modifier = Modifier.fillMaxWidth(), label = { Text("نص الرسالة") }, minLines = 4) }
                    item {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("announcement" to "إعلان", "update" to "تحديث", "warning" to "تحذير", "maintenance" to "صيانة").forEach { (v, label) ->
                                FilterChip(selected = broadcastKind == v, onClick = { broadcastKind = v }, label = { Text(label) })
                            }
                        }
                    }
                    item {
                        Button(enabled = !busy && broadcastTitle.isNotBlank() && broadcastBody.isNotBlank(), onClick = {
                            perform {
                                val result = ownerAction(token, JSONObject().put("action", "broadcast_send")
                                    .put("title", broadcastTitle).put("body", broadcastBody).put("kind", broadcastKind).put("target", "all"))
                                val count = result.optJSONObject("broadcast")?.optInt("recipients_count") ?: 0
                                message = "تم إرسال الإعلان إلى $count حساب"
                                broadcastTitle = ""; broadcastBody = ""
                            }
                        }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = ownerAccent, contentColor = ownerBg)) {
                            Icon(Icons.Rounded.Send, null); Spacer(Modifier.width(6.dp)); Text("إرسال لجميع المستخدمين")
                        }
                    }
                    item { ActionButton("سجل الإعلانات السابقة", Icons.Rounded.History, !busy) { loadBroadcasts() } }
                    items(broadcasts) { b ->
                        InfoCard(b.optString("title"), b.optString("body"), "المستلمون: ${b.optInt("recipients_count")} • ${b.optString("created_at")}")
                    }
                }
                "words" -> LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item { SectionHeader("الكلمات المحظورة والفلاتر", "قائمة الحماية الحالية") }
                    item { OutlinedTextField(newWord, { newWord = it }, modifier = Modifier.fillMaxWidth(), label = { Text("إضافة كلمة جديدة") }, singleLine = true) }
                    item { ActionButton("إضافة إلى قائمة الحظر", Icons.Rounded.Add, !busy && newWord.isNotBlank()) {
                        perform {
                            ownerAction(token, JSONObject().put("action", "banned_word_add").put("word", newWord))
                            newWord = ""
                            val r = ownerAction(token, JSONObject().put("action", "banned_words_list"))
                            words = r.optJSONArray("words")?.toObjects() ?: emptyList()
                        }
                    } }
                    item { ActionButton("تحديث القائمة", Icons.Rounded.Refresh, !busy) { loadWords() } }
                    items(words) { word ->
                        Surface(color = ownerPanel, shape = RoundedCornerShape(11.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(word.optString("word"), color = Color.White, fontWeight = FontWeight.SemiBold)
                                    Text(if (word.optBoolean("is_active", true)) "نشطة" else "متوقفة", color = if (word.optBoolean("is_active", true)) ownerGreen else ownerMuted, fontSize = 11.sp)
                                }
                                TextButton(onClick = {
                                    perform {
                                        ownerAction(token, JSONObject().put("action", "banned_word_toggle").put("id", word.getString("id")).put("enabled", !word.optBoolean("is_active", true)))
                                        val r = ownerAction(token, JSONObject().put("action", "banned_words_list"))
                                        words = r.optJSONArray("words")?.toObjects() ?: emptyList()
                                    }
                                }) { Text(if (word.optBoolean("is_active", true)) "تعطيل" else "تفعيل", color = ownerAccent) }
                                TextButton(onClick = {
                                    perform {
                                        ownerAction(token, JSONObject().put("action", "banned_word_remove").put("id", word.getString("id")))
                                        words = words.filterNot { it.optString("id") == word.optString("id") }
                                    }
                                }) { Text("حذف", color = ownerRed) }
                            }
                        }
                    }
                    item { Text("الإصدار الحالي يدعم الإضافة والتفعيل والتعطيل والحذف. دعم Regex والتصنيف والاستيراد الجماعي يتطلب توسيع محرك الفلترة قبل إظهاره كميزة فعالة.", color = ownerMuted, fontSize = 11.sp) }
                }
                "audit" -> {
                    val filteredAudit = audit.filter {
                        val q = auditQuery.trim()
                        q.isBlank() || it.optString("action").contains(q, true) ||
                            it.optString("actor_id").contains(q, true) || it.optString("target_user_id").contains(q, true) ||
                            it.optJSONObject("details")?.toString()?.contains(q, true) == true
                    }
                    LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        item { SectionHeader("السجل الإداري والتدقيق", "سجل عمليات الخادم • غير قابل للتعديل من التطبيق") }
                        item { OutlinedTextField(auditQuery, { auditQuery = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("بحث بالمسؤول أو العملية أو المعرّف") }) }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { loadAudit() }, enabled = !busy, colors = ButtonDefaults.buttonColors(containerColor = ownerAccent, contentColor = ownerBg)) { Text("تحديث السجل") }
                                OutlinedButton(onClick = {
                                    val csv = buildString {
                                        append("id,action,actor_id,target_user_id,details,created_at\n")
                                        filteredAudit.forEach { e ->
                                            append(listOf(e.optString("id"),e.optString("action"),e.optString("actor_id"),
                                                e.optString("target_user_id"),e.optJSONObject("details")?.toString().orEmpty(),e.optString("created_at"))
                                                .joinToString(",") { "\"${it.replace("\"", "\"\"")}\"" })
                                            append("\n")
                                        }
                                    }
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("WASL audit CSV", csv))
                                    Toast.makeText(context, "تم نسخ تقرير CSV", Toast.LENGTH_SHORT).show()
                                }) { Text("نسخ CSV") }
                            }
                        }
                        items(filteredAudit) { e ->
                            Surface(color = ownerPanel, shape = RoundedCornerShape(11.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(e.optString("action"), color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                        Text("#${e.optString("id")}", color = ownerAccent, fontSize = 10.sp)
                                    }
                                    Text("المنفذ: ${e.optString("actor_id")}", color = ownerMuted, fontSize = 11.sp)
                                    Text("الهدف: ${e.optString("target_user_id")}", color = ownerMuted, fontSize = 11.sp)
                                    Text(e.optJSONObject("details")?.toString() ?: "", color = ownerMuted, fontSize = 11.sp)
                                    Text(e.optString("created_at"), color = ownerAccent, fontSize = 10.sp)
                                }
                            }
                        }
                        if (filteredAudit.isEmpty()) item { EmptyState("لا توجد سجلات", "حمّل السجل أو غيّر عبارة البحث.") }
                    }
                }
                "security" -> LazyColumn(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item { SectionHeader("الأمان والحماية", "مراقبة أحداث الأمان وصلاحية المالك") }
                    item { SecurityStatusCard() }
                    item { ActionButton("فحص أحداث الأمان", Icons.Rounded.Refresh, !busy) { loadSecurity() } }
                    items(securityEvents) { e ->
                        InfoCard(e.optString("event_type", "حدث أمني"),
                            e.optJSONObject("details")?.toString() ?: "",
                            "المستخدم: ${e.optString("user_id")} • ${e.optString("created_at")}")
                    }
                    if (securityEvents.isEmpty()) item { EmptyState("لا توجد أحداث معروضة", "اضغط فحص أحداث الأمان لتحميل أحدث السجلات.") }
                    item { Text("لا نعرض أزرار قفل طوارئ أو إدارة مفاتيح API وهمية. هذه العمليات تتطلب سياسة خادم ومفاتيح سرية محفوظة خارج التطبيق.", color = ownerMuted, fontSize = 11.sp) }
                }
            }
        }
    }

    selectedUser?.let { user ->
        val control = user.optJSONObject("control")
        AlertDialog(
            onDismissRequest = { selectedUser = null },
            title = { Text("إدارة @${user.optString("username")}") },
            text = { Text("البريد: ${user.optString("email")}\nالمعرّف: ${user.optString("public_id")}\nاختر إجراءً إدارياً. جميع الإجراءات تتحقق من صلاحية المالك على الخادم.") },
            confirmButton = {
                Column {
                    TextButton(onClick = { selectedUser = null; perform { ownerAction(token, JSONObject().put("action","user_action").put("operation","ban").put("user_id",user.getString("id")).put("duration","day").put("reason","إجراء إداري")) } }) { Text("حظر 24 ساعة") }
                    TextButton(onClick = { selectedUser = null; perform { ownerAction(token, JSONObject().put("action","user_action").put("operation","ban").put("user_id",user.getString("id")).put("duration","week").put("reason","إجراء إداري")) } }) { Text("حظر 7 أيام") }
                    TextButton(onClick = { selectedUser = null; perform { ownerAction(token, JSONObject().put("action","user_action").put("operation","ban").put("user_id",user.getString("id")).put("duration","permanent").put("reason","إجراء إداري")) } }) { Text("حظر دائم", color = ownerRed) }
                    TextButton(onClick = { selectedUser = null; perform { ownerAction(token, JSONObject().put("action","user_action").put("operation",if (control?.optBoolean("is_permanently_banned")==true || !control?.optString("ban_until").isNullOrBlank()) "unban" else "mute").put("user_id",user.getString("id")).put("reason","إجراء إداري")) } }) { Text(if (control?.optBoolean("is_permanently_banned")==true || !control?.optString("ban_until").isNullOrBlank()) "إلغاء الحظر" else "كتم الحساب") }
                    TextButton(onClick = { selectedUser = null; perform { ownerAction(token, JSONObject().put("action","user_action").put("operation","moderator").put("user_id",user.getString("id")).put("enabled",true)) } }) { Text("تعيين مشرف") }
                    TextButton(onClick = { selectedUser = null; perform { ownerAction(token, JSONObject().put("action","user_action").put("operation","moderator").put("user_id",user.getString("id")).put("enabled",false)) } }) { Text("إزالة صلاحية المشرف") }
                }
            },
            dismissButton = { TextButton(onClick = { selectedUser = null }) { Text("إغلاق") } }
        )
    }

    selectedVerification?.let { req ->
        var rejectReason by remember(req) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { selectedVerification = null },
            title = { Text("مراجعة طلب التوثيق") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(req.optString("full_name"), fontWeight = FontWeight.Bold)
                    Text(req.optString("reason"), color = ownerMuted)
                    if (req.optString("link").isNotBlank()) Text(req.optString("link"), color = ownerBlue)
                    OutlinedTextField(rejectReason, { rejectReason = it }, label = { Text("سبب الرفض (عند الرفض)") })
                }
            },
            confirmButton = {
                Column {
                    TextButton(onClick = {
                        selectedVerification = null
                        perform {
                            ownerAction(token, JSONObject().put("action","verification_action").put("request_id",req.getString("id")).put("decision","approve"))
                            val r=ownerAction(token,JSONObject().put("action","verification_list")); verification=r.optJSONArray("requests")?.toObjects()?:emptyList()
                        }
                    }) { Text("اعتماد التوثيق", color = ownerGreen) }
                    TextButton(onClick = {
                        selectedVerification = null
                        perform {
                            ownerAction(token, JSONObject().put("action","verification_action").put("request_id",req.getString("id")).put("decision","reject").put("reason",rejectReason))
                            val r=ownerAction(token,JSONObject().put("action","verification_list")); verification=r.optJSONArray("requests")?.toObjects()?:emptyList()
                        }
                    }) { Text("رفض الطلب", color = ownerRed) }
                }
            },
            dismissButton = { TextButton(onClick = { selectedVerification = null }) { Text("إلغاء") } }
        )
    }
}

private fun reportAction(report: JSONObject, operation: String, token: String,
                         perform: (suspend () -> Unit) -> Unit, after: () -> Unit) {
    perform {
        ownerAction(token, JSONObject().put("action","report_action").put("operation",operation)
            .put("report_id",report.getString("id")).put("reason","إجراء من مركز البلاغات"))
        after()
    }
}

@Composable
private fun DashboardTile(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
                          tint: Color, modifier: Modifier = Modifier) {
    Surface(color = ownerPanel, shape = RoundedCornerShape(15.dp), modifier = modifier) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
            Text(value, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text(label, color = ownerMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun MetricLine(label: String, value: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = ownerMuted)
        Text(value.toString(), color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun QuickAction(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Icon(icon, null, tint = ownerAccent)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = ownerMuted, fontSize = 11.sp)
        }
        Icon(Icons.Rounded.ChevronLeft, null, tint = ownerMuted)
    }
}

@Composable
private fun UserCard(user: JSONObject, onManage: () -> Unit) {
    Surface(color = ownerPanel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(user.optString("full_name").ifBlank { user.optString("username", "حساب WASL") }, color = Color.White, fontWeight = FontWeight.Bold)
            Text("@${user.optString("username")} • ${user.optString("public_id")}", color = ownerMuted)
            Text("${user.optString("email")} • ${user.optString("phone")}", color = ownerMuted, fontSize = 11.sp)
            val control = user.optJSONObject("control")
            Text(if (user.optBoolean("is_verified")) "موثّق ✓" else "غير موثّق",
                color = if (user.optBoolean("is_verified")) ownerGreen else ownerAccent, fontSize = 12.sp)
            Text("الحظر: " + when {
                control?.optBoolean("is_permanently_banned") == true -> "دائم"
                !control?.optString("ban_until").isNullOrBlank() -> "مؤقت"
                else -> "لا يوجد"
            } + " • الكتم: " + if (control?.optBoolean("is_muted") == true) "مفعّل" else "غير مفعّل",
                color = ownerMuted, fontSize = 11.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("آخر جهاز: ${user.optJSONObject("device")?.optString("device_name") ?: "غير متاح"}",
                    color = ownerMuted, fontSize = 10.sp, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = onManage) { Text("إدارة الحساب") }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = ownerMuted, fontSize = 12.sp)
    }
}

@Composable
private fun ActionButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = ownerAccent, contentColor = ownerBg)) {
        Icon(icon, null); Spacer(Modifier.width(7.dp)); Text(label)
    }
}

@Composable
private fun InfoCard(title: String, body: String, foot: String) {
    Surface(color = ownerPanel, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold)
            Text(body, color = ownerMuted, fontSize = 12.sp)
            Text(foot, color = ownerAccent, fontSize = 10.sp)
        }
    }
}

@Composable
private fun EmptyState(title: String, body: String) {
    Surface(color = ownerPanel, shape = RoundedCornerShape(13.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.Inbox, null, tint = ownerMuted, modifier = Modifier.size(28.dp))
            Text(title, color = Color.White, fontWeight = FontWeight.Bold)
            Text(body, color = ownerMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun SecurityStatusCard() {
    Surface(color = ownerPanel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.VerifiedUser, null, tint = ownerGreen)
                Spacer(Modifier.width(8.dp))
                Text("التحقق من صلاحية المالك", color = Color.White, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("مفعل", color = ownerGreen, fontSize = 11.sp)
            }
            HorizontalDivider(color = ownerMuted.copy(alpha = .2f))
            Text("كل إجراء إداري حساس يعاد التحقق منه على الخادم باستخدام جلسة المستخدم وصلاحية المالك.", color = ownerMuted, fontSize = 12.sp)
        }
    }
}
