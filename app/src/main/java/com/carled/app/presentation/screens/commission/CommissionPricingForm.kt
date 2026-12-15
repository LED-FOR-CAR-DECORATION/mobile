package com.carled.app.presentation.screens.commission

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.core.common.Resource
import com.carled.app.domain.model.User
import com.carled.app.domain.model.commission.*
import com.carled.app.presentation.components.MirageButton
import com.carled.app.presentation.theme.Green
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink

private enum class CommissionWizardStep(val index: Int, val shortLabel: String, val heading: String, val helpGuide: String) {
    TIER(
        0,
        "1. Gói",
        "Chọn gói thiết kế",
        "Chọn gói thiết kế có sẵn hoặc gói Tùy chỉnh để tự thiết lập thông số."
    ),
    SPECS(
        1,
        "2. Thông số",
        "Cấu hình thông số",
        "Chọn kích thước, hiệu ứng và các tùy chọn kỹ thuật cho yêu cầu thiết kế."
    ),
    IDEA(
        2,
        "3. Ý tưởng",
        "Thông tin ý tưởng",
        "Nhập tên thiết kế, mô tả phong cách/màu sắc và đính kèm tối đa 5 ảnh tham khảo."
    ),
    REVIEW(
        3,
        "4. Chi phí",
        "Chi phí & Gửi yêu cầu",
        "Kiểm tra lại gói, thông số, tổng chi phí ước tính trước khi gửi yêu cầu."
    )
}

private data class CommissionHelpTopic(val title: String, val details: String)

