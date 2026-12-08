package com.concertx.app.di

import android.content.Context
import com.concertx.app.data.local.AppDatabase
import com.concertx.app.data.otp.OtpManager
import com.concertx.app.data.otp.SmsOtpService
import com.concertx.app.data.remote.VolleyConcertService
import com.concertx.app.data.repository.AuthRepository
import com.concertx.app.data.repository.ConcertRepository
import com.concertx.app.data.repository.RoomTransactionRunner
import com.concertx.app.data.repository.TransactionRepository
import com.concertx.app.data.session.SessionManager

/**
 * Manual dependency injection container holding application-scoped singleton instances.
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val database: AppDatabase by lazy {
        AppDatabase.getInstance(appContext)
    }

    val sessionManager: SessionManager by lazy {
        SessionManager(appContext)
    }

    val otpManager: OtpManager by lazy {
        OtpManager()
    }

    val smsOtpService: SmsOtpService by lazy {
        SmsOtpService(appContext)
    }

    val volleyConcertService: VolleyConcertService by lazy {
        VolleyConcertService(appContext)
    }

    val transactionRunner: RoomTransactionRunner by lazy {
        RoomTransactionRunner(database)
    }

    val authRepository: AuthRepository by lazy {
        AuthRepository(
            userDao = database.userDao(),
            sessionStore = sessionManager,
            otpManager = otpManager,
            otpDispatcher = smsOtpService
        )
    }

    val concertRepository: ConcertRepository by lazy {
        ConcertRepository(
            concertDao = database.concertDao(),
            remoteDataSource = volleyConcertService
        )
    }

    val transactionRepository: TransactionRepository by lazy {
        TransactionRepository(
            transactionDao = database.transactionDao(),
            concertDao = database.concertDao(),
            transactionRunner = transactionRunner
        )
    }
}
