package ru.nto.guestmanagement.mobile.ui.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestDetails
import ru.nto.guestmanagement.mobile.data.RequestStatus
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.data.formatDateTime
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds
import ru.nto.guestmanagement.mobile.ui.common.StatusLabel
import ru.nto.guestmanagement.mobile.ui.refresh.RefreshGate
import ru.nto.guestmanagement.mobile.ui.refresh.ResumeEffect

@Composable
fun RequestDetailsScreen(
    container: AppContainer,
    requestId: Long,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit,
) {
    var details by remember { mutableStateOf<RequestDetails?>(null) }
    var initialError by remember { mutableStateOf(false) }
    var offline by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
    var cancelLoading by remember { mutableStateOf(false) }
    var cancelError by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val gate = remember(requestId) { RefreshGate() }
    val api = remember(container) { RequestsApi(container.httpClient) }

    fun refresh() {
        gate.launch(scope) {
            loading = true
            try {
                val code = container.session.current()
                if (code.isNullOrEmpty()) {
                    container.session.clear()
                    onSessionExpired()
                    return@launch
                }
                when (val result = api.get(code, requestId)) {
                    is ApiResult.Success -> {
                        details = result.value
                        initialError = false
                        offline = false
                    }
                    ApiResult.Unauthorized -> { container.session.clear(); onSessionExpired() }
                    else -> {
                        if (details == null) initialError = true else offline = true
                    }
                }
            } finally { loading = false }
        }
    }

    ResumeEffect { refresh() }

    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("Отменить заявку?") },
            text = { Text("Вы действительно хотите отменить эту заявку?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (cancelLoading) return@TextButton
                        confirmCancel = false
                        cancelLoading = true
                        scope.launch {
                            try {
                                val code = container.session.current()
                                if (code.isNullOrEmpty()) {
                                    container.session.clear()
                                    onSessionExpired()
                                    return@launch
                                }
                                when (val result = api.cancel(code, requestId)) {
                                    is ApiResult.Success -> { details = result.value; cancelError = "" }
                                    ApiResult.Unauthorized -> { container.session.clear(); onSessionExpired() }
                                    is ApiResult.Conflict -> {
                                        cancelError = "Заявка уже рассмотрена"
                                        refresh()
                                    }
                                    else -> cancelError = "Не удалось отменить заявку. Проверьте соединение и попробуйте ещё раз."
                                }
                            } finally { cancelLoading = false }
                        }
                    },
                    modifier = Modifier.testTag(TestIds.DETAILS_CANCEL_CONFIRM)
                ) { Text("Отменить заявку") }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancel = false }, modifier = Modifier.testTag(TestIds.DETAILS_CANCEL_DISMISS)) {
                    Text("Назад")
                }
            }
        )
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Детали заявки", style = MaterialTheme.typography.headlineMedium)
            TextButton(onClick = onBack, modifier = Modifier.testTag(TestIds.DETAILS_BACK)) { Text("Назад") }
        }
        OutlinedButton(onClick = { refresh() }, modifier = Modifier.testTag(TestIds.DETAILS_REFRESH)) { Text("Обновить") }

        if (loading && details == null) CircularProgressIndicator()
        if (initialError) {
            Text("Не удалось загрузить заявку", color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag(TestIds.DETAILS_ERROR))
            OutlinedButton(onClick = { refresh() }, modifier = Modifier.testTag(TestIds.DETAILS_RETRY)) { Text("Повторить") }
        }
        if (offline) Text("Нет связи", color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag(TestIds.DETAILS_OFFLINE))
        if (cancelError.isNotBlank()) {
            Text(cancelError, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag(TestIds.DETAILS_CANCEL_ERROR))
        }

        details?.let { item ->
            if (item.status == RequestStatus.PENDING) {
                Button(
                    onClick = { confirmCancel = true },
                    enabled = !cancelLoading,
                    modifier = Modifier.fillMaxWidth().testTag(TestIds.DETAILS_CANCEL)
                ) { Text("Отменить заявку") }
            }
            DetailLine("ID", item.id.toString(), TestIds.DETAILS_ID)
            DetailLine("ФИО", item.fullName, TestIds.DETAILS_NAME)
            DetailLine("Телефон", item.phone, TestIds.DETAILS_PHONE)
            if (!item.organization.isNullOrBlank()) DetailLine("Организация", item.organization, TestIds.DETAILS_ORGANIZATION)
            DetailLine("Цель", item.purpose, TestIds.DETAILS_PURPOSE)
            DetailLine("Начало", formatDateTime(item.validFrom), TestIds.DETAILS_VALID_FROM)
            DetailLine("Окончание", formatDateTime(item.validTo), TestIds.DETAILS_VALID_TO)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Статус:")
                StatusLabel(item.status, TestIds.DETAILS_STATUS)
            }
            DetailLine("Создана", formatDateTime(item.createdAt), TestIds.DETAILS_CREATED_AT)
            DetailLine("Изменена", formatDateTime(item.updatedAt), TestIds.DETAILS_UPDATED_AT)
            if (item.status == RequestStatus.REJECTED) {
                DetailLine("Комментарий охраны", item.comment.orEmpty(), TestIds.DETAILS_COMMENT)
            }
            if (cancelLoading) CircularProgressIndicator()
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun DetailLine(label: String, value: String, tag: String) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag(tag))
    }
}
