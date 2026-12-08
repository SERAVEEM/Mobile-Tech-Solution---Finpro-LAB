package com.concertx.app.ui.profile

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.concertx.app.ConcertXApplication
import com.concertx.app.R
import com.concertx.app.databinding.FragmentProfileBinding
import com.concertx.app.ui.auth.LoginActivity
import com.concertx.app.ui.common.EdgeToEdgeHelper
import com.concertx.app.ui.common.ViewModelFactory

/**
 * Profile fragment displaying the current user's read-only details and logout confirmation.
 */
class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ProfileViewModel by viewModels {
        ViewModelFactory((requireActivity().application as ConcertXApplication).appContainer)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        EdgeToEdgeHelper.applyStatusBarTopInset(binding.headerContainer)
        EdgeToEdgeHelper.applyNavBarBottomInset(binding.profileSheet)

        binding.btnLogout.setOnClickListener {
            confirmLogout()
        }

        observeViewModel()
        viewModel.loadProfile()
    }

    private fun confirmLogout() {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.logout_dialog_title)
            .setMessage(R.string.logout_dialog_message)
            .setPositiveButton(R.string.btn_logout) { _, _ ->
                viewModel.logout()
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun observeViewModel() {
        viewModel.user.observe(viewLifecycleOwner) { user ->
            val username = user?.username.orEmpty()
            binding.tvUsername.text = username
            binding.tvEmail.text = user?.email.orEmpty()
            binding.tvPhone.text = user?.phoneNumber.orEmpty()
            binding.tvAvatarInitial.text =
                (username.trim().firstOrNull()?.uppercaseChar() ?: 'C').toString()
        }

        viewModel.loggedOutEvent.observe(viewLifecycleOwner) { event ->
            event.getContentIfNotHandled() ?: return@observe
            val intent = Intent(requireContext(), LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
            requireActivity().finish()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
