package com.wasl.owner

import com.wasl.owner.core.config.SupabaseConfig

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

private val Ink = Color(0xFF101827)
private val Panel = Color(0xFF1B2638)
private val Accent = Color(0xFFFF9F43)
private val Muted = Color(0xFF9BA9BC)
private val http = OkHttpClient()

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Ink, surface = Panel)) {
                OwnerApp()
            }
        }
    }
}

private data class DashboardStats(
    val users: Int, val online: Int, val active24h: Int, val conversations: Int,
    val messages: Int, val messagesToday: Int, val newUsersToday: Int, val reports: Int,
    val posts: Int, val channels: Int, val groups: Int, val weekly: List<JSONObject>
)

private suspend fun signIn(email: String, password: String): Pair<String, String> = withContext(Dispatchers.IO) {
    val body = JSONObject().put("email", email).put("password", password).toString()
        .toRequestBody("application/json".toMediaType())
    val request = Request.Builder()
        .url("${SupabaseConfig.URL}/auth/v1/token?grant_type=password")
        .addHeader("apikey", SupabaseConfig.PUBLISHABLE_KEY)
        .addHeader("Content-Type", "application/json")
        .post(body).build()
    http.newCall(request).execute().use { response ->
        val json = JSONObject(response.body?.string().orEmpty())
        if (!response.isSuccessful) throw IOException(json.optString("msg", json.optString("message", "تعذر تسجيل الدخول")))
        json.getString("access_token") to json.optString("refresh_token")
    }
}

