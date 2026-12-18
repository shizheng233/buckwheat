package com.danilkinkin.buckwheat.sms

import android.app.Notification
import android.app.Person
import android.content.Context
import androidx.lifecycle.asFlow
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.danilkinkin.buckwheat.budgetDataStore
import com.danilkinkin.buckwheat.di.DatabaseModule
import com.danilkinkin.buckwheat.di.FakeGetCurrentDateUseCase
import com.danilkinkin.buckwheat.di.SettingsRepository
import com.danilkinkin.buckwheat.di.SpendsRepository
import com.danilkinkin.buckwheat.settingsDataStore
import com.danilkinkin.buckwheat.util.toDate
import com.danilkinkin.buckwheat.util.toLocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsAccountingTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun usesLatestIncomingMessageOnlyAndSkipsReplies() {
        val user = Person.Builder().setName("Me").build()
        val bank = Person.Builder().setName("Bank").build()
        val style = Notification.MessagingStyle(user)
            .addMessage("Paid 20", 1, bank)
            .addMessage("Paid 15", 2, bank)
        val builder = Notification.Builder(context, SMS_CHANNEL).setStyle(style)
        assertEquals(SmsMessage("Paid 15", 2, "Bank"), builder.build().latestSms(100))
        style.addMessage("Paid 10", 3, null as Person?)
        assertNull(builder.build().latestSms(100))
    }

    @Test
    fun prefersExpandedBodyOverTruncatedText() {
        val builder = Notification.Builder(context, SMS_CHANNEL)
            .setContentTitle("Bank")
            .setContentText("Paid…")
            .setWhen(42)
            .setStyle(Notification.BigTextStyle().bigText("Paid 12.34"))
        assertEquals(SmsMessage("Paid 12.34", 42, "Bank"), builder.build().latestSms(100))
    }

    @Test
    fun savesRulesInOrderAndDisablesAfterLastDeletion() = runBlocking {
        val before = context.settingsDataStore.data.first()
        try {
            val settings = SettingsRepository(context)
            settings.smsSettings.first().expressions.forEach { settings.updateSmsRule(it, null) }
            settings.updateSmsRule(null, "Paid (.+)")
            settings.updateSmsRule(null, "Spent (.+)")
            settings.enableSms(true)
            settings.updateSmsRule("Paid (.+)", """Paid (\d+)""")
            val saved = SettingsRepository(context).smsSettings.first()
            assertEquals(listOf("""Paid (\d+)""", "Spent (.+)"), saved.expressions)
            assertTrue(saved.enabledSince != null)
            saved.expressions.forEach { settings.updateSmsRule(it, null) }
            assertEquals(SmsSettings(), settings.smsSettings.first())
        } finally {
            context.settingsDataStore.updateData { before }
        }
    }

    @Test
    fun booksOnceAcrossConcurrentUpdatesAndPreservesTodaysSpendingAtRollover() = runBlocking {
        val before = context.budgetDataStore.data.first()
        val db = Room.inMemoryDatabaseBuilder(context, DatabaseModule::class.java).build()
        try {
            val clock = FakeGetCurrentDateUseCase()
            val repository = SpendsRepository(context, db.transactionDao(), clock)
            val today = clock.value.toLocalDate()
            repository.setBudget(300.toBigDecimal(), today.plusDays(2).toDate())
            val expense = SmsExpense("10.50".toBigDecimal(), "Coffee")
            val results = List(3) { async { repository.addSmsExpense(expense, "same-message") } }.awaitAll()
            assertEquals(1, results.count { it })
            assertEquals("Coffee", repository.getAllSpends().asFlow().first().single().comment)

            clock.value = today.plusDays(1).toDate()
            assertTrue(repository.addSmsExpense(expense, "next-message"))
            assertEquals("279.00".toBigDecimal(), repository.howMuchBudgetRest())
            val daily = repository.whatBudgetForDay(applyTodaySpends = true)
            assertEquals("144.75".toBigDecimal(), daily)
            repository.setDailyBudget(daily)
            assertEquals(expense.amount, repository.getSpent().first())
            assertEquals(expense.amount, repository.getSpentFromDailyBudget().first())
            repository.finishBudget(clock.value)
            assertFalse(repository.addSmsExpense(expense, "after-finish"))
            assertEquals(2, repository.getAllSpends().asFlow().first().size)
        } finally {
            db.close()
            context.budgetDataStore.updateData { before }
        }
    }
}
