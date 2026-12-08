package com.concertx.app.ui.home

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.concertx.app.ConcertXApplication
import com.concertx.app.R
import com.concertx.app.data.local.entity.ConcertEntity
import com.concertx.app.databinding.FragmentHomeBinding
import com.concertx.app.ui.common.EdgeToEdgeHelper
import com.concertx.app.ui.common.ViewModelFactory
import com.concertx.app.ui.detail.ConcertDetailActivity
import com.concertx.app.ui.search.SearchActivity

/**
 * Home catalog fragment displaying greeting header, city filter chips, synced concerts, and search navigation.
 */
class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private val viewModel: HomeViewModel by viewModels {
        ViewModelFactory((requireActivity().application as ConcertXApplication).appContainer)
    }

    private lateinit var concertAdapter: ConcertAdapter
    private var hasSyncError = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        EdgeToEdgeHelper.applyStatusBarTopInset(binding.headerContent)

        concertAdapter = ConcertAdapter(isHorizontal = true) { concert ->
            val intent = Intent(requireContext(), ConcertDetailActivity::class.java).apply {
                putExtra(ConcertDetailActivity.EXTRA_CONCERT_ID, concert.concertId)
            }
            startActivity(intent)
        }

        binding.rvConcerts.apply {
            layoutManager = LinearLayoutManager(
                requireContext(),
                LinearLayoutManager.HORIZONTAL,
                false
            )
            adapter = concertAdapter
        }

        binding.searchBarContainer.setOnClickListener { openSearch() }
        binding.ivSearch.setOnClickListener { openSearch() }
        binding.tvViewAll.setOnClickListener { openSearch() }
        binding.btnRetry.setOnClickListener { viewModel.syncConcertsIfNeeded() }

        setupCityChips()
        observeViewModel()
        viewModel.loadGreeting()
        viewModel.syncConcertsIfNeeded()
    }

    private fun openSearch() {
        startActivity(Intent(requireContext(), SearchActivity::class.java))
    }

    private fun setupCityChips() {
        val chipMapping = listOf(
            binding.chipAll to null,
            binding.chipJakarta to getString(R.string.city_jakarta),
            binding.chipJogjakarta to getString(R.string.city_jogjakarta),
            binding.chipSurabaya to getString(R.string.city_surabaya)
        )
        chipMapping.forEach { (chip, city) ->
            chip.setOnClickListener { viewModel.selectCity(city) }
        }
        viewModel.selectedCity.observe(viewLifecycleOwner) { activeCity ->
            chipMapping.forEach { (chip, city) ->
                val isSelected = if (city == null) {
                    activeCity.isNullOrBlank()
                } else {
                    activeCity.equals(city, ignoreCase = true)
                }
                chip.isSelected = isSelected
                chip.setTypeface(null, if (isSelected) Typeface.BOLD else Typeface.NORMAL)
                chip.setBackgroundResource(
                    if (isSelected) R.drawable.bg_chip_selected else R.drawable.bg_chip_unselected
                )
                chip.setTextColor(
                    ContextCompat.getColor(
                        requireContext(),
                        if (isSelected) R.color.ink_on_dark else R.color.ink_primary
                    )
                )
            }
        }
    }

    private fun observeViewModel() {
        viewModel.greetingUsername.observe(viewLifecycleOwner) { username ->
            val cleanName = username?.trim()?.takeIf { it.isNotEmpty() }
            binding.tvGreeting.text = if (cleanName != null) {
                getString(R.string.greeting_format, cleanName)
            } else {
                getString(R.string.greeting_guest)
            }
            binding.tvAvatarInitial.text =
                (cleanName?.firstOrNull()?.uppercaseChar() ?: 'C').toString()
        }

        viewModel.concerts.observe(viewLifecycleOwner) { concerts ->
            concertAdapter.submitList(concerts)
            if (concerts.isNotEmpty()) {
                hasSyncError = false
            }
            renderCatalogState(concerts)
        }

        viewModel.isLoading.observe(viewLifecycleOwner) { isLoading ->
            if (isLoading) {
                hasSyncError = false
            }
            renderCatalogState()
        }

        viewModel.errorMessage.observe(viewLifecycleOwner) { event ->
            val message = event.getContentIfNotHandled() ?: return@observe
            if (viewModel.concerts.value.isNullOrEmpty()) {
                hasSyncError = true
                binding.tvErrorMessage.text = message
                renderCatalogState()
            } else {
                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun renderCatalogState(
        concerts: List<ConcertEntity> = viewModel.concerts.value.orEmpty()
    ) {
        val isLoading = viewModel.isLoading.value == true
        val hasConcerts = concerts.isNotEmpty()
        binding.layoutLoading.isVisible = isLoading && !hasConcerts
        binding.layoutError.isVisible = !isLoading && hasSyncError && !hasConcerts
        binding.tvEmptyConcerts.isVisible = !isLoading && !hasSyncError && !hasConcerts
        binding.rvConcerts.isVisible = hasConcerts
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