private suspend fun loadDashboard(accessToken: String): DashboardStats = withContext(Dispatchers.IO) {
    val body = "{}".toRequestBody("application/json".toMediaType())
    val request = Request.Builder()
        .url("${SupabaseConfig.URL}/functions/v1/wasl-owner-dashboard")
        .addHeader("apikey", SupabaseConfig.PUBLISHABLE_KEY)
        .addHeader("Authorization", "Bearer $accessToken")
        .post(body).build()
    http.newCall(request).execute().use { response ->
        val json = JSONObject(response.body?.string().orEmpty())
        if (!response.isSuccessful) throw IOException(json.optString("error", "رفض الخادم الطلب"))
        val s = json.getJSONObject("stats")
        val weeklyJson = s.optJSONArray("weekly")
        val days = mutableListOf<JSONObject>()
        if (weeklyJson != null) for (i in 0 until weeklyJson.length()) days.add(weeklyJson.getJSONObject(i))
        DashboardStats(
            s.optInt("usersTotal"), s.optInt("onlineNow"), s.optInt("active24h"),
            s.optInt("conversationsTotal"), s.optInt("messagesTotal"), s.optInt("messagesToday"),
            s.optInt("newUsersToday"), s.optInt("openReports"), s.optInt("postsTotal"),
            s.optInt("channelsTotal"), s.optInt("groupsTotal"), days
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun OwnerApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("owner_session", 0) }
    var token by remember { mutableStateOf(prefs.getString("access_token", null)) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var stats by remember { mutableStateOf<DashboardStats?>(null) }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(token) {
        val current = token ?: return@LaunchedEffect
        while (true) {
            loading = stats == null
            try { stats = loadDashboard(current); error = "" }
            catch (e: Exception) { if (stats == null) error = e.message ?: "تعذر الاتصال" }
            finally { loading = false }
            delay(30_000)
        }
    }

    if (token == null) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Rounded.AdminPanelSettings, null, tint = Accent, modifier = Modifier.size(64.dp))
            Text("WASL OWNER", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
            Text("تسجيل الدخول بحساب WASL", color = Muted, modifier = Modifier.padding(bottom = 24.dp))
            OutlinedTextField(email, { email = it }, label = { Text("البريد الإلكتروني") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(password, { password = it }, label = { Text("كلمة المرور") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            if (error.isNotBlank()) Text(error, color = Color(0xFFFF7777), modifier = Modifier.padding(12.dp))
            Button(onClick = {
                if (email.isBlank() || password.isBlank()) { error = "أدخل البريد وكلمة المرور"; return@Button }
                loading = true; error = ""
                scope.launch {
                    try {
                        val session = signIn(email.trim(), password)
                        prefs.edit().putString("access_token", session.first).putString("refresh_token", session.second).apply()
                        token = session.first
                    } catch (e: Exception) { error = e.message ?: "فشل تسجيل الدخول" }
                    finally { loading = false }
                }
            }, enabled = !loading, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                if (loading) CircularProgressIndicator(Modifier.size(18.dp), color = Ink)
                else Text("تسجيل الدخول")
            }
            Text("يتم التحقق من صلاحية المالك على الخادم، ولا تكفي معرفة كلمة المرور وحدها.", color = Muted, fontSize = 11.sp,
                modifier = Modifier.padding(top = 18.dp))
        }
    } else if (stats == null) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.Lock, null, tint = Accent, modifier = Modifier.size(54.dp))
            Text(if (loading) "جارٍ التحقق من صلاحية المالك..." else "تعذر فتح لوحة المالك", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(error, color = Muted, modifier = Modifier.padding(top = 12.dp))
            if (error.contains("صلاحية") || error.contains("403")) {
                Text("حسابك لم يُضف بعد إلى قائمة مالكي المنصة. أرسل بريد حساب WASL الذي ستستخدمه للمالك الأول.", color = Accent,
                    modifier = Modifier.padding(top = 12.dp))
            }
            OutlinedButton(onClick = {
                prefs.edit().clear().apply(); token = null; stats = null; password = ""
            }, modifier = Modifier.padding(top = 20.dp)) { Text("تسجيل الخروج") }
            TextButton(onClick = { val t = token; if (t != null) { loading = true; scope.launch {
                try { stats = loadDashboard(t); error = "" } catch (e: Exception) { error = e.message ?: "فشل" } finally { loading = false }
            } } }) { Text("إعادة المحاولة") }
        }
    } else {
        val s = stats!!
        Scaffold(containerColor = Ink, topBar = {
            TopAppBar(title = { Column { Text("WASL OWNER", fontWeight = FontWeight.Black); Text("لوحة إدارة المنصة", fontSize = 11.sp, color = Muted) } },
                actions = { IconButton(onClick = { prefs.edit().clear().apply(); token = null; stats = null }) { Icon(Icons.Rounded.Logout, "خروج", tint = Color.White) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Ink, titleContentColor = Color.White))
        }) { pad ->
            LazyColumn(Modifier.fillMaxSize().padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { Text("مؤشرات المنصة الحية — تحديث تلقائي كل 30 ثانية", color = Muted) }
                item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { StatCard("إجمالي المستخدمين", s.users, Modifier.weight(1f)); StatCard("متصلون الآن", s.online, Modifier.weight(1f)) } }
                item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { StatCard("نشطون آخر 24 ساعة", s.active24h, Modifier.weight(1f)); StatCard("مستخدمون جدد اليوم", s.newUsersToday, Modifier.weight(1f)) } }
                item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { StatCard("المحادثات", s.conversations, Modifier.weight(1f)); StatCard("الرسائل إجمالاً", s.messages, Modifier.weight(1f)) } }
                item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { StatCard("رسائل اليوم", s.messagesToday, Modifier.weight(1f)); StatCard("بلاغات مفتوحة", s.reports, Modifier.weight(1f)) } }
                item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { StatCard("المنشورات", s.posts, Modifier.weight(1f)); StatCard("القنوات", s.channels, Modifier.weight(1f)) } }
                item { StatCard("المجموعات", s.groups, Modifier.fillMaxWidth()) }
                item { Text("نشاط آخر 7 أيام", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp) }
                items(s.weekly.size) { i ->
                    val d = s.weekly[i]
                    Surface(color = Panel, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(13.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(d.optString("date"), color = Muted)
                            Text("مستخدمون: ${d.optInt("users")}  •  رسائل: ${d.optInt("messages")}", color = Color.White)
                        }
                    }
                }
                item { Text("الاتصال بقاعدة WASL نشط. الإحصائيات تُقرأ من الخادم بعد التحقق من صلاحية المالك.", color = Accent, fontSize = 12.sp) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatCard(title: String, value: Int, modifier: Modifier = Modifier) {
    Surface(modifier, color = Panel, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text(value.toString(), color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Text(title, color = Muted, fontSize = 12.sp)
        }
    }
}