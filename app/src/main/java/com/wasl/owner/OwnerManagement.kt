package com.wasl.owner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
private val ownerAccent = Color(0xFFFF9F43)
private val ownerPanel = Color(0xFF1B2638)
private val ownerMuted = Color(0xFF9BA9BC)
private val ownerBg = Color(0xFF101827)

private suspend fun ownerAction(token: String, payload: JSONObject): JSONObject =
    withContext(Dispatchers.IO) {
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
                throw IOException(json.optString("error").ifBlank { "تعذر تنفيذ الطلب: ${response.code}" })
            }
            json
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerManagementScreen(token: String, stats: DashboardStats, onLogout: () -> Unit) {
    val tabs = listOf(
        "overview" to "الرئيسية", "accounts" to "الحسابات",
        "verification" to "التوثيق", "reports" to "البلاغات",
        "broadcast" to "رسائل الشركة", "words" to "الكلمات",
        "audit" to "السجل"
    )
    var tab by remember { mutableStateOf("overview") }
    var query by remember { mutableStateOf("") }
    var users by remember { mutableStateOf(listOf<JSONObject>()) }
    var reports by remember { mutableStateOf(listOf<JSONObject>()) }
    var words by remember { mutableStateOf(listOf<JSONObject>()) }
    var newWord by remember { mutableStateOf("") }
    var selectedUser by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun perform(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            message = ""
            try {
                block()
                message = "اكتملت العملية"
            } catch (e: Exception) {
                message = e.message ?: "حدث خطأ"
            } finally {
                busy = false
            }
        }
    }

    Scaffold(
        containerColor = ownerBg,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("WASL OWNER", color = Color.White, fontWeight = FontWeight.Black)
                        Text("مركز التحكم والإدارة", color = ownerMuted, fontSize = 11.sp)
                    }
                },
                actions = {
                    TextButton(onClick = onLogout) {
                        Text("خروج", color = ownerAccent)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ownerBg)
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ScrollableTabRow(
                selectedTabIndex = tabs.indexOfFirst { it.first == tab }.coerceAtLeast(0),
                containerColor = ownerBg,
                contentColor = ownerAccent
            ) {
                tabs.forEach { entry ->
                    Tab(
                        selected = tab == entry.first,
                        onClick = { tab = entry.first },
                        text = { Text(entry.second) }
                    )
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = ownerAccent)
            if (message.isNotBlank()) {
                Text(message, color = ownerAccent, modifier = Modifier.padding(12.dp))
            }
            when (tab) {
                "overview" -> LazyColumn(
                    Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item { Text("مؤشرات المنصة", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold) }
                    item { Text("تحديث تلقائي كل 30 ثانية", color = ownerMuted) }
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
                }

                "accounts", "verification" -> LazyColumn(
                    Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text(
                            if (tab == "verification") "إدارة التوثيق" else "إدارة الحسابات",
                            color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("الاسم أو اسم المستخدم أو المعرّف") }
                        )
                    }
                    item {
                        Button(
                            onClick = {
                                perform {
                                    val result = ownerAction(
                                        token,
                                        JSONObject().put("action", "users_search").put("query", query)
                                    )
                                    val array = result.optJSONArray("users") ?: JSONArray()
                                    users = (0 until array.length()).map { array.getJSONObject(it) }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("بحث") }
                    }
                    items(users) { user ->
                        Surface(
                            color = ownerPanel,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    user.optString("full_name").ifBlank { user.optString("username", "حساب WASL") },
                                    color = Color.White, fontWeight = FontWeight.Bold
                                )
                                Text("@${user.optString("username")} • ${user.optString("public_id")}", color = ownerMuted)
                                Text(user.optString("email"), color = ownerMuted, fontSize = 12.sp)
                                Text(
                                    if (user.optBoolean("is_verified")) "موثّق ✓" else "غير موثّق",
                                    color = ownerAccent
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = {
                                        perform {
                                            ownerAction(
                                                token,
                                                JSONObject().put("action", "user_action")
                                                    .put("operation", "verify")
                                                    .put("user_id", user.getString("id"))
                                                    .put("enabled", !user.optBoolean("is_verified"))
                                            )
                                            val result = ownerAction(token, JSONObject().put("action", "users_search").put("query", query))
                                            val array = result.optJSONArray("users") ?: JSONArray()
                                            users = (0 until array.length()).map { array.getJSONObject(it) }
                                        }
                                    }) {
                                        Text(if (user.optBoolean("is_verified")) "إلغاء التوثيق" else "توثيق")
                                    }
                                    OutlinedButton(onClick = { selectedUser = user }) { Text("إجراءات") }
                                }
                            }
                        }
                    }
                    if (tab == "verification") {
                        item {
                            Text(
                                "توثيق الشركات والبوتات والقنوات والمجموعات يتطلب ربط حقول الاعتماد الخاصة بكل نوع في قاعدة البيانات وتطبيق WASL.",
                                color = ownerMuted
                            )
                        }
                    }
                }

                "reports" -> LazyColumn(
                    Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item { Text("البلاغات", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                    item {
                        Button(onClick = {
                            perform {
                                val result = ownerAction(token, JSONObject().put("action", "reports_list"))
                                val array = result.optJSONArray("reports") ?: JSONArray()
                                reports = (0 until array.length()).map { array.getJSONObject(it) }
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("تحديث البلاغات") }
                    }
                    items(reports) { report ->
                        Surface(color = ownerPanel, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp)) {
                                Text(report.optString("reason", "بلاغ"), color = Color.White, fontWeight = FontWeight.Bold)
                                Text(report.optString("details"), color = ownerMuted)
                                Text("المعرّف: ${report.optString("id")}", color = ownerMuted, fontSize = 11.sp)
                            }
                        }
                    }
                }

                "broadcast" -> LazyColumn(
                    Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item { Text("رسائل حساب الشركة", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                    item {
                        Text(
                            "قسم مخصص لإعلانات الإدارة التي تظهر لجميع مستخدمي WASL. واجهة الإرسال جاهزة للتصميم، لكن الإرسال الفعلي يحتاج جدول إشعارات جماعية وسياسة تسليم/قراءة وربطاً في تطبيق WASL؛ لم يتم تفعيله حتى لا تظهر رسالة نجاح وهمية.",
                            color = ownerMuted
                        )
                    }
                }

                "words" -> LazyColumn(
                    Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item { Text("الكلمات المحظورة", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                    item { OutlinedTextField(newWord, { newWord = it }, modifier = Modifier.fillMaxWidth(), label = { Text("كلمة جديدة") }) }
                    item {
                        Button(
                            onClick = {
                                perform {
                                    ownerAction(token, JSONObject().put("action", "banned_word_add").put("word", newWord))
                                    newWord = ""
                                    val result = ownerAction(token, JSONObject().put("action", "banned_words_list"))
                                    val array = result.optJSONArray("words") ?: JSONArray()
                                    words = (0 until array.length()).map { array.getJSONObject(it) }
                                }
                            },
                            enabled = newWord.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("إضافة") }
                    }
                    item {
                        OutlinedButton(onClick = {
                            perform {
                                val result = ownerAction(token, JSONObject().put("action", "banned_words_list"))
                                val array = result.optJSONArray("words") ?: JSONArray()
                                words = (0 until array.length()).map { array.getJSONObject(it) }
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("تحميل القائمة") }
                    }
                    items(words) { word ->
                        Surface(color = ownerPanel, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(word.optString("word"), color = Color.White, modifier = Modifier.padding(14.dp))
                        }
                    }
                }

                "audit" -> LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
                    item { Text("سجل التدقيق", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                    item {
                        Text(
                            "يحتاج عرض السجل إلى endpoint قراءة مخصص. لن نعرض بيانات غير متصلة أو نتائج افتراضية.",
                            color = ownerMuted
                        )
                    }
                }
            }
        }
    }

    selectedUser?.let { user ->
        AlertDialog(
            onDismissRequest = { selectedUser = null },
            title = { Text("إجراءات الحساب") },
            text = { Text("الحساب: ${user.optString("username")}\nيمكنك حظر الحساب أو إلغاء الحظر.") },
            confirmButton = {
                TextButton(onClick = {
                    selectedUser = null
                    perform {
                        ownerAction(
                            token,
                            JSONObject().put("action", "user_action")
                                .put("operation", "ban")
                                .put("user_id", user.getString("id"))
                                .put("duration", "day")
                                .put("reason", "إجراء إداري")
                        )
                    }
                }) { Text("حظر 24 ساعة", color = ownerAccent) }
            },
            dismissButton = {
                TextButton(onClick = {
                    selectedUser = null
                    perform {
                        ownerAction(
                            token,
                            JSONObject().put("action", "user_action")
                                .put("operation", "unban")
                                .put("user_id", user.getString("id"))
                        )
                    }
                }) { Text("إلغاء الحظر") }
            }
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
