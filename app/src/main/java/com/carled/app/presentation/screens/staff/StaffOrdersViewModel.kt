package com.carled.app.presentation.screens.staff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carled.app.core.common.Resource
import com.carled.app.domain.model.staff.StaffOrderSummary
import com.carled.app.domain.repository.StaffOrderRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StaffOrdersUiState(
    val searchQuery: String = "",
    val orders: List<StaffOrderSummary> = emptyList(),
    val page: Int = 0,
    val totalPages: Int = 0,
    val totalElements: Long = 0L,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null
) {
    val canLoadMore: Boolean
        get() = !isLoading && !isLoadingMore && page + 1 < totalPages

    val filteredOrders: List<StaffOrderSummary>
        get() {
            val q = searchQuery.trim().lowercase()
            if (q.isEmpty()) return orders
            return orders.filter { order ->
                order.orderId.toString().contains(q) ||
                    "ord-${order.orderId}".contains(q) ||
                    order.primaryProductName.lowercase().contains(q) ||
                    (order.recipientName?.lowercase()?.contains(q) == true) ||
                    (order.customerFullName?.lowercase()?.contains(q) == true) ||
                    (order.recipientPhone?.lowercase()?.contains(q) == true)
            }
        }
}

class StaffOrdersViewModel(
    private val repository: StaffOrderRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(StaffOrdersUiState())
    val uiState: StateFlow<StaffOrdersUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val res = repository.listPendingOrders(statusFilter = null, page = 0, size = 20)) {
                is Resource.Success -> {
                    val data = res.data
                    _uiState.update {
                        it.copy(
                            orders = data.items,
                            page = data.page,
                            totalPages = data.totalPages,
                            totalElements = data.totalElements,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }
                is Resource.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = res.message
                        )
                    }
                }
                Resource.Loading -> Unit
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (!state.canLoadMore) return
        val nextPage = state.page + 1
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true, errorMessage = null) }
            when (val res = repository.listPendingOrders(statusFilter = null, page = nextPage, size = 20)) {
                is Resource.Success -> {
                    val data = res.data
                    _uiState.update { current ->
                        val merged = (current.orders + data.items).distinctBy { it.orderId }
                        current.copy(
                            orders = merged,
                            page = data.page,
                            totalPages = data.totalPages,
                            totalElements = data.totalElements,
                            isLoadingMore = false
                        )
                    }
                }
                is Resource.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoadingMore = false,
                            errorMessage = res.message
                        )
                    }
                }
                Resource.Loading -> Unit
            }
        }
    }
}
