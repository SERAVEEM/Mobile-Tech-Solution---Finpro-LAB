package com.concertx.app.ui.search

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import com.concertx.app.ConcertXApplication
import com.concertx.app.databinding.ActivitySearchBinding
import com.concertx.app.ui.common.EdgeToEdgeHelper
import com.concertx.app.ui.common.ViewModelFactory
import com.concertx.app.ui.detail.ConcertDetailActivity
import com.concertx.app.ui.home.ConcertAdapter

/**
 * Live search screen filtering concerts by title, artist, or city.
 */
class SearchActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySearchBinding

    private val viewModel: SearchViewModel by viewModels {
        ViewModelFactory((application as ConcertXApplication).appContainer)
    }

    private lateinit var concertAdapter: ConcertAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySearchBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.enableDarkStageEdgeToEdge(this)
        EdgeToEdgeHelper.applyStatusBarTopInset(binding.headerContainer)
        EdgeToEdgeHelper.applyNavBarBottomInset(binding.rvSearchResults)

        binding.btnBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        concertAdapter = ConcertAdapter { concert ->
            val intent = Intent(this, ConcertDetailActivity::class.java).apply {
                putExtra(ConcertDetailActivity.EXTRA_CONCERT_ID, concert.concertId)
            }
            startActivity(intent)
        }

        binding.rvSearchResults.apply {
            layoutManager = LinearLayoutManager(this@SearchActivity)
            adapter = concertAdapter
        }

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                viewModel.setSearchQuery(s?.toString().orEmpty())
            }
        })

        viewModel.searchResults.observe(this) { concerts ->
            concertAdapter.submitList(concerts)
            val isEmpty = concerts.isEmpty()
            binding.tvEmpty.isVisible = isEmpty
            binding.rvSearchResults.isVisible = !isEmpty
        }
    }
}
