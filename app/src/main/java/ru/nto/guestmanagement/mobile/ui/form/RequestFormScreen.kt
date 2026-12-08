package ru.nto.guestmanagement.mobile.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.CreateRequestBody
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.data.toApi
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds

private val strictDateFormatter = DateTimeFormatter.ofPattern("dd.MM.uuuu").withResolverStyle(ResolverStyle.STRICT)
private val strictTimeFormatter = DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT)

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
    var loading by remember { mutableStateOf(false) }
    var commonError by remember { mutableStateOf("") }
    val serverErrors = remember { mutableStateMapOf<String, String>() }
    val scope = rememberCoroutineScope()
    val api = remember(container) { RequestsApi(container.httpClient) }

    fun parsedDate(): LocalDate? = try { LocalDate.parse(date, strictDateFormatter) } catch (_: Exception) { null }
    fun parsedFrom(): LocalTime? = try { LocalTime.parse(timeFrom, strictTimeFormatter) } catch (_: Exception) { null }
    fun parsedTo(): LocalTime? = try { LocalTime.parse(timeTo, strictTimeFormatter) } catch (_: Exception) { null }

    val d = parsedDate()
    val from = parsedFrom()
    val to = parsedTo()
    val start = if (d != null && from != null) LocalDateTime.of(d, from) else null
    val end = if (d != null && to != null) LocalDateTime.of(d, to) else null
    val validationErrors = buildMap<String, String> {
        if (d == null) put("date", "Введите существующую дату в формате ДД.ММ.ГГГГ")
        if (from == null || (start != null && start.isBefore(container.timeProvider.now()))) {
            put("validFrom", if (from == null) "Введите время в формате ЧЧ:ММ" else "Начало не может быть раньше текущего времени")
        }
        if (to == null || (start != null && end != null && (!end.isAfter(start) || end.toLocalDate() != start.toLocalDate()))) {
            put("validTo", "Окончание должно быть позже начала в тот же день")
        }
        if (fullName.trim().length !in 5..150) put("fullName", "Введите ФИО (от 5 до 150 символов)")
        if (!phone.trim().matches(Regex("\\+7[0-9]{10}"))) put("phone", "Телефон должен содержать +7 и 10 цифр")
        if (organization.trim().length > 150) put("organization", "Не более 150 символов")
        if (purpose.trim().length !in 5..200) put("purpose", "Введите цель (от 5 до 200 символов)")
    }
    val clientErrors = if (attempted) validationErrors else emptyMap()

    fun errorText(key: String): String? = serverErrors[key] ?: clientErrors[key]
    fun fieldChanged(key: String) { serverErrors.remove(key); commonError = "" }

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Новая заявка", style = MaterialTheme.typography.headlineMedium)
        OutlinedButton(onClick = onBack, modifier = Modifier.testTag(TestIds.FORM_BACK)) { Text("Назад") }

        FormField("ФИО гостя", fullName, { fullName = it; fieldChanged("fullName") }, TestIds.FORM_FULL_NAME, errorText("fullName"), errorTag("fullName"))
        FormField("Телефон", phone, { phone = it; fieldChanged("phone") }, TestIds.FORM_PHONE, errorText("phone"), errorTag("phone"), "+79991234567", KeyboardType.Phone)
        FormField("Организация (необязательно)", organization, { organization = it; fieldChanged("organization") }, TestIds.FORM_ORGANIZATION, errorText("organization"), errorTag("organization"))
        FormField("Цель посещения", purpose, { purpose = it; fieldChanged("purpose") }, TestIds.FORM_PURPOSE, errorText("purpose"), errorTag("purpose"))
        FormField("Дата", date, { date = it; fieldChanged("date") }, TestIds.FORM_DATE, errorText("date"), errorTag("date"), "ДД.ММ.ГГГГ")
        FormField("Время начала", timeFrom, { timeFrom = it; fieldChanged("validFrom") }, TestIds.FORM_TIME_FROM, errorText("validFrom"), errorTag("validFrom"), "ЧЧ:ММ")
        FormField("Время окончания", timeTo, { timeTo = it; fieldChanged("validTo") }, TestIds.FORM_TIME_TO, errorText("validTo"), errorTag("validTo"), "ЧЧ:ММ")

        if (commonError.isNotBlank()) {
            Text(commonError, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag(TestIds.FORM_ERROR_COMMON))
        }
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.testTag(TestIds.FORM_LOADING))
        }
        Button(
            onClick = {
                if (loading) return@Button
                attempted = true
                commonError = ""
                if (validationErrors.isNotEmpty()) return@Button
                val requestStart = start ?: return@Button
                val requestEnd = end ?: return@Button
                val body = CreateRequestBody(
                    fullName.trim(), phone.trim(), organization.trim().ifEmpty { null }, purpose.trim(),
                    requestStart.toApi(), requestEnd.toApi()
                )
                loading = true
                scope.launch {
                    try {
                        val code = container.session.current()
                        if (code.isNullOrEmpty()) {
                            container.session.clear()
                            onSessionExpired()
                            return@launch
                        }
                        when (val result = api.create(code, body)) {
                            is ApiResult.Success -> onCreated()
                            ApiResult.Unauthorized -> { container.session.clear(); onSessionExpired() }
                            is ApiResult.FieldErrors -> {
                                serverErrors.clear()
                                serverErrors.putAll(result.errors)
                            }
                            is ApiResult.Conflict -> commonError = "На это время уже есть заявка для указанного телефона"
                            ApiResult.Network, is ApiResult.Failure, ApiResult.NotFound ->
                                commonError = "Не удалось отправить заявку. Проверьте соединение и попробуйте ещё раз."
                        }
                    } finally { loading = false }
                }
            },
            enabled = !loading,
            modifier = Modifier.fillMaxWidth().testTag(TestIds.FORM_SUBMIT)
        ) { Text("Отправить") }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun FormField(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    tag: String,
    error: String?,
    errorTag: String,
    hint: String? = null,
    keyboard: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        supportingText = hint?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth().testTag(tag)
    )
    if (!error.isNullOrBlank()) {
        Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag(errorTag))
    }
}

private fun errorTag(key: String): String = when (key) {
    "fullName" -> TestIds.FORM_ERROR_FULL_NAME
    "phone" -> TestIds.FORM_ERROR_PHONE
    "organization" -> TestIds.FORM_ERROR_ORGANIZATION
    "purpose" -> TestIds.FORM_ERROR_PURPOSE
    "date" -> TestIds.FORM_ERROR_DATE
    "validFrom" -> TestIds.FORM_ERROR_VALID_FROM
    else -> TestIds.FORM_ERROR_VALID_TO
}
