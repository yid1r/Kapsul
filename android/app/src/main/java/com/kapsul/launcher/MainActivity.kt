package com.kapsul.launcher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope

private const val WIDGET_HOST_ID = 4242
private const val REQ_WIDGET_CONF = 77

class MainActivity : ComponentActivity() {
    private lateinit var state: LauncherState
    private lateinit var dual: SecondScreen
    private var pendingFolder: String? = null
    private var pendingImage: String? = null
    private lateinit var widgetHost: AppWidgetHost
    private val widgetViews = HashMap<Int, android.view.View>()
    private var pendingWidget: Pair<Int, (Int?) -> Unit>? = null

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
        state.onImagePicked(target, uri)
    }

    private val videoPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { keep(uri); state.setVideo(uri) }
    }

    /** Autorisation de placer un widget (Android la demande une fois par appli de widgets). */
    private val widgetBind = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val (id, done) = pendingWidget ?: return@registerForActivityResult
        pendingWidget = null
        if (r.resultCode == RESULT_OK) AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.let { configure(id, it, done) } ?: done(id)
        else { widgetHost.deleteAppWidgetId(id); done(null) }
    }

    private fun configure(id: Int, info: AppWidgetProviderInfo, done: (Int?) -> Unit) {
        if (info.configure == null) return done(id)
        pendingWidget = id to done
        try {
            widgetHost.startAppWidgetConfigureActivityForResult(this, id, 0, REQ_WIDGET_CONF, null)
        } catch (_: Exception) {
            pendingWidget = null; done(id)
        }
    }

    @Deprecated("Configuration des widgets : Android ne passe que par cette méthode")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_WIDGET_CONF) return
        val (id, done) = pendingWidget ?: return
        pendingWidget = null
        if (resultCode == RESULT_OK) done(id) else { widgetHost.deleteAppWidgetId(id); done(null) }
    }

    private val audioPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { keep(uri); state.setMusic(uri) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Mode « Chemin du fichier (file://) » : certains émulateurs n'acceptent que ce format.
        android.os.StrictMode.setVmPolicy(android.os.StrictMode.VmPolicy.Builder().build())
        state = LauncherState(this, lifecycleScope, object : Pickers {
            override fun folder(sysId: String) = launchSafely { pendingFolder = sysId; folderPicker.launch(null) }
            override fun image(target: String) = launchSafely { pendingImage = target; imagePicker.launch(arrayOf("image/*")) }
            override fun audio() = launchSafely { audioPicker.launch(arrayOf("audio/*")) }
            override fun video() = launchSafely { videoPicker.launch(arrayOf("video/*")) }
            override fun bindWidget(info: AppWidgetProviderInfo, done: (Int?) -> Unit) {
                val id = widgetHost.allocateAppWidgetId()
                val mgr = AppWidgetManager.getInstance(this@MainActivity)
                if (mgr.bindAppWidgetIdIfAllowed(id, info.provider)) return configure(id, info, done)
                pendingWidget = id to done
                launchSafely {
                    widgetBind.launch(
                        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider),
                    )
                }
            }
            override fun deleteWidget(id: Int) {
                widgetViews.remove(id)
                try { widgetHost.deleteAppWidgetId(id) } catch (_: Exception) {}
            }
            override fun widgetView(id: Int): android.view.View? = widgetViews[id] ?: try {
                AppWidgetManager.getInstance(this@MainActivity).getAppWidgetInfo(id)
                    ?.let { widgetHost.createView(this@MainActivity, id, it) }?.also { widgetViews[id] = it }
            } catch (_: Exception) {
                null
            }
        })
        widgetHost = AppWidgetHost(this, WIDGET_HOST_ID)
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
        try { widgetHost.startListening() } catch (_: Exception) {}
    }

    override fun onResume() {
        super.onResume()
        state.refreshIfStale()
    }

    /** Un jeu ou une appli passe devant : on libère l'écran 2 et on coupe la musique. */
    override fun onStop() {
        state.inserting = null // écran quitté pendant l'insertion : on ne lance rien dans le dos de l'utilisateur
        dual.stop()
        state.music.pause()
        try { widgetHost.stopListening() } catch (_: Exception) {}
        super.onStop()
    }

    // ---------- Manette et clavier ----------
    private val handler = Handler(Looper.getMainLooper())
    private var longFired = false
    private val longPress = Runnable { longFired = true; state.input(Act.LONG) }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean = handleKey(event)

    /** Joysticks : utilisés directement par le recadrage ; ailleurs, Android les change en croix. */
    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val joystick = event.isFromSource(InputDevice.SOURCE_JOYSTICK) && event.action == MotionEvent.ACTION_MOVE
        if (!joystick || state.crop == null) return super.dispatchGenericMotionEvent(event)
        state.stickL = Offset(event.getAxisValue(MotionEvent.AXIS_X), event.getAxisValue(MotionEvent.AXIS_Y))
        state.stickR = Offset(event.getAxisValue(MotionEvent.AXIS_Z), event.getAxisValue(MotionEvent.AXIS_RZ))
        // La croix de certaines manettes passe par ces axes : on la laisse devenir des touches.
        val hat = event.getAxisValue(MotionEvent.AXIS_HAT_X) != 0f || event.getAxisValue(MotionEvent.AXIS_HAT_Y) != 0f
        return if (hat) super.dispatchGenericMotionEvent(event) else true
    }

    private fun handleKey(event: KeyEvent): Boolean {
        val code = event.keyCode
        // Reconfiguration des touches : la touche relâchée prend le rôle demandé.
        if (state.remapStep != null) {
            if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) return super.dispatchKeyEvent(event)
            if (event.action == KeyEvent.ACTION_UP) state.remapKey(code)
            return true
        }
        if (state.searchFocused || state.textFocused) {
            val enter = code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == state.keyFor("a")
            val back = code == KeyEvent.KEYCODE_BACK || code == state.keyFor("b") || code == KeyEvent.KEYCODE_ESCAPE
            val down = code == KeyEvent.KEYCODE_DPAD_DOWN && state.searchFocused
            if (!enter && !back && !down) return super.dispatchKeyEvent(event)
            if (event.action == KeyEvent.ACTION_UP) {
                if (state.textFocused) { if (enter) state.textSubmit++ else state.text = null }
                else state.blurRequest++
            }
            return true
        }
        val act = state.actForKey(code) ?: return super.dispatchKeyEvent(event)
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
