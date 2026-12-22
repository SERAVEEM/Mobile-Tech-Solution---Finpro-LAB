package com.concertx.app.ui.detail

import android.annotation.SuppressLint
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.MotionEvent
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
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.Marker
import java.io.File
import java.text.NumberFormat
import java.util.Locale

/**
 * Concert detail screen displaying concert metadata, venue map marker, and atomic ticket purchase.
 */
class ConcertDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityConcertDetailBinding

    private val viewModel: ConcertDetailViewModel by viewModels {
        ViewModelFactory((application as ConcertXApplication).appContainer)
    }

    private var concertId: Int = INVALID_CONCERT_ID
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

        Configuration.getInstance().apply {
            userAgentValue = packageName
            osmdroidBasePath = File(cacheDir, "osmdroid")
            osmdroidTileCache = File(osmdroidBasePath, "tiles")
        }

        binding = ActivityConcertDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.enableDarkStageEdgeToEdge(this)
        EdgeToEdgeHelper.applyStatusBarTopInset(binding.topBarOverlay)
        EdgeToEdgeHelper.applyNavBarBottomInset(binding.layoutPurchaseBar)

        setupMapView()
        setupListeners()
        observeViewModel()
        viewModel.loadConcert(concertId)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupMapView() {
        binding.mapView.apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        view.parent?.requestDisallowInterceptTouchEvent(false)
                }
                false
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::binding.isInitialized) {
            binding.mapView.onResume()
        }
    }

    override fun onPause() {
        if (::binding.isInitialized) {
            binding.mapView.onPause()
        }
        super.onPause()
    }

    override fun onDestroy() {
        if (::binding.isInitialized) {
            binding.mapView.onDetach()
        }
        super.onDestroy()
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
                renderVenueMarker(concert)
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

    private fun renderVenueMarker(concert: ConcertEntity) {
        val point = GeoPoint(concert.latitude, concert.longitude)
        binding.mapView.apply {
            controller.setZoom(DEFAULT_MAP_ZOOM)
            controller.setCenter(point)
            overlays.clear()
            val marker = Marker(this).apply {
                position = point
                title = concert.venue
                snippet = concert.city
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            }
            overlays.add(marker)
            marker.showInfoWindow()
            invalidate()
        }
    }

    companion object {
        const val EXTRA_CONCERT_ID = "extra_concert_id"
        private const val INVALID_CONCERT_ID = -1
        private const val DEFAULT_MAP_ZOOM = 16.0
    }
}
