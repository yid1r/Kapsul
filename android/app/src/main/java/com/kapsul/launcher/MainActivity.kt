package com.kapsul.launcher

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope

class MainActivity : ComponentActivity() {
    private lateinit var state: LauncherState
    private var pendingFolder: String? = null

    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val id = pendingFolder ?: return@registerForActivityResult
        pendingFolder = null
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
            }
            state.setFolder(id, uri)
            state.toast = "Dossier enregistré, recherche des jeux…"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        state = LauncherState(this, lifecycleScope) { id ->
            pendingFolder = id
            try {
                folderPicker.launch(null)
            } catch (_: Exception) {
                state.toast = "Le sélecteur de dossiers n'est pas disponible"
            }
        }
        state.loadAll()
        setContent { KapsulApp(state) }
    }

    /** Appui sur Home alors que Kapsul est déjà affiché : retour à l'accueil. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) state.goHome()
    }

    override fun onResume() {
        super.onResume()
        state.refreshIfStale()
    }

    // ---------- Manette et clavier ----------
    private val handler = Handler(Looper.getMainLooper())
    private var longFired = false
    private val longPress = Runnable { longFired = true; state.input(Act.LONG) }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (state.searchFocused) {
            val leave = code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_BACK ||
                code == KeyEvent.KEYCODE_BUTTON_B || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_ESCAPE
            if (!leave) return super.dispatchKeyEvent(event)
            if (event.action == KeyEvent.ACTION_UP) state.blurRequest++
            return true
        }
        val confirm = if (state.confirmRight) KeyEvent.KEYCODE_BUTTON_B else KeyEvent.KEYCODE_BUTTON_A
        val cancel = if (state.confirmRight) KeyEvent.KEYCODE_BUTTON_A else KeyEvent.KEYCODE_BUTTON_B
        val act = when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> Act.UP
            KeyEvent.KEYCODE_DPAD_DOWN -> Act.DOWN
            KeyEvent.KEYCODE_DPAD_LEFT -> Act.LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> Act.RIGHT
            confirm, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> Act.A
            cancel, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> Act.B
            KeyEvent.KEYCODE_BUTTON_X -> Act.X
            KeyEvent.KEYCODE_BUTTON_Y -> Act.Y
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_Q -> Act.L
            KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_E -> Act.R
            KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_O -> Act.START
            else -> return super.dispatchKeyEvent(event)
        }
        if (act == Act.A) {
            // Valider au relâchement ; maintenu 550 ms = modifier.
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                longFired = false
                handler.postDelayed(longPress, 550)
            } else if (event.action == KeyEvent.ACTION_UP) {
                handler.removeCallbacks(longPress)
                if (!longFired) state.input(Act.A)
            }
            return true
        }
        if (event.action == KeyEvent.ACTION_DOWN) state.input(act)
        return true
    }
}
