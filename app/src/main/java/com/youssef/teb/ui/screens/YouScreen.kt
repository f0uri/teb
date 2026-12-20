package com.youssef.teb.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youssef.teb.BuildConfig
import com.youssef.teb.ui.Settings
import com.youssef.teb.ui.components.Divider
import com.youssef.teb.ui.components.Pressable
import com.youssef.teb.ui.theme.LocalYt
import com.youssef.teb.update.UpdateChecker
import kotlinx.coroutines.launch

@Composable
fun YouScreen(settings: Settings) {
    val p = LocalYt.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.bg)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "أنت",
            color = p.text,
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp)
        )
        SettingRow("مشغل يوتيوب الحقيقي (ويب)", checked = settings.webPlayer) { settings.updateWebPlayer(it) }
        SettingRow("الوضع الداكن", checked = settings.dark) { settings.updateDark(it) }
        SettingRow("صوت النقر", checked = settings.sound) { settings.updateSound(it) }
        SettingRow("الاهتزاز", checked = settings.haptics) { settings.updateHaptics(it) }
        Divider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("الإصدار", color = p.text, fontSize = 14.sp)
            Text(
                text = BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")",
                color = p.dim,
                fontSize = 13.sp
            )
        }
        Divider()
        Pressable(
            onClick = {
                if (!busy) {
                busy = true
                status = "جارٍ التحقق…"
                scope.launch {
                    val release = UpdateChecker.latest()
                    busy = false
                    if (release == null) {
                        status = "تعذر التحقق من التحديثات"
                    } else if (release.versionCode <= BuildConfig.VERSION_CODE) {
                        status = "أنت على آخر إصدار"
                    } else if (!context.packageManager.canRequestPackageInstalls()) {
                        status = "اسمح بتثبيت التطبيقات من هذا المصدر ثم أعد المحاولة"
                        runCatching {
                            context.startActivity(
                                Intent(
                                    android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + context.packageName)
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    } else {
                        status = "الإصدار " + release.tag + " متوفر، جارٍ التنزيل…"
                        val file = UpdateChecker.download(context, release.apkUrl)
                        if (file == null) {
                            status = "تعذر تنزيل التحديث"
                        } else {
                            status = "افتح المثبّت لإتمام التحديث"
                            UpdateChecker.install(context, file)
                        }
                    }
                }
                }
            },
            scale = 0.99f
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("التحقق من التحديثات", color = p.text, fontSize = 14.sp)
            }
        }
        if (status.isNotEmpty()) {
            Text(
                text = status,
                color = p.dim,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun SettingRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalYt.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = p.text, fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
