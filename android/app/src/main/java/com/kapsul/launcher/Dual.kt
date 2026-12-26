package com.kapsul.launcher

import android.app.Activity
import android.app.ActivityOptions
import android.app.Presentation
import android.content.Intent
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** Liens partagés entre l'activité principale et celle du second écran. */
object Kapsul {
    var state: LauncherState? = null
    var keys: ((KeyEvent) -> Boolean)? = null
    var second: Activity? = null
}

/**
 * Affiche l'interface de l'écran 2 sur le second écran de la console.
 * Deux méthodes : une fenêtre Presentation (la plus simple), ou une activité lancée sur l'autre écran
 * si la console refuse les fenêtres Presentation. Tout disparaît quand un jeu est lancé, pour laisser
 * l'écran libre aux émulateurs DS et 3DS.
 */
class SecondScreen(private val activity: ComponentActivity, private val st: LauncherState) {
    private val dm = activity.getSystemService(DisplayManager::class.java)
    private var presentation: Presentation? = null
    private var started = false
    private val handler = Handler(Looper.getMainLooper())

    private val listener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) = refresh()
        override fun onDisplayRemoved(id: Int) = refresh()
        override fun onDisplayChanged(id: Int) {}
    }

    fun target(): Display? {
        val others = dm.displays.filter { it.displayId != Display.DEFAULT_DISPLAY && it.state != Display.STATE_OFF }
        return dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).firstOrNull { it.displayId != Display.DEFAULT_DISPLAY }
            ?: others.firstOrNull()
    }

    fun start() {
        started = true
        dm.registerDisplayListener(listener, handler)
        refresh()
    }

    fun stop() {
        started = false
        try { dm.unregisterDisplayListener(listener) } catch (_: Exception) {}
        hide()
    }

    fun refresh() {
        val d = target()
        st.secondDisplay = d?.let { "${it.name} (${it.mode.physicalWidth}×${it.mode.physicalHeight})" }
        if (!started || d == null || st.screen2 == "off") return hide()
        val method = st.screen2Method
        if (method != "activity") {
            if (presentation?.display?.displayId == d.displayId) return
            hide()
            try {
                presentation = KPresentation(activity, d).also { it.show() }
                return
            } catch (_: Exception) {
                presentation = null
                if (method == "window") { st.toast = "Le second écran refuse la méthode « Fenêtre »"; return }
            }
        }
        if (Kapsul.second != null) return
        hide()
        try {
            val opts = ActivityOptions.makeBasic().setLaunchDisplayId(d.displayId)
            activity.startActivity(
                Intent(activity, SecondActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK),
                opts.toBundle(),
            )
        } catch (_: Exception) {
            st.toast = "Impossible d'afficher sur le second écran"
        }
    }

    private fun hide() {
        try { presentation?.dismiss() } catch (_: Exception) {}
        presentation = null
        Kapsul.second?.finish()
        Kapsul.second = null
    }

    private class KPresentation(private val owner: ComponentActivity, display: Display) : Presentation(owner, display) {
        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            // Toucher l'écran 2 ne doit pas voler les touches de la manette à l'écran 1.
            window?.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
            window?.decorView?.let {
                it.setViewTreeLifecycleOwner(owner)
                it.setViewTreeSavedStateRegistryOwner(owner)
            }
            setContentView(ComposeView(context).apply { setContent { Kapsul.state?.let { SecondScreenUi(it) } } })
        }

        override fun dispatchKeyEvent(event: KeyEvent): Boolean = Kapsul.keys?.invoke(event) ?: super.dispatchKeyEvent(event)
    }
}

/** Activité du second écran, utilisée quand la méthode « Fenêtre » ne marche pas. */
class SecondActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val st = Kapsul.state ?: return finish()
        Kapsul.second = this
        setContent { SecondScreenUi(st) }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean = Kapsul.keys?.invoke(event) ?: super.dispatchKeyEvent(event)

    override fun onDestroy() {
        if (Kapsul.second === this) Kapsul.second = null
        super.onDestroy()
    }
}
