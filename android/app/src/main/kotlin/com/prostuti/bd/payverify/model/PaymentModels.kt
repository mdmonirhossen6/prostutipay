package com.prostuti.bd.payverify.model

enum class PaymentProvider {
    BKASH,
    NAGAD,
    UNKNOWN
}

data class ParsedPayment(
    val trxId: String,
    val provider: PaymentProvider,
    val amountTk: Double,
    val senderNumber: String?,
    val smsTimeMillis: Long?
) {
    fun toChannelMap(): Map<String, Any?> = mapOf(
        "trxId" to trxId,
        "provider" to provider.name,
        "amountTk" to amountTk,
        "senderNumber" to senderNumber,
        "smsTimeMillis" to smsTimeMillis
    )
}

data class PaymentRecord(
    val id: Long = 0L,
    val trxId: String,
    val provider: PaymentProvider,
    val amountTk: Double,
    val senderNumber: String?,
    val smsTimeMillis: Long?,
    val receivedAtMillis: Long,
    val rawBody: String,
    val senderAddress: String,
    val synced: Int = 0
) {
    fun toChannelMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "trxId" to trxId,
        "provider" to provider.name,
        "amountTk" to amountTk,
        "senderNumber" to senderNumber,
        "smsTimeMillis" to smsTimeMillis,
        "receivedAtMillis" to receivedAtMillis,
        "rawBody" to rawBody,
        "senderAddress" to senderAddress,
        "synced" to synced
    )
}
