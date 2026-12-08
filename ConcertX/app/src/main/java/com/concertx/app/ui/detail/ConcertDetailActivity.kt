package com.concertx.app.ui.detail

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.concertx.app.ConcertXApplication
import com.concertx.app.R
import com.concertx.app.data.local.entity.ConcertEntity
import com.concertx.app.databinding.ActivityConcertDetailBinding
import com.concertx.app.ui.common.EdgeToEdgeHelper
import com.concertx.app.ui.common.ViewModelFactory
import com.concertx.app.ui.home.loadConcertPoster
import com.concertx.app.util.AppResult
import com.concertx.app.util.Validators
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import java.text.NumberFormat
import java.util.Locale

/**
 * Concert detail screen displaying concert metadata, venue map marker, and atomic ticket purchase.
 */
class ConcertDetailActivity : AppCompatActivity(), OnMapReadyCallback {

    private lateinit var binding: ActivityConcertDetailBinding

    private val viewModel: ConcertDetailViewModel by viewModels {
        ViewModelFactory((application as ConcertXApplication).appContainer)
    }

    private var concertId: Int = INVALID_CONCERT_ID
    private var googleMap: GoogleMap? = null
    private var currentConcert: ConcertEntity? = null

    private val priceFormatter: NumberFormat =
        NumberFormat.getIntegerInstance(Locale.forLanguageTag("id-ID"))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        concertId = intent.getIntExtra(EXTRA_CONCERT_ID, INVALID_CONCERT_ID)
        if (concertId <= 0) {
            Toast.makeText(this, R.string.invalid_concert, Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        binding = ActivityConcertDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.enableDarkStageEdgeToEdge(this)
        EdgeToEdgeHelper.applyStatusBarTopInset(binding.topBarOverlay)
        EdgeToEdgeHelper.applyNavBarBottomInset(binding.layoutPurchaseBar)

        val mapFragment =
            supportFragmentManager.findFragmentById(R.id.mapFragment) as? SupportMapFragment
        mapFragment?.getMapAsync(this)

        setupListeners()
        observeViewModel()
        viewModel.loadConcert(concertId)
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map
        renderMapMarkerIfReady()
    }

    private fun setupListeners() {
        binding.btnBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.etQuantity.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                viewModel.onQuantityChanged(s?.toString().orEmpty())
                updateBuyButtonText()
            }
        })

        binding.btnBuy.setOnClickListener {
            viewModel.buyTicket(concertId, binding.etQuantity.text.toString())
        }
    }

    private fun observeViewModel() {
        viewModel.concert.observe(this) { concert ->
            currentConcert = concert
            if (concert != null) {
                bindConcert(concert)
                renderMapMarkerIfReady()
            }
            updateBuyButtonText()
        }

        viewModel.isBuyEnabled.observe(this) { isEnabled ->
            binding.btnBuy.isEnabled = isEnabled
        }

        viewModel.purchaseResult.observe(this) { event ->
            val result = event.getContentIfNotHandled() ?: return@observe
            when (result) {
                is AppResult.Success -> {
                    binding.etQuantity.text?.clear()
                    Toast.makeText(this, R.string.purchase_success, Toast.LENGTH_SHORT).show()
                }
                is AppResult.Error -> {
                    Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun updateBuyButtonText() {
        val concert = currentConcert
        val rawQty = binding.etQuantity.text?.toString().orEmpty()
        val qty = rawQty.trim().toIntOrNull()
        binding.btnBuy.text = if (
            concert != null &&
            qty != null &&
            qty > 0 &&
            Validators.isValidPurchaseInput(rawQty, concert.stock)
        ) {
            val formattedTotal = getString(
                R.string.concert_price_format,
                priceFormatter.format(qty.toLong() * concert.price.toLong())
            )
            getString(R.string.buy_ticket_total_format, formattedTotal)
        } else {
            getString(R.string.btn_buy)
        }
    }

    private fun bindConcert(concert: ConcertEntity) {
        binding.ivPoster.loadConcertPoster(concert.image)
        binding.tvTitle.text = concert.title
        binding.tvVenue.text = concert.venue
        binding.tvCity.text = concert.city
        binding.tvDate.text = concert.date
        binding.tvPrice.text =
            getString(R.string.concert_price_format, priceFormatter.format(concert.price))
        binding.tvStock.text = getString(R.string.concert_stock_format, concert.stock)
        binding.tvDescription.text = concert.description
    }

    private fun renderMapMarkerIfReady() {
        val map = googleMap ?: return
        val concert = currentConcert ?: return
        val latLng = LatLng(concert.latitude, concert.longitude)
        map.clear()
        map.addMarker(MarkerOptions().position(latLng).title(concert.venue))
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(latLng, DEFAULT_MAP_ZOOM))
    }

    companion object {
        const val EXTRA_CONCERT_ID = "extra_concert_id"
        private const val INVALID_CONCERT_ID = -1
        private const val DEFAULT_MAP_ZOOM = 15f
    }
}
