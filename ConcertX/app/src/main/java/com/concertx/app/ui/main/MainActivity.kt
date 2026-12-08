package com.concertx.app.ui.main

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.fragment.app.Fragment
import com.concertx.app.R
import com.concertx.app.databinding.ActivityMainBinding
import com.concertx.app.ui.common.EdgeToEdgeHelper
import com.concertx.app.ui.home.HomeFragment
import com.concertx.app.ui.profile.ProfileFragment
import com.concertx.app.ui.transaction.TransactionFragment

/**
 * Main host activity coordinating bottom navigation between Home, Transaction, and Profile tabs.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        EdgeToEdgeHelper.enableDarkStageEdgeToEdge(this)
        EdgeToEdgeHelper.applyNavBarBottomInset(binding.bottomNavDock)
        // Keep BottomNavigationView from double-padding system navigation insets inside bottomNavDock.
        ViewCompat.setOnApplyWindowInsetsListener(binding.bottomNavigation) { _, insets -> insets }

        if (savedInstanceState == null) {
            switchFragment(HomeFragment())
        }
        moveNavIndicator(tabIndexFor(binding.bottomNavigation.selectedItemId), animate = false)

        binding.bottomNavigation.setOnItemSelectedListener { item ->
            val fragment: Fragment = when (item.itemId) {
                R.id.nav_home -> HomeFragment()
                R.id.nav_transaction -> TransactionFragment()
                R.id.nav_profile -> ProfileFragment()
                else -> return@setOnItemSelectedListener false
            }
            switchFragment(fragment)
            moveNavIndicator(tabIndexFor(item.itemId), animate = true)
            true
        }

        binding.bottomNavigation.setOnItemReselectedListener {
            // Keep active fragment intact when tapping the currently selected tab.
        }
    }

    private fun switchFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }

    private fun tabIndexFor(itemId: Int): Int = when (itemId) {
        R.id.nav_home -> 0
        R.id.nav_transaction -> 1
        R.id.nav_profile -> 2
        else -> 0
    }

    private fun moveNavIndicator(index: Int, animate: Boolean) {
        binding.bottomNavigation.post {
            val tabCount = binding.bottomNavigation.menu.size()
            if (tabCount <= 0 || binding.bottomNavigation.width <= 0) return@post
            val tabWidth = binding.bottomNavigation.width.toFloat() / tabCount
            val indicatorWidth = binding.viewNavIndicator.width.toFloat()
            val targetX = tabWidth * index + (tabWidth - indicatorWidth) / 2f
            if (animate) {
                binding.viewNavIndicator.animate()
                    .translationX(targetX)
                    .setDuration(NAV_INDICATOR_DURATION_MS)
                    .start()
            } else {
                binding.viewNavIndicator.translationX = targetX
            }
        }
    }

    companion object {
        private const val NAV_INDICATOR_DURATION_MS = 200L
    }
}
