package ru.nto.guestmanagement.mobile.ui.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds

@Composable
fun LoginScreen(container: AppContainer, sessionExpired: Boolean, onLoggedIn: () -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(if (sessionExpired) "Сессия завершена" else "") }
    val scope = rememberCoroutineScope()
    val api = remember(container) { RequestsApi(container.httpClient) }

    LaunchedEffect(Unit) {
        val saved = container.session.current()в
        if (!saved.isNullOrEmpty()) onLoggedIn()
    }

    val valid = code.length == 4 && code.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' }
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Вход сотрудника", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = code,
            onValueChange = { code = it; error = "" },
            label = { Text("Код сотрудника") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            modifier = Modifier.fillMaxWidth().testTag(TestIds.AUTH_CODE)
        )
        if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp).testTag(if (sessionExpired && error == "Сессия завершена") TestIds.AUTH_SESSION_EXPIRED else TestIds.AUTH_ERROR))
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                if (!valid || loading) return@Button
                error = ""
                loading = true
                scope.launch {
                    try {
                        when (val result = api.auth(code)) {
                            is ApiResult.Success -> {
                                container.session.save(code)
                                onLoggedIn()
                            }
                            else -> error = "Не удалось войти. Проверьте код и попробуйте ещё раз."
                        }
                    } finally { loading = false }
                }
            },
            enabled = valid && !loading,
            modifier = Modifier.fillMaxWidth().testTag(TestIds.AUTH_SUBMIT)
        ) { Text("Войти") }
        if (loading) {
            Spacer(Modifier.height(12.dp))
            CircularProgressIndicator(modifier = Modifier.testTag(TestIds.AUTH_LOADING))
        }
    }
}
