package com.wasl.owner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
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

private suspend fun ownerAction(token: String, payload: JSONObject): JSONObject = withContext(Dispatchers.IO) {
    val request = Request.Builder()
        .url("${com.wasl.owner.core.config.SupabaseConfig.URL}/functions/v1/wasl-owner-admin")
        .addHeader("apikey", com.wasl.owner.core.config.SupabaseConfig.PUBLISHABLE_KEY)
        .addHeader("Authorization", "Bearer $token")
        .post(payload.toString().toRequestBody("application/json".toMediaType()))
        .build()
    ownerHttp.newCall(request).execute().use { response ->
        val json = JSONObject(response.body?.string().orEmpty())
        if (!response.isSuccessful) throw IOException(json.optString("error", "تعذر تنفيذ الطلب"))
        json
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerManagementScreen(token: String, stats: DashboardStats, onLogout: () -> Unit) {
    var tab by remember { mutableStateOf("overview") }
    var query by remember { mutableStateOf("") }
    var users by remember { mutableStateOf(listOf<JSONObject>()) }
    var reports by remember { mutableStateOf(listOf<JSONObject>()) }
    var history by remember { mutableStateOf(listOf<JSONObject>()) }
    var word by remember { mutableStateOf("") }
    var words by remember { mutableStateOf(listOf<JSONObject>()) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("announcement") }
    var selectedUser by remember { mutableStateOf<JSONObject?>(null) }
    var confirmBroadcast by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun perform(action: suspend () -> Unit) {
        scope.launch {
            busy = true
            try { action(); message = "تمت العملية بنجاح" }
            catch (e: Exception) { message = e.message ?: "حدث خطأ" }
            finally { busy = false }
        }
    }

    Scaffold(
        containerColor = Color(0xFF101827),
        topBar = {
            TopAppBar(
                title = { Column { Text("WASL OWNER", fontWeight = FontWeight.Black); Text("مركز التحكم والإدارة", color = ownerMuted, fontSize = 11.sp) } },
                actions = { IconButton(onClick = onLogout) { Icon(Icons.Rounded.Logout, "خروج", tint = Color.White) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF101827), titleContentColor = Color.White)
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ScrollableTabRow(selectedTabIndex = listOf("overview","accounts","verification","reports","broadcast","words","audit").indexOf(tab).coerceAtLeast(0),
                containerColor = Color(0xFF101827), contentColor = ownerAccent, edgePadding = 8.dp) {
                listOf("overview" to "الرئيسية", "accounts" to "الحسابات", "verification" to "التوثيق", "reports" to "البلاغات", "broadcast" to "رسائل عامة", "words" to "الكلمات", "audit" to "السجل").forEach { (key,label) ->
                    Tab(selected = tab == key, onClick = { tab = key }, text = { Text(label) })
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = ownerAccent)
            if (message.isNotBlank()) Text(message, color = ownerAccent, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            when (tab) {
                "overview" -> LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item { Text("مؤشرات المنصة الحية", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                    item { Text("تحديث تلقائي كل 30 ثانية", color = ownerMuted) }
                    item { StatPair("إجمالي المستخدمين",stats.users,"متصلون الآن",stats.online) }
                    item { StatPair("نشطون آخر 24 ساعة",stats.active24h,"مستخدمون جدد اليوم",stats.newUsersToday) }
                    item { StatPair("المحادثات",stats.conversations,"الرسائل إجمالاً",stats.messages) }
                    item { StatPair("رسائل اليوم",stats.messagesToday,"بلاغات مفتوحة",stats.reports) }
                    item { StatPair("المنشورات",stats.posts,"القنوات",stats.channels) }
                    item { StatPair("المجموعات",stats.groups,"",0) }
                    item { Text("مركز إدارة WASL", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
                    item { Text("إدارة الحسابات والتوثيق والإشعارات الرسمية ومراجعة البلاغات. الإجراءات الحساسة تنفذ عبر الخادم وتُسجل.", color = ownerMuted) }
                }
                "accounts" -> LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        OutlinedTextField(
                            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                            singleLine = true, label = { Text("ابحث بالاسم أو اسم المستخدم أو المعرّف") },
                            trailingIcon = {
                                IconButton(onClick = {
                                    perform {
                                        val result = ownerAction(token, JSONObject().put("action", "users_search").put("query", query))
                                        val array = result.optJSONArray("users") ?: JSONArray()
                                        users = (0 until array.length()).map { array.getJSONObject(it) }
                                    }
                                }) { Icon(Icons.Rounded.Search, "بحث") }
                            }
                        )
                    }
                    items(users) { user ->
                        val name=user.optString("full_name",user.optString("username","حساب WASL"))
                        Surface(color=ownerPanel,shape=RoundedCornerShape(16.dp),modifier=Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                Text(name, color=Color.White,fontWeight=FontWeight.Bold)
                                Text("@${user.optString("username")}  •  ${user.optString("public_id")}",color=ownerMuted,fontSize=12.sp)
                                Text(user.optString("email","") ,color=ownerMuted,fontSize=12.sp)
                                Text(if(user.optBoolean("is_verified")) "موثّق ✓" else "غير موثّق",color=if(user.optBoolean("is_verified")) ownerAccent else ownerMuted)
                                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick={run { ownerAction(token,JSONObject().put("action","user_action").put("operation","verify").put("user_id",user.getString("id")).put("enabled",!user.optBoolean("is_verified"))); val r=ownerAction(token,JSONObject().put("action","users_search").put("query",query)); val a=r.optJSONArray("users")?:JSONArray(); users=(0 until a.length()).map{a.getJSONObject(it)} }}) { Text(if(user.optBoolean("is_verified")) "إلغاء التوثيق" else "توثيق") }
                                    OutlinedButton(onClick={selectedUser=user}) { Text("إجراءات الحساب") }
                                }
                            }
                        }
                    }
                }
                "verification" -> LazyColumn(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    item { Text("مركز التوثيق",color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Bold) }
                    item { Text("ابحث عن الحساب ثم استخدم زر توثيق. توثيق القنوات والمجموعات والبوتات والشركات يحتاج حقول اعتماد مستقلة وربطها بواجهات تطبيق WASL قبل تفعيله.",color=ownerMuted) }
                    item { OutlinedTextField(query,{query=it},modifier=Modifier.fillMaxWidth(),label={Text("اسم الحساب أو المعرّف")}) }
                    item { Button(onClick={tab="accounts"},modifier=Modifier.fillMaxWidth()) { Text("فتح إدارة الحسابات") } }
                    item { Text("الحالات التي يجب دعمها: أفراد • شركات • بوتات • قنوات • مجموعات.",color=ownerAccent) }
                }
                "reports" -> LazyColumn(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    item { Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween,modifier=Modifier.fillMaxWidth()) { Text("البلاغات المفتوحة",color=Color.White,fontWeight=FontWeight.Bold,fontSize=19.sp); Button(onClick={run { val r=ownerAction(token,JSONObject().put("action","reports_list")); val a=r.optJSONArray("reports")?:JSONArray(); reports=(0 until a.length()).map{a.getJSONObject(it)} }}) { Text("تحديث") } } }
                    items(reports) { report ->
                        Surface(color=ownerPanel,shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp)) {
                                Text(report.optString("reason","بلاغ"),color=Color.White,fontWeight=FontWeight.Bold)
                                Text(report.optString("details"),color=ownerMuted)
                                Text("رقم البلاغ: ${report.optString("id")}",color=ownerMuted,fontSize=10.sp)
                                Text("مراجعة البلاغات وإغلاقها متاح من خدمة الإدارة.",color=ownerAccent,fontSize=12.sp)
                            }
                        }
                    }
                }
                "broadcast" -> LazyColumn(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    item { Text("رسالة من إدارة WASL الرسمية",color=Color.White,fontWeight=FontWeight.Bold,fontSize=20.sp) }
                    item { Text("ترسل إلى جميع الحسابات المسجلة، وتظهر داخل إشعارات التطبيق. تأكد من المحتوى قبل الإرسال.",color=ownerMuted) }
                    item { OutlinedTextField(title,{title=it},modifier=Modifier.fillMaxWidth(),label={Text("عنوان الرسالة")},singleLine=true) }
                    item { OutlinedTextField(body,{body=it},modifier=Modifier.fillMaxWidth().heightIn(min=130.dp),label={Text("نص الرسالة")}) }
                    item { Text("نوع الرسالة",color=ownerMuted) }
                    item { Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) { listOf("announcement" to "إعلان","update" to "تحديث","warning" to "تحذير","maintenance" to "صيانة").forEach{(v,l)-> FilterChip(selected=kind==v,onClick={kind=v},label={Text(l)}) } } }
                    item { Button(onClick={confirmBroadcast=true},enabled=title.isNotBlank()&&body.isNotBlank(),modifier=Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Send,null); Spacer(Modifier.width(8.dp)); Text("إرسال لجميع الحسابات") } }
                    item { OutlinedButton(onClick={run { val r=ownerAction(token,JSONObject().put("action","broadcast_history")); val a=r.optJSONArray("broadcasts")?:JSONArray(); history=(0 until a.length()).map{a.getJSONObject(it)} },modifier=Modifier.fillMaxWidth()) { Text("تحديث سجل الرسائل") } }
                    item { Text("سجل الرسائل المرسلة",color=Color.White,fontWeight=FontWeight.Bold) }
                    items(history) { item -> Surface(color=ownerPanel,shape=RoundedCornerShape(12.dp),modifier=Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) { Text(item.optString("title"),color=Color.White,fontWeight=FontWeight.Bold); Text("${item.optInt("recipients_count")} حساب • ${item.optString("created_at")}",color=ownerMuted,fontSize=11.sp); Text(item.optString("body"),color=ownerMuted) } } }
                }
                "words" -> LazyColumn(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    item { Text("قائمة الكلمات المحظورة",color=Color.White,fontWeight=FontWeight.Bold,fontSize=19.sp) }
                    item { OutlinedTextField(word,{word=it},modifier=Modifier.fillMaxWidth(),label={Text("كلمة جديدة")},singleLine=true) }
                    item { Button(onClick={run { ownerAction(token,JSONObject().put("action","banned_word_add").put("word",word)); word=""; val r=ownerAction(token,JSONObject().put("action","banned_words_list")); val a=r.optJSONArray("words")?:JSONArray(); words=(0 until a.length()).map{a.getJSONObject(it)} }},modifier=Modifier.fillMaxWidth()) { Text("إضافة كلمة") } }
                    item { OutlinedButton(onClick={run { val r=ownerAction(token,JSONObject().put("action","banned_words_list")); val a=r.optJSONArray("words")?:JSONArray(); words=(0 until a.length()).map{a.getJSONObject(it)} }},modifier=Modifier.fillMaxWidth()) { Text("تحميل القائمة") } }
                    items(words) { w -> Surface(color=ownerPanel,shape=RoundedCornerShape(12.dp),modifier=Modifier.fillMaxWidth()) { Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) { Text(w.optString("word"),color=Color.White); Text(w.optString("id").take(8),color=ownerMuted,fontSize=10.sp) } } }
                }
                "audit" -> LazyColumn(Modifier.fillMaxSize().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    item { Text("سجل التدقيق الإداري",color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Bold) }
                    item { Text("تُسجل إجراءات التوثيق والحظر والإشراف والبلاغات والإعلانات في قاعدة البيانات الخاصة. عرض السجل التفصيلي سيضاف بعد ربط واجهة القراءة المخصصة.",color=ownerMuted) }
                }
            }
        }
    }

    if (confirmBroadcast) AlertDialog(
        onDismissRequest={confirmBroadcast=false},
        title={Text("تأكيد الإرسال الجماعي")},
        text={Text("سيتم إرسال «$title» إلى جميع حسابات WASL. لا يمكن التراجع عن الإشعارات بعد تسليمها.")},
        confirmButton={TextButton(onClick={confirmBroadcast=false; run { val r=ownerAction(token,JSONObject().put("action","broadcast_send").put("title",title).put("body",body).put("kind",kind).put("target","all")); message="تم إرسال الرسالة إلى ${r.getJSONObject("broadcast").optInt("recipients_count")} حساب"; title=""; body="" }}) { Text("إرسال الآن",color=ownerAccent) }},
        dismissButton={TextButton(onClick={confirmBroadcast=false}) { Text("إلغاء") }}
    )
    if (selectedUser != null) {
        val user=selectedUser!!
        AlertDialog(
            onDismissRequest={selectedUser=null},
            title={Text("إجراءات الحساب")},
            text={Text("الحساب: ${user.optString("username")}\nيمكنك حظر الحساب أو إلغاء الحظر. الإجراءات تسجل في سجل الإدارة.")},
            confirmButton={TextButton(onClick={selectedUser=null; run { ownerAction(token,JSONObject().put("action","user_action").put("operation","ban").put("user_id",user.getString("id")).put("duration","day").put("reason","إجراء إداري")); message="تم حظر الحساب لمدة 24 ساعة" }}) { Text("حظر 24 ساعة",color=ownerAccent) }},
            dismissButton={TextButton(onClick={selectedUser=null; run { ownerAction(token,JSONObject().put("action","user_action").put("operation","unban").put("user_id",user.getString("id"))); message="تم إلغاء الحظر" }}) { Text("إلغاء الحظر") }}
        )
    }
}

@Composable
private fun StatPair(a:String,av:Int,b:String,bv:Int) {
    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Surface(color=ownerPanel,shape=RoundedCornerShape(16.dp),modifier=Modifier.weight(1f)) { Column(Modifier.padding(16.dp)) { Text(av.toString(),color=Color.White,fontSize=27.sp,fontWeight=FontWeight.Bold); Text(a,color=ownerMuted,fontSize=12.sp) } }
        Surface(color=ownerPanel,shape=RoundedCornerShape(16.dp),modifier=Modifier.weight(1f)) { Column(Modifier.padding(16.dp)) { Text(if(b.isBlank()) "—" else bv.toString(),color=Color.White,fontSize=27.sp,fontWeight=FontWeight.Bold); Text(b.ifBlank{" "},color=ownerMuted,fontSize=12.sp) } }
    }
}
