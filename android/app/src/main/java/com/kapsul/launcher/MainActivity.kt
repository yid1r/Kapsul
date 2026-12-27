package com.kapsul.launcher

import android.content.Intent
import android.net.Uri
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
    private lateinit var dual: SecondScreen
    private var pendingFolder: String? = null
    private var pendingImage: String? = null

    private fun keep(uri: Uri) = try {
        contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } catch (_: SecurityException) {
    }

    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val id = pendingFolder ?: return@registerForActivityResult
        pendingFolder = null
        if (uri != null) {
            keep(uri)
            state.setFolder(id, uri)
            state.toast = "Dossier enregistré, recherche des jeux…"
        }
    }

    private val imagePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = pendingImage ?: return@registerForActivityResult
        pendingImage = null
        if (uri == null) return@registerForActivityResult
        when {
            target == "background" -> state.setBackground(uri)
            target.startsWith("cover:") -> { state.covers.setCustom(target.removePrefix("cover:"), uri); state.toast = "Image changée" }
        }
    }

    private val audioPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { keep(uri); state.setMusic(uri) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        state = LauncherState(this, lifecycleScope, object : Pickers {
            override fun folder(sysId: String) = launchSafely { pendingFolder = sysId; folderPicker.launch(null) }
            override fun image(target: String) = launchSafely { pendingImage = target; imagePicker.launch(arrayOf("image/*")) }
            override fun audio() = launchSafely { audioPicker.launch(arrayOf("audio/*")) }
        })
        dual = SecondScreen(this, state)
        state.dual = dual
        Kapsul.state = state
        Kapsul.keys = ::handleKey
        state.loadAll()
        setContent { KapsulApp(state) }
    }

    private fun launchSafely(f: () -> Unit) = try {
        f()
    } catch (_: Exception) {
        state.toast = "Le sélecteur de fichiers n'est pas disponible"
    }

    /** Appui sur Home alors que Kapsul est déjà affiché : retour à l'accueil. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) state.goHome()
    }

    override fun onStart() {
        super.onStart()
        dual.start()
        state.music.resume()
    }

    override fun onResume() {
        super.onResume()
        state.refreshIfStale()
    }

    /** Un jeu ou une appli passe devant : on libère l'écran 2 et on coupe la musique. */
    override fun onStop() {
        dual.stop()
        state.music.pause()
        super.onStop()
    }

    // ---------- Manette et clavier ----------
    private val handler = Handler(Looper.getMainLooper())
    private var longFired = false
    private val longPress = Runnable { longFired = true; state.input(Act.LONG) }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean = handleKey(event)

    private fun handleKey(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (state.searchFocused || state.textFocused) {
            val ok = if (state.nintendoLayout) KeyEvent.KEYCODE_BUTTON_B else KeyEvent.KEYCODE_BUTTON_A
            val ko = if (state.nintendoLayout) KeyEvent.KEYCODE_BUTTON_A else KeyEvent.KEYCODE_BUTTON_B
            val enter = code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == ok
            val back = code == KeyEvent.KEYCODE_BACK || code == ko || code == KeyEvent.KEYCODE_ESCAPE
            val down = code == KeyEvent.KEYCODE_DPAD_DOWN && state.searchFocused
            if (!enter && !back && !down) return super.dispatchKeyEvent(event)
            if (event.action == KeyEvent.ACTION_UP) {
                if (state.textFocused) { if (enter) state.textSubmit++ else state.text = null }
                else state.blurRequest++
            }
            return true
        }
        // Disposition Nintendo : A à droite, B en bas, X en haut, Y à gauche (Android nomme les touches par position Xbox).
        val n = state.nintendoLayout
        val confirm = if (n) KeyEvent.KEYCODE_BUTTON_B else KeyEvent.KEYCODE_BUTTON_A
        val cancel = if (n) KeyEvent.KEYCODE_BUTTON_A else KeyEvent.KEYCODE_BUTTON_B
        val xKey = if (n) KeyEvent.KEYCODE_BUTTON_Y else KeyEvent.KEYCODE_BUTTON_X
        val yKey = if (n) KeyEvent.KEYCODE_BUTTON_X else KeyEvent.KEYCODE_BUTTON_Y
        val act = when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> Act.UP
            KeyEvent.KEYCODE_DPAD_DOWN -> Act.DOWN
            KeyEvent.KEYCODE_DPAD_LEFT -> Act.LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> Act.RIGHT
            confirm, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> Act.A
            cancel, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> Act.B
            xKey, KeyEvent.KEYCODE_X -> Act.X
            yKey, KeyEvent.KEYCODE_Y -> Act.Y
            KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_Q -> Act.L
            KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_E -> Act.R
            KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_O -> Act.START
            else -> return super.dispatchKeyEvent(event)
        }
        if (act == Act.A) {
            // Valider au relâchement ; maintenu 550 ms = menu de l'élément.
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
