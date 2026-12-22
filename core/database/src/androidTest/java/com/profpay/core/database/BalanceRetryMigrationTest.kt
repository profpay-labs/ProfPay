package com.profpay.core.database

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.entities.wallet.BalanceRefresh
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class BalanceRetryMigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @get:Rule
    val migrations = MigrationTestHelper(instrumentation, AppDatabase::class.java)

    @Test
    fun existingBalanceRequestsKeepTheirIdAndAreReadyAfterUpgrade(): Unit = runBlocking {
        val name = "balance-retry-upgrade-${UUID.randomUUID()}"

        try {
            migrations.createDatabase(name, 11).use { sql ->
                sql.execSQL("INSERT INTO balance_refresh (owner, address, token, id) VALUES ('wallet', 'address', 'TRX', 42)")
            }
            migrations.runMigrationsAndValidate(
                name, 15, true, BALANCE_RETRY_MIGRATION, AUTOMATIC_AML_RETRY_MIGRATION, AML_PAYMENT_IDENTITY_MIGRATION, AUTOMATIC_AML_HISTORY_MIGRATION,
            ).close()

            val db = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
            try {
                val queue = db.getWalletSyncDao()
                assertEquals(BalanceRefresh("wallet", "address", "TRX", id = 42), queue.pending("wallet").single())

                queue.deferBalanceRequest("wallet", "address", "TRX", retryAt = 60_000)
                assertFalse(queue.isReady(42, 59_999))
                assertEquals(60_000L, queue.pending("wallet").single().retryAt)
            } finally {
                db.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
