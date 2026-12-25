package app.marlboroadvance.mpvex.ui.player

import android.content.Context
import android.util.Log
import app.marlboroadvance.mpvex.preferences.AdvancedPreferences
import app.marlboroadvance.mpvex.preferences.PlayerPreferences
import app.marlboroadvance.mpvex.ui.preferences.CB_PER_SIDE
import app.marlboroadvance.mpvex.ui.preferences.CustomButton
import app.marlboroadvance.mpvex.ui.preferences.PILL_LONG_LUA
import app.marlboroadvance.mpvex.ui.preferences.pillFields
import app.marlboroadvance.mpvex.ui.preferences.CustomButtonGrid
import app.marlboroadvance.mpvex.ui.preferences.parseCustomButtons
import `is`.xyz.mpv.MPVLib
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Manages custom user-defined buttons, including Lua script generation and MPV integration.
 */
class CustomButtonManager(
    private val context: Context,
    private val playerPreferences: PlayerPreferences,
    private val advancedPreferences: AdvancedPreferences,
    private val json: Json,
    private val scope: CoroutineScope
) {
    companion object {
        private const val TAG = "CustomButtonManager"
        private const val CUSTOM_BUTTONS_LOADED_FLAG = "user-data/mpvex/custombuttons_loaded"
        private const val UNLOAD_MESSAGE = "custombuttons_unload"
    }

    data class CustomButtonState(
        val button: CustomButton,
        val isLeft: Boolean,
    ) {
        val id: String get() = button.id
        val label: String get() = button.title
        val alwaysOnTop: Boolean get() = button.alwaysOnTop
    }

    private val _grid = MutableStateFlow(CustomButtonGrid())
    val grid = _grid.asStateFlow()

    private val _customButtons = MutableStateFlow<List<CustomButtonState>>(emptyList())
    val customButtons = _customButtons.asStateFlow()

    private var setupJob: Job? = null
    private val loadMutex = Mutex()
    private var isMpvReady = false
    private var scriptPath: String? = null
    private var loadedScript: String? = null

    fun onMpvInitialized() {
        isMpvReady = true
        reloadScript("mpv_initialized")
    }

    /** Wczytuje przyciski z ustawień. Wołane też przy każdej zmianie podczas filmu. */
    fun setup() {
        setupJob?.cancel()
        setupJob = scope.launch(Dispatchers.IO) {
            loadMutex.withLock {
                try {
                    update()
                } catch (e: Exception) {
                    Log.e(TAG, "Error setting up custom buttons", e)
                }
            }
        }
    }

    private fun update() {
        val uiButtons = mutableListOf<CustomButtonState>()
        val scriptContent = buildString {
            val jsonString = playerPreferences.customButtons.get()
            if (advancedPreferences.enableLuaScripts.get() && jsonString.isNotBlank()) {
                val data = parseCustomButtons(jsonString)
                _grid.value = data.grid
                data.slots.forEachIndexed { index, btn ->
                    if (btn != null && btn.enabled) {
                        val safeId = btn.id.replace("-", "_")
                        processButton(btn, safeId, index < CB_PER_SIDE, uiButtons)
                    }
                }
            }

            if (uiButtons.isNotEmpty()) {
                append("mp.register_script_message('$UNLOAD_MESSAGE', function() mp.keep_running = false end)\n")
                append("mp.set_property_native('$CUSTOM_BUTTONS_LOADED_FLAG', '1')\n")
            }
        }

        _customButtons.value = uiButtons

        // Zmiana samego wyglądu nie dotyczy skryptu: nie uruchamiaj go wtedy od nowa
        if (scriptContent == loadedScript) return

        if (scriptContent.isEmpty()) {
            scriptPath = null
            unloadScript()
            return
        }

        val scriptsDir = File(context.filesDir, "scripts")
        if (!scriptsDir.exists()) scriptsDir.mkdirs()

        val file = File(scriptsDir, "custombuttons.lua")
        file.writeText(scriptContent)
        scriptPath = file.absolutePath

        if (isMpvReady) {
            if (!loadScript(file)) {
                Log.w(TAG, "Failed to load custombuttons.lua")
            }
        } else {
            Log.d(TAG, "Deferring custombuttons.lua load until MPV is ready")
        }
    }

    private fun reloadScript(reason: String) {
        if (!isMpvReady) return

        scope.launch(Dispatchers.IO) {
            loadMutex.withLock {
                if (!advancedPreferences.enableLuaScripts.get()) return@withLock

                val currentPath = scriptPath ?: return@withLock
                if (isScriptLoaded()) return@withLock

                val file = File(currentPath)
                if (!file.exists()) {
                    Log.w(TAG, "custombuttons.lua missing during $reason, rebuilding")
                    setup()
                    return@withLock
                }

                if (!loadScript(file)) {
                    Log.w(TAG, "custombuttons.lua load failed during $reason")
                }
            }
        }
    }

    private fun isScriptLoaded(): Boolean =
        runCatching { MPVLib.getPropertyString(CUSTOM_BUTTONS_LOADED_FLAG) == "1" }
            .getOrDefault(false)

    /** Kończy poprzednią wersję skryptu: dwie naraz wykonywałyby każde dotknięcie podwójnie. */
    private fun unloadScript() {
        if (loadedScript != null) runCatching { MPVLib.command("script-message", UNLOAD_MESSAGE) }
        loadedScript = null
        runCatching { MPVLib.setPropertyString(CUSTOM_BUTTONS_LOADED_FLAG, "0") }
    }

    private fun loadScript(file: File): Boolean {
        unloadScript()
        return runCatching {
            MPVLib.command("load-script", file.absolutePath)
            loadedScript = file.readText()
            true
        }.getOrElse {
            Log.w(TAG, "load-script failed: ${it.message}")
            false
        }
    }

    fun callButton(id: String) {
        val safeId = id.replace("-", "_")
        MPVLib.command("script-message", "call_button_$safeId")
    }

    fun callButtonLongPress(id: String) {
        val safeId = id.replace("-", "_")
        MPVLib.command("script-message", "call_button_long_$safeId")
    }

    fun callFieldLongPress(id: String, field: Int) {
        val safeId = id.replace("-", "_")
        MPVLib.command("script-message", "call_button_field_${safeId}_$field")
    }

    private fun StringBuilder.processButton(
        btn: CustomButton,
        safeId: String,
        isLeft: Boolean,
        uiList: MutableList<CustomButtonState>,
    ) {
        val label = btn.title
        val command = btn.content
        val longPressCommand = btn.longPressContent
        val onStartup = btn.onStartup
        if (label.isNotBlank()) {
            uiList.add(CustomButtonState(btn, isLeft))

            if (onStartup.isNotBlank()) {
                append(onStartup)
                append("\n")
            }

            if (command.isNotBlank()) {
                append(
                    """
                    function button_${safeId}()
                        ${command}
                    end
                    mp.register_script_message('call_button_${safeId}', button_${safeId})
                    """.trimIndent()
                )
                append("\n")
            }

            if (btn.isPill) {
                btn.pillFields.forEachIndexed { i, field ->
                    if (field.longMode == PILL_LONG_LUA && field.longLua.isNotBlank()) {
                        append("mp.register_script_message('call_button_field_${safeId}_$i', function()\n${field.longLua}\nend)\n")
                    }
                }
            }

            if (longPressCommand.isNotBlank()) {
                append(
                    """
                    function button_long_${safeId}()
                        ${longPressCommand}
                    end
                    mp.register_script_message('call_button_long_${safeId}', button_long_${safeId})
                    """.trimIndent()
                )
                append("\n")
            }
        }
    }
}
