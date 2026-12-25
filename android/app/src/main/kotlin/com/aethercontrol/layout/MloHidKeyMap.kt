package com.aethercontrol.layout

import com.aethercontrol.network.NetworkManager

/**
 * Translates Monect (.mlo) input bindings into AetherControl protocol calls.
 *
 * Covers:
 * - Xbox 360 controller buttons (keyType = 0)
 * - Xbox 360 analog triggers LT/RT (keyType = 1 / 2)
 * - Joystick axes (xAxis / yAxis)
 * - USB HID keyboard usage codes (used by keyboard/WASD .mlo layouts)
 * - Mouse button clicks
 */
object MloInputMapper {

    /**
     * Maps Monect `x360ControllerInput` button `value` (when `keyType == 0`)
     * to AetherControl server `GamepadButton` IDs (see `protocol/messages.py`).
     */
    fun mapX360Button(monectValue: Int): Int? = when (monectValue) {
        0 -> 13  // D-Pad Up    -> DPAD_UP
        1 -> 14  // D-Pad Down  -> DPAD_DOWN
        2 -> 15  // D-Pad Left  -> DPAD_LEFT
        3 -> 16  // D-Pad Right -> DPAD_RIGHT
        4 -> 9   // START       -> START
        5 -> 8   // BACK        -> SELECT
        6 -> 11  // LS          -> THUMBL
        7 -> 12  // RS          -> THUMBR
        8 -> 4   // LB          -> TL
        9 -> 5   // RB          -> TR
        10 -> 10 // GUIDE       -> MODE
        12 -> 0  // A           -> BTN_A
        13 -> 1  // B           -> BTN_B
        14 -> 2  // X           -> BTN_X
        15 -> 3  // Y           -> BTN_Y
        else -> null
    }

    /**
     * Maps Monect joystick `<xAxis type="..."/>` / `<yAxis type="..."/>`
     * to AetherControl server `GamepadAxis` IDs:
     * 0=LS_X, 1=LS_Y, 2=RS_X, 3=RS_Y, 4=LT, 5=RT
     */
    fun mapJoystickAxis(axis: MloAxisBinding?, isX: Boolean, fallbackIndex: Int = 0): Int {
        if (axis != null) {
            return when (axis.type) {
                1 -> 4  // LT trigger
                2 -> 5  // RT trigger
                3 -> 0  // Left stick X
                4 -> 1  // Left stick Y
                5 -> 2  // Right stick X
                6 -> 3  // Right stick Y
                else -> if (isX) fallbackIndex * 2 else fallbackIndex * 2 + 1
            }
        }
        return if (isX) fallbackIndex * 2 else fallbackIndex * 2 + 1
    }

    /**
     * Maps USB HID Keyboard/Keypad usage IDs (0x04..0xE7) to AetherControl server key names
     * matching `UInputBackend.KEY_MAP`.
     */
    fun mapHidKeyCode(hidCode: Int): String? = when (hidCode) {
        // Letters A-Z (USB HID 4..29)
        4 -> "A"; 5 -> "B"; 6 -> "C"; 7 -> "D"; 8 -> "E"; 9 -> "F"; 10 -> "G"
        11 -> "H"; 12 -> "I"; 13 -> "J"; 14 -> "K"; 15 -> "L"; 16 -> "M"; 17 -> "N"
        18 -> "O"; 19 -> "P"; 20 -> "Q"; 21 -> "R"; 22 -> "S"; 23 -> "T"; 24 -> "U"
        25 -> "V"; 26 -> "W"; 27 -> "X"; 28 -> "Y"; 29 -> "Z"
        // Number row 1-9, 0 (USB HID 30..39)
        30 -> "1"; 31 -> "2"; 32 -> "3"; 33 -> "4"; 34 -> "5"
        35 -> "6"; 36 -> "7"; 37 -> "8"; 38 -> "9"; 39 -> "0"
        // Controls
        40 -> "ENTER"
        41 -> "ESC"
        42 -> "BACKSPACE"
        43 -> "TAB"
        44 -> "SPACE"
        57 -> "CAPSLOCK"
        // Function keys F1-F12
        58 -> "F1"; 59 -> "F2"; 60 -> "F3"; 61 -> "F4"; 62 -> "F5"; 63 -> "F6"
        64 -> "F7"; 65 -> "F8"; 66 -> "F9"; 67 -> "F10"; 68 -> "F11"; 69 -> "F12"
        70 -> "PRINTSCREEN"
        71 -> "SCROLLLOCK"
        72 -> "PAUSE"
        73 -> "INSERT"
        74 -> "HOME"
        75 -> "PAGEUP"
        76 -> "DELETE"
        77 -> "END"
        78 -> "PAGEDOWN"
        // Arrows
        79 -> "RIGHT"
        80 -> "LEFT"
        81 -> "DOWN"
        82 -> "UP"
        // Numpad
        83 -> "NUMLOCK"
        84 -> "KPSLASH"
        85 -> "KPASTERISK"
        86 -> "KPMINUS"
        87 -> "KPPLUS"
        88 -> "KPENTER"
        89 -> "KP1"; 90 -> "KP2"; 91 -> "KP3"; 92 -> "KP4"; 93 -> "KP5"
        94 -> "KP6"; 95 -> "KP7"; 96 -> "KP8"; 97 -> "KP9"; 98 -> "KP0"
        99 -> "KPDOT"
        // Modifiers
        224 -> "LCTRL"
        225 -> "LSHIFT"
        226 -> "LALT"
        227 -> "LMETA"
        228 -> "RCTRL"
        229 -> "RSHIFT"
        230 -> "RALT"
        231 -> "RMETA"
        else -> null
    }

    /** Execute a list of MLO input actions against [networkManager]. */
    fun dispatchActions(
        actions: List<MloInputAction>,
        isDownFallback: Boolean,
        networkManager: NetworkManager,
    ) {
        for (input in actions) {
            when (input) {
                is MloInputAction.X360Input -> when (input.keyType) {
                    0 -> {
                        val buttonId = mapX360Button(input.value) ?: continue
                        val pressed = when (input.action) {
                            0 -> true
                            1 -> false
                            else -> isDownFallback
                        }
                        networkManager.sendGamepadButton(buttonId, pressed)
                    }
                    1 -> {
                        // Left Trigger (axis 4). Server maps [-1.0, 1.0] -> [0, 255].
                        val pressed = input.value != 0 || (isDownFallback && input.action == 0)
                        networkManager.sendGamepadAxis(4, if (pressed) 1.0f else -1.0f)
                    }
                    2 -> {
                        // Right Trigger (axis 5). Server maps [-1.0, 1.0] -> [0, 255].
                        val pressed = input.value != 0 || (isDownFallback && input.action == 0)
                        networkManager.sendGamepadAxis(5, if (pressed) 1.0f else -1.0f)
                    }
                }
                is MloInputAction.KeyboardInput -> {
                    val keyName = mapHidKeyCode(input.keyCode) ?: continue
                    val pressed = when (input.action) {
                        0 -> true
                        1 -> false
                        else -> isDownFallback
                    }
                    if (pressed) networkManager.sendKeyDown(keyName)
                    else networkManager.sendKeyUp(keyName)
                }
                is MloInputAction.MouseInput -> {
                    if (input.dx != 0 || input.dy != 0) {
                        networkManager.sendMouseMove(input.dx, input.dy)
                    } else {
                        val pressed = when (input.action) {
                            0 -> true
                            1 -> false
                            else -> isDownFallback
                        }
                        networkManager.sendMouseButton(input.button, pressed)
                    }
                }
            }
        }
    }
}
