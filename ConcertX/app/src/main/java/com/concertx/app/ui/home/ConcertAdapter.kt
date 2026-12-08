package com.concertx.app.ui.home

import android.annotation.SuppressLint
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.concertx.app.R
import com.concertx.app.data.local.entity.ConcertEntity
import com.concertx.app.databinding.ItemConcertBinding
import java.text.NumberFormat
import java.util.Locale

/**
 * Resolves a concert drawable by [imageName], falling back to a built-in gallery icon if missing.
 */
@SuppressLint("DiscouragedApi")
internal fun ImageView.loadConcertPoster(imageName: String) {
    val resId = context.resources.getIdentifier(imageName, "drawable", context.packageName)
    setImageResource(if (resId != 0) resId else android.R.drawable.ic_menu_gallery)
}

/**
 * RecyclerView adapter displaying concerts using [DiffUtil] for Home and Search lists.
 */
class ConcertAdapter(
    private val isHorizontal: Boolean = false,
    private val onConcertClick: (ConcertEntity) -> Unit
) : ListAdapter<ConcertEntity, ConcertAdapter.ConcertViewHolder>(DIFF_CALLBACK) {

    private val priceFormatter: NumberFormat =
        NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID"))

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ConcertViewHolder {
        val binding = ItemConcertBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        val metrics = parent.resources.displayMetrics
        val lp = (binding.root.layoutParams as? RecyclerView.LayoutParams)
            ?: RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        if (isHorizontal) {
            lp.width = dpToPx(296f, metrics)
            lp.marginEnd = dpToPx(14f, metrics)
            lp.bottomMargin = dpToPx(8f, metrics)
        } else {
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT
            lp.marginEnd = 0
            lp.bottomMargin = dpToPx(14f, metrics)
        }
        binding.root.layoutParams = lp
        return ConcertViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ConcertViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    private fun dpToPx(dp: Float, metrics: android.util.DisplayMetrics): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, metrics).toInt()

    inner class ConcertViewHolder(
        private val binding: ItemConcertBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(concert: ConcertEntity) {
            binding.ivPoster.loadConcertPoster(concert.image)
            binding.tvTitle.text = concert.title
            binding.tvVenue.text = concert.venue
            binding.tvCity.text = concert.city
            binding.tvDate.text = concert.date
            binding.tvPrice.text = binding.root.context.getString(
                R.string.concert_price_format,
                priceFormatter.format(concert.price)
            )
            binding.root.setOnClickListener { onConcertClick(concert) }
        }
    }

    companion object {
        private val DIFF_CALLBACK = object : DiffUtil.ItemCallback<ConcertEntity>() {
            override fun areItemsTheSame(oldItem: ConcertEntity, newItem: ConcertEntity): Boolean =
                oldItem.concertId == newItem.concertId

            override fun areContentsTheSame(oldItem: ConcertEntity, newItem: ConcertEntity): Boolean =
                oldItem == newItem
        }
    }
}
