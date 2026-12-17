package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.firebase.configureAppCheck
import com.example.ui.ChatScreen
import com.example.ui.components.GoogleAuthScreen
import com.example.ui.components.OnboardingScreen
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
                    AppEntryState.Login -> {
                        GoogleAuthScreen(
                            onAuthSuccess = {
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
