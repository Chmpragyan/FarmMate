package com.example.farmmate

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.farmmate.ui.theme.FarmMateTheme
import androidx.appcompat.app.AppCompatActivity
import com.example.farmmate.ui.AppNav
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { FarmMateTheme { AppNav() } }
    }
}