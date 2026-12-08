package com.concertx.app.ui.common

import android.graphics.Color
import android.view.View
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.concertx.app.R

/**
 * Helpers for dark-stage edge-to-edge system bars and non-stacking window inset padding.
 */
object EdgeToEdgeHelper {

    /**
     * Enables edge-to-edge layout on [activity] with a transparent status bar and configures
     * status/navigation bar icon appearance via [androidx.core.view.WindowInsetsControllerCompat].
     */
    @Suppress("DEPRECATION")
    fun enableDarkStageEdgeToEdge(
        activity: ComponentActivity,
        lightStatusBarIcons: Boolean = false,
        lightNavBarIcons: Boolean = true
    ) {
        val window = activity.window
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = if (lightNavBarIcons) {
            ContextCompat.getColor(activity, R.color.surface_card)
        } else {
            Color.TRANSPARENT
        }

        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = lightStatusBarIcons
            isAppearanceLightNavigationBars = lightNavBarIcons
        }
    }

    /**
     * Adds the top status bar (and cutout) inset to [view]'s initial XML top padding without
     * accumulating padding across repeated inset dispatches.
     */
    fun applyStatusBarTopInset(view: View) {
        applyVerticalInset(
            view = view,
            typeMask = WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout(),
            applyTop = true
        )
    }

    /**
     * Adds the bottom navigation bar and IME keyboard insets to [view]'s initial XML bottom
     * padding without accumulating padding across repeated inset dispatches.
     */
    fun applyNavBarBottomInset(view: View) {
        applyVerticalInset(
            view = view,
            typeMask = WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.ime(),
            applyTop = false
        )
    }

    private fun applyVerticalInset(view: View, typeMask: Int, applyTop: Boolean) {
        val initialTop = view.paddingTop
        val initialBottom = view.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(view) { target, insets ->
            val systemInset = insets.getInsets(typeMask)
            if (applyTop) {
                target.updatePadding(top = initialTop + systemInset.top)
            } else {
                target.updatePadding(bottom = initialBottom + systemInset.bottom)
            }
            insets
        }

        if (view.isAttachedToWindow) {
            ViewCompat.requestApplyInsets(view)
        } else {
            view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    v.removeOnAttachStateChangeListener(this)
                    ViewCompat.requestApplyInsets(v)
                }

                override fun onViewDetachedFromWindow(v: View) = Unit
            })
        }
    }
}
