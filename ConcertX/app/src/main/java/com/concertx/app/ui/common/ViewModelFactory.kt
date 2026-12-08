package com.concertx.app.ui.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.concertx.app.di.AppContainer
import com.concertx.app.ui.auth.LoginViewModel
import com.concertx.app.ui.auth.OtpViewModel
import com.concertx.app.ui.auth.RegisterViewModel
import com.concertx.app.ui.detail.ConcertDetailViewModel
import com.concertx.app.ui.home.HomeViewModel
import com.concertx.app.ui.profile.ProfileViewModel
import com.concertx.app.ui.search.SearchViewModel
import com.concertx.app.ui.transaction.TransactionViewModel

/**
 * Factory creating ConcertX ViewModels wired with dependencies from [appContainer].
 */
class ViewModelFactory(private val appContainer: AppContainer) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(LoginViewModel::class.java) ->
            LoginViewModel(appContainer.authRepository) as T
        modelClass.isAssignableFrom(RegisterViewModel::class.java) ->
            RegisterViewModel(appContainer.authRepository) as T
        modelClass.isAssignableFrom(OtpViewModel::class.java) ->
            OtpViewModel(appContainer.authRepository) as T
        modelClass.isAssignableFrom(HomeViewModel::class.java) ->
            HomeViewModel(appContainer.concertRepository, appContainer.authRepository) as T
        modelClass.isAssignableFrom(TransactionViewModel::class.java) ->
            TransactionViewModel(appContainer.transactionRepository, appContainer.authRepository) as T
        modelClass.isAssignableFrom(ProfileViewModel::class.java) ->
            ProfileViewModel(appContainer.authRepository) as T
        modelClass.isAssignableFrom(ConcertDetailViewModel::class.java) ->
            ConcertDetailViewModel(
                appContainer.concertRepository,
                appContainer.transactionRepository,
                appContainer.authRepository
            ) as T
        modelClass.isAssignableFrom(SearchViewModel::class.java) ->
            SearchViewModel(appContainer.concertRepository) as T
        else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
