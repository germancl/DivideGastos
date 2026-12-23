package com.german.dividegastos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.german.dividegastos.ui.home.HomeScreen
import com.german.dividegastos.ui.home.HomeViewModel
import com.german.dividegastos.ui.theme.DivideGastosTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val repository = (application as DivideGastosApp).container.financeRepository

        setContent {
            DivideGastosTheme {
                val viewModel: HomeViewModel = viewModel(
                    factory = HomeViewModel.provideFactory(repository)
                )
                HomeScreen(viewModel = viewModel)
            }
        }
    }
}