package ru.nto.guestmanagement.mobile.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.R
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.CreateRequestBody
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.data.toApi
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

private val strictDateFormatter = DateTimeFormatter.ofPattern("dd.MM.uuuu", Locale.ROOT)
    .withResolverStyle(ResolverStyle.STRICT)
private val strictTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    .withResolverStyle(ResolverStyle.STRICT)

private fun parseDate(value: String): LocalDate? {
    if (!Regex("^\\d{2}\\.\\d{2}\\.\\d{4}$").matches(value)) return null
    return try { LocalDate.parse(value, strictDateFormatter) } catch (_: Exception) { null }
}

private fun parseTime(value: String): LocalTime? {
    if (!Regex("^\\d{2}:\\d{2}$").matches(value)) return null
    return try { LocalTime.parse(value, strictTimeFormatter) } catch (_: Exception) { null }
}

private fun validateForm(
    fullName: String,
    phone: String,
    organization: String,
    purpose: String,
    date: String,
    timeFrom: String,
    timeTo: String,
    now: LocalDateTime,
): Map<String, String> {
    val errors = linkedMapOf<String, String>()
    val name = fullName.trim()
    val normalizedPhone = phone.trim()
    val org = organization.trim()
    val goal = purpose.trim()

    if (name.length !in 5..150) errors["fullName"] = "ФИО должно содержать от 5 до 150 символов"
    if (!Regex("^\\+7[0-9]{10}$").matches(normalizedPhone)) {
        errors["phone"] = "Укажите телефон в формате +7XXXXXXXXXX"
    }
    if (org.length > 150) errors["organization"] = "Организация — не более 150 символов"
    if (goal.length !in 5..200) errors["purpose"] = "Цель должна содержать от 5 до 200 символов"

    val parsedDate = parseDate(date.trim())
    if (parsedDate == null) errors["date"] = "Введите существующую дату в формате ДД.ММ.ГГГГ"

    val parsedFrom = parseTime(timeFrom.trim())
    if (parsedFrom == null) {
        errors["validFrom"] = "Введите время начала в формате ЧЧ:ММ"
    } else if (parsedDate != null && LocalDateTime.of(parsedDate, parsedFrom).isBefore(now)) {
        errors["validFrom"] = "Начало не может быть раньше текущего времени"
    }

    val parsedTo = parseTime(timeTo.trim())
    if (parsedTo == null) {
        errors["validTo"] = "Введите время окончания в формате ЧЧ:ММ"
    } else if (parsedDate != null && parsedFrom != null &&
        !LocalDateTime.of(parsedDate, parsedTo).isAfter(LocalDateTime.of(parsedDate, parsedFrom))
    ) {
        errors["validTo"] = "Окончание должно быть позже начала в тот же день"
    }

    return errors
}

@Composable
fun RequestFormScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onCreated: () -> Unit,
    onSessionExpired: () -> Unit,
) {
    var fullName by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var organization by rememberSaveable { mutableStateOf("") }
    var purpose by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf("") }
    var timeFrom by rememberSaveable { mutableStateOf("") }
    var timeTo by rememberSaveable { mutableStateOf("") }
    var attempted by rememberSaveable { mutableStateOf(false) }
    var clientErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var serverErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var commonError by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun revalidate() {
        if (attempted) {
            clientErrors = validateForm(
                fullName, phone, organization, purpose, date, timeFrom, timeTo,
                container.timeProvider.now(),
            )
        }
    }

    fun fieldError(key: String): String? = serverErrors[key] ?: clientErrors[key]

    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.form_title), style = MaterialTheme.typography.titleLarge)
        TextButton(onClick = onBack, modifier = Modifier.testTag(TestIds.FORM_BACK)) {
            Text(stringResource(R.string.action_back))
        }

        FormField(
            label = stringResource(R.string.form_full_name),
            value = fullName,
            onValueChange = {
                fullName = it
                serverErrors = serverErrors - "fullName"
                revalidate()
            },
            tag = TestIds.FORM_FULL_NAME,
            error = fieldError("fullName"),
            errorTag = TestIds.FORM_ERROR_FULL_NAME,
        )
        FormField(
            label = stringResource(R.string.form_phone),
            value = phone,
            onValueChange = {
                phone = it
                serverErrors = serverErrors - "phone"
                revalidate()
            },
            tag = TestIds.FORM_PHONE,
            error = fieldError("phone"),
            errorTag = TestIds.FORM_ERROR_PHONE,
            keyboardType = KeyboardType.Phone,
        )
        FormField(
            label = stringResource(R.string.form_organization),
            value = organization,
            onValueChange = {
                organization = it
                serverErrors = serverErrors - "organization"
                revalidate()
            },
            tag = TestIds.FORM_ORGANIZATION,
            error = fieldError("organization"),
            errorTag = TestIds.FORM_ERROR_ORGANIZATION,
        )
        FormField(
            label = stringResource(R.string.form_purpose),
            value = purpose,
            onValueChange = {
                purpose = it
                serverErrors = serverErrors - "purpose"
                revalidate()
            },
            tag = TestIds.FORM_PURPOSE,
            error = fieldError("purpose"),
            errorTag = TestIds.FORM_ERROR_PURPOSE,
        )
        FormField(
            label = stringResource(R.string.form_date),
            value = date,
            onValueChange = {
                date = it
                revalidate()
            },
            tag = TestIds.FORM_DATE,
            error = fieldError("date"),
            errorTag = TestIds.FORM_ERROR_DATE,
        )
        FormField(
            label = stringResource(R.string.form_time_from),
            value = timeFrom,
            onValueChange = {
                timeFrom = it
                serverErrors = serverErrors - "validFrom"
                revalidate()
            },
            tag = TestIds.FORM_TIME_FROM,
            error = fieldError("validFrom"),
            errorTag = TestIds.FORM_ERROR_VALID_FROM,
        )
        FormField(
            label = stringResource(R.string.form_time_to),
            value = timeTo,
            onValueChange = {
                timeTo = it
                serverErrors = serverErrors - "validTo"
                revalidate()
            },
            tag = TestIds.FORM_TIME_TO,
            error = fieldError("validTo"),
            errorTag = TestIds.FORM_ERROR_VALID_TO,
        )

        commonError?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().testTag(TestIds.FORM_ERROR_COMMON),
            )
        }

        if (loading) {
            CircularProgressIndicator(modifier = Modifier.testTag(TestIds.FORM_LOADING))
        }

        Button(
            onClick = {
                if (loading) return@Button
                attempted = true
                val errors = validateForm(
                    fullName, phone, organization, purpose, date, timeFrom, timeTo,
                    container.timeProvider.now(),
                )
                clientErrors = errors
                if (errors.isNotEmpty()) return@Button

                scope.launch {
                    loading = true
                    commonError = null
                    try {
                        val code = container.session.current()
                        if (code == null) {
                            container.session.clear()
                            onSessionExpired()
                            return@launch
                        }

                        val parsedDate = parseDate(date.trim())!!
                        val from = LocalDateTime.of(parsedDate, parseTime(timeFrom.trim())!!)
                        val to = LocalDateTime.of(parsedDate, parseTime(timeTo.trim())!!)
                        val body = CreateRequestBody(
                            fullName = fullName.trim(),
                            phone = phone.trim(),
                            organization = organization.trim().takeIf { it.isNotEmpty() },
                            purpose = purpose.trim(),
                            validFrom = from.toApi(),
                            validTo = to.toApi(),
                        )

                        when (val result = RequestsApi(container.httpClient).create(code, body)) {
                            is ApiResult.Success -> onCreated()
                            ApiResult.Unauthorized -> {
                                container.session.clear()
                                onSessionExpired()
                            }
                            is ApiResult.FieldErrors -> serverErrors = result.errors
                            is ApiResult.Conflict -> commonError =
                                "На это время уже есть заявка для указанного телефона"
                            ApiResult.Network -> commonError =
                                "Не удалось отправить заявку. Проверьте соединение и повторите попытку"
                            is ApiResult.Failure -> commonError =
                                result.message ?: "Не удалось отправить заявку. Попробуйте ещё раз"
                            ApiResult.NotFound -> commonError = "Не удалось отправить заявку. Попробуйте ещё раз"
                        }
                    } finally {
                        loading = false
                    }
                }
            },
            enabled = !loading,
            modifier = Modifier.fillMaxWidth().testTag(TestIds.FORM_SUBMIT),
        ) {
            Text(stringResource(R.string.form_submit))
        }
    }
}

@Composable
private fun FormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    tag: String,
    error: String?,
    errorTag: String,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            singleLine = true,
            isError = error != null,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier.fillMaxWidth().testTag(tag),
        )
        if (error != null) {
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().testTag(errorTag),
            )
        }
    }
}
