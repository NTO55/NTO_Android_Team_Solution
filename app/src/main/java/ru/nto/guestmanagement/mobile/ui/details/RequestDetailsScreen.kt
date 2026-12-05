package ru.nto.guestmanagement.mobile.ui.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.R
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestDetails
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.data.RequestStatus
import ru.nto.guestmanagement.mobile.data.formatDateTime
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.TestIds
import ru.nto.guestmanagement.mobile.ui.common.StatusLabel
import ru.nto.guestmanagement.mobile.ui.common.containerViewModel
import ru.nto.guestmanagement.mobile.ui.refresh.RefreshGate
import ru.nto.guestmanagement.mobile.ui.refresh.ResumeEffect

class RequestDetailsViewModel(
    private val container: AppContainer,
    private val requestId: Long,
) : ViewModel() {
    var details by mutableStateOf<RequestDetails?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var initialError by mutableStateOf(false)
        private set
    var offline by mutableStateOf(false)
        private set
    var cancelLoading by mutableStateOf(false)
        private set
    var cancelError by mutableStateOf<String?>(null)
        private set

    private val refreshGate = RefreshGate()
    private var refreshEpoch = 0

    fun refresh(onSessionExpired: () -> Unit) {
        val epoch = refreshEpoch
        refreshGate.launch(viewModelScope) {
            loading = true
            try {
                val code = container.session.current()
                if (code == null) {
                    container.session.clear()
                    onSessionExpired()
                    return@launch
                }

                when (val result = RequestsApi(container.httpClient).get(code, requestId)) {
                    is ApiResult.Success -> {
                        details = result.value
                        initialError = false
                        offline = false
                    }
                    ApiResult.Unauthorized -> {
                        container.session.clear()
                        onSessionExpired()
                    }
                    else -> {
                        if (details == null) {
                            initialError = true
                            offline = false
                        } else {
                            offline = true
                            initialError = false
                        }
                    }
                }
            } finally {
                if (epoch == refreshEpoch) loading = false
            }
        }
    }

    fun cancel(onSessionExpired: () -> Unit) {
        if (cancelLoading) return
        viewModelScope.launch {
            cancelLoading = true
            cancelError = null
            try {
                val code = container.session.current()
                if (code == null) {
                    container.session.clear()
                    onSessionExpired()
                    return@launch
                }

                when (val result = RequestsApi(container.httpClient).cancel(code, requestId)) {
                    is ApiResult.Success -> {
                        details = result.value
                        offline = false
                    }
                    ApiResult.Unauthorized -> {
                        container.session.clear()
                        onSessionExpired()
                    }
                    is ApiResult.Conflict -> {
                        cancelError = "Заявка уже рассмотрена"
                        refreshEpoch++
                        refreshGate.cancel()
                        loading = false
                        refresh(onSessionExpired)
                    }
                    ApiResult.Network -> cancelError = "Не удалось отменить заявку: нет связи"
                    is ApiResult.Failure -> cancelError =
                        result.message ?: "Не удалось отменить заявку. Попробуйте ещё раз"
                    else -> cancelError = "Не удалось отменить заявку. Попробуйте ещё раз"
                }
            } finally {
                cancelLoading = false
            }
        }
    }
}

