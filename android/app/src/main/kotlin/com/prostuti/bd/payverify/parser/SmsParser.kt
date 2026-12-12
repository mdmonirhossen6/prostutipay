package com.prostuti.bd.payverify.parser

import com.prostuti.bd.payverify.model.ParsedPayment
import com.prostuti.bd.payverify.model.PaymentProvider
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

interface ProviderParser {
    val provider: PaymentProvider
    fun canHandle(senderAddress: String, body: String): Boolean
    fun parse(senderAddress: String, body: String, receivedAtMillis: Long): ParsedPayment?
}

internal object ParserCommon {
    private val OTP_OR_PIN_REGEX = Regex(
        """(?i)\b(?:otp|one[\s-]*time(?:\s+password|\s+pin)?|verification\s+code|verify\s+code|security\s+code|secret\s+code|your\s+pin|do\s+not\s+share\s+(?:this|your)?\s*(?:pin|code|otp))\b"""
    )

    private val NON_INCOMING_REGEX = Regex(
        """(?i)\b(?:cash[\s-]*out|cashed\s+out|you\s+have\s+sent|send\s+money\s+to|money\s+sent|sent\s+(?:tk\.?|bdt|৳)|paid\s+(?:tk\.?|bdt|৳)|payment\s+(?:of\s+(?:tk\.?|bdt|৳)|to\b|successful)|mobile\s+recharge|top[\s-]*up|bill\s+pay|debited|withdrawn)\b"""
    )

    private val INCOMING_SIGNAL_REGEX = Regex(
        """(?i)\b(?:you\s+have\s+received|money\s+received|received\s+(?:tk\.?|bdt|৳|payment|money)|cash[\s-]*in|credited)\b"""
    )

    private val TRX_ID_REGEX = Regex(
        """(?i)\b(?:trx\s*id|txn\s*id|transaction\s*id)\s*:?\s*([A-Za-z0-9]+)\b"""
    )

    private val SENTENCE_AMOUNT_REGEX = Regex(
        """(?i)\b(?:received|cash[\s-]*in|credited)\s+(?:money\s+|payment\s+)?(?:of\s+|by\s+)?(?:tk\.?|bdt|৳)\s*([0-9][0-9,]*(?:\.[0-9]+)?)\b"""
    )

    private val LABELED_AMOUNT_REGEX = Regex(
        """(?i)\bamount\s*:?\s*(?:tk\.?|bdt|৳)?\s*([0-9][0-9,]*(?:\.[0-9]+)?)\b"""
    )

    private val SENDER_NUMBER_REGEX = Regex(
        """(?i)\b(?:from|sender)\s*:?\s*(?:\+?88)?(01[3-9]\d{8})\b"""
    )

    private val DATE_SLASH_REGEX = Regex(
        """\b(\d{2}/\d{2}/\d{4}\s+\d{2}:\d{2}(?::\d{2})?)\b"""
    )

    private val DATE_DASH_REGEX = Regex(
        """\b(\d{2}-\d{2}-\d{4}\s+\d{2}:\d{2}(?::\d{2})?)\b"""
    )

    fun isIncomingPaymentSms(body: String): Boolean {
        val normalized = body.trim()
        if (normalized.isEmpty()) return false
        if (OTP_OR_PIN_REGEX.containsMatchIn(normalized)) return false
        if (NON_INCOMING_REGEX.containsMatchIn(normalized)) return false
        return INCOMING_SIGNAL_REGEX.containsMatchIn(normalized)
    }

    fun extractTrxId(body: String): String? {
        val raw = TRX_ID_REGEX.find(body)?.groupValues?.getOrNull(1)?.trim()
        if (raw.isNullOrEmpty()) return null
        return raw.uppercase(Locale.US)
    }

    fun extractAmount(body: String): Double? {
        val raw = LABELED_AMOUNT_REGEX.find(body)?.groupValues?.getOrNull(1)
            ?: SENTENCE_AMOUNT_REGEX.find(body)?.groupValues?.getOrNull(1)
            ?: return null
        val cleaned = raw.replace(",", "").trim()
        val parsed = cleaned.toDoubleOrNull() ?: return null
        return if (parsed > 0.0) parsed else null
    }

    fun extractSenderNumber(body: String): String? {
        return SENDER_NUMBER_REGEX.find(body)?.groupValues?.getOrNull(1)?.trim()
    }

    fun extractSmsTimeMillis(body: String): Long? {
        val slashMatch = DATE_SLASH_REGEX.find(body)?.groupValues?.getOrNull(1)
        if (slashMatch != null) {
            return parseDate(slashMatch, '/')
        }
        val dashMatch = DATE_DASH_REGEX.find(body)?.groupValues?.getOrNull(1)
        if (dashMatch != null) {
            return parseDate(dashMatch, '-')
        }
        return null
    }

