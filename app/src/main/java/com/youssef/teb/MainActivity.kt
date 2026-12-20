package com.youssef.teb

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.youssef.teb.ui.AppRoot
import com.youssef.teb.ui.AppViewModel
import com.youssef.teb.ui.Feedback

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Feedback.init(this)
        setContent { Root() }
    }

    @Composable
    private fun Root() {
        val vm: AppViewModel = viewModel()
        AppRoot(vm)
    }
}