@Composable
fun RequestDetailsScreen(
    container: AppContainer,
    requestId: Long,
    onBack: () -> Unit,
    onSessionExpired: () -> Unit,
) {
    val viewModel = containerViewModel { RequestDetailsViewModel(container, requestId) }
    var showCancelDialog by remember { mutableStateOf(false) }

    ResumeEffect { viewModel.refresh(onSessionExpired) }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.details_title), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onBack, modifier = Modifier.testTag(TestIds.DETAILS_BACK)) {
                Text(stringResource(R.string.action_back))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = { viewModel.refresh(onSessionExpired) },
                modifier = Modifier.testTag(TestIds.DETAILS_REFRESH),
            ) {
                Text(stringResource(R.string.action_refresh))
            }
            if (viewModel.loading) CircularProgressIndicator(modifier = Modifier.height(22.dp))
        }

        if (viewModel.offline) {
            Text(
                text = stringResource(R.string.offline),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(vertical = 4.dp).testTag(TestIds.DETAILS_OFFLINE),
            )
        }

        if (viewModel.initialError && viewModel.details == null) {
            Text(
                text = stringResource(R.string.details_error),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(vertical = 8.dp).testTag(TestIds.DETAILS_ERROR),
            )
            TextButton(
                onClick = { viewModel.refresh(onSessionExpired) },
                modifier = Modifier.testTag(TestIds.DETAILS_RETRY),
            ) {
                Text(stringResource(R.string.action_retry))
            }
        } else if (viewModel.details == null) {
            if (viewModel.loading) {
                Spacer(Modifier.height(12.dp))
                CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        } else {
            val item = viewModel.details!!
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
                item { DetailRow(stringResource(R.string.details_label_id), item.id.toString(), TestIds.DETAILS_ID) }
                item { DetailRow(stringResource(R.string.details_label_name), item.fullName, TestIds.DETAILS_NAME) }
                item { DetailRow(stringResource(R.string.details_label_phone), item.phone, TestIds.DETAILS_PHONE) }
                if (!item.organization.isNullOrBlank()) {
                    item {
                        DetailRow(
                            stringResource(R.string.details_label_organization),
                            item.organization.orEmpty(),
                            TestIds.DETAILS_ORGANIZATION,
                        )
                    }
                }
                item { DetailRow(stringResource(R.string.details_label_purpose), item.purpose, TestIds.DETAILS_PURPOSE) }
                item {
                    DetailRow(
                        stringResource(R.string.details_label_from),
                        formatDateTime(item.validFrom),
                        TestIds.DETAILS_VALID_FROM,
                    )
                }
                item {
                    DetailRow(
                        stringResource(R.string.details_label_to),
                        formatDateTime(item.validTo),
                        TestIds.DETAILS_VALID_TO,
                    )
                }
                item {
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Text(stringResource(R.string.details_label_status), style = MaterialTheme.typography.labelMedium)
                        StatusLabel(item.status, TestIds.DETAILS_STATUS)
                    }
                }
                item {
                    DetailRow(
                        stringResource(R.string.details_label_created),
                        formatDateTime(item.createdAt),
                        TestIds.DETAILS_CREATED_AT,
                    )
                }
                item {
                    DetailRow(
                        stringResource(R.string.details_label_updated),
                        formatDateTime(item.updatedAt),
                        TestIds.DETAILS_UPDATED_AT,
                    )
                }
                if (item.status == RequestStatus.REJECTED) {
                    item {
                        DetailRow(
                            stringResource(R.string.details_label_comment),
                            item.comment.orEmpty(),
                            TestIds.DETAILS_COMMENT,
                        )
                    }
                }
            }
        }

        viewModel.cancelError?.let {
            Text(
                text = it,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag(TestIds.DETAILS_CANCEL_ERROR),
            )
        }

        if (viewModel.details?.status == RequestStatus.PENDING) {
            Button(
                onClick = { showCancelDialog = true },
                enabled = !viewModel.cancelLoading,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag(TestIds.DETAILS_CANCEL),
            ) {
                Text(stringResource(R.string.details_cancel))
            }
        }
    }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text(stringResource(R.string.details_cancel_title)) },
            text = { Text(stringResource(R.string.details_cancel_text)) },
            confirmButton = {
                Button(
                    onClick = {
                        showCancelDialog = false
                        viewModel.cancel(onSessionExpired)
                    },
                    enabled = !viewModel.cancelLoading,
                    modifier = Modifier.testTag(TestIds.DETAILS_CANCEL_CONFIRM),
                ) {
                    Text(stringResource(R.string.details_cancel))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCancelDialog = false },
                    modifier = Modifier.testTag(TestIds.DETAILS_CANCEL_DISMISS),
                ) {
                    Text(stringResource(R.string.action_back))
                }
            },
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String, tag: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag(tag))
    }
}
