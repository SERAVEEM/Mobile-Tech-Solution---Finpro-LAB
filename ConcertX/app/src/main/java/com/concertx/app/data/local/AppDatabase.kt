package com.concertx.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.concertx.app.data.local.dao.ConcertDao
import com.concertx.app.data.local.dao.TransactionDao
import com.concertx.app.data.local.dao.UserDao
import com.concertx.app.data.local.entity.ConcertEntity
import com.concertx.app.data.local.entity.TransactionEntity
import com.concertx.app.data.local.entity.UserEntity

/**
 * Room database definition for ConcertX (`Users`, `Concerts`, and `Transaction`).
 */
@Database(
    entities = [UserEntity::class, ConcertEntity::class, TransactionEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    /** Returns the [UserDao] for user account persistence. */
    abstract fun userDao(): UserDao

    /** Returns the [ConcertDao] for concert catalog persistence. */
    abstract fun concertDao(): ConcertDao

    /** Returns the [TransactionDao] for ticket purchase persistence. */
    abstract fun transactionDao(): TransactionDao

    companion object {
        private const val DATABASE_NAME = "concertx.db"

        @Volatile
        private var instance: AppDatabase? = null

        /**
         * Returns the thread-safe singleton [AppDatabase] instance.
         */
        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                ).build().also { instance = it }
            }
        }
    }
}
