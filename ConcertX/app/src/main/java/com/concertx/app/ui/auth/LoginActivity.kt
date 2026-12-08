package com.concertx.app.ui.auth

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.concertx.app.ConcertXApplication
import com.concertx.app.R
import com.concertx.app.databinding.ActivityLoginBinding
import com.concertx.app.ui.common.EdgeToEdgeHelper
import com.concertx.app.ui.common.ViewModelFactory
import com.concertx.app.ui.main.MainActivity
import com.concertx.app.util.AppResult

/**
 * Entry login screen handling SMS permission prompt, credential submission, and OTP navigation.
 */
class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding

    private val viewModel: LoginViewModel by viewModels {
        ViewModelFactory((application as ConcertXApplication).appContainer)
    }

    private val requestSmsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        submitLogin()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (viewModel.isLoggedIn()) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }

        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.enableDarkStageEdgeToEdge(this)
        EdgeToEdgeHelper.applyStatusBarTopInset(binding.headerContainer)
        EdgeToEdgeHelper.applyNavBarBottomInset(binding.formSheet)

        setupListeners()
        observeViewModel()
    }

    private fun setupListeners() {
        binding.btnLogin.setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                submitLogin()
            } else {
                requestSmsPermissionLauncher.launch(Manifest.permission.SEND_SMS)
            }
        }

        binding.tvRegister.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }
    }

    private fun submitLogin() {
        viewModel.login(
            username = binding.etUsername.text.toString(),
            password = binding.etPassword.text.toString()
        )
    }

    private fun observeViewModel() {
        viewModel.isLoading.observe(this) { isLoading ->
            binding.btnLogin.isEnabled = !isLoading
        }

        viewModel.loginResult.observe(this) { event ->
            val result = event.getContentIfNotHandled() ?: return@observe
            when (result) {
                is AppResult.Success -> {
                    val dispatch = result.data.dispatchResult
                    if (!dispatch.sentViaSmsManager) {
                        Toast.makeText(
                            this,
                            getString(R.string.debug_otp_toast, dispatch.debugOtpCode),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    startActivity(Intent(this, OtpActivity::class.java))
                }
                is AppResult.Error -> {
                    Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
