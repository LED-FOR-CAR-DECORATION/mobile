package com.carled.app.presentation.screens.commission

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import com.carled.app.core.common.Resource
import com.carled.app.domain.model.User
import com.carled.app.domain.model.commission.isChatActive
import com.carled.app.presentation.components.HardStyle
import com.carled.app.presentation.components.MirageButton
import com.carled.app.presentation.components.WindowFrame
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.components.hardSurface
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink

private enum class CommissionTab(val label: String) {
    CREATE("Form dịch vụ"),
    PROGRESS("Lịch sử"),
    INBOX("Hộp thư")
}

private const val CommissionPageSize = 5

@Composable
internal fun CommissionScreen(user: User, modifier: Modifier = Modifier, back: () -> Unit = {}) {
    val model: CommissionViewModel = viewModel(key = "commission:${user.id}")
    var tab by rememberSaveable(user.id) { mutableStateOf(CommissionTab.CREATE) }
    var selectedId by rememberSaveable(user.id) { mutableStateOf<Long?>(null) }
    var conversationId by rememberSaveable(user.id) { mutableStateOf<Long?>(null) }
    var paymentCode by rememberSaveable(user.id) { mutableStateOf<String?>(null) }

    // Auto-open the payment dialog if confirming a revision just produced a new
    // extra-fee payment session, instead of relying on the user to spot the
    // "pay now" button after the commission detail reloads.
    val pendingPaymentCode by model.pendingPaymentCode.collectAsState()
    LaunchedEffect(pendingPaymentCode) {
        pendingPaymentCode?.let {
            paymentCode = it
            model.consumePendingPaymentCode()
        }
    }

    WindowFrame(
        title = "Commission",
        onClose = back,
        compact = true,
        modifier = modifier.fillMaxSize()
    ) {
        Column(Modifier.fillMaxWidth()) {
            CommissionTabRow(
                selectedTab = tab,
                onSelectTab = { item ->
                    tab = item
                    if (item == CommissionTab.PROGRESS || item == CommissionTab.INBOX) {
                        model.loadCommissions()
                    }
                }
            )

            key(tab) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (tab) {
                        CommissionTab.CREATE -> CommissionForm(user, model) { id, code ->
                            tab = CommissionTab.PROGRESS
                            selectedId = id
                            model.loadDetail(id)
                            if (code != null) paymentCode = code
                        }
                        CommissionTab.PROGRESS -> CommissionHistoryTab(
                            model = model,
                            onSelectCommission = { id ->
                                selectedId = id
                                model.loadDetail(id)
                            }
                        )
                        CommissionTab.INBOX -> CommissionInboxTab(
                            model = model,
                            onOpenConversation = { id -> conversationId = id }
                        )
                    }
                }
            }
        }
    }

    // Chat stays mounted underneath: PaymentDialog is its own Dialog window, so it
    // can layer on top instead of forcing the inbox conversation to close when a
    // revision confirm produces a new extra-fee payment session.
    conversationId?.let { id ->
        CommissionConversation(id, model, onClose = { conversationId = null })
    }
    paymentCode?.let { code ->
        PaymentDialog(code, model, onClose = { paymentCode = null })
    }
    if (conversationId == null && paymentCode == null) {
        selectedId?.let { id ->
            val detailState by model.detail.collectAsState()
            when (val state = detailState[id]) {
                is Resource.Success -> CommissionTimeline(
                    state.data,
                    model,
                    onClose = { selectedId = null },
                    onOpenChat = { selectedId = null; conversationId = id },
                    onOpenPayment = { code -> paymentCode = code }
                )
                is Resource.Error -> Dialog(onDismissRequest = { selectedId = null }) {
                    WindowFrame("Lỗi", Modifier.fillMaxWidth(), onClose = { selectedId = null }, compact = true) {
                        Text(state.message, color = Ink)
                    }
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun CommissionTabRow(
    selectedTab: CommissionTab,
    onSelectTab: (CommissionTab) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectableGroup()
    ) {
        CommissionTab.entries.forEach { item ->
            val selected = selectedTab == item
            Box(
                Modifier
                    .weight(1f)
                    .background(if (selected) GreenLight else Cream)
                    .border(0.5.dp, Ink)
                    .selectable(selected, role = Role.Tab) { onSelectTab(item) }
                    .padding(horizontal = 2.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Ink,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CommissionHistoryTab(
    model: CommissionViewModel,
    onSelectCommission: (Long) -> Unit
) {
    val commissionsState by model.commissions.collectAsState()
    var statusFilter by rememberSaveable { mutableStateOf<String?>(null) }
    CommissionPanel(
        "Lịch sử đơn tạo",
        onRefresh = { model.loadCommissions() },
        refreshEnabled = commissionsState !is Resource.Loading
    ) {
        when (val state = commissionsState) {
            is Resource.Loading -> {
                CircularProgressIndicator(color = Ink)
                Text("Đang tải…", color = Ink)
            }
            is Resource.Error -> {
                Text(state.message, color = Ink)
                MirageButton("Thử lại", { model.loadCommissions() })
            }
            is Resource.Success -> {
                val statuses = remember(state.data) { state.data.map { it.status }.distinct().sorted() }
                CommissionStatusFilterDropdown(
                    statuses = statuses,
                    selected = statusFilter,
                    onSelect = { statusFilter = it }
                )
                val filtered = remember(state.data, statusFilter) {
                    statusFilter?.let { f -> state.data.filter { it.status == f } } ?: state.data
                }
                PaginatedCommissionList(
                    items = filtered,
                    emptyMessage = if (statusFilter == null) "Chưa có yêu cầu commission nào." else "Không có đơn nào ở trạng thái này.",
                    resetKey = statusFilter
                ) { item ->
                    RequestCard(item) { onSelectCommission(item.commissionId) }
                }
            }
        }
    }
}

@Composable
private fun CommissionInboxTab(
    model: CommissionViewModel,
    onOpenConversation: (Long) -> Unit
) {
    val commissionsState by model.commissions.collectAsState()
    var statusFilter by rememberSaveable { mutableStateOf<String?>(null) }
    CommissionPanel(
        "Quản lý hộp thư",
        onRefresh = { model.loadCommissions() },
        refreshEnabled = commissionsState !is Resource.Loading
    ) {
        when (val state = commissionsState) {
            is Resource.Loading -> CircularProgressIndicator(color = Ink)
            is Resource.Error -> {
                Text(state.message, color = Ink)
                MirageButton("Thử lại", { model.loadCommissions() })
            }
            is Resource.Success -> {
                val chatty = remember(state.data) { state.data.filter { it.isChatActive } }
                val statuses = remember(chatty) { chatty.map { it.status }.distinct().sorted() }
                CommissionStatusFilterDropdown(
                    statuses = statuses,
                    selected = statusFilter,
                    onSelect = { statusFilter = it }
                )
                val filtered = remember(chatty, statusFilter) {
                    statusFilter?.let { f -> chatty.filter { it.status == f } } ?: chatty
                }
                PaginatedCommissionList(
                    items = filtered,
                    emptyMessage = if (statusFilter == null) "Chưa có cuộc trò chuyện nào." else "Không có cuộc trò chuyện nào ở trạng thái này.",
                    resetKey = statusFilter
                ) { item ->
                    RequestCard(item) { onOpenConversation(item.commissionId) }
                }
            }
        }
    }
}

/** Dropdown filter defaulting to "Tất cả" followed by each distinct status. */
@Composable
private fun CommissionStatusFilterDropdown(
    statuses: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit
) {
    if (statuses.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    val currentLabel = selected?.let(::commissionStatusLabel) ?: "Tất cả"

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .flatSurface(color = Cream)
                .clickable(role = Role.DropdownList) { expanded = true }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Trạng thái: $currentLabel",
                color = Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = "Chọn trạng thái",
                tint = Ink
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(Cream)
        ) {
            DropdownMenuItem(
                text = {
                    Text(
                        text = "Tất cả",
                        color = Ink,
                        fontWeight = if (selected == null) FontWeight.ExtraBold else FontWeight.Normal
                    )
                },
                onClick = {
                    onSelect(null)
                    expanded = false
                }
            )
            statuses.forEach { status ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = commissionStatusLabel(status),
                            color = Ink,
                            fontWeight = if (selected == status) FontWeight.ExtraBold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        onSelect(status)
                        expanded = false
                    }
                )
            }
        }
    }
}

/** Shared list pager for the history and inbox tabs: N items per page, with prev/next controls. */
@Composable
private fun <T> PaginatedCommissionList(
    items: List<T>,
    emptyMessage: String,
    resetKey: Any? = null,
    itemContent: @Composable (T) -> Unit
) {
    if (items.isEmpty()) {
        Text(emptyMessage, color = Ink)
        return
    }

    var page by rememberSaveable(resetKey) { mutableIntStateOf(0) }
    val totalPages = ((items.size + CommissionPageSize - 1) / CommissionPageSize).coerceAtLeast(1)
    LaunchedEffect(items.size) {
        if (page >= totalPages) page = (totalPages - 1).coerceAtLeast(0)
    }
    val paged = remember(items, page) {
        val fromIndex = (page * CommissionPageSize).coerceAtMost(items.size)
        val toIndex = (fromIndex + CommissionPageSize).coerceAtMost(items.size)
        items.subList(fromIndex, toIndex)
    }

    paged.forEach { itemContent(it) }

    if (totalPages > 1) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CommissionPagerButton(
                label = "< Trước",
                enabled = page > 0,
                onClick = { page = (page - 1).coerceAtLeast(0) },
                modifier = Modifier.weight(1f).height(40.dp)
            )
            Box(
                modifier = Modifier
                    .flatSurface(color = GreenLight)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Trang ${page + 1}/$totalPages",
                    color = Ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
            CommissionPagerButton(
                label = "Sau >",
                enabled = page < totalPages - 1,
                onClick = { page = (page + 1).coerceAtMost(totalPages - 1) },
                modifier = Modifier.weight(1f).height(40.dp)
            )
        }
    }
}

@Composable
private fun CommissionPagerButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .hardSurface(
                color = Cream,
                offset = HardStyle.CardOffset,
                borderWidth = 2.dp
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}