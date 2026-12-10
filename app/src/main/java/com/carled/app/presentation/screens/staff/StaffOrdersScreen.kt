package com.carled.app.presentation.screens.staff

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.carled.app.domain.model.User
import com.carled.app.domain.model.staff.StaffOrderSummary
import com.carled.app.presentation.components.MirageBackground
import com.carled.app.presentation.components.MirageButton
import com.carled.app.presentation.components.MirageCard
import com.carled.app.presentation.components.MirageInk
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.MirageSage
import com.carled.app.presentation.components.miragePanel
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.ErrorRed
import com.carled.app.presentation.theme.Ink
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffOrdersScreen(
    vm: StaffOrdersViewModel,
    user: User?,
    onOpenOrder: (Long) -> Unit,
    onLogout: () -> Unit
) {
    val state by vm.uiState.collectAsState()
    var showLogoutConfirm by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, vm) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        containerColor = MirageBackground,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MirageBackground),
                title = {
                    Column {
                        Text(
                            text = "ĐƠN HÀNG CẦN XỬ LÝ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black,
                            color = Ink
                        )
                        val staffInfo = listOfNotNull(
                            user?.fullName?.takeIf { it.isNotBlank() },
                            user?.email?.takeIf { it.isNotBlank() }
                        ).firstOrNull() ?: "Nhân viên kho"
                        Text(
                            text = "$staffInfo · ${staffRoleLabel(user?.role)}",
                            fontSize = 11.sp,
                            color = MirageMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(onClick = vm::refresh, enabled = !state.isLoading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Làm mới", tint = Ink)
                    }
                    IconButton(onClick = { showLogoutConfirm = true }) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Đăng xuất", tint = Ink)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = vm::updateSearchQuery,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Tìm mã đơn, tên khách, SĐT, sản phẩm...", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MirageMuted) },
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MirageInk,
                    unfocusedBorderColor = MirageInk,
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White
                )
            )

            Text(
                text = "Đơn hàng cần xử lý: ${state.filteredOrders.size} / ${state.totalElements}",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MirageMuted
            )

            state.errorMessage?.let { error ->
                MirageCard(color = Color(0xFFFFF1F1)) {
                    Text(error, color = ErrorRed, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    MirageButton(
                        text = "Thử lại",
                        onClick = vm::refresh,
                        secondary = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (state.isLoading && state.orders.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MirageInk)
                }
            } else if (state.filteredOrders.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    MirageCard(color = Cream, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Không có đơn hàng nào cần xử lý",
                            fontWeight = FontWeight.Bold,
                            color = Ink,
                            fontSize = 15.sp
                        )
                        Text(
                            text = "Các đơn hàng có thiết bị LED đang chờ đóng gói và bàn giao AhaMove sẽ hiển thị tại đây.",
                            color = MirageMuted,
                            fontSize = 13.sp
                        )
                        MirageButton(
                            text = "Tải lại danh sách",
                            onClick = vm::refresh,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.filteredOrders, key = { it.orderId }) { order ->
                        StaffOrderCard(
                            order = order,
                            onClick = { onOpenOrder(order.orderId) }
                        )
                    }

                    if (state.canLoadMore) {
                        item {
                            MirageButton(
                                text = "Tải thêm đơn hàng",
                                onClick = vm::loadMore,
                                secondary = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    } else if (state.isLoadingMore) {
                        item {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = MirageInk, modifier = Modifier.size(24.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text("Đăng xuất", fontWeight = FontWeight.Bold, color = Ink) },
            text = { Text("Bạn muốn đăng xuất khỏi tài khoản nhân viên hiện tại?") },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutConfirm = false
                    onLogout()
                }) {
                    Text("Đăng xuất", color = ErrorRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text("Hủy", color = Ink)
                }
            }
        )
    }
}

@Composable
private fun StaffOrderCard(
    order: StaffOrderSummary,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .miragePanel(Color.White)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "#ORD-${order.orderId}",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                color = Ink
            )
            Box(
                modifier = Modifier
                    .background(Color(0xFFDFF5E5), RoundedCornerShape(6.dp))
                    .border(1.dp, MirageInk, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = staffOrderStatusLabel(order.status),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Ink
                )
            }
        }

        Text(
            text = order.primaryProductName.ifBlank { "Đơn hàng thiết bị LED" },
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = Ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        val recipient = order.recipientName?.takeIf { it.isNotBlank() }
            ?: order.customerFullName?.takeIf { it.isNotBlank() }
            ?: "Khách hàng"
        val phone = order.recipientPhone?.takeIf { it.isNotBlank() }
        Text(
            text = if (phone != null) "$recipient · $phone" else recipient,
            fontSize = 12.sp,
            color = MirageMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        HorizontalDivider(color = Color(0xFFE5E5E5))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = formatVnd(order.totalAmount),
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    color = Ink
                )
                Text(
                    text = "${order.totalItems} sản phẩm",
                    fontSize = 11.sp,
                    color = MirageMuted
                )
            }

            Row(
                modifier = Modifier
                    .background(MirageSage, RoundedCornerShape(8.dp))
                    .border(1.5.dp, MirageInk, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.QrCodeScanner,
                    contentDescription = null,
                    tint = MirageInk,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Xử lý đơn",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MirageInk
                )
            }
        }
    }
}

internal fun staffRoleLabel(role: String?): String = when (role?.removePrefix("ROLE_")?.uppercase()?.trim()) {
    "STAFF" -> "Nhân viên"
    "MANAGER" -> "Quản lý"
    "ADMIN" -> "Quản trị viên"
    else -> "Nhân viên kho"
}

internal fun staffOrderStatusLabel(status: String): String = when (status.uppercase()) {
    "PENDING" -> "Chờ thanh toán"
    "PAID" -> "Đã thanh toán"
    "PROCESSING", "PARTIALLY_FULFILLED" -> "Cần xử lý"
    "SHIPPING" -> "Đang giao hàng"
    "DELIVERED" -> "Đã giao hàng"
    "COMPLETED" -> "Hoàn tất"
    "CANCELLED" -> "Đã hủy"
    "FAILED" -> "Thất bại"
    "REFUNDED" -> "Đã hoàn tiền"
    else -> "Đang cập nhật"
}

internal fun formatVnd(amount: Double): String {
    val formatter = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"))
    return "${formatter.format(amount.toLong())} VNĐ"
}
