package com.example.btcchart

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.btcchart.data.binance.BinanceFuturesCandleRepository
import com.example.btcchart.ui.ChartScreen
import com.example.btcchart.ui.ChartViewModel
import okhttp3.OkHttpClient

class MainActivity : ComponentActivity() {
    // lifecycle-viewmodel-compose is not on the generated classpath, so the Compose viewModel()
    // is unavailable. ViewModelProvider scopes the ViewModel to this activity's ViewModelStore:
    // onCleared stays owned by the lifecycle owner and survives configuration changes.
    private val viewModel: ChartViewModel by lazy {
        ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    @Suppress("UNCHECKED_CAST")
                    return ChartViewModel(BinanceFuturesCandleRepository(OkHttpClient())) as T
                }
            },
        )[ChartViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                ChartScreen(viewModel = viewModel)
            }
        }
    }
}
