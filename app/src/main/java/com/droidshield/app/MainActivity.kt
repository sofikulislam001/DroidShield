package com.droidshield.app

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Navy = Color(0xFF07111F)
private val Panel = Color(0xFF101F33)
private val Green = Color(0xFF00E58B)
private val Cyan = Color(0xFF20C8FF)
private val Muted = Color(0xFF9DB0C7)
private val Red = Color(0xFFFF5368)
private val Amber = Color(0xFFFFC857)

private val weights = mapOf(
    "android.permission.CAMERA" to 12, "android.permission.RECORD_AUDIO" to 15,
    "android.permission.ACCESS_FINE_LOCATION" to 18, "android.permission.ACCESS_COARSE_LOCATION" to 8,
    "android.permission.ACCESS_BACKGROUND_LOCATION" to 22, "android.permission.READ_CONTACTS" to 12,
    "android.permission.WRITE_CONTACTS" to 10, "android.permission.READ_SMS" to 22,
    "android.permission.SEND_SMS" to 20, "android.permission.RECEIVE_SMS" to 18,
    "android.permission.READ_CALL_LOG" to 18, "android.permission.WRITE_CALL_LOG" to 18,
    "android.permission.READ_PHONE_STATE" to 8, "android.permission.READ_EXTERNAL_STORAGE" to 8,
    "android.permission.READ_MEDIA_IMAGES" to 7, "android.permission.READ_MEDIA_VIDEO" to 7,
    "android.permission.READ_MEDIA_AUDIO" to 6, "android.permission.BODY_SENSORS" to 12
)

data class AppEntry(
    val label: String, val packageName: String, val version: String,
    val systemApp: Boolean, val installed: Long, val updated: Long,
    val granted: List<String>, val declared: List<String>
) {
    val risk get() = granted.sumOf { weights[it] ?: 0 }.coerceAtMost(100)
    val level get() = when { risk >= 45 -> "HIGH"; risk >= 20 -> "MEDIUM"; else -> "LOW" }
}

class MainActivity : ComponentActivity() {
    private fun loadApps(): List<AppEntry> {
        val pm = packageManager
        val installed = try {
            if (Build.VERSION.SDK_INT >= 33) pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            else @Suppress("DEPRECATION") pm.getInstalledApplications(0)
        } catch (_: Exception) { emptyList() }
        return installed.mapNotNull { info ->
            if (info.packageName == packageName) return@mapNotNull null
            val pi = try {
                if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(info.packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
                else @Suppress("DEPRECATION") pm.getPackageInfo(info.packageName, PackageManager.GET_PERMISSIONS)
            } catch (_: Exception) { null } ?: return@mapNotNull null
            val declared = pi.requestedPermissions?.toList().orEmpty()
            val granted = declared.filter { p -> try { pm.checkPermission(p, info.packageName) == PackageManager.PERMISSION_GRANTED } catch (_: Exception) { false } }
            AppEntry(
                try { pm.getApplicationLabel(info).toString() } catch (_: Exception) { info.packageName },
                info.packageName, pi.versionName ?: "Unknown",
                (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                pi.firstInstallTime, pi.lastUpdateTime, granted, declared
            )
        }.sortedBy { it.label.lowercase(Locale.getDefault()) }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(7,17,31)
        window.navigationBarColor = android.graphics.Color.rgb(7,17,31)
        setContent { DroidShieldApp(::loadApps, ::openAppSettings, ::openSpecial, ::shareReport, ::openReleases) }
    }
    private fun openAppSettings(pkg: String) { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))) }
    private fun openSpecial(action: String) { try { startActivity(Intent(action)) } catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) } }
    private fun shareReport(report: String) {
        val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, "DroidShield Security Report"); putExtra(Intent.EXTRA_TEXT, report) }
        startActivity(Intent.createChooser(i, "Share security report"))
    }
    private fun openReleases() { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/sofikulislam001/DroidShield/releases"))) }
}

