package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.agent.AgentMemoryStore
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.getFirebaseAuthOrNull
import com.example.data.firebase.getFirestoreOrNull
import com.example.data.firebase.resolveOptionalStringResource
import com.example.data.firebase.signOutUser
import com.example.data.repository.DeviceTrackerStore
import com.example.data.repository.WaylineRepository
import com.example.data.service.BleOfflineBeaconService
import com.example.data.service.DeviceSoundFinder
import com.example.data.service.LiveLocationWebSocketClient
import com.example.data.service.SensorLocationService
import com.example.data.service.WaylineAiService
import com.example.ui.WaylineViewModel
import com.example.ui.components.WaylineLogoRevealSplash
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.WaylineHomeScreen
import com.example.ui.theme.WaylineTheme
import com.example.widget.CoPilotAppWidgetProvider
import com.google.android.gms.maps.MapsInitializer
import com.google.firebase.auth.FirebaseAuth

class MainActivity : ComponentActivity() {
    private val widgetCoPilotTrigger = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Mandatory App Check configuration with launch intent BEFORE Compose UI or Firebase calls
        configureAppCheck(this, intent)

        // Pre-warm Google Maps renderer immediately in parallel with splash so map loads fast
        runCatching {
            MapsInitializer.initialize(applicationContext, MapsInitializer.Renderer.LATEST) { }
        }

        if (intent?.getBooleanExtra(CoPilotAppWidgetProvider.EXTRA_OPEN_COPILOT, false) == true) {
            widgetCoPilotTrigger.intValue += 1
        }

        // Crisp light status & navigation bars matching the calibrated off-white Quick Map theme
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.parseColor("#FFFFFF"),
                android.graphics.Color.parseColor("#FFFFFF")
            )
        )

        setContent {
            WaylineTheme(darkTheme = false) {
                QuickMapAppRoot(widgetCoPilotTrigger = widgetCoPilotTrigger.intValue)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(CoPilotAppWidgetProvider.EXTRA_OPEN_COPILOT, false)) {
            widgetCoPilotTrigger.intValue += 1
        }
    }
}

@Composable
private fun QuickMapAppRoot(widgetCoPilotTrigger: Int = 0) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val firebaseAuth = remember { getFirebaseAuthOrNull() }
    var currentUser by remember { mutableStateOf(firebaseAuth?.currentUser) }
    var showLogoReveal by remember { mutableStateOf(widgetCoPilotTrigger == 0) }
    var loginRevealStarted by remember { mutableStateOf(widgetCoPilotTrigger > 0) }
    var enteredPreviewMode by remember { mutableStateOf(widgetCoPilotTrigger > 0 && firebaseAuth?.currentUser == null) }

    DisposableEffect(firebaseAuth) {
        if (firebaseAuth == null) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
            }
            firebaseAuth.addAuthStateListener(listener)
            onDispose { firebaseAuth.removeAuthStateListener(listener) }
        }
    }

    val user = currentUser
    val showHome = user != null || enteredPreviewMode

    Box(modifier = Modifier.fillMaxSize()) {
        if (!showHome) {
            AuthScreen(
                startAnimation = loginRevealStarted || !showLogoReveal,
                fromSplashReveal = true,
                onAuthSuccess = {
                    currentUser = getFirebaseAuthOrNull()?.currentUser
                },
                onContinuePreview = {
                    enteredPreviewMode = true
                }
            )
        } else {
            val sessionKey = user?.uid ?: "local_preview_session"
            key(sessionKey) {
                val viewModel: WaylineViewModel = viewModel(
                    key = sessionKey,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            val databaseId = app.resolveOptionalStringResource("firestore_database_id") ?: "(default)"
                            val db = getFirestoreOrNull(databaseId)
                            WaylineViewModel(
                                repository = WaylineRepository(db, firebaseAuth),
                                aiService = WaylineAiService(),
                                sensorService = SensorLocationService(app),
                                wsClient = LiveLocationWebSocketClient(),
                                memoryStore = AgentMemoryStore(app),
                                deviceStore = DeviceTrackerStore(app),
                                bleService = BleOfflineBeaconService(app),
                                soundFinder = DeviceSoundFinder(app),
                                currentUserId = user?.uid,
                                firebaseUser = user
                            )
                        }
                    }
                )
                LaunchedEffect(widgetCoPilotTrigger) {
                    if (widgetCoPilotTrigger > 0) {
                        viewModel.openCoAssistant(null)
                    }
                }
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn(tween(260)) + scaleIn(initialScale = 0.98f, animationSpec = tween(260))
                ) {
                    WaylineHomeScreen(
                        viewModel = viewModel,
                        isSignedIn = user != null,
                        onOpenSignIn = { enteredPreviewMode = false },
                        onSignOut = {
                            signOutUser(
                                credentialManager = credentialManager,
                                scope = scope,
                                onSignOutComplete = {
                                    enteredPreviewMode = false
                                    currentUser = null
                                }
                            )
                        }
                    )
                }
            }
        }

        // Choreographed Lottie Quick Map logo reveal with seamless cross-dissolve into Login
        if (showLogoReveal) {
            WaylineLogoRevealSplash(
                onBeginTransition = { loginRevealStarted = true },
                onRevealFinished = {
                    loginRevealStarted = true
                    showLogoReveal = false
                }
            )
        }
    }
}
