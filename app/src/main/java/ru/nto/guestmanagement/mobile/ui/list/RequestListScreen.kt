package ru.nto.guestmanagement.mobile.ui.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.R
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

class RequestListViewModel(private val container: AppContainer) : ViewModel() {
    var selectedFilter by mutableStateOf<RequestStatus?>(null)
        private set
    var requests by mutableStateOf<List<RequestSummary>?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var initialError by mutableStateOf(false)
        private set
    var offline by mutableStateOf(false)
        private set

    private val refreshGate = RefreshGate()
    private var filterEpoch = 0

    fun selectFilter(status: RequestStatus?, onSessionExpired: () -> Unit) {
        // Повторное нажатие активного фильтра работает как повторная загрузка,
        // например после первоначальной сетевой ошибки.
        if (selectedFilter == status) {
            refresh(onSessionExpired)
            return
        }

        selectedFilter = status
        filterEpoch++
        refreshGate.cancel()
        loading = false
        requests = null
        initialError = false
        offline = false
        refresh(onSessionExpired)
    }

    fun refresh(onSessionExpired: () -> Unit) {
        val epoch = filterEpoch
        val filter = selectedFilter
        refreshGate.launch(viewModelScope) {
            loading = true
            try {
                val code = container.session.current()
                if (code == null) {
                    container.session.clear()
                    onSessionExpired()
                    return@launch
                }

                val result = RequestsApi(container.httpClient).list(code, filter)
                if (epoch != filterEpoch) return@launch

                when (result) {
                    is ApiResult.Success -> {
                        requests = result.value
                        initialError = false
                        offline = false
                    }
                    ApiResult.Unauthorized -> {
                        container.session.clear()
                        onSessionExpired()
                    }
                    else -> {
                        if (requests == null) {
                            initialError = true
                            offline = false
                        } else {
                            offline = true
                            initialError = false
                        }
                    }
                }
            } finally {
                if (epoch == filterEpoch) loading = false
            }
        }
    }
}

@Composable
fun RequestListScreen(
    container: AppContainer,
    onOpenDetails: (Long) -> Unit,
    onAddRequest: () -> Unit,
    onLogout: () -> Unit,
    onSessionExpired: () -> Unit,
) {
    val viewModel = containerViewModel { RequestListViewModel(container) }
    val scope = rememberCoroutineScope()

    ResumeEffect { viewModel.refresh(onSessionExpired) }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.list_title), style = MaterialTheme.typography.titleLarge)
            TextButton(
                onClick = {
                    scope.launch {
                        container.session.clear()
                        onLogout()
                    }
                },
                modifier = Modifier.testTag(TestIds.REQUESTS_LOGOUT),
            ) {
                Text(stringResource(R.string.action_logout))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = { viewModel.refresh(onSessionExpired) },
                modifier = Modifier.testTag(TestIds.REQUESTS_REFRESH),
            ) {
                Text(stringResource(R.string.action_refresh))
            }
            if (viewModel.loading) CircularProgressIndicator(modifier = Modifier.height(22.dp))
        }

        FilterRow(
            selected = viewModel.selectedFilter,
            onSelect = { viewModel.selectFilter(it, onSessionExpired) },
        )

        if (viewModel.offline) {
            Text(
                text = stringResource(R.string.offline),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(vertical = 4.dp).testTag(TestIds.REQUESTS_OFFLINE),
            )
        }

        when {
            viewModel.initialError && viewModel.requests == null -> {
                Text(
                    text = stringResource(R.string.list_error),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 12.dp).testTag(TestIds.REQUESTS_ERROR),
                )
            }
            viewModel.requests == null && viewModel.loading -> {
                Spacer(Modifier.height(8.dp))
                CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            }
            viewModel.requests != null && viewModel.requests!!.isEmpty() -> {
                Text(
                    text = stringResource(R.string.list_empty),
                    modifier = Modifier.padding(vertical = 20.dp).testTag(TestIds.REQUESTS_EMPTY),
                )
            }
            viewModel.requests != null -> {
                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    itemsIndexed(viewModel.requests!!, key = { _, item -> item.id }) { index, item ->
                        RequestCard(index = index, item = item, onOpen = onOpenDetails)
                    }
                }
            }
        }

        Button(
            onClick = onAddRequest,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag(TestIds.REQUESTS_ADD),
        ) {
            Text(stringResource(R.string.action_add))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterRow(selected: RequestStatus?, onSelect: (RequestStatus?) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        StatusFilterChip(
            label = stringResource(R.string.filter_all),
            tag = TestIds.REQUESTS_FILTER_ALL,
            selected = selected == null,
            onClick = { onSelect(null) },
        )
        StatusFilterChip(
            label = stringResource(R.string.filter_pending),
            tag = TestIds.REQUESTS_FILTER_PENDING,
            selected = selected == RequestStatus.PENDING,
            onClick = { onSelect(RequestStatus.PENDING) },
        )
        StatusFilterChip(
            label = stringResource(R.string.filter_approved),
            tag = TestIds.REQUESTS_FILTER_APPROVED,
            selected = selected == RequestStatus.APPROVED,
            onClick = { onSelect(RequestStatus.APPROVED) },
        )
        StatusFilterChip(
            label = stringResource(R.string.filter_rejected),
            tag = TestIds.REQUESTS_FILTER_REJECTED,
            selected = selected == RequestStatus.REJECTED,
            onClick = { onSelect(RequestStatus.REJECTED) },
        )
        StatusFilterChip(
            label = stringResource(R.string.filter_cancelled),
            tag = TestIds.REQUESTS_FILTER_CANCELLED,
            selected = selected == RequestStatus.CANCELLED,
            onClick = { onSelect(RequestStatus.CANCELLED) },
        )
    }
}

/**
 * Фильтр с одним семантическим узлом для тега, выбранного состояния и действия.
 * Так автотест может нажать именно на тег, а не на вложенный Text.
 */
@Composable
private fun StatusFilterChip(
    label: String,
    tag: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier
            .semantics(mergeDescendants = true) {
                testTag = tag
                role = Role.RadioButton
                this.selected = selected
                onClick(label = label, action = {
                    onClick()
                    true
                })
            }
            .pointerInput(tag) {
                detectTapGestures(onTap = { onClick() })
            },
        shape = RoundedCornerShape(8.dp),
        color = if (selected) colors.secondaryContainer else colors.surface,
        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
        border = if (selected) null else BorderStroke(1.dp, colors.outline),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun RequestCard(index: Int, item: RequestSummary, onOpen: (Long) -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            // Тег и действие находятся на одном semantics-узле; потомки остаются отдельными для поиска полей карточки.
            .semantics(mergeDescendants = false) {
                testTag = TestIds.requestsPos(index)
                role = Role.Button
                onClick(label = "Открыть заявку", action = {
                    onOpen(item.id)
                    true
                })
            }
            // Реальный tap без clickable(), который объединил бы семантику дочерних полей.

            .pointerInput(item.id) {
                detectTapGestures(onTap = { onOpen(item.id) })
            },
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = item.fullName,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.testTag(TestIds.REQUEST_NAME),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatDate(item.validFrom),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag(TestIds.REQUEST_DATE),
                )
                Text(
                    text = formatInterval(item.validFrom, item.validTo),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag(TestIds.REQUEST_TIME),
                )
                StatusLabel(item.status, TestIds.REQUEST_STATUS)
            }
        }
    }
}
