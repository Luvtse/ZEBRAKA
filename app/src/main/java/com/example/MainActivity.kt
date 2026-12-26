package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.di.AppContainer
import com.example.ui.AuthScreen
import com.example.ui.ProvideAppLocale
import com.example.ui.ZebrakaScreen
import com.example.ui.ZebrakaViewModel
import com.example.ui.theme.ZebrakaTheme
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure App Check with launch intent before Compose UI, ViewModels, or any Firebase call.
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        val appContainer = AppContainer(applicationContext)

        setContent {
            val auth = remember { appContainer.firebaseAuth }
            var currentUser by remember { mutableStateOf(auth.currentUser) }
            var triedAutoSignIn by remember { mutableStateOf(false) }
            val preAuthLanguage by appContainer.languagePreferences.interfaceLanguage
                .collectAsStateWithLifecycle()
            val coroutineScope = rememberCoroutineScope()

            DisposableEffect(auth) {
                val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                    currentUser = firebaseAuth.currentUser
                }
                auth.addAuthStateListener(listener)
                onDispose {
                    auth.removeAuthStateListener(listener)
                }
            }

            // Attempt silent Google auto sign-in once for returning authorized users.
            LaunchedEffect(currentUser) {
                if (currentUser == null && !triedAutoSignIn) {
                    triedAutoSignIn = true
                    appContainer.googleAuthHelper.attemptAutoSignIn(this@MainActivity)?.let { user ->
                        currentUser = user
                    }
                }
            }

            val signedInUser = currentUser
            if (signedInUser == null) {
                ProvideAppLocale(language = preAuthLanguage) {
                    ZebrakaTheme(language = preAuthLanguage) {
                        AuthScreen(
                            interfaceLanguage = preAuthLanguage,
                            googleAuthHelper = appContainer.googleAuthHelper,
                            onToggleLanguage = { nextLang ->
                                coroutineScope.launch {
                                    appContainer.languagePreferences.setInterfaceLanguage(nextLang)
                                }
                            },
                            onSignedIn = {
                                currentUser = auth.currentUser
                            },
                            activityContext = this@MainActivity,
                        )
                    }
                }
            } else {
                val uid = signedInUser.uid
                key(uid) {
                    val factory = remember(uid) {
                        appContainer.zebrakaViewModelFactory(currentUser = signedInUser)
                    }
                    val zebrakaViewModel: ZebrakaViewModel = viewModel(
                        key = uid,
                        factory = factory,
                    )
                    val uiState by zebrakaViewModel.uiState.collectAsStateWithLifecycle()
                    ProvideAppLocale(language = uiState.interfaceLanguage) {
                        ZebrakaTheme(language = uiState.interfaceLanguage) {
                            ZebrakaScreen(
                                viewModel = zebrakaViewModel,
                                activityContext = this@MainActivity,
                            )
                        }
                    }
                }
            }
        }
    }
}
