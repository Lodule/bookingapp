package com.bookingapp.akright

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bookingapp.akright.data.Repo
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                // Keeps content clear of the status bar and navigation bar (Android 15+ draws edge to edge).
                Surface(modifier = Modifier.fillMaxSize().safeDrawingPadding()) { AppRoot() }
            }
        }
    }
}

private sealed interface Stage {
    data object Loading : Stage
    data object SignedOut : Stage
    data object Customer : Stage
    data object Provider : Stage
    data object Admin : Stage
    data class Failed(val message: String) : Stage
}

/** Decides what to show: sign-in, the customer app, or the provider app, based on the user's role. */
@Composable
fun AppRoot() {
    if (BuildConfig.SUPABASE_URL.isBlank() || BuildConfig.SUPABASE_ANON_KEY.isBlank()) {
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            Text("Setup needed: add supabase.url and supabase.anonKey to local.properties, then rebuild.")
        }
        return
    }

    var stage by remember { mutableStateOf<Stage>(Stage.Loading) }
    var version by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(version) {
        stage = try {
            if (!Repo.isSignedIn()) {
                Stage.SignedOut
            } else {
                when (Repo.myRole()) {
                    "provider" -> Stage.Provider
                    "admin" -> Stage.Admin
                    else -> Stage.Customer
                }
            }
        } catch (e: Exception) {
            Stage.Failed(friendlyError(e))
        }
    }

    when (val current = stage) {
        Stage.Loading -> Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { CircularProgressIndicator() }

        Stage.SignedOut -> AuthScreen(onSignedIn = { version++ })

        Stage.Customer -> CustomerHome(onSignOut = {
            scope.launch {
                Repo.signOut()
                version++
            }
        })

        Stage.Provider -> ProviderHome(onSignOut = {
            scope.launch {
                Repo.signOut()
                version++
            }
        })

        Stage.Admin -> AdminHome(onSignOut = {
            scope.launch {
                Repo.signOut()
                version++
            }
        })

        is Stage.Failed -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(current.message)
            Button(onClick = {
                scope.launch {
                    Repo.signOut()
                    version++
                }
            }) { Text("Sign out") }
        }
    }
}
