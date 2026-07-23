package com.marcolminc.creditopsv2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.util.Locale

@Composable
fun RepaymentReceiptPreviewCard(receipt: RepaymentReceiptDto) {
    val context = LocalContext.current
    val payment = receipt.repayment
    val customer = receipt.customer
    val loan = receipt.loan

    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("CreditOps payment receipt", fontWeight = FontWeight.ExtraBold, color = Color.Black)
                    Text(
                        listOfNotNull(receipt.branch?.name, receipt.region?.name).joinToString(" • ").ifBlank { "Official customer receipt" },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.DarkGray
                    )
                }
            }

            HorizontalDivider(color = Color.LightGray)

            Text(
                receipt.receiptNumber ?: "Receipt pending",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = Color.Black
            )
            Text(
                receiptDateTime(payment?.collectedAt ?: receipt.issuedAt),
                style = MaterialTheme.typography.bodySmall,
                color = Color.DarkGray
            )

            ReceiptPreviewRow("Customer", customer?.name ?: "Customer #${customer?.id ?: "-"}")
            customer?.phone?.takeIf { it.isNotBlank() }?.let { ReceiptPreviewRow("Phone", it) }
            ReceiptPreviewRow("Loan", "#${loan?.id ?: payment?.id ?: "-"}")
            ReceiptPreviewRow("Payment method", receiptPaymentMethod(payment?.method))
            payment?.reference?.takeIf { it.isNotBlank() }?.let { ReceiptPreviewRow("Reference", it) }

            HorizontalDivider(color = Color.LightGray)

            ReceiptPreviewAmountRow("Amount paid", payment?.amountPaid)
            ReceiptPreviewAmountRow("Total paid to date", loan?.totalPaidToDate)
            ReceiptPreviewAmountRow("Outstanding balance", loan?.outstandingBalance)

            HorizontalDivider(color = Color.LightGray)

            ReceiptPreviewRow("Collected by", receipt.collector?.name ?: "Field Officer")
            ReceiptPreviewRow(
                "Branch",
                listOfNotNull(receipt.branch?.name, receipt.branch?.code).joinToString(" • ").ifBlank { "-" }
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            "Verification code",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            receipt.verificationCode ?: "Unavailable",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { RepaymentReceiptPrinter.print(context, receipt) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Print, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Print / Save PDF")
            }

            OutlinedButton(
                onClick = { BluetoothReceiptTransferLauncher.openSend(receipt) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Bluetooth, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Send via Bluetooth")
            }
        }
    }
}

@Composable
fun RepaymentReceiptLoadingCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Text("Loading official receipt…", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun RepaymentReceiptErrorCard(message: String, onRetry: (() -> Unit)?) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    message,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            if (onRetry != null) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = onRetry, modifier = Modifier.align(Alignment.End)) {
                    Text("Retry receipt")
                }
            }
        }
    }
}

@Composable
private fun ReceiptPreviewRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Color.DarkGray)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Color.Black)
    }
}

@Composable
private fun ReceiptPreviewAmountRow(label: String, amount: Double?) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), color = Color.DarkGray)
        Text(receiptMoney(amount), fontWeight = FontWeight.ExtraBold, color = Color.Black)
    }
}

private fun receiptMoney(amount: Double?): String = "TZS " + NumberFormat
    .getNumberInstance(Locale.US)
    .apply { maximumFractionDigits = 0 }
    .format(amount ?: 0.0)

private fun receiptPaymentMethod(method: String?): String = when (method?.lowercase()) {
    "mobile_money" -> "Mobile money"
    "bank" -> "Bank"
    else -> "Cash"
}

private fun receiptDateTime(value: String?): String {
    if (value.isNullOrBlank()) return "Date unavailable"
    val date = value.substringBefore('T').split('-')
    val time = value.substringAfter('T', "").take(5)
    val day = if (date.size == 3) "${date[2]}/${date[1]}/${date[0]}" else value.substringBefore('T')
    return if (time.isBlank()) day else "$day • $time"
}
