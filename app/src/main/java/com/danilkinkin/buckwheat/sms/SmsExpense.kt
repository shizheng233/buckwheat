package com.danilkinkin.buckwheat.sms

import com.google.re2j.Pattern
import com.google.re2j.PatternSyntaxException
import java.math.BigDecimal
import java.security.MessageDigest
import java.util.Base64

data class SmsExpense(val amount: BigDecimal, val comment: String)

data class SmsMessage(val body: String, val timestamp: Long, val sender: String) {
    // Notification keys can be reused by a whole conversation. Keep only a digest on disk.
    fun fingerprint(): String {
        val bytes = "$timestamp\u0000$sender\u0000$body".toByteArray()
        return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(bytes))
    }
}

class SmsRule private constructor(
    private val pattern: Pattern,
    private val amountGroup: Int,
    private val commentGroup: Int?,
) {
    companion object {
        private val amountFormat = Regex("""(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3})+)(?:\.[0-9]{1,2})?""")

        fun compile(expression: String): SmsRule? {
            if (expression.isBlank() || expression.length > 512 || expression.any { it == '\n' || it == '\r' }) {
                return null
            }
            return try {
                val pattern = Pattern.compile(expression)
                val groups = pattern.namedGroups()
                if ("amount" in groups || "comment" in groups) {
                    SmsRule(pattern, groups["amount"] ?: return null, groups["comment"])
                } else {
                    if (pattern.groupCount() == 0) return null
                    SmsRule(pattern, 1, 2.takeIf { pattern.groupCount() >= 2 })
                }
            } catch (_: PatternSyntaxException) {
                null
            }
        }
    }

    fun match(body: String): SmsExpense? {
        val matcher = pattern.matcher(body)
        if (!matcher.find()) return null
        val raw = matcher.group(amountGroup)?.trim() ?: return null
        if (!amountFormat.matches(raw)) return null
        val amount = raw.replace(",", "").toBigDecimal()
        if (amount.signum() <= 0) return null
        val comment = commentGroup?.let { matcher.group(it)?.trim() }
        return SmsExpense(amount, comment.orEmpty())
    }
}

data class SmsSettings(val expressions: List<String> = emptyList(), val enabledSince: Long? = null) {
    fun match(message: SmsMessage): SmsExpense? {
        if (enabledSince == null || message.timestamp < enabledSince) return null
        return expressions.firstNotNullOfOrNull { SmsRule.compile(it)?.match(message.body) }
    }
}
