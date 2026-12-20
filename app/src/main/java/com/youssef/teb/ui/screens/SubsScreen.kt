package com.youssef.teb.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.youssef.teb.ui.theme.LocalYt

@Composable
fun SubsScreen() {
    val p = LocalYt.current
    Column(
        modifier = Modifier.fillMaxSize().background(p.bg).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("الاشتراكات", color = p.text, fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "تسجيل الدخول غير مدعوم في هذا الإصدار، لذلك لا تظهر قنواتك المشترك بها هنا.",
            color = p.dim,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
    }
}
