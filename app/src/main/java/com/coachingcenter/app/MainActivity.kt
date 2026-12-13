package com.coachingcenter.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.coachingcenter.app.ui.AppRoot
import com.coachingcenter.app.ui.CoachingTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CoachingTheme { AppRoot() } }
    }
}
