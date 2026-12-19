package id.kasaku.app.ui.draft

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kasaku.app.core.money.Rupiah
import id.kasaku.app.domain.model.BookKind
import id.kasaku.app.domain.model.TxSource
import id.kasaku.app.ingest.ai.ImageHint
import id.kasaku.app.ui.components.CategoryGlyph
import id.kasaku.app.ui.components.IndonesianFormatters
import id.kasaku.app.ui.components.MemphisButton
import id.kasaku.app.ui.components.MemphisCard
import id.kasaku.app.ui.components.MemphisIcon
import id.kasaku.app.ui.components.MemphisMotionSpecs
import id.kasaku.app.ui.components.MemphisVectorIcon
import id.kasaku.app.ui.components.memphisDestructiveInk
import id.kasaku.app.ui.components.rememberReducedMotion
import id.kasaku.app.ui.theme.MemphisTheme
import java.io.File

@Composable
fun DraftInboxScreen(
    onBack: () -> Unit,
    onEditTx: (String) -> Unit,
    onAddManual: () -> Unit = {},
    onOpenReviewImport: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: DraftInboxViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            viewModel.extractImages(listOf(uri), ImageHint.RECEIPT, onOpenReviewImport)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.extractImages(uris, ImageHint.BANK_MUTATION, onOpenReviewImport)
        }
    }

    DraftInboxContent(
        uiState = uiState,
        onBack = onBack,
        onTakePhoto = {
            val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val file = File(dir, "receipt_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        },
        onPickScreenshots = {
            galleryLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        },
        onAddManual = onAddManual,
        onConfirmPersonal = { viewModel.confirmDraft(it, BookKind.PERSONAL) },
        onConfirmBusiness = { viewModel.confirmDraft(it, BookKind.BUSINESS) },
        onEditTx = onEditTx,
        onDiscard = viewModel::discardDraft,
        onDismissError = viewModel::clearError,
        modifier = modifier,
    )
}

@Composable
internal fun DraftInboxContent(
    uiState: DraftInboxUiState,
    onBack: () -> Unit,
    onTakePhoto: () -> Unit = {},
    onPickScreenshots: () -> Unit = {},
    onAddManual: () -> Unit = {},
    onConfirmPersonal: (String) -> Unit,
    onConfirmBusiness: (String) -> Unit,
    onEditTx: (String) -> Unit,
    onDiscard: (String) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val reducedMotion = rememberReducedMotion()
    val displayError = when (uiState.errorCode) {
        DraftErrorCode.PERSONAL_BOOK_UNAVAILABLE -> strings.draftErrorBookUnavailable(isBusiness = false)
        DraftErrorCode.BUSINESS_BOOK_UNAVAILABLE -> strings.draftErrorBookUnavailable(isBusiness = true)
        DraftErrorCode.CONFIRM_FAILED -> uiState.errorMessage?.takeIf { it.isNotBlank() } ?: strings.draft.errorConfirmFailed
        DraftErrorCode.DISCARD_FAILED -> uiState.errorMessage?.takeIf { it.isNotBlank() } ?: strings.draft.errorDiscardFailed
        DraftErrorCode.SCAN_FAILED -> uiState.errorMessage?.takeIf { it.isNotBlank() } ?: strings.capture.scanErrorFallback
        null -> uiState.errorMessage
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "draft_topbar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surface)
                        .border(2.dp, colors.border, RoundedCornerShape(14.dp))
                        .semantics {
                            role = Role.Button
                            contentDescription = strings.actionBack
                        }
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    MemphisVectorIcon(
                        icon = MemphisIcon.Back,
                        tint = colors.ink,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.draft.title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = colors.ink,
                    )
                    Text(
                        text = strings.draftPendingSubtitle(uiState.drafts.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.mutedInk,
                    )
                }
            }
        }

        item(key = "draft_quick_capture") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickCaptureTile(
                    label = strings.capture.tilePhotoReceipt,
                    icon = MemphisIcon.Camera,
                    containerColor = colors.yellow,
                    enabled = !uiState.isExtracting,
                    onClick = onTakePhoto,
                    modifier = Modifier.weight(1f),
                )
                QuickCaptureTile(
                    label = strings.capture.tileScreenshot,
                    icon = MemphisIcon.Sales,
                    containerColor = colors.periwinkle,
                    enabled = !uiState.isExtracting,
                    onClick = onPickScreenshots,
                    modifier = Modifier.weight(1f),
                )
                QuickCaptureTile(
                    label = strings.capture.tileManual,
                    icon = MemphisIcon.Add,
                    containerColor = colors.teal,
                    enabled = !uiState.isExtracting,
                    onClick = onAddManual,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item(key = "draft_extracting") {
            AnimatedVisibility(
                visible = uiState.isExtracting,
                enter = if (reducedMotion) fadeIn(tween(90)) else expandVertically(tween(220, easing = MemphisMotionSpecs.EmphasizedDecelerate)) + fadeIn(tween(180)),
                exit = if (reducedMotion) fadeOut(tween(90)) else shrinkVertically(tween(180, easing = MemphisMotionSpecs.EmphasizedAccelerate)) + fadeOut(tween(140)),
            ) {
                MemphisCard(
                    containerColor = colors.yellow,
                    contentColor = colors.onMemphisAccent,
                    cornerRadius = 14.dp,
                    shadowOffset = 2.dp,
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = colors.onMemphisAccent,
                            strokeWidth = 2.5.dp,
                        )
                        Text(
                            text = strings.capture.scanningBanner,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.onMemphisAccent,
                        )
                    }
                }
            }
        }

        if (displayError != null) {
            item(key = "draft_error") {
                MemphisCard(
                    containerColor = colors.coral,
                    contentColor = colors.onMemphisAccent,
                    cornerRadius = 14.dp,
                    shadowOffset = 2.dp,
                    contentPadding = PaddingValues(12.dp),
                    onClick = onDismissError,
                ) {
                    Text(
                        text = displayError,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.onMemphisAccent,
                    )
                }
            }
        }

        if (uiState.drafts.isEmpty()) {
            item(key = "draft_empty") {
                MemphisCard(
                    containerColor = colors.surface,
                    contentColor = colors.ink,
                    accentStripeColor = colors.periwinkle,
                    showDots = true,
                    dotsColor = colors.periwinkle,
                    cornerRadius = 20.dp,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.periwinkle)
                                .border(2.dp, colors.border, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            MemphisVectorIcon(
                                icon = MemphisIcon.Spark,
                                tint = colors.onMemphisAccent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            text = strings.draft.emptyTitle,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = colors.ink,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = strings.draft.emptySubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.mutedInk,
                    )
                }
            }
        } else {
            items(
                items = uiState.drafts,
                key = { it.id },
            ) { draft ->
                Box(modifier = Modifier.animateItem()) {
                    DraftCard(
                        draft = draft,
                        canConfirmPersonal = uiState.canConfirmPersonal,
                        canConfirmBusiness = uiState.canConfirmBusiness,
                        onConfirmPersonal = { onConfirmPersonal(draft.id) },
                        onConfirmBusiness = { onConfirmBusiness(draft.id) },
                        onEdit = { onEditTx(draft.id) },
                        onDiscard = { onDiscard(draft.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickCaptureTile(
    label: String,
    icon: MemphisIcon,
    containerColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MemphisTheme.colors
    MemphisCard(
        containerColor = containerColor,
        contentColor = colors.onMemphisAccent,
        cornerRadius = 16.dp,
        shadowOffset = 3.dp,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
        onClick = if (enabled) onClick else null,
        modifier = modifier.defaultMinSize(minHeight = 76.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MemphisVectorIcon(
                icon = icon,
                tint = colors.onMemphisAccent,
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.onMemphisAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DraftCard(
    draft: DraftItem,
    canConfirmPersonal: Boolean,
    canConfirmBusiness: Boolean,
    onConfirmPersonal: () -> Unit,
    onConfirmBusiness: () -> Unit,
    onEdit: () -> Unit,
    onDiscard: () -> Unit,
) {
    val colors = MemphisTheme.colors
    val strings = MemphisTheme.strings
    val reducedMotion = rememberReducedMotion()
    val destructiveInk = memphisDestructiveInk()
    val sourceLabel = when (draft.source) {
        TxSource.MANUAL -> strings.draft.sourceManual
        TxSource.RECEIPT_PHOTO -> strings.draft.sourceReceiptPhoto
        TxSource.BANK_SCREENSHOT -> strings.draft.sourceBankScreenshot
        TxSource.NOTIFICATION -> strings.draft.sourceNotification
        TxSource.IMPORT -> strings.draft.sourceImport
    }
    val displayTitle = if (draft.hasTitleFallback) strings.draft.defaultTitle else draft.title
    val displayCategory = if (draft.hasCategory) draft.suggestedCategoryName else strings.draft.uncategorized
    val displayDate = if (draft.occurredAtMillis > 0L) {
        IndonesianFormatters.formatShortDateTime(draft.occurredAtMillis, strings.language)
    } else {
        draft.dateLabel
    }

    MemphisCard(
        containerColor = colors.surface,
        contentColor = colors.ink,
        accentStripeColor = colors.periwinkle,
        cornerRadius = 18.dp,
        shadowOffset = 3.dp,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CategoryGlyph(
                iconKey = draft.categoryIconKey,
                colorKey = draft.categoryColorKey,
                size = 40.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.periwinkle)
                        .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = sourceLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = colors.onMemphisAccent,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$displayCategory · $displayDate",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = Rupiah.format(draft.amount),
                style = MemphisTheme.numericTypography.amountCard,
                color = colors.ink,
                maxLines = 1,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MemphisButton(
                onClick = onConfirmPersonal,
                enabled = canConfirmPersonal,
                containerColor = colors.yellow,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = strings.draft.confirmPersonal,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                )
            }

            if (canConfirmBusiness) {
                MemphisButton(
                    onClick = onConfirmBusiness,
                    containerColor = colors.teal,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = strings.draft.confirmBusiness,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceElevated)
                    .border(1.5.dp, colors.border, RoundedCornerShape(12.dp))
                    .semantics { role = Role.Button }
                    .clickable(onClick = onEdit),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = strings.actionEdit,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.ink,
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceElevated)
                    .border(1.5.dp, colors.border, RoundedCornerShape(12.dp))
                    .semantics { role = Role.Button }
                    .clickable(onClick = onDiscard),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MemphisVectorIcon(
                        icon = MemphisIcon.Delete,
                        tint = destructiveInk,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = strings.draft.discard,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = destructiveInk,
                    )
                }
            }
        }
    }
}
