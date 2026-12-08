package com.concertx.app.ui.transaction

import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.concertx.app.R
import com.concertx.app.data.local.model.TransactionWithConcert
import com.concertx.app.databinding.ItemTransactionBinding
import com.concertx.app.ui.home.loadConcertPoster

/**
 * RecyclerView adapter displaying user ticket transactions with inline quantity editing and cancellation.
 */
class TransactionAdapter(
    private val onUpdateClick: (transactionId: Int, rawNewQty: String) -> Unit,
    private val onDeleteClick: (TransactionWithConcert) -> Unit
) : ListAdapter<TransactionWithConcert, TransactionAdapter.TransactionViewHolder>(DIFF_CALLBACK) {

    private val errorMessages = mutableMapOf<Int, String>()
    private val draftQuantities = mutableMapOf<Int, String>()

    override fun submitList(list: List<TransactionWithConcert>?) {
        if (list != null) {
            val activeIds = list.mapTo(HashSet()) { it.transactionId }
            errorMessages.keys.retainAll(activeIds)
            draftQuantities.keys.retainAll(activeIds)
        }
        super.submitList(list)
    }

    /** Displays an inline validation [message] on the row matching [transactionId]. */
    fun setItemError(transactionId: Int, message: String) {
        errorMessages[transactionId] = message
        val index = currentList.indexOfFirst { it.transactionId == transactionId }
        if (index != -1) {
            notifyItemChanged(index, PAYLOAD_ERROR)
        }
    }

    /** Clears any inline error and unsaved quantity draft for [transactionId]. */
    fun clearItemError(transactionId: Int) {
        errorMessages.remove(transactionId)
        draftQuantities.remove(transactionId)
        val index = currentList.indexOfFirst { it.transactionId == transactionId }
        if (index != -1) {
            notifyItemChanged(index, PAYLOAD_ERROR)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TransactionViewHolder {
        val binding = ItemTransactionBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return TransactionViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TransactionViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    override fun onBindViewHolder(
        holder: TransactionViewHolder,
        position: Int,
        payloads: MutableList<Any>
    ) {
        if (payloads.contains(PAYLOAD_ERROR)) {
            holder.bindError(errorMessages[getItem(position).transactionId])
        } else {
            super.onBindViewHolder(holder, position, payloads)
        }
    }

    inner class TransactionViewHolder(
        private val binding: ItemTransactionBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        private var boundTransactionId: Int = -1
        private var isBinding: Boolean = false

        init {
            binding.etNewQty.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    if (isBinding || boundTransactionId == -1) return
                    draftQuantities[boundTransactionId] = s?.toString().orEmpty()
                    if (errorMessages.remove(boundTransactionId) != null) {
                        binding.etNewQty.error = null
                    }
                }
            })
        }

        fun bind(item: TransactionWithConcert) {
            isBinding = true
            boundTransactionId = item.transactionId
            binding.ivPoster.loadConcertPoster(item.image)
            binding.tvTitle.text = item.title
            binding.tvVenue.text = item.venue
            binding.tvDate.text = item.date
            binding.tvCurrentQty.text = itemView.context.getString(
                R.string.transaction_current_qty,
                item.quantity
            )

            val displayQty = draftQuantities[item.transactionId] ?: item.quantity.toString()
            binding.etNewQty.setText(displayQty)
            binding.etNewQty.error = errorMessages[item.transactionId]
            isBinding = false

            binding.btnUpdate.setOnClickListener {
                onUpdateClick(item.transactionId, binding.etNewQty.text.toString())
            }
            binding.btnDelete.setOnClickListener {
                onDeleteClick(item)
            }
        }

        fun bindError(message: String?) {
            if (message != null) {
                binding.etNewQty.requestFocus()
            }
            binding.etNewQty.error = message
        }
    }

    companion object {
        private const val PAYLOAD_ERROR = "payload_error"

        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<TransactionWithConcert>() {
            override fun areItemsTheSame(
                oldItem: TransactionWithConcert,
                newItem: TransactionWithConcert
            ): Boolean = oldItem.transactionId == newItem.transactionId

            override fun areContentsTheSame(
                oldItem: TransactionWithConcert,
                newItem: TransactionWithConcert
            ): Boolean = oldItem == newItem
        }
    }
}
