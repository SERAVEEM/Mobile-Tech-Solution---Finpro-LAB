package com.concertx.app.ui.transaction

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.concertx.app.ConcertXApplication
import com.concertx.app.R
import com.concertx.app.data.local.model.TransactionWithConcert
import com.concertx.app.databinding.FragmentTransactionBinding
import com.concertx.app.ui.common.EdgeToEdgeHelper
import com.concertx.app.ui.common.ViewModelFactory
import com.concertx.app.util.AppResult

/**
 * Fragment displaying the user's ticket transactions with inline quantity update and delete flows.
 */
class TransactionFragment : Fragment() {

    private var _binding: FragmentTransactionBinding? = null
    private val binding get() = _binding!!

    private val viewModel: TransactionViewModel by viewModels {
        ViewModelFactory((requireActivity().application as ConcertXApplication).appContainer)
    }

    private lateinit var transactionAdapter: TransactionAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTransactionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        EdgeToEdgeHelper.applyStatusBarTopInset(binding.headerContainer)
        EdgeToEdgeHelper.applyNavBarBottomInset(binding.rvTransactions)

        transactionAdapter = TransactionAdapter(
            onUpdateClick = { transactionId, rawNewQty ->
                viewModel.updateQuantity(transactionId, rawNewQty)
            },
            onDeleteClick = { item ->
                confirmDelete(item)
            }
        )

        binding.rvTransactions.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = transactionAdapter
        }

        observeViewModel()
    }

    private fun confirmDelete(item: TransactionWithConcert) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.delete_dialog_title)
            .setMessage(getString(R.string.delete_dialog_message, item.title))
            .setPositiveButton(R.string.btn_delete) { _, _ ->
                viewModel.deleteTransaction(item.transactionId)
            }
            .setNegativeButton(R.string.dialog_cancel, null)
            .show()
    }

    private fun observeViewModel() {
        viewModel.transactions.observe(viewLifecycleOwner) { transactions ->
            transactionAdapter.submitList(transactions)
            val isEmpty = transactions.isEmpty()
            binding.tvEmpty.isVisible = isEmpty
            binding.rvTransactions.isVisible = !isEmpty
        }

        viewModel.updateOutcome.observe(viewLifecycleOwner) { event ->
            val outcome = event.getContentIfNotHandled() ?: return@observe
            when (val result = outcome.result) {
                is AppResult.Success -> {
                    transactionAdapter.clearItemError(outcome.transactionId)
                    Toast.makeText(
                        requireContext(),
                        R.string.transaction_updated,
                        Toast.LENGTH_SHORT
                    ).show()
                }
                is AppResult.Error -> {
                    transactionAdapter.setItemError(outcome.transactionId, result.message)
                }
            }
        }

        viewModel.deleteResult.observe(viewLifecycleOwner) { event ->
            val result = event.getContentIfNotHandled() ?: return@observe
            when (result) {
                is AppResult.Success -> {
                    Toast.makeText(
                        requireContext(),
                        R.string.transaction_deleted,
                        Toast.LENGTH_SHORT
                    ).show()
                }
                is AppResult.Error -> {
                    Toast.makeText(requireContext(), result.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
