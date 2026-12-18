package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.firebase.configureAppCheck
import com.example.ui.ChatScreen
import com.example.ui.components.OnboardingScreen
import com.example.ui.components.WelcomeStartScreen
import com.example.ui.theme.AskMeTheme
import com.example.ui.viewmodel.AppEntryState
import com.example.ui.viewmodel.ChatViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI or ViewModel creation.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val chatViewModel: ChatViewModel = viewModel()
            val themeMode by chatViewModel.themeMode.collectAsStateWithLifecycle()
            val appEntryState by chatViewModel.appEntryState.collectAsStateWithLifecycle()

            AskMeTheme(themeMode = themeMode) {
                when (appEntryState) {
                    AppEntryState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                        )
                    }
                    AppEntryState.Welcome -> {
                        WelcomeStartScreen(
                            onStartClick = {
                                chatViewModel.markFirstLaunchAuthCompleted()
                            }
                        )
                    }
                    AppEntryState.Onboarding -> {
                        OnboardingScreen(
                            onFinishOnboarding = {
                                chatViewModel.markOnboardingCompleted()
                            }
                        )
                    }
                    AppEntryState.MainChat -> {
                        ChatScreen(viewModel = chatViewModel)
                    }
                }
            }
        }
    }
}
