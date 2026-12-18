package com.danilkinkin.buckwheat.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmsExpenseTest {
    private val payment = """(?:消费|支付)([0-9,.]+)元(?:，商户：(.+))?"""
    private val rule = requireNotNull(SmsRule.compile(payment))

    @Test
    fun capturesOnlyAmountAndOptionalTag() {
        assertEquals(
            SmsExpense("1234.50".toBigDecimal(), "面包店"),
            rule.match("尾号1234，消费1,234.50元，商户：面包店  "),
        )
        assertEquals(SmsExpense(10.toBigDecimal(), ""), rule.match("支付10元，余额1234.56元"))
        assertNull(rule.match("收入500元，余额1234.56元"))
    }

    @Test
    fun capturesMerchantBeforeAmountAndIgnoresBalance() {
        val icbc = requireNotNull(SmsRule.compile(
            """支出[(（]消费(?:网银在线-)?(?P<comment>.+?)[)）]\s*(?P<amount>[0-9,.]+)元"""
        ))
        val text = "尾号0000卡12月17日21:35支出(消费网银在线-优尼特（Riunite）葡萄酒京…)50.88元，余额0000.00元。【工商银行】"
        assertEquals(SmsExpense("50.88".toBigDecimal(), "优尼特（Riunite）葡萄酒京…"), icbc.match(text))
        assertNull(icbc.match("尾号0000卡退款50.88元，余额100.00元。【工商银行】"))
    }

    @Test
    fun preauthorizationRequiresItsOwnRule() {
        val text = "您的借记卡0000于1210发生预授权交易，已冻结3.34人民币，具体以后续实际扣款为准。【中国银行】"
        assertNull(rule.match(text))
        val hold = requireNotNull(SmsRule.compile(
            """发生(?P<comment>预授权交易)[，,]已冻结(?P<amount>[0-9,.]+)人民币"""
        ))
        assertEquals(SmsExpense("3.34".toBigDecimal(), "预授权交易"), hold.match(text))
    }

    @Test
    fun namedGroupsIgnoreUnrelatedNumbers() {
        val amountOnly = requireNotNull(SmsRule.compile("""尾号(\d+)支出(?P<amount>[\d.]+)元"""))
        assertEquals(SmsExpense("10.20".toBigDecimal(), ""), amountOnly.match("尾号1234支出10.20元"))
        assertNull(SmsRule.compile("(?P<comment>.+)"))
    }

    @Test
    fun rejectsInvalidAndNonPositiveAmounts() {
        val anyAmount = requireNotNull(SmsRule.compile("(.+)"))
        listOf("0", "0.00", "-12", "1.234", "1,23", "1,,234", "1e7", "12.", "￥12").forEach {
            assertNull(it, anyAmount.match(it))
        }
    }

    @Test
    fun rejectsInvalidExpressionsOrMissingCaptureGroup() {
        listOf("", "(", "[", "(?:abc)", "(.+)\n(.+)", "a".repeat(513) + "(1)").forEach {
            assertNull(it, SmsRule.compile(it))
        }
    }

    @Test
    fun disabledAndOldNotificationsAreSkipped() {
        val message = SmsMessage("支付10元", 10, "银行")
        assertNull(SmsSettings(listOf(payment)).match(message))
        assertNull(SmsSettings(listOf(payment), 11).match(message))
    }

    @Test
    fun usesFirstValidRuleOnly() {
        val message = SmsMessage("消费10元，商户：超市，余额100元", 10, "银行")
        val settings = SmsSettings(listOf("(", "消费(10元)", "消费([0-9]+)元", payment, "余额([0-9]+)"), 1)
        assertEquals(SmsExpense(10.toBigDecimal(), ""), settings.match(message))
    }

    @Test
    fun identifiesRepeatsButNotSeparateIdenticalPurchases() {
        val message = SmsMessage("支付10元", 10, "银行")
        assertEquals(message.fingerprint(), message.copy().fingerprint())
        assertNotEquals(message.fingerprint(), message.copy(timestamp = 11).fingerprint())
        assertNotEquals(message.fingerprint(), message.copy(sender = "银行2").fingerprint())
    }
}