    private fun parseDate(text: String, sep: Char): Long? {
        val normalized = text.replace(Regex("""\s+"""), " ").trim()
        val pattern = if (normalized.count { it == ':' } == 2) {
            "dd${sep}MM${sep}yyyy HH:mm:ss"
        } else {
            "dd${sep}MM${sep}yyyy HH:mm"
        }
        val formatter = SimpleDateFormat(pattern, Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("Asia/Dhaka")
        }
        return try {
            formatter.parse(normalized)?.time
        } catch (_: ParseException) {
            null
        }
    }
}

object BkashParser : ProviderParser {
    override val provider: PaymentProvider = PaymentProvider.BKASH

    private val BKASH_BODY_HINT = Regex(
        """(?i)\byou\s+have\s+received\b[\s\S]*\b(?:trx\s*id|transaction\s*id)\b"""
    )

    override fun canHandle(senderAddress: String, body: String): Boolean {
        if (senderAddress.contains("bkash", ignoreCase = true)) return true
        if (senderAddress.isBlank() && BKASH_BODY_HINT.containsMatchIn(body)) return true
        return false
    }

    override fun parse(senderAddress: String, body: String, receivedAtMillis: Long): ParsedPayment? {
        if (!ParserCommon.isIncomingPaymentSms(body)) return null
        val trxId = ParserCommon.extractTrxId(body) ?: return null
        val amountTk = ParserCommon.extractAmount(body) ?: return null
        return ParsedPayment(
            trxId = trxId,
            provider = PaymentProvider.BKASH,
            amountTk = amountTk,
            senderNumber = ParserCommon.extractSenderNumber(body),
            smsTimeMillis = ParserCommon.extractSmsTimeMillis(body)
        )
    }
}

object NagadParser : ProviderParser {
    override val provider: PaymentProvider = PaymentProvider.NAGAD

    private val NAGAD_BODY_HINT = Regex(
        """(?i)\bmoney\s+received\b[\s\S]*\bamount\s*:?[\s\S]*\b(?:txn\s*id|trx\s*id|transaction\s*id)\b"""
    )

    override fun canHandle(senderAddress: String, body: String): Boolean {
        if (senderAddress.contains("nagad", ignoreCase = true)) return true
        if (senderAddress.isBlank() && NAGAD_BODY_HINT.containsMatchIn(body)) return true
        return false
    }

    override fun parse(senderAddress: String, body: String, receivedAtMillis: Long): ParsedPayment? {
        if (!ParserCommon.isIncomingPaymentSms(body)) return null
        val trxId = ParserCommon.extractTrxId(body) ?: return null
        val amountTk = ParserCommon.extractAmount(body) ?: return null
        return ParsedPayment(
            trxId = trxId,
            provider = PaymentProvider.NAGAD,
            amountTk = amountTk,
            senderNumber = ParserCommon.extractSenderNumber(body),
            smsTimeMillis = ParserCommon.extractSmsTimeMillis(body)
        )
    }
}

object GenericLabelParser : ProviderParser {
    override val provider: PaymentProvider = PaymentProvider.UNKNOWN

    override fun canHandle(senderAddress: String, body: String): Boolean = true

    override fun parse(senderAddress: String, body: String, receivedAtMillis: Long): ParsedPayment? {
        if (!ParserCommon.isIncomingPaymentSms(body)) return null
        val trxId = ParserCommon.extractTrxId(body) ?: return null
        val amountTk = ParserCommon.extractAmount(body) ?: return null
        val inferredProvider = when {
            senderAddress.contains("bkash", ignoreCase = true) -> PaymentProvider.BKASH
            senderAddress.contains("nagad", ignoreCase = true) -> PaymentProvider.NAGAD
            else -> PaymentProvider.UNKNOWN
        }
        return ParsedPayment(
            trxId = trxId,
            provider = inferredProvider,
            amountTk = amountTk,
            senderNumber = ParserCommon.extractSenderNumber(body),
            smsTimeMillis = ParserCommon.extractSmsTimeMillis(body)
        )
    }
}

object SmsParser {
    val parsers: List<ProviderParser> = listOf(
        BkashParser,
        NagadParser,
        GenericLabelParser
    )

    fun parse(senderAddress: String, body: String, receivedAtMillis: Long): ParsedPayment? {
        val cleanBody = body.trim()
        if (cleanBody.isEmpty()) return null
        for (parser in parsers) {
            if (parser.canHandle(senderAddress, cleanBody)) {
                val parsed = parser.parse(senderAddress, cleanBody, receivedAtMillis)
                if (parsed != null) return parsed
            }
        }
        return null
    }
}
