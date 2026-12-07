package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import com.example.alarm.CareDoseAlarmScheduler
import com.example.auth.GuestSessionPrefs
import com.example.auth.attemptAutoSignIn
import com.example.auth.safeFirebaseAuth
import com.example.data.LOCAL_GUEST_UID
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CareDoseMainScreen
import com.example.ui.theme.CareDoseTheme
import com.google.firebase.auth.FirebaseAuth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        CareDoseAlarmScheduler.ensureNotificationChannels(this)
        setContent {
            CareDoseTheme {
                CareDoseRoot()
            }
        }
    }
}

@Composable
fun CareDoseRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val firebaseAuth = remember(context) { safeFirebaseAuth(context) }

    var currentUser by remember(firebaseAuth) { mutableStateOf(firebaseAuth?.currentUser) }
    var isGuestMode by remember { mutableStateOf(GuestSessionPrefs.isGuestMode(context)) }

    DisposableEffect(firebaseAuth) {
        if (firebaseAuth == null) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
                if (auth.currentUser != null) {
                    GuestSessionPrefs.setGuestMode(context, false)
                    isGuestMode = false
                }
            }
            firebaseAuth.addAuthStateListener(listener)
            onDispose { firebaseAuth.removeAuthStateListener(listener) }
        }
    }

    LaunchedEffect(firebaseAuth) {
        if (firebaseAuth != null && currentUser == null && !isGuestMode) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    GuestSessionPrefs.setGuestMode(context, false)
                    isGuestMode = false
                    currentUser = firebaseAuth.currentUser
                },
                onUnauthenticated = { },
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null && !isGuestMode) {
        AuthScreen(
            onAuthSuccess = {
                GuestSessionPrefs.setGuestMode(context, false)
                isGuestMode = false
                currentUser = firebaseAuth?.currentUser
            },
            onContinueWithoutSignIn = {
                GuestSessionPrefs.setGuestMode(context, true)
                isGuestMode = true
            }
        )
    } else {
        val uid = user?.uid ?: LOCAL_GUEST_UID
        val guestActive = user == null && isGuestMode
        key("${uid}_$guestActive") {
            CareDoseMainScreen(
                currentUserId = uid,
                isGuestMode = guestActive,
                userDisplayName = if (guestActive) "Patient" else user?.displayName,
                userEmail = user?.email,
                onSignedOut = {
                    GuestSessionPrefs.setGuestMode(context, false)
                    isGuestMode = false
                    currentUser = firebaseAuth?.currentUser
                },
                onGoogleSignInSuccess = {
                    GuestSessionPrefs.setGuestMode(context, false)
                    isGuestMode = false
                    currentUser = firebaseAuth?.currentUser
                }
            )
        }
    }
}
