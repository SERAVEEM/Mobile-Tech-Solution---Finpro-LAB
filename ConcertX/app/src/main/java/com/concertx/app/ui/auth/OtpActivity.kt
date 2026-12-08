package com.concertx.app.ui.auth

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.concertx.app.ConcertXApplication
import com.concertx.app.R
import com.concertx.app.databinding.ActivityOtpBinding
import com.concertx.app.ui.common.EdgeToEdgeHelper
import com.concertx.app.ui.common.ViewModelFactory
import com.concertx.app.ui.main.MainActivity
import com.concertx.app.util.AppResult

/**
 * Two-factor OTP verification screen with live resend cooldown ticker and attempt limits.
 */
class OtpActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOtpBinding

    private val viewModel: OtpViewModel by viewModels {
        ViewModelFactory((application as ConcertXApplication).appContainer)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOtpBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.enableDarkStageEdgeToEdge(this)
        EdgeToEdgeHelper.applyStatusBarTopInset(binding.headerContainer)
        EdgeToEdgeHelper.applyNavBarBottomInset(binding.formSheet)

        val pendingPhone = viewModel.getPendingPhoneNumber()
        binding.tvOtpInstruction.text = if (!pendingPhone.isNullOrBlank()) {
            getString(R.string.otp_sent_to, pendingPhone)
        } else {
            getString(R.string.otp_instruction)
        }

        setupListeners()
        observeViewModel()
        viewModel.startCooldownTicker()
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.btnSubmit.setOnClickListener {
            viewModel.verifyOtp(binding.etOtpCode.text.toString())
        }

        binding.tvResendCode.setOnClickListener {
            if (binding.tvResendCode.isEnabled) {
                viewModel.resendOtp()
            }
        }
    }

    private fun observeViewModel() {
        viewModel.cooldownSeconds.observe(this) {
            updateResendUi()
        }

        viewModel.remainingResendAttempts.observe(this) {
            updateResendUi()
        }

        viewModel.verifyResult.observe(this) { event ->
            val result = event.getContentIfNotHandled() ?: return@observe
            when (result) {
                is AppResult.Success -> {
                    val intent = Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                    startActivity(intent)
                    finish()
                }
                is AppResult.Error -> {
                    Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show()
                }
            }
        }

        viewModel.resendResult.observe(this) { event ->
            val result = event.getContentIfNotHandled() ?: return@observe
            when (result) {
                is AppResult.Success -> {
                    val dispatch = result.data
                    if (!dispatch.sentViaSmsManager) {
                        Toast.makeText(
                            this,
                            getString(R.string.debug_otp_toast, dispatch.debugOtpCode),
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        Toast.makeText(this, R.string.otp_resent, Toast.LENGTH_SHORT).show()
                    }
                }
                is AppResult.Error -> {
                    Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun updateResendUi() {
        val attempts = viewModel.remainingResendAttempts.value ?: 0
        val cooldown = viewModel.cooldownSeconds.value ?: 0
        when {
            attempts <= 0 -> {
                binding.tvResendCode.text = getString(R.string.resend_limit_reached)
                binding.tvResendCode.isEnabled = false
            }
            cooldown > 0 -> {
                binding.tvResendCode.text = getString(R.string.resend_code_cooldown, cooldown)
                binding.tvResendCode.isEnabled = false
            }
            else -> {
                binding.tvResendCode.text = getString(R.string.resend_code_ready, attempts)
                binding.tvResendCode.isEnabled = true
            }
        }
        val resendTextColor = if (binding.tvResendCode.isEnabled) {
            R.color.accent_orange_text
        } else {
            R.color.ink_secondary
        }
        binding.tvResendCode.setTextColor(ContextCompat.getColor(this, resendTextColor))
        binding.tvResendCode.alpha = 1.0f
    }
}