@Composable
internal fun CommissionForm(
    user: User,
    model: CommissionViewModel,
    onSubmitted: (Long, String?) -> Unit
) {
    val pricingState by model.pricing.collectAsState()
    val submissionState by model.submission.collectAsState()
    val draft = model.draft

    var currentStepIndex by rememberSaveable { mutableIntStateOf(0) }
    var stepError by rememberSaveable { mutableStateOf<String?>(null) }
    var activeHelp by remember { mutableStateOf<CommissionHelpTopic?>(null) }

    val catalog = (pricingState as? Resource.Success)?.data
    val orderedTiers = remember(catalog) {
        catalog?.let { it.presetTiers + listOfNotNull(it.customTier) }.orEmpty()
    }
    val selectedTier = remember(catalog, draft.selectedTierCode) {
        catalog?.tiers?.firstOrNull { it.tierCode == draft.selectedTierCode }
    }
    val visibleRules = remember(catalog, draft.selections) {
        catalog?.let { CommissionPriceCalculator.visibleRulesInOrder(it.rules, draft.selections) }.orEmpty()
    }
    val priceResult = remember(catalog, draft.selections) {
        catalog?.let { CommissionPriceCalculator.calculate(it.rules, draft.selections) }
    }
    val estimatedTotal: Long? = remember(selectedTier, priceResult) {
        when {
            selectedTier == null -> priceResult?.total
            !selectedTier.isCustom && selectedTier.basePrice > 0L -> selectedTier.basePrice
            else -> priceResult?.total ?: selectedTier.basePrice
        }
    }

    LaunchedEffect(orderedTiers) {
        if (draft.selectedTierCode == null && orderedTiers.size == 1) {
            model.selectTier(orderedTiers.first().tierCode)
        }
    }

    LaunchedEffect(submissionState) {
        val result = submissionState
        if (result is Resource.Success) {
            currentStepIndex = 0
            stepError = null
            onSubmitted(result.data.commissionId, result.data.activePaymentCode)
            model.consumeSubmission()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.addReference(uri, MAX_REFERENCES)
    }

    val currentStep = CommissionWizardStep.entries.getOrElse(currentStepIndex) { CommissionWizardStep.TIER }
    val step1Done = selectedTier != null
    val step2Done = step1Done && (selectedTier?.isCustom != true || priceResult?.missingRequiredRuleKeys.isNullOrEmpty())
    val step3Done = step2Done && draft.isBriefValid

    fun validateAndMoveTo(targetIndex: Int) {
        stepError = null
        if (targetIndex <= currentStepIndex) {
            currentStepIndex = targetIndex
            return
        }
        if (targetIndex >= CommissionWizardStep.SPECS.index && !step1Done) {
            currentStepIndex = CommissionWizardStep.TIER.index
            stepError = "Vui lòng chọn 1 gói thiết kế trước khi tiếp tục."
            return
        }
        if (targetIndex >= CommissionWizardStep.IDEA.index && selectedTier?.isCustom == true) {
            val missingKeys = priceResult?.missingRequiredRuleKeys.orEmpty()
            if (missingKeys.isNotEmpty()) {
                val missingNames = visibleRules
                    .filter { it.ruleKey in missingKeys }
                    .joinToString(", ") { it.configName }
                currentStepIndex = CommissionWizardStep.SPECS.index
                stepError = "Vui lòng hoàn thành thông số bắt buộc: $missingNames."
                return
            }
        }
        if (targetIndex >= CommissionWizardStep.REVIEW.index && !draft.isBriefValid) {
            currentStepIndex = CommissionWizardStep.IDEA.index
            stepError = "Vui lòng nhập đầy đủ Tên thiết kế và Mô tả ý tưởng."
            return
        }
        currentStepIndex = targetIndex
    }

    val headerPriceBadge = estimatedTotal?.takeIf { it > 0L }?.let(::formatVndAmount)
    val isRefreshing = pricingState is Resource.Loading

    CommissionWizardPanel(
        title = "Đặt thiết kế riêng",
        priceBadge = headerPriceBadge,
        onHelp = {
            activeHelp = CommissionHelpTopic(
                title = "Bước ${currentStep.index + 1}/4 · ${currentStep.heading}",
                details = currentStep.helpGuide
            )
        },
        onRefresh = model::loadPricing,
        refreshEnabled = !isRefreshing
    ) {
        when (val state = pricingState) {
            is Resource.Loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Ink)
            }

            is Resource.Error -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(state.message, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                MirageButton("Tải lại bảng giá", model::loadPricing, Modifier.fillMaxWidth())
            }

            is Resource.Success -> {
                WizardStepTabBar(
                    currentStep = currentStep,
                    completed = mapOf(
                        CommissionWizardStep.TIER to step1Done,
                        CommissionWizardStep.SPECS to step2Done,
                        CommissionWizardStep.IDEA to step3Done,
                        CommissionWizardStep.REVIEW to false
                    ),
                    onSelectStep = { validateAndMoveTo(it.index) }
                )

                stepError?.let { errorMsg ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFFFFEFEF), CardShape)
                            .border(1.dp, MaterialTheme.colorScheme.error, CardShape)
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = errorMsg,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                when (currentStep) {
                    CommissionWizardStep.TIER -> TierStepContent(
                        tiers = orderedTiers,
                        selectedTierCode = draft.selectedTierCode,
                        onSelectTier = { code ->
                            model.selectTier(code)
                            stepError = null
                        },
                        onShowTierHelp = { tier ->
                            val lines = buildList {
                                val priceText = if (tier.isCustom && tier.basePrice == 0L) "Tính theo thông số" else formatVndAmount(tier.basePrice)
                                add("Giá: $priceText")
                                add("Số lần sửa miễn phí: ${tier.maxRevisions} lần")
                                tier.savingsAmount?.takeIf { it > 0L }?.let {
                                    add("Tiết kiệm: ${formatVndAmount(it)}")
                                }
                                tier.description?.takeIf { it.isNotBlank() }?.let { add(it) }
                            }
                            activeHelp = CommissionHelpTopic(tier.tierName, lines.joinToString("\n"))
                        },
                        onNext = { validateAndMoveTo(CommissionWizardStep.SPECS.index) }
                    )

                    CommissionWizardStep.SPECS -> SpecsStepContent(
                        catalog = state.data,
                        selectedTier = selectedTier,
                        visibleRules = visibleRules,
                        selections = draft.selections,
                        estimatedTotal = estimatedTotal ?: 0L,
                        onShowHelp = { title, details ->
                            activeHelp = CommissionHelpTopic(title, details)
                        },
                        onSelectSingle = { ruleKey, optionCode ->
                            model.selectSingle(ruleKey, optionCode)
                            stepError = null
                        },
                        onToggleMulti = { ruleKey, optionCode ->
                            model.toggleMulti(ruleKey, optionCode)
                            stepError = null
                        },
                        onSetQuantity = { ruleKey, qty ->
                            model.setQuantity(ruleKey, qty)
                            stepError = null
                        },
                        onSetText = { ruleKey, text ->
                            model.setText(ruleKey, text)
                            stepError = null
                        },
                        onBack = { validateAndMoveTo(CommissionWizardStep.TIER.index) },
                        onNext = { validateAndMoveTo(CommissionWizardStep.IDEA.index) }
                    )

                    CommissionWizardStep.IDEA -> IdeaStepContent(
                        title = draft.title,
                        description = draft.description,
                        references = draft.references,
                        onShowHelp = {
                            activeHelp = CommissionHelpTopic(
                                title = "Thông tin ý tưởng",
                                details = "Nhập tên thiết kế, mô tả phong cách/màu sắc mong muốn và đính kèm tối đa $MAX_REFERENCES ảnh tham khảo."
                            )
                        },
                        onTitleChange = {
                            model.updateTitle(it)
                            stepError = null
                        },
                        onDescriptionChange = {
                            model.updateDescription(it)
                            stepError = null
                        },
                        onPickImage = { picker.launch(ImagePickerRequest) },
                        onRemoveImage = model::removeReference,
                        onBack = { validateAndMoveTo(CommissionWizardStep.SPECS.index) },
                        onNext = { validateAndMoveTo(CommissionWizardStep.REVIEW.index) }
                    )

                    CommissionWizardStep.REVIEW -> ReviewStepContent(
                        user = user,
                        selectedTier = selectedTier,
                        draft = draft,
                        priceResult = priceResult,
                        estimatedTotal = estimatedTotal ?: 0L,
                        submissionState = submissionState,
                        onShowHelp = {
                            val policyLines = buildList {
                                add("Tổng chi phí ước tính dựa trên gói hoặc các thông số bạn đã chọn.")
                                selectedTier?.let {
                                    add("Bao gồm ${it.maxRevisions} lần sửa miễn phí.")
                                    if (it.extraRevisionFeePercent > 0) {
                                        add("Phụ phí khi sửa vượt giới hạn: ${it.extraRevisionFeePercent}%.")
                                    }
                                }
                            }
                            activeHelp = CommissionHelpTopic("Chi phí & Gửi yêu cầu", policyLines.joinToString("\n"))
                        },
                        onBack = { validateAndMoveTo(CommissionWizardStep.IDEA.index) },
                        onSubmit = model::submit
                    )
                }
            }
        }
    }

    activeHelp?.let { help ->
        AlertDialog(
            onDismissRequest = { activeHelp = null },
            containerColor = Color.White,
            title = {
                Text(
                    text = help.title,
                    color = Ink,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    text = help.details,
                    color = Ink,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { activeHelp = null }) {
                    Text("Đóng", color = Ink, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun WizardStepTabBar(
    currentStep: CommissionWizardStep,
    completed: Map<CommissionWizardStep, Boolean>,
    onSelectStep: (CommissionWizardStep) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        CommissionWizardStep.entries.forEach { step ->
            val isActive = step == currentStep
            val isDone = completed[step] == true && !isActive
            val bgColor = when {
                isActive -> Green
                isDone -> GreenLight
                else -> Color.White
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .background(bgColor, CardShape)
                    .border(if (isActive) 2.dp else 1.dp, Ink, CardShape)
                    .clickable(role = Role.Tab) { onSelectStep(step) }
                    .padding(horizontal = 4.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = step.shortLabel,
                    color = Ink,
                    fontSize = 11.sp,
                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isDone) {
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Ink,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TierStepContent(
    tiers: List<PricingTier>,
    selectedTierCode: String?,
    onSelectTier: (String) -> Unit,
    onShowTierHelp: (PricingTier) -> Unit,
    onNext: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (tiers.isEmpty()) {
            Text("Chưa có gói dịch vụ nào khả dụng.", color = Ink, fontSize = 12.sp)
        } else {
            tiers.forEach { tier ->
                TierCard(
                    tier = tier,
                    selected = tier.tierCode == selectedTierCode,
                    onClick = { onSelectTier(tier.tierCode) },
                    onHelpClick = { onShowTierHelp(tier) }
                )
            }
        }

        MirageButton(
            text = "Tiếp tục · Chọn thông số",
            onClick = onNext,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SpecsStepContent(
    catalog: CommissionPricingResponse,
    selectedTier: PricingTier?,
    visibleRules: List<PricingRule>,
    selections: Map<String, CommissionPriceCalculator.RuleSelection>,
    estimatedTotal: Long,
    onShowHelp: (String, String) -> Unit,
    onSelectSingle: (String, String) -> Unit,
    onToggleMulti: (String, String) -> Unit,
    onSetQuantity: (String, Int) -> Unit,
    onSetText: (String, String) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit
) {
    val bundledLabels = remember(catalog, selectedTier) {
        if (selectedTier == null || selectedTier.isCustom || selectedTier.bundledOptionIds.isEmpty()) {
            emptyList()
        } else {
            catalog.rules
                .flatMap { it.options }
                .filter { it.optionId in selectedTier.bundledOptionIds }
                .map { it.optionLabel }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(GreenLight, CardShape)
                .border(1.dp, Ink, CardShape)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Gói: ${selectedTier?.tierName ?: "Chưa chọn"}",
                    color = Ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (bundledLabels.isNotEmpty()) {
                    HelpBadgeButton(
                        onClick = {
                            onShowHelp(
                                "Bao gồm trong gói ${selectedTier?.tierName.orEmpty()}",
                                bundledLabels.joinToString("\n• ", prefix = "• ")
                            )
                        }
                    )
                }
            }
            Text(
                text = if (estimatedTotal > 0L) formatVndAmount(estimatedTotal) else "Đang tính",
                color = Ink,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        if (visibleRules.isEmpty()) {
            Text("Gói này không yêu cầu thêm thông số cấu hình.", color = Ink, fontSize = 12.sp)
        } else {
            visibleRules.forEach { rule ->
                PricingRuleRow(
                    rule = rule,
                    selection = selections[rule.ruleKey],
                    onHelpClick = rule.description?.takeIf { it.isNotBlank() }?.let { desc ->
                        { onShowHelp(rule.configName, desc) }
                    },
                    onSelectSingle = { code -> onSelectSingle(rule.ruleKey, code) },
                    onToggleMulti = { code -> onToggleMulti(rule.ruleKey, code) },
                    onSetQuantity = { qty -> onSetQuantity(rule.ruleKey, qty) },
                    onSetText = { text -> onSetText(rule.ruleKey, text) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MirageButton("Quay lại", onBack, Modifier.weight(1f), secondary = true)
            MirageButton("Tiếp tục · Ý tưởng", onNext, Modifier.weight(1.4f))
        }
    }
}

@Composable
private fun IdeaStepContent(
    title: String,
    description: String,
    references: List<android.net.Uri>,
    onShowHelp: () -> Unit,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onPickImage: () -> Unit,
    onRemoveImage: (android.net.Uri) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Thông tin ý tưởng",
                color = Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold
            )
            HelpBadgeButton(onClick = onShowHelp)
        }

        CommissionField(
            value = title,
            onChange = onTitleChange,
            label = "Tên thiết kế *"
        )
        CommissionField(
            value = description,
            onChange = onDescriptionChange,
            label = "Mô tả chi tiết *",
            multiline = true
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White, CardShape)
                .border(1.dp, Ink, CardShape)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ảnh tham khảo (${references.size}/$MAX_REFERENCES)",
                    color = Ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                if (references.size < MAX_REFERENCES) {
                    Row(
                        modifier = Modifier
                            .background(GreenLight, CardShape)
                            .border(1.dp, Ink, CardShape)
                            .clickable(role = Role.Button, onClick = onPickImage)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, null, tint = Ink, modifier = Modifier.size(14.dp))
                        Text("Thêm ảnh", color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (references.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    references.forEach { uri ->
                        Box(modifier = Modifier.size(54.dp)) {
                            LocalImagePreview(
                                uri = uri,
                                label = "Ảnh tham khảo",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .border(1.dp, Ink, CardShape)
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(18.dp)
                                    .background(Color.White, CircleShape)
                                    .border(1.dp, Ink, CircleShape)
                                    .clickable { onRemoveImage(uri) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Close, "Xóa ảnh", tint = Ink, modifier = Modifier.size(11.dp))
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MirageButton("Quay lại", onBack, Modifier.weight(1f), secondary = true)
            MirageButton("Tiếp tục · Chi phí", onNext, Modifier.weight(1.4f))
        }
    }
}

@Composable
private fun ReviewStepContent(
    user: User,
    selectedTier: PricingTier?,
    draft: CommissionDraft,
    priceResult: CommissionPriceCalculator.Result?,
    estimatedTotal: Long,
    submissionState: Resource<CommissionResponse>?,
    onShowHelp: () -> Unit,
    onBack: () -> Unit,
    onSubmit: () -> Unit
) {
    val isSubmitting = submissionState is Resource.Loading
    val isCustomer = user.role.equals("CUSTOMER", ignoreCase = true)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White, CardShape)
                .border(1.5.dp, Ink, CardShape)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Tóm tắt yêu cầu & chi phí",
                    color = Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                HelpBadgeButton(onClick = onShowHelp)
            }
            HorizontalDivider(color = Ink.copy(alpha = 0.2f))

            SummaryLine("Gói thiết kế", selectedTier?.tierName ?: "Chưa chọn")
            SummaryLine("Tên thiết kế", draft.title.trim())
            SummaryLine("Ảnh đính kèm", "${draft.references.size} ảnh")

            HorizontalDivider(color = Ink.copy(alpha = 0.2f))

            if (selectedTier != null && !selectedTier.isCustom && selectedTier.basePrice > 0L) {
                SummaryLine("Giá gói trọn gói", formatVndAmount(selectedTier.basePrice))
                selectedTier.savingsAmount?.takeIf { it > 0L }?.let { saved ->
                    SummaryLine("Tiết kiệm", "-${formatVndAmount(saved)}")
                }
            } else {
                val lines = priceResult?.lineItems.orEmpty()
                if (lines.isEmpty()) {
                    Text("Chưa chọn tùy chọn có phụ phí.", color = Ink.copy(alpha = 0.7f), fontSize = 11.sp)
                } else {
                    lines.forEach { item ->
                        SummaryLine("${item.configName}: ${item.optionLabel}", "+${formatVndAmount(item.amount)}")
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GreenLight, CardShape)
                    .border(1.dp, Ink, CardShape)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Tổng chi phí ước tính", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                Text(formatVndAmount(estimatedTotal), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        if (!isCustomer) {
            Text(
                text = "Chỉ tài khoản Khách hàng mới có thể gửi yêu cầu thiết kế.",
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        (submissionState as? Resource.Error)?.let { err ->
            Text(err.message, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MirageButton("Quay lại", onBack, Modifier.weight(1f), enabled = !isSubmitting, secondary = true)
            MirageButton(
                text = if (isSubmitting) "Đang gửi..." else "Gửi yêu cầu",
                onClick = onSubmit,
                enabled = !isSubmitting && isCustomer && selectedTier != null && draft.isBriefValid,
                modifier = Modifier.weight(1.5f)
            )
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            color = Ink.copy(alpha = 0.75f),
            fontSize = 12.sp,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            color = Ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun TierCard(
    tier: PricingTier,
    selected: Boolean,
    onClick: () -> Unit,
    onHelpClick: (() -> Unit)? = null
) {
    val bgColor = if (selected) GreenLight else Color.White
    val borderWidth = if (selected) 2.dp else 1.dp
    val priceText = when {
        tier.isCustom && tier.basePrice == 0L -> "Tính theo thông số"
        else -> formatVndAmount(tier.basePrice)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor, CardShape)
            .border(borderWidth, Ink, CardShape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .background(if (selected) Green else Color.White, CircleShape)
                    .border(1.5.dp, Ink, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Box(Modifier.size(7.dp).background(Ink, CircleShape))
                }
            }
            Text(
                text = tier.tierName,
                color = Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (onHelpClick != null) {
                HelpBadgeButton(onClick = onHelpClick)
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = priceText,
            color = Ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
internal fun PricingRuleRow(
    rule: PricingRule,
    selection: CommissionPriceCalculator.RuleSelection?,
    onHelpClick: (() -> Unit)? = null,
    onSelectSingle: (String) -> Unit,
    onToggleMulti: (String) -> Unit,
    onSetQuantity: (Int) -> Unit,
    onSetText: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White, CardShape)
            .border(1.dp, Ink, CardShape)
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = buildString {
                    append(rule.configName)
                    if (rule.isRequired) append(" *")
                },
                color = Ink,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (onHelpClick != null) {
                HelpBadgeButton(onClick = onHelpClick)
            }
        }

        when (rule.selectionType) {
            SelectionType.SINGLE_SELECT -> {
                val sortedOptions = remember(rule.options) { rule.options.sortedBy { it.displayOrder } }
                val selectedCode = selection?.selectedOptionCodes?.firstOrNull()
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    sortedOptions.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            pair.forEach { option ->
                                val isSelected = option.optionCode == selectedCode
                                OptionPill(
                                    option = option,
                                    selected = isSelected,
                                    onClick = { onSelectSingle(option.optionCode) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            SelectionType.MULTI_SELECT -> {
                val selectedCodes = selection?.selectedOptionCodes.orEmpty()
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    rule.options.sortedBy { it.displayOrder }.forEach { option ->
                        val checked = option.optionCode in selectedCodes
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (checked) GreenLight else Color.White, CardShape)
                                .border(if (checked) 1.5.dp else 1.dp, Ink, CardShape)
                                .clickable(role = Role.Checkbox) { onToggleMulti(option.optionCode) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(15.dp)
                                        .background(if (checked) Green else Color.White, CardShape)
                                        .border(1.dp, Ink, CardShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (checked) {
                                        Icon(Icons.Default.Check, null, tint = Ink, modifier = Modifier.size(11.dp))
                                    }
                                }
                                Text(option.optionLabel, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                            OptionModifierLabel(option)?.let { modText ->
                                Text(modText, color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            SelectionType.QUANTITY -> {
                val min = rule.minQuantity ?: 0
                val max = rule.maxQuantity ?: 999
                val qty = (selection?.quantity ?: min).coerceIn(min, max)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = rule.options.firstOrNull()?.let { opt ->
                            OptionModifierLabel(opt)?.let { "${opt.optionLabel} ($it)" } ?: opt.optionLabel
                        } ?: "Số lượng ($min–$max)",
                        color = Ink,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .background(Color.White, CardShape)
                                .border(1.dp, Ink, CardShape)
                                .clickable(enabled = qty > min) { onSetQuantity((qty - 1).coerceAtLeast(min)) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Remove, "Giảm", tint = Ink, modifier = Modifier.size(14.dp))
                        }
                        Text("$qty", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .background(GreenLight, CardShape)
                                .border(1.dp, Ink, CardShape)
                                .clickable(enabled = qty < max) { onSetQuantity((qty + 1).coerceAtMost(max)) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Add, "Tăng", tint = Ink, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            SelectionType.TEXT_INPUT -> {
                CommissionField(
                    value = selection?.text.orEmpty(),
                    onChange = onSetText,
                    label = "Nhập ${rule.configName.lowercase()}"
                )
            }
        }
    }
}

@Composable
private fun OptionPill(
    option: PricingOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(if (selected) GreenLight else Color.White, CardShape)
            .border(if (selected) 1.5.dp else 1.dp, Ink, CardShape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = option.optionLabel,
            color = Ink,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        OptionModifierLabel(option)?.let { modText ->
            Text(
                text = modText,
                color = Ink.copy(alpha = 0.78f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun OptionModifierLabel(option: PricingOption): String? = when (option.modifierType) {
    ModifierType.FLAT_ADD -> if (option.basePrice == 0L) null else "+${formatVndAmount(option.basePrice)}"
    ModifierType.BASE_PERCENT -> if (option.basePrice == 0L) null else "+${option.basePrice}% cơ bản"
    ModifierType.SUBTOTAL_PERCENT -> if (option.basePrice == 0L) null else "+${option.basePrice}% tạm tính"
}