@Composable
fun DroidShieldApp(loadApps: () -> List<AppEntry>, openSettings: (String) -> Unit, openSpecial: (String) -> Unit, share: (String) -> Unit, releases: () -> Unit) {
    var apps by remember { mutableStateOf(emptyList<AppEntry>()) }
    var selected by remember { mutableStateOf<AppEntry?>(null) }
    var tab by remember { mutableStateOf("HOME") }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("ALL") }
    var showSystem by remember { mutableStateOf(true) }
    var scanning by remember { mutableStateOf(false) }
    var lastScan by remember { mutableLongStateOf(0L) }
    var history by remember { mutableStateOf(listOf<String>()) }
    fun scan() {
        scanning = true
        apps = loadApps()
        lastScan = System.currentTimeMillis()
        history = (listOf("Scan • " + SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(lastScan)) + " • ${apps.size} apps") + history).take(20)
        scanning = false
    }
    LaunchedEffect(Unit) { scan() }
    val high = apps.count { it.level == "HIGH" }
    val medium = apps.count { it.level == "MEDIUM" }
    val sensitive = apps.sumOf { a -> a.granted.count { it in weights.keys } }
    val score = (100 - apps.sumOf { it.risk } / (apps.size.coerceAtLeast(1) * 2)).coerceIn(0,100)
    val visible = apps.filter { (showSystem || !it.systemApp) && (it.label.contains(query,true) || it.packageName.contains(query,true)) && (filter == "ALL" || it.level == filter) }

    MaterialTheme(colorScheme = darkColorScheme(background=Navy, surface=Panel, primary=Green, secondary=Cyan, onBackground=Color.White, onSurface=Color.White)) {
        Surface(Modifier.fillMaxSize(), color=Navy) {
            if (selected != null) {
                AppDetails(selected!!, { selected=null }, { openSettings(selected!!.packageName) })
            } else Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment=Alignment.CenterVertically) {
                    Icon(Icons.Default.Shield, null, tint=Green, modifier=Modifier.size(36.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("DroidShield", fontSize=23.sp, fontWeight=FontWeight.ExtraBold)
                        Text("PROTECT YOUR PRIVACY", color=Muted, fontSize=10.sp, letterSpacing=1.5.sp)
                    }
                    Icon(Icons.Default.VerifiedUser, null, tint=Cyan, modifier=Modifier.size(25.dp))
                }
                Row(Modifier.fillMaxWidth().padding(horizontal=12.dp), horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    listOf("HOME","APPS","TOOLS","REPORT").forEach { name ->
                        FilterChip(selected=tab==name, onClick={tab=name}, label={Text(name,fontSize=10.sp)})
                    }
                }
                when(tab) {
                    "HOME" -> LazyColumn(Modifier.weight(1f), contentPadding=PaddingValues(18.dp), verticalArrangement=Arrangement.spacedBy(14.dp)) {
                        item {
                            Card(colors=CardDefaults.cardColors(containerColor=Panel), shape=RoundedCornerShape(24.dp)) {
                                Column(Modifier.padding(18.dp)) {
                                    Text("DEVICE SECURITY", color=Muted, fontSize=12.sp, fontWeight=FontWeight.Bold)
                                    Row(verticalAlignment=Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("$score", color=Green, fontSize=50.sp, fontWeight=FontWeight.ExtraBold)
                                            Text("Estimated privacy score", color=Muted, fontSize=13.sp)
                                        }
                                        Icon(Icons.Default.Shield, null, tint=Green, modifier=Modifier.size(64.dp))
                                    }
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                        Metric("APPS",apps.size.toString(),Cyan,Modifier.weight(1f))
                                        Metric("HIGH RISK",high.toString(),Red,Modifier.weight(1f))
                                        Metric("SENSITIVE",sensitive.toString(),Amber,Modifier.weight(1f))
                                    }
                                    Spacer(Modifier.height(14.dp))
                                    Button(onClick={scan()}, modifier=Modifier.fillMaxWidth(), colors=ButtonDefaults.buttonColors(containerColor=Green)) {
                                        Icon(Icons.Default.Refresh,null,tint=Navy); Spacer(Modifier.width(8.dp))
                                        Text(if(scanning) "Scanning…" else "Scan Device",color=Navy,fontWeight=FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        item { Text("SECURITY OVERVIEW",color=Muted,fontSize=12.sp,fontWeight=FontWeight.Bold) }
                        item { Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            SummaryCard("High risk",high.toString(),Red,Modifier.weight(1f))
                            SummaryCard("Medium",medium.toString(),Amber,Modifier.weight(1f))
                            SummaryCard("Low",apps.count{it.level=="LOW"}.toString(),Green,Modifier.weight(1f))
                        } }
                        item {
                            Card(colors=CardDefaults.cardColors(containerColor=Panel)) {
                                Column(Modifier.padding(15.dp)) {
                                    Text("PRIVACY CHECKLIST",fontWeight=FontWeight.Bold)
                                    Text("• Review camera, microphone and location access\n• Remove permissions you do not need\n• Check Accessibility and notification access\n• Uninstall apps you no longer use",color=Muted,fontSize=12.sp,lineHeight=20.sp)
                                }
                            }
                        }
                        item { Text("Last scan: " + if(lastScan==0L) "Not yet" else SimpleDateFormat("dd MMM, hh:mm a",Locale.getDefault()).format(Date(lastScan)),color=Muted,fontSize=11.sp) }
                        item { Text("Scores are heuristic indicators, not malware detection. Android controls permission changes.",color=Muted,fontSize=10.sp) }
                    }
                    "APPS" -> Column(Modifier.weight(1f).padding(horizontal=16.dp)) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(value=query,onValueChange={query=it},modifier=Modifier.fillMaxWidth(),placeholder={Text("Search installed apps…",color=Muted)},leadingIcon={Icon(Icons.Default.Search,null,tint=Cyan)},singleLine=true,colors=OutlinedTextFieldDefaults.colors(focusedBorderColor=Green,unfocusedBorderColor=Color(0xFF30435D),focusedTextColor=Color.White,unfocusedTextColor=Color.White))
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text("Include system apps",color=Muted,fontSize=12.sp,modifier=Modifier.weight(1f))
                            Switch(checked=showSystem,onCheckedChange={showSystem=it})
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) { listOf("ALL","HIGH","MEDIUM","LOW").forEach { f -> FilterChip(selected=filter==f,onClick={filter=f},label={Text(f,fontSize=10.sp)}) } }
                        LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(vertical=10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                            items(visible,key={it.packageName}) { app -> AppRow(app){selected=app} }
                        }
                    }
                    "TOOLS" -> LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        item { Text("SPECIAL ACCESS & PRIVACY",color=Muted,fontSize=12.sp,fontWeight=FontWeight.Bold) }
                        item { ToolRow("Usage access","Review apps that can access usage stats",Icons.Default.Assessment){openSpecial(Settings.ACTION_USAGE_ACCESS_SETTINGS)} }
                        item { ToolRow("Display over other apps","Review overlay access",Icons.Default.Layers){openSpecial(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)} }
                        item { ToolRow("Notification access","Review notification listeners",Icons.Default.Notifications){openSpecial(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)} }
                        item { ToolRow("Accessibility services","Review powerful accessibility access",Icons.Default.Accessibility){openSpecial(Settings.ACTION_ACCESSIBILITY_SETTINGS)} }
                        item { ToolRow("Install unknown apps","Review apps allowed to install APKs",Icons.Default.GetApp){openSpecial(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)} }
                        item { ToolRow("Device security settings","Open Android security settings",Icons.Default.Security){openSpecial(Settings.ACTION_SECURITY_SETTINGS)} }
                        item { Text("Some settings screens vary by Android version and device maker.",color=Muted,fontSize=10.sp) }
                    }
                    else -> LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                        item { Text("SECURITY REPORT",color=Muted,fontSize=12.sp,fontWeight=FontWeight.Bold) }
                        item {
                            Card(colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(18.dp)) {
                                Column(Modifier.padding(16.dp)) {
                                    Text("DroidShield Device Summary",fontSize=18.sp,fontWeight=FontWeight.Bold)
                                    ReportLine("Installed apps",apps.size.toString())
                                    ReportLine("High risk apps",high.toString(),Red)
                                    ReportLine("Medium risk apps",medium.toString(),Amber)
                                    ReportLine("Sensitive grants",sensitive.toString(),Cyan)
                                    ReportLine("Privacy score (estimate)","$score/100",Green)
                                    Button(onClick={
                                        val report=buildString {
                                            appendLine("DroidShield Security Report")
                                            appendLine("Generated: ${Date()}")
                                            appendLine("Apps: ${apps.size}")
                                            appendLine("Estimated privacy score: $score/100")
                                            appendLine("High risk: $high | Medium: $medium")
                                            appendLine("Sensitive permission grants: $sensitive")
                                            appendLine()
                                            apps.filter{it.level!="LOW"}.forEach { a ->
                                                appendLine("${a.label} (${a.packageName}) — ${a.level} ${a.risk}/100")
                                                a.granted.filter{it in weights.keys}.forEach{appendLine("  • $it")}
                                            }
                                            appendLine()
                                            appendLine("Note: heuristic only; not malware detection.")
                                        }
                                        share(report)
                                    },modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Green)) {
                                        Icon(Icons.Default.Share,null,tint=Navy); Spacer(Modifier.width(8.dp)); Text("Share / Export Report",color=Navy,fontWeight=FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        item { Text("SCAN HISTORY",color=Muted,fontSize=12.sp,fontWeight=FontWeight.Bold) }
                        if(history.isEmpty()) item { Text("No scan history yet.",color=Muted) }
                        else items(history) { Text("• $it",color=Muted,fontSize=12.sp) }
                        item {
                            Divider(color=Panel)
                            Text("APP UPDATES",color=Muted,fontSize=12.sp,fontWeight=FontWeight.Bold)
                            Text("Check GitHub Releases. Android requires user confirmation to install APK updates.",color=Muted,fontSize=11.sp)
                            OutlinedButton(onClick=releases,modifier=Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.SystemUpdate,null,tint=Cyan); Spacer(Modifier.width(8.dp)); Text("Check GitHub Releases")
                            }
                        }
                        item {
                            Text("ABOUT DROIDSHIELD",color=Muted,fontSize=12.sp,fontWeight=FontWeight.Bold)
                            Text("Version 1.0.0 • Protect Your Privacy. Secure Your Device.",fontSize=13.sp)
                            Text("DroidShield does not silently change permissions or upload your app inventory.",color=Muted,fontSize=11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable fun Metric(label:String,value:String,color:Color,modifier:Modifier=Modifier) {
    Column(modifier.background(Navy,RoundedCornerShape(14.dp)).padding(12.dp)) {
        Text(value,color=color,fontSize=23.sp,fontWeight=FontWeight.Bold)
        Text(label,color=Muted,fontSize=9.sp)
    }
}
@Composable fun SummaryCard(title:String,value:String,color:Color,modifier:Modifier) {
    Card(modifier,colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(14.dp)) {
        Column(Modifier.padding(12.dp)) { Text(value,color=color,fontSize=24.sp,fontWeight=FontWeight.Bold); Text(title,color=Muted,fontSize=10.sp) }
    }
}
@Composable fun AppRow(app:AppEntry,onClick:()->Unit) {
    val color=when(app.level){"HIGH"->Red;"MEDIUM"->Amber;else->Green}
    Card(Modifier.fillMaxWidth().clickable(onClick=onClick),colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(16.dp)) {
        Row(Modifier.padding(13.dp),verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).background(Navy,CircleShape),contentAlignment=Alignment.Center){Icon(Icons.Default.Android,null,tint=Green)}
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(app.label,fontWeight=FontWeight.SemiBold,maxLines=1)
                Text("${app.granted.size} granted • ${if(app.systemApp) "System" else "User app"}",color=Muted,fontSize=10.sp)
                Text(app.packageName,color=Muted,fontSize=9.sp,maxLines=1)
            }
            Surface(color=color.copy(alpha=.15f),shape=RoundedCornerShape(20.dp)){Text(app.level,color=color,modifier=Modifier.padding(horizontal=8.dp,vertical=5.dp),fontSize=9.sp,fontWeight=FontWeight.Bold)}
        }
    }
}
@Composable fun ToolRow(title:String,subtitle:String,icon:androidx.compose.ui.graphics.vector.ImageVector,onClick:()->Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick=onClick),colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(15.dp)) {
        Row(Modifier.padding(15.dp),verticalAlignment=Alignment.CenterVertically) {
            Icon(icon,null,tint=Cyan,modifier=Modifier.size(27.dp)); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)){Text(title,fontWeight=FontWeight.SemiBold);Text(subtitle,color=Muted,fontSize=10.sp)}
            Icon(Icons.Default.ChevronRight,null,tint=Muted)
        }
    }
}
@Composable fun ReportLine(label:String,value:String,color:Color=Color.White) {
    Row(Modifier.fillMaxWidth().padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(label,color=Muted,fontSize=12.sp,modifier=Modifier.weight(1f)); Text(value,color=color,fontWeight=FontWeight.Bold,fontSize=13.sp)
    }
}

