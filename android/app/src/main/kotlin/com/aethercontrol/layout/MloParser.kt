package com.aethercontrol.layout

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.InputStream

/**
 * Pull-parser for Monect `.mlo` `layout.xml` files.
 *
 * Unknown tags and optional attributes are skipped gracefully so any `.mlo`
 * layout version (1.0 / 1.1 / 1.2 / custom variants) can be imported safely.
 */
object MloParser {

    fun parse(inputStream: InputStream, id: String, directory: File? = null): MloLayout {
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
        }
        val parser = factory.newPullParser()
        parser.setInput(inputStream, "UTF-8")

        var name = id
        var version = "1.0"
        var orientation = "landscape"
        var isFullScreen = true
        var description = ""
        var author = ""
        var email = ""
        val pages = mutableListOf<MloPage>()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "layout" -> {
                        version = parser.getAttributeValue(null, "version") ?: version
                        name = parser.getAttributeValue(null, "name") ?: name
                        orientation = parser.getAttributeValue(null, "orientation") ?: orientation
                        isFullScreen = parser.getAttributeValue(null, "isFullScreen")?.toBooleanStrictOrNull() ?: true
                    }
                    "description" -> description = readText(parser)
                    "author" -> author = readText(parser)
                    "email" -> email = readText(parser)
                    "page" -> pages.add(parsePage(parser))
                }
            }
            event = parser.next()
        }

        return MloLayout(
            id = id,
            name = name.ifBlank { id },
            version = version,
            orientation = orientation,
            isFullScreen = isFullScreen,
            description = description,
            author = author,
            email = email,
            pages = pages,
            directory = directory,
        )
    }

    private fun parsePage(parser: XmlPullParser): MloPage {
        val pageName = parser.getAttributeValue(null, "name") ?: "Page"
        val icon = parser.getAttributeValue(null, "icon") ?: ""
        val type = parser.getAttributeValue(null, "type")?.toIntOrNull() ?: 0
        val controls = mutableListOf<MloControl>()

        val startDepth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == startDepth)) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "button" -> controls.add(parseButton(parser))
                    "joystick" -> controls.add(parseJoystick(parser))
                    "dpad", "direction" -> controls.add(parseDPad(parser))
                    "touchpad" -> controls.add(parseTouchpad(parser))
                    "slider" -> controls.add(parseSlider(parser))
                }
            }
            event = parser.next()
        }

        return MloPage(name = pageName, icon = icon, type = type, controls = controls)
    }

    private fun parseButton(parser: XmlPullParser): MloControl.Button {
        var name = ""
        var shape = MloShape()
        var upIcon = ""
        var downIcon = ""
        var upBg = ""
        var downBg = ""
        val downInputs = mutableListOf<MloInputAction>()
        val upInputs = mutableListOf<MloInputAction>()
        var holdTriggerDuration = -1
        var needConfirm = false

        val startDepth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == startDepth)) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "name" -> name = readText(parser)
                    "shape" -> shape = parseShape(parser)
                    "upIcon" -> upIcon = readText(parser)
                    "downIcon" -> downIcon = readText(parser)
                    "background" -> {
                        val (up, down) = parseBackground(parser)
                        upBg = up
                        downBg = down
                    }
                    "downInputs" -> downInputs.addAll(parseInputList(parser))
                    "upInputs" -> upInputs.addAll(parseInputList(parser))
                    "holdTriggerDuration" -> holdTriggerDuration = readText(parser).toIntOrNull() ?: -1
                    "needConfirm" -> needConfirm = readText(parser).toBooleanStrictOrNull() ?: false
                    else -> skipTag(parser)
                }
            }
            event = parser.next()
        }

        return MloControl.Button(
            name = name,
            shape = shape,
            upIcon = upIcon,
            downIcon = downIcon,
            upBackground = upBg,
            downBackground = downBg,
            downInputs = downInputs,
            upInputs = upInputs,
            holdTriggerDuration = holdTriggerDuration,
            needConfirm = needConfirm,
        )
    }

    private fun parseJoystick(parser: XmlPullParser): MloControl.Joystick {
        val type = parser.getAttributeValue(null, "type") ?: "axis"
        var name = ""
        var shape = MloShape()
        var background = ""
        var ball = ""
        var xAxis: MloAxisBinding? = null
        var yAxis: MloAxisBinding? = null
        val downInputs = mutableListOf<MloInputAction>()
        val upInputs = mutableListOf<MloInputAction>()

        val startDepth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == startDepth)) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "name" -> name = readText(parser)
                    "shape" -> shape = parseShape(parser)
                    "background" -> background = readText(parser)
                    "ball" -> ball = readText(parser)
                    "xAxis" -> xAxis = parseAxis(parser)
                    "yAxis" -> yAxis = parseAxis(parser)
                    "downInputs" -> downInputs.addAll(parseInputList(parser))
                    "upInputs" -> upInputs.addAll(parseInputList(parser))
                    else -> skipTag(parser)
                }
            }
            event = parser.next()
        }

        return MloControl.Joystick(
            name = name,
            type = type,
            shape = shape,
            background = background,
            ball = ball,
            xAxis = xAxis,
            yAxis = yAxis,
            downInputs = downInputs,
            upInputs = upInputs,
        )
    }

    private fun parseDPad(parser: XmlPullParser): MloControl.DPad {
        var name = "D-Pad"
        var shape = MloShape()
        var background = ""
        val downInputs = mutableListOf<MloInputAction>()
        val upInputs = mutableListOf<MloInputAction>()

        val startDepth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == startDepth)) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "name" -> name = readText(parser)
                    "shape" -> shape = parseShape(parser)
                    "background" -> background = readText(parser)
                    "downInputs" -> downInputs.addAll(parseInputList(parser))
                    "upInputs" -> upInputs.addAll(parseInputList(parser))
                    else -> skipTag(parser)
                }
            }
            event = parser.next()
        }

        return MloControl.DPad(
            name = name,
            shape = shape,
            background = background,
            downInputs = downInputs,
            upInputs = upInputs,
        )
    }

    private fun parseTouchpad(parser: XmlPullParser): MloControl.Touchpad {
        var name = "Touchpad"
        var shape = MloShape()
        var background = ""

        val startDepth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == startDepth)) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "name" -> name = readText(parser)
                    "shape" -> shape = parseShape(parser)
                    "background" -> background = readText(parser)
                    else -> skipTag(parser)
                }
            }
            event = parser.next()
        }

        return MloControl.Touchpad(name = name, shape = shape, background = background)
    }

    private fun parseSlider(parser: XmlPullParser): MloControl.Slider {
        var name = ""
        var shape = MloShape()
        var background = ""
        var ball = ""
        val isVertical = parser.getAttributeValue(null, "orientation")?.equals("vertical", true) == true
        var xAxis: MloAxisBinding? = null
        var yAxis: MloAxisBinding? = null
        val downInputs = mutableListOf<MloInputAction>()
        val upInputs = mutableListOf<MloInputAction>()

        val startDepth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == startDepth)) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "name" -> name = readText(parser)
                    "shape" -> shape = parseShape(parser)
                    "background" -> background = readText(parser)
                    "ball" -> ball = readText(parser)
                    "xAxis" -> xAxis = parseAxis(parser)
                    "yAxis" -> yAxis = parseAxis(parser)
                    "downInputs" -> downInputs.addAll(parseInputList(parser))
                    "upInputs" -> upInputs.addAll(parseInputList(parser))
                    else -> skipTag(parser)
                }
            }
            event = parser.next()
        }

        return MloControl.Slider(
            name = name,
            shape = shape,
            background = background,
            ball = ball,
            isVertical = isVertical,
            xAxis = xAxis,
            yAxis = yAxis,
            downInputs = downInputs,
            upInputs = upInputs,
        )
    }

    private fun parseShape(parser: XmlPullParser): MloShape {
        val left = parser.getAttributeValue(null, "left")?.toFloatOrNull() ?: 0f
        val top = parser.getAttributeValue(null, "top")?.toFloatOrNull() ?: 0f
        val width = parser.getAttributeValue(null, "width")?.toFloatOrNull() ?: 0.1f
        val height = parser.getAttributeValue(null, "height")?.toFloatOrNull() ?: 0.1f
        skipTag(parser)
        return MloShape(left, top, width, height)
    }

    private fun parseAxis(parser: XmlPullParser): MloAxisBinding {
        val device = parser.getAttributeValue(null, "device")?.toIntOrNull() ?: 9
        val type = parser.getAttributeValue(null, "type")?.toIntOrNull() ?: 0
        skipTag(parser)
        return MloAxisBinding(device = device, type = type)
    }

    private fun parseBackground(parser: XmlPullParser): Pair<String, String> {
        var up = ""
        var down = ""
        val startDepth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == startDepth)) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "up" -> up = readText(parser)
                    "down" -> down = readText(parser)
                    else -> skipTag(parser)
                }
            }
            event = parser.next()
        }
        return up to down
    }

    private fun parseInputList(parser: XmlPullParser): List<MloInputAction> {
        val actions = mutableListOf<MloInputAction>()
        val startDepth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == startDepth)) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "x360ControllerInput" -> actions.add(parseX360Input(parser))
                    "keyboardInput" -> actions.add(parseKeyboardInput(parser))
                    "mouseInput" -> actions.add(parseMouseInput(parser))
                    else -> skipTag(parser)
                }
            }
            event = parser.next()
        }
        return actions
    }

    private fun parseX360Input(parser: XmlPullParser): MloInputAction.X360Input {
        var playerId = 0
        var keyType = 0
        var action = 0
        var value = 0
        val startDepth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == startDepth)) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "playerID" -> playerId = readText(parser).toIntOrNull() ?: 0
                    "keyType" -> keyType = readText(parser).toIntOrNull() ?: 0
                    "action" -> action = readText(parser).toIntOrNull() ?: 0
                    "value" -> value = readText(parser).toIntOrNull() ?: 0
                    else -> skipTag(parser)
                }
            }
            event = parser.next()
        }
        return MloInputAction.X360Input(playerId, keyType, action, value)
    }

    private fun parseKeyboardInput(parser: XmlPullParser): MloInputAction.KeyboardInput {
        var action = 0
        var keyCode = 0
        val startDepth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == startDepth)) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "action" -> action = readText(parser).toIntOrNull() ?: 0
                    "value" -> keyCode = readText(parser).toIntOrNull() ?: 0
                    else -> skipTag(parser)
                }
            }
            event = parser.next()
        }
        return MloInputAction.KeyboardInput(action, keyCode)
    }

    private fun parseMouseInput(parser: XmlPullParser): MloInputAction.MouseInput {
        var action = 0
        var button = 0
        var dx = 0
        var dy = 0
        val startDepth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == startDepth)) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "action" -> action = readText(parser).toIntOrNull() ?: 0
                    "button", "value" -> button = readText(parser).toIntOrNull() ?: 0
                    "dx", "x" -> dx = readText(parser).toIntOrNull() ?: 0
                    "dy", "y" -> dy = readText(parser).toIntOrNull() ?: 0
                    else -> skipTag(parser)
                }
            }
            event = parser.next()
        }
        return MloInputAction.MouseInput(action, button, dx, dy)
    }

    private fun readText(parser: XmlPullParser): String {
        var result = ""
        if (parser.next() == XmlPullParser.TEXT) {
            result = parser.text?.trim() ?: ""
            parser.nextTag()
        }
        return result
    }

    private fun skipTag(parser: XmlPullParser) {
        if (parser.isEmptyElementTag) return
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> return
            }
        }
    }
}
