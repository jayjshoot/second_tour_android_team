
package ru.nto.guestmanagement.mobile.ui.list

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag as semanticsTestTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestStatus
import ru.nto.guestmanagement.mobile.data.RequestSummary
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.data.formatDate
import ru.nto.guestmanagement.mobile.data.formatInterval
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds
import ru.nto.guestmanagement.mobile.ui.common.StatusLabel
import ru.nto.guestmanagement.mobile.ui.common.containerViewModel
import ru.nto.guestmanagement.mobile.ui.refresh.RefreshGate
import ru.nto.guestmanagement.mobile.ui.refresh.ResumeEffect

private class RequestListState : ViewModel() {
    var selected by mutableStateOf("ALL")
    var requests by mutableStateOf<List<RequestSummary>?>(null)
    var initialError by mutableStateOf(false)
    var offline by mutableStateOf(false)

    var filterJob: Job? = null
    var filterRequestId = 0L

    val gate = RefreshGate()
}

private data class FilterOption(
    val label: String,
    val status: RequestStatus?,
    val tag: String
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RequestListScreen(
    container: AppContainer,
    onOpenDetails: (Long) -> Unit,
    onAddRequest: () -> Unit,
    onLogout: () -> Unit,
    onSessionExpired: () -> Unit,
) {
    val options = remember {
        listOf(
            FilterOption("Все", null, TestIds.REQUESTS_FILTER_ALL),
            FilterOption("На рассмотрении", RequestStatus.PENDING, TestIds.REQUESTS_FILTER_PENDING),
            FilterOption("Одобрены", RequestStatus.APPROVED, TestIds.REQUESTS_FILTER_APPROVED),
            FilterOption("Отклонены", RequestStatus.REJECTED, TestIds.REQUESTS_FILTER_REJECTED),
            FilterOption("Отменены", RequestStatus.CANCELLED, TestIds.REQUESTS_FILTER_CANCELLED),
        )
    }

    val state = containerViewModel { RequestListState() }
    val scope = rememberCoroutineScope()
    val gate = state.gate
    val api = remember(container) { RequestsApi(container.httpClient) }

    fun cancelFilterRequest() {
        state.filterRequestId++
        state.filterJob?.cancel()
        state.filterJob = null
    }

    fun refresh() {
        cancelFilterRequest()

        val option = options.first {
            (it.status?.name ?: "ALL") == state.selected
        }

        gate.launch(scope) {
            val code = container.session.current()

            if (code.isNullOrEmpty()) {
                container.session.clear()
                onSessionExpired()
                return@launch
            }

            when (val result = api.list(code, option.status)) {
                is ApiResult.Success -> {
                    state.requests = result.value
                    state.initialError = false
                    state.offline = false
                }

                ApiResult.Unauthorized -> {
                    container.session.clear()
                    onSessionExpired()
                }

                else -> {
                    if (state.requests == null) {
                        state.initialError = true
                    } else {
                        state.offline = true
                    }
                }
            }
        }
    }

    ResumeEffect { refresh() }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "Заявки",
                style = MaterialTheme.typography.headlineMedium
            )

            OutlinedButton(
                onClick = {
                    scope.launch {
                        container.session.clear()
                        onLogout()
                    }
                },
                modifier = Modifier.testTag(TestIds.REQUESTS_LOGOUT)
            ) {
                Text("Выйти")
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            options.forEach { option ->
    val key = option.status?.name ?: "ALL"
    val isSelected = state.selected == key

    Surface(
        modifier = Modifier
            .selectable(
                selected = isSelected,
                role = Role.RadioButton,
                onClick = {
                    if (state.selected != key) {
                        gate.cancel()
                        cancelFilterRequest()

                        state.selected = key
                        state.requests = null
                        state.initialError = false
                        state.offline = false

                        val requestId = state.filterRequestId
                        val status = option.status

                        state.filterJob = scope.launch {
                            val code = container.session.current()

                            if (code.isNullOrEmpty()) {
                                if (requestId == state.filterRequestId) {
                                    container.session.clear()
                                    onSessionExpired()
                                }
                                return@launch
                            }

                            when (val result = api.list(code, status)) {
                                is ApiResult.Success -> {
                                    if (requestId == state.filterRequestId) {
                                        state.requests = result.value
                                        state.initialError = false
                                        state.offline = false
                                    }
                                }

                                ApiResult.Unauthorized -> {
                                    if (requestId == state.filterRequestId) {
                                        container.session.clear()
                                        onSessionExpired()
                                    }
                                }

                                else -> {
                                    if (requestId == state.filterRequestId) {
                                        state.initialError = true
                                        state.offline = false
                                    }
                                }
                            }
                        }
                    }
                }
            )
            .testTag(option.tag),
        shape = RoundedCornerShape(50),
        color = if (isSelected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        contentColor = if (isSelected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        border = BorderStroke(
            1.dp,
            if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline
            }
        )
    ) {
        Text(
            text = option.label,
            modifier = Modifier.padding(
                horizontal = 12.dp,
                vertical = 8.dp
            )
        )
    }
}

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onAddRequest,
                modifier = Modifier
                    .weight(1f)
                    .testTag(TestIds.REQUESTS_ADD)
            ) {
                Text("Новая заявка")
            }

            OutlinedButton(
                onClick = { refresh() },
                modifier = Modifier.testTag(TestIds.REQUESTS_REFRESH)
            ) {
                Text("Обновить")
            }
        }

        if (state.offline) {
            Text(
                "Нет связи",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag(TestIds.REQUESTS_OFFLINE)
            )
        }

        if (state.initialError) {
            Text(
                "Не удалось загрузить заявки",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag(TestIds.REQUESTS_ERROR)
            )
        } else if (state.requests != null && state.requests!!.isEmpty()) {
            Text(
                "Заявок нет",
                modifier = Modifier
                    .padding(16.dp)
                    .testTag(TestIds.REQUESTS_EMPTY)
            )
        } else if (state.requests != null) {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(state.requests!!) { index, item ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(item.id) {
                                detectTapGestures(
                                    onTap = { onOpenDetails(item.id) }
                                )
                            }
                            .semantics(mergeDescendants = false) {
                                semanticsTestTag = TestIds.requestsPos(index)
                                onClick(label = "Открыть заявку") {
                                    onOpenDetails(item.id)
                                    true
                                }
                            }
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                item.fullName,
                                modifier = Modifier.testTag(TestIds.REQUEST_NAME)
                            )
                            Text(
                                formatDate(item.validFrom),
                                modifier = Modifier.testTag(TestIds.REQUEST_DATE)
                            )
                            Text(
                                formatInterval(item.validFrom, item.validTo),
                                modifier = Modifier.testTag(TestIds.REQUEST_TIME)
                            )
                            StatusLabel(
                                item.status,
                                TestIds.REQUEST_STATUS
                            )
                        }
                    }
                }
            }
        }
    }
}