@Composable fun AppDetails(app:AppEntry,onBack:()->Unit,onSettings:()->Unit) {
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            IconButton(onClick=onBack){Icon(Icons.Default.ArrowBack,null,tint=Color.White)}
            Text("APP INSPECTOR",color=Muted,fontWeight=FontWeight.Bold,fontSize=12.sp)
        }
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            item {
                Text(app.label,fontSize=26.sp,fontWeight=FontWeight.Bold)
                Text(app.packageName,color=Muted,fontSize=11.sp)
                Text("Version ${app.version} • ${if(app.systemApp) "System app" else "User-installed app"}",color=Muted,fontSize=11.sp)
            }
            item {
                Card(colors=CardDefaults.cardColors(containerColor=Panel),shape=RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("RISK INDICATOR",color=Muted,fontSize=11.sp)
                        Text("${app.risk}/100 • ${app.level}",color=when(app.level){"HIGH"->Red;"MEDIUM"->Amber;else->Green},fontSize=24.sp,fontWeight=FontWeight.Bold)
                        Text("Based on sensitive permissions currently granted. Not a malware scan.",color=Muted,fontSize=10.sp)
                    }
                }
            }
            item {
                Text("APP INFORMATION",fontWeight=FontWeight.Bold)
                ReportLine("Installed",if(app.installed>0) SimpleDateFormat("dd MMM yyyy",Locale.getDefault()).format(Date(app.installed)) else "Unknown")
                ReportLine("Last updated",if(app.updated>0) SimpleDateFormat("dd MMM yyyy",Locale.getDefault()).format(Date(app.updated)) else "Unknown")
                ReportLine("Declared permissions",app.declared.size.toString())
            }
            item { Text("DECLARED PERMISSIONS",fontWeight=FontWeight.Bold); Text("${app.granted.size} granted • ${app.declared.size-app.granted.size} not granted",color=Muted,fontSize=11.sp) }
            if(app.declared.isEmpty()) item { Text("No requested permissions listed.",color=Muted,fontSize=12.sp) }
            items(app.declared.sorted()) { permission ->
                val granted=permission in app.granted
                Row(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(10.dp)).padding(11.dp),verticalAlignment=Alignment.CenterVertically) {
                    Icon(if(granted) Icons.Default.CheckCircle else Icons.Default.Block,null,tint=if(granted) Green else Muted)
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text(permission.substringAfterLast('.').replace('_',' '),fontSize=11.sp,fontWeight=FontWeight.Medium)
                        Text(if(granted) "GRANTED" else "NOT GRANTED",color=if(granted) Green else Muted,fontSize=9.sp)
                    }
                    if(permission in weights.keys) Text("SENSITIVE",color=Amber,fontSize=8.sp,fontWeight=FontWeight.Bold)
                }
            }
        }
        Button(onClick=onSettings,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=Green),shape=RoundedCornerShape(14.dp)) {
            Icon(Icons.Default.Settings,null,tint=Navy); Spacer(Modifier.width(8.dp)); Text("Open Android App Settings",color=Navy,fontWeight=FontWeight.Bold)
        }
        Text("Change permissions securely in Android Settings.",color=Muted,fontSize=10.sp,modifier=Modifier.align(Alignment.CenterHorizontally).padding(top=6.dp))
    }
}
