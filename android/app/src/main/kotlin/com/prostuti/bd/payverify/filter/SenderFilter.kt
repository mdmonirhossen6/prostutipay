package com.prostuti.bd.payverify.filter

import android.content.Context
import java.util.Locale

object SenderFilter {
    val DEFAULT_SENDERS: List<String> = listOf("bkash", "nagad", "rocket", "upay", "16216")

    fun matches(senderAddress: String?, allowedSenders: List<String>): Boolean {
        val sender = senderAddress?.trim()
        if (sender.isNullOrEmpty()) return false
        val normalizedSender = sender.lowercase(Locale.US)
        return allowedSenders.any { rawPattern ->
            val pattern = rawPattern.trim().lowercase(Locale.US)
            pattern.isNotEmpty() && normalizedSender.contains(pattern)
        }
    }

    fun normalizeList(senders: List<String>): List<String> {
        val seen = HashSet<String>()
        val result = ArrayList<String>()
        for (raw in senders) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            val key = trimmed.lowercase(Locale.US)
            if (seen.add(key)) {
                result.add(trimmed)
            }
        }
        return result
    }
}

class SenderFilterStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    fun getSenders(): List<String> {
        val raw = prefs.getString(KEY_SENDER_FILTERS, null)
            ?: return SenderFilter.DEFAULT_SENDERS
        val parsed = SenderFilter.normalizeList(raw.split(DELIMITER))
        return parsed.ifEmpty { emptyList() }
    }

    fun setSenders(senders: List<String>): List<String> {
        val normalized = SenderFilter.normalizeList(senders)
        prefs.edit()
            .putString(KEY_SENDER_FILTERS, normalized.joinToString(DELIMITER))
            .apply()
        return normalized
    }

    fun resetToDefault(): List<String> {
        prefs.edit().remove(KEY_SENDER_FILTERS).apply()
        return SenderFilter.DEFAULT_SENDERS
    }

    companion object {
        private const val PREFS_NAME = "prostuti_pay_verifier_prefs"
        private const val KEY_SENDER_FILTERS = "sender_filters"
        private const val DELIMITER = "\n"
    }
}
