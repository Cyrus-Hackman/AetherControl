package com.aethercontrol.layout

import java.io.File

/**
 * Data models representing a parsed Monect (.mlo) custom control layout.
 *
 * A `.mlo` file is a ZIP archive containing:
 * - `layout.xml` describing metadata, pages, normalized control shapes, and input bindings
 * - `res/drawable/` PNG/image assets referenced by control icons and backgrounds
 */
data class MloLayout(
    val id: String,
    val name: String,
    val version: String = "1.0",
    val orientation: String = "landscape",
    val isFullScreen: Boolean = true,
    val description: String = "",
    val author: String = "",
    val email: String = "",
    val pages: List<MloPage> = emptyList(),
    val directory: File? = null,
) {
    /** Resolve a drawable filename referenced in layout.xml inside this layout's extracted directory. */
    fun resolveDrawable(name: String?): File? {
        if (name.isNullOrBlank() || directory == null) return null
        val clean = name.trim().replace('\\', '/').substringAfterLast('/')
        if (clean.isEmpty()) return null
        val candidates = listOf(
            File(directory, "res/drawable/$clean"),
            File(directory, "res/drawable-nodpi/$clean"),
            File(directory, name.trim().removePrefix("/")),
        )
        return candidates.firstOrNull { it.isFile && it.canonicalPath.startsWith(directory.canonicalPath) }
    }
}

data class MloPage(
    val name: String = "page 1",
    val icon: String = "",
    val type: Int = 0,
    val controls: List<MloControl> = emptyList(),
)

/** Normalized screen coordinates in [0.0, 1.0]. */
data class MloShape(
    val left: Float = 0f,
    val top: Float = 0f,
    val width: Float = 0.1f,
    val height: Float = 0.1f,
)

data class MloAxisBinding(
    val device: Int = 9,
    val type: Int = 0,
)

sealed class MloInputAction {
    /**
     * Xbox 360 controller input action:
     * - keyType = 0: digital button (action 0=down, 1=up; value = Monect X360 button code)
     * - keyType = 1: Left Trigger (LT) analog/digital (value = -1 pressed, 0 released, or 0..1)
     * - keyType = 2: Right Trigger (RT) analog/digital (value = -1 pressed, 0 released, or 0..1)
     */
    data class X360Input(
        val playerId: Int = 0,
        val keyType: Int = 0,
        val action: Int = 0,
        val value: Int = 0,
    ) : MloInputAction()

    /** Keyboard input action using USB HID usage ID (e.g. 4='A', 26='W', 40=Enter). */
    data class KeyboardInput(
        val action: Int = 0,
        val keyCode: Int = 0,
    ) : MloInputAction()

    /** Mouse button or movement action. */
    data class MouseInput(
        val action: Int = 0,
        val button: Int = 0,
        val dx: Int = 0,
        val dy: Int = 0,
    ) : MloInputAction()
}

sealed class MloControl {
    abstract val shape: MloShape

    data class Button(
        val name: String = "",
        override val shape: MloShape = MloShape(),
        val upIcon: String = "",
        val downIcon: String = "",
        val upBackground: String = "",
        val downBackground: String = "",
        val downInputs: List<MloInputAction> = emptyList(),
        val upInputs: List<MloInputAction> = emptyList(),
        val holdTriggerDuration: Int = -1,
        val needConfirm: Boolean = false,
    ) : MloControl()

    data class Joystick(
        val name: String = "",
        val type: String = "axis",
        override val shape: MloShape = MloShape(),
        val background: String = "",
        val ball: String = "",
        val xAxis: MloAxisBinding? = null,
        val yAxis: MloAxisBinding? = null,
        val downInputs: List<MloInputAction> = emptyList(),
        val upInputs: List<MloInputAction> = emptyList(),
    ) : MloControl()

    data class DPad(
        val name: String = "D-Pad",
        override val shape: MloShape = MloShape(),
        val background: String = "",
        val downInputs: List<MloInputAction> = emptyList(),
        val upInputs: List<MloInputAction> = emptyList(),
    ) : MloControl()

    data class Touchpad(
        val name: String = "Touchpad",
        override val shape: MloShape = MloShape(),
        val background: String = "",
    ) : MloControl()

    data class Slider(
        val name: String = "",
        override val shape: MloShape = MloShape(),
        val background: String = "",
        val ball: String = "",
        val isVertical: Boolean = false,
        val xAxis: MloAxisBinding? = null,
        val yAxis: MloAxisBinding? = null,
        val downInputs: List<MloInputAction> = emptyList(),
        val upInputs: List<MloInputAction> = emptyList(),
    ) : MloControl()
}
