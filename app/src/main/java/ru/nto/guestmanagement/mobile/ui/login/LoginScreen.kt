package ru.nto.guestmanagement.mobile.ui.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.R
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds

private val employeeCodePattern = Regex("^[A-Za-z0-9]{4}$")

@Composable
fun LoginScreen(container: AppContainer, sessionExpired: Boolean, onLoggedIn: () -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val unknownCodeText = stringResource(R.string.login_error_unknown_code)
    val networkErrorText = stringResource(R.string.login_error_network)
    val otherErrorText = stringResource(R.string.login_error_other)

    LaunchedEffect(sessionExpired) {
        if (sessionExpired) {
            code = ""
        } else {
            val savedCode = container.session.current()
            if (savedCode != null) onLoggedIn()
        }
    }

    val validCode = employeeCodePattern.matches(code)

    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = stringResource(R.string.login_title), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(24.dp))

        if (sessionExpired) {
            Text(
                text = stringResource(R.string.login_session_expired),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().testTag(TestIds.AUTH_SESSION_EXPIRED),
            )
            Spacer(Modifier.height(12.dp))
        }

        OutlinedTextField(
            value = code,
            onValueChange = {
                code = it
                error = null
            },
            modifier = Modifier.fillMaxWidth().testTag(TestIds.AUTH_CODE),
            label = { Text(stringResource(R.string.login_code_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            enabled = !loading,
        )
        Spacer(Modifier.height(16.dp))

        Button(
            onClick = {
                if (!validCode || loading) return@Button
                scope.launch {
                    loading = true
                    error = null
                    try {
                        when (val result = RequestsApi(container.httpClient).auth(code)) {
                            is ApiResult.Success -> {
                                container.session.save(code)
                                onLoggedIn()
                            }
                            ApiResult.Unauthorized -> error = unknownCodeText
                            ApiResult.Network -> error = networkErrorText
                            is ApiResult.Failure -> error = result.message ?: otherErrorText
                            else -> error = otherErrorText
                        }
                    } finally {
                        loading = false
                    }
                }
            },
            enabled = validCode && !loading,
            modifier = Modifier.fillMaxWidth().testTag(TestIds.AUTH_SUBMIT),
        ) {
            Text(stringResource(R.string.login_submit))
        }

        if (loading) {
            Spacer(Modifier.height(12.dp))
            CircularProgressIndicator(modifier = Modifier.testTag(TestIds.AUTH_LOADING))
        }

        error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag(TestIds.AUTH_ERROR))
        }
    }
}
