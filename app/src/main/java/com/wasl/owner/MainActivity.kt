package com.wasl.owner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF101827)
private val Panel = Color(0xFF1B2638)
private val Accent = Color(0xFFFF9F43)
private val Muted = Color(0xFF9BA9BC)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Ink, surface = Panel)) { OwnerHome() } }
    }
}

@Composable
private fun OwnerHome() {
    var selected by remember { mutableStateOf("الرئيسية") }
    val sections = listOf("الرئيسية", "المستخدمون", "القنوات والمجموعات", "البلاغات", "التوثيق", "المشرفون", "الإشعارات", "سجل التدقيق")
    Scaffold(containerColor = Ink, bottomBar = {
        NavigationBar(containerColor = Panel) {
            NavigationBarItem(selected == "الرئيسية", { selected = "الرئيسية" }, icon = { Icon(Icons.Rounded.Dashboard, null) }, label = { Text("الرئيسية") })
            NavigationBarItem(selected == "المستخدمون", { selected = "المستخدمون" }, icon = { Icon(Icons.Rounded.People, null) }, label = { Text("المستخدمون") })
            NavigationBarItem(selected == "البلاغات", { selected = "البلاغات" }, icon = { Icon(Icons.Rounded.Flag, null) }, label = { Text("البلاغات") })
            NavigationBarItem(selected == "الإعدادات", { selected = "الإعدادات" }, icon = { Icon(Icons.Rounded.Settings, null) }, label = { Text("الإعدادات") })
        }
    }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(14.dp), color = Accent) { Icon(Icons.Rounded.AdminPanelSettings, null, Modifier.padding(11.dp), tint = Ink) }
                    Spacer(Modifier.width(12.dp))
                    Column { Text("WASL OWNER", color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp); Text("لوحة إدارة منصة وصل", color = Muted, fontSize = 12.sp) }
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Rounded.NotificationsNone, null, tint = Color.White)
                }
            }
            item {
                Surface(color = Panel, shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(18.dp)) {
                        Text("مرحباً بك، مالك المنصة", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text("مركز التحكم والإشراف على WASL", color = Muted, modifier = Modifier.padding(top = 5.dp))
                        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Shield, null, tint = Accent)
                            Text("وصول المالك محمي — يتطلب تحققاً من الخادم", color = Accent, fontSize = 11.sp, modifier = Modifier.padding(start = 7.dp))
                        }
                    }
                }
            }
            item { Text("نظرة عامة", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("المستخدمون", "—", Icons.Rounded.People, Modifier.weight(1f))
                    StatCard("القنوات", "—", Icons.Rounded.Campaign, Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("البلاغات", "—", Icons.Rounded.Flag, Modifier.weight(1f))
                    StatCard("المشرفون", "—", Icons.Rounded.AdminPanelSettings, Modifier.weight(1f))
                }
            }
            item { Text("أدوات الإدارة", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp) }
            items(sections.drop(1).size) { index ->
                val title = sections.drop(1)[index]
                Surface(color = Panel, shape = RoundedCornerShape(15.dp), onClick = { selected = title }) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(sectionIcon(title), null, tint = Accent)
                        Text(title, color = Color.White, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
                        Icon(Icons.Rounded.ChevronLeft, null, tint = Muted)
                    }
                }
            }
            item { Text("البيانات الحقيقية ستظهر بعد إكمال ربط Supabase والتحقق من صلاحية المالك.", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 8.dp)) }
        }
    }
}

@Composable
private fun StatCard(title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Surface(modifier, color = Panel, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(15.dp)) {
            Icon(icon, null, tint = Accent)
            Text(value, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            Text(title, color = Muted, fontSize = 12.sp)
        }
    }
}

private fun sectionIcon(title: String) = when (title) {
    "المستخدمون" -> Icons.Rounded.People
    "القنوات والمجموعات" -> Icons.Rounded.Campaign
    "البلاغات" -> Icons.Rounded.Flag
    "التوثيق" -> Icons.Rounded.Verified
    "المشرفون" -> Icons.Rounded.AdminPanelSettings
    "الإشعارات" -> Icons.Rounded.Notifications
    else -> Icons.Rounded.History
}