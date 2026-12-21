package com.bookingapp.akright

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.bookingapp.akright.data.Repo
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(onSignedIn: () -> Unit) {
    var signUpMode by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isProvider by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Akright Booking", style = MaterialTheme.typography.headlineMedium)
        Text(if (signUpMode) "Create an account" else "Sign in")

        if (signUpMode) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Full name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password (at least 6 characters)") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )

        if (signUpMode) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = isProvider, onCheckedChange = { isProvider = it })
                Text("I own or run a salon or barber shop")
            }
        }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        info?.let { Text(it) }

        Button(
            enabled = !busy && email.isNotBlank() && password.length >= 6 && (!signUpMode || name.isNotBlank()),
            onClick = {
                scope.launch {
                    busy = true
                    error = null
                    info = null
                    try {
                        if (signUpMode) {
                            val signedIn = Repo.signUp(name.trim(), email.trim(), password, isProvider)
                            if (signedIn) onSignedIn() else info = "Check your email to confirm your account, then sign in."
                        } else {
                            Repo.signIn(email.trim(), password)
                            onSignedIn()
                        }
                    } catch (e: Exception) {
                        error = friendlyError(e)
                    } finally {
                        busy = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (signUpMode) "Create account" else "Sign in")
        }

        TextButton(onClick = {
            signUpMode = !signUpMode
            error = null
            info = null
        }) {
            Text(if (signUpMode) "Already have an account? Sign in" else "New here? Create an account")
        }
    }
}
