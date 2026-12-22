package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.util.SupportConstants
import com.example.util.UpiQrGenerator

private val PRESET_AMOUNTS = listOf(10, 20, 50, 100, 200, 500)

private data class UpiAppOption(
    val label: String,
    val packageName: String,
    val testTag: String
)

private val UPI_APPS = listOf(
    UpiAppOption("Google Pay", "com.google.android.apps.nbu.paisa.user", "upi_app_gpay"),
    UpiAppOption("PhonePe", "com.phonepe.app", "upi_app_phonepe"),
    UpiAppOption("Paytm", "net.one97.paytm", "upi_app_paytm"),
    UpiAppOption("BHIM", "in.org.npci.upiapp", "upi_app_bhim")
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UpiSupportSheet(
    isDark: Boolean,
    reduceTransparency: Boolean,
    onOpenBuyMeCoffeeWeb: () -> Unit,
    onShowMessage: (String, MessageType) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colorScheme = MaterialTheme.colorScheme
    val containerColor = if (reduceTransparency) {
        colorScheme.surfaceContainerHigh
    } else {
        colorScheme.surfaceContainerLow
    }

    var selectedAmount by remember { mutableDoubleStateOf(50.0) }
    var customAmountText by remember { mutableStateOf("") }
    var amountError by remember { mutableStateOf<String?>(null) }
    var prefillAmount by remember { mutableStateOf(false) }
    var showThankYou by remember { mutableStateOf(false) }

    val formattedAmount = remember(selectedAmount) {
        if (selectedAmount % 1.0 == 0.0) selectedAmount.toInt().toString()
        else String.format(java.util.Locale.US, "%.2f", selectedAmount)
    }

    val upiUri = remember(selectedAmount, prefillAmount) {
        UpiQrGenerator.buildUpiUri(
            upiId = SupportConstants.SUPPORT_UPI_ID,
            payeeName = SupportConstants.SUPPORT_UPI_NAME,
            amount = selectedAmount,
            includeAmount = prefillAmount
        )
    }

    val qrBitmap = remember(upiUri) {
        runCatching {
            UpiQrGenerator.generateBitmap(
                content = upiUri,
                sizePx = 480,
                quietZone = 4
            ).asImageBitmap()
        }.getOrNull()
    }

    val coffeeAccent = if (isDark) Color(0xFFFFCC80) else Color(0xFFB54708)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = containerColor,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(coffeeAccent.copy(alpha = if (isDark) 0.20f else 0.14f))
                        .border(1.dp, coffeeAccent.copy(alpha = 0.35f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Coffee,
                        contentDescription = null,
                        tint = coffeeAccent,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Buy me a coffee",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface
                    )
                    Text(
                        text = "Voluntary support via UPI • Zero ads & free forever",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }

            // Most reliable: Copy UPI ID card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colorScheme.primaryContainer.copy(alpha = if (isDark) 0.55f else 0.72f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        colorScheme.primary.copy(alpha = 0.32f),
                        RoundedCornerShape(18.dp)
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "OFFICIAL UPI ID • MOST RELIABLE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = SupportConstants.SUPPORT_UPI_ID,
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface
                        )
                        Text(
                            text = SupportConstants.SUPPORT_UPI_NAME,
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = {
                            copyUpiIdToClipboard(context, SupportConstants.SUPPORT_UPI_ID)
                            onShowMessage(
                                "UPI ID copied — paste in your UPI app to pay ₹$formattedAmount.",
                                MessageType.INFO
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("upi_copy_id_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "Copy UPI ID",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy")
                    }
                }
            }

            // Honest compatibility tip
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colorScheme.secondaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Text(
                        text = "Some UPI apps (like super.money, GPay, or PhonePe) decline direct app links or pre-filled amounts to personal UPI IDs. Copying the UPI ID and paying inside your app is the most reliable option.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }

            // QR Code preview
            if (qrBitmap != null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.White)
                            .border(1.dp, colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                            .padding(10.dp)
                    ) {
                        Image(
                            bitmap = qrBitmap,
                            contentDescription = "UPI QR code for ${SupportConstants.SUPPORT_UPI_ID}",
                            modifier = Modifier.size(176.dp)
                        )
                    }
                    Text(
                        text = if (prefillAmount) {
                            "₹$formattedAmount • Pre-filled in QR & link"
                        } else {
                            "Suggested: ₹$formattedAmount • Enter in your UPI app"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.primary,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Preset amount chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Choose a suggested amount (INR)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PRESET_AMOUNTS.forEach { preset ->
                        val isSelected = customAmountText.isBlank() && selectedAmount == preset.toDouble()
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedAmount = preset.toDouble()
                                customAmountText = ""
                                amountError = null
                            },
                            label = { Text("₹$preset", fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colorScheme.primaryContainer,
                                selectedLabelColor = colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("upi_amount_$preset")
                        )
                    }
                }

                OutlinedTextField(
                    value = customAmountText,
                    onValueChange = { raw ->
                        customAmountText = raw
                        if (raw.isBlank()) {
                            amountError = null
                            return@OutlinedTextField
                        }
                        val parsed = raw.trim().toDoubleOrNull()
                        if (parsed == null || parsed < 1.0 || parsed > 100000.0) {
                            amountError = "Enter an amount between ₹1 and ₹1,00,000."
                        } else {
                            amountError = null
                            selectedAmount = kotlin.math.round(parsed * 100.0) / 100.0
                        }
                    },
                    label = { Text("Custom amount (₹)") },
                    singleLine = true,
                    isError = amountError != null,
                    supportingText = amountError?.let { msg -> { Text(msg) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upi_custom_amount_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { prefillAmount = !prefillAmount }
                        .padding(horizontal = 4.dp)
                        .testTag("upi_prefill_toggle"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = prefillAmount,
                        onCheckedChange = { prefillAmount = it }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pre-fill amount in QR & app link",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = colorScheme.onSurface
                        )
                        Text(
                            text = "Leave off if your UPI app declines the payment.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Launch UPI apps
            OutlinedButton(
                onClick = {
                    launchUpiIntent(
                        context = context,
                        upiUri = upiUri,
                        packageName = null,
                        onFallbackCopied = {
                            onShowMessage(
                                "No UPI app found. Copied ${SupportConstants.SUPPORT_UPI_ID}.",
                                MessageType.INFO
                            )
                        }
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("upi_open_any_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Payments,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Open Any UPI App")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UPI_APPS.take(2).forEach { app ->
                    OutlinedButton(
                        onClick = {
                            launchUpiIntent(
                                context = context,
                                upiUri = upiUri,
                                packageName = app.packageName,
                                onFallbackCopied = {
                                    onShowMessage(
                                        "${app.label} not found. Copied ${SupportConstants.SUPPORT_UPI_ID}.",
                                        MessageType.INFO
                                    )
                                }
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag(app.testTag)
                    ) {
                        Text(app.label, maxLines = 1)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UPI_APPS.drop(2).forEach { app ->
                    OutlinedButton(
                        onClick = {
                            launchUpiIntent(
                                context = context,
                                upiUri = upiUri,
                                packageName = app.packageName,
                                onFallbackCopied = {
                                    onShowMessage(
                                        "${app.label} not found. Copied ${SupportConstants.SUPPORT_UPI_ID}.",
                                        MessageType.INFO
                                    )
                                }
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag(app.testTag)
                    ) {
                        Text(app.label, maxLines = 1)
                    }
                }
            }

            HorizontalDivider(color = colorScheme.outlineVariant)

            // Secondary web Buy Me a Coffee option
            TextButton(
                onClick = {
                    onDismiss()
                    onOpenBuyMeCoffeeWeb()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("upi_web_coffee_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Coffee,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Buy Me a Coffee (Web / Card)")
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
            }

            // Honest confirmation handling
            OutlinedButton(
                onClick = { showThankYou = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("upi_confirm_done_button")
            ) {
                Text("I completed a voluntary contribution")
            }

            AnimatedVisibility(visible = showThankYou) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colorScheme.tertiaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = colorScheme.tertiary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Thank you for supporting Dakhale! Please keep your UPI app receipt—Dakhale works offline and cannot verify payment status automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
        }
    }
}

private fun copyUpiIdToClipboard(context: Context, upiId: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("Dakhale UPI ID", upiId))
}

private fun launchUpiIntent(
    context: Context,
    upiUri: String,
    packageName: String?,
    onFallbackCopied: () -> Unit
) {
    val uri = Uri.parse(upiUri)
    if (packageName != null) {
        val targeted = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage(packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(targeted)
            return
        } catch (_: ActivityNotFoundException) {
            // Fall through to generic chooser
        } catch (_: Exception) {
            // Fall through to generic chooser
        }
    }
    val generic = Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(Intent.createChooser(generic, "Pay with UPI"))
    } catch (_: Exception) {
        copyUpiIdToClipboard(context, SupportConstants.SUPPORT_UPI_ID)
        onFallbackCopied()
    }
}
