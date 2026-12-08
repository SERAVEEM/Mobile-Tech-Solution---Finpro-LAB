package com.concertx.app.ui.main

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.concertx.app.R
import com.concertx.app.databinding.ActivityMainBinding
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

        if (savedInstanceState == null) {
            switchFragment(HomeFragment())
        }

        binding.bottomNavigation.setOnItemSelectedListener { item ->
            val fragment: Fragment = when (item.itemId) {
                R.id.nav_home -> HomeFragment()
                R.id.nav_transaction -> TransactionFragment()
                R.id.nav_profile -> ProfileFragment()
                else -> return@setOnItemSelectedListener false
            }
            switchFragment(fragment)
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
}
