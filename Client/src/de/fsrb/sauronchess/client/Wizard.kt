package de.fsrb.sauronchess.client

import korlibs.image.color.*
import korlibs.io.net.http.*
import korlibs.io.serialization.json.*
import korlibs.io.stream.*
import korlibs.korge.input.*
import korlibs.korge.scene.*
import korlibs.korge.view.*
import korlibs.korge.view.align.*
import korlibs.math.geom.*
import kotlinx.coroutines.*

class Slot(var roundRect: RoundRect, var number: Int) : Container() {
    init {
        roundRect.addTo(this)
    }
}

class Wizard : Scene() {

    private var maxSlots = 4
    private var slots: MutableList<Slot> = mutableListOf()
    private lateinit var whiteQueen: RoundRect
    private lateinit var blackQueen: RoundRect
    private val backgroundSize = Size(100, 100)
    private val corners = RectCorners(10)
    private lateinit var onlinePlayButton: RoundRect
    private lateinit var offlinePlayButton: RoundRect
    private lateinit var slotBackground: RoundRect

    private fun updateColors() {
        for (rr in slots) {
            rr.roundRect.color = if (Game.currentSlot == rr.number) Colors.GREEN else Colors.RED

        }
    }

    private fun updateOnlinePlayButtonColors() {
        onlinePlayButton.color = if (Game.onlinePlay) Colors.GREEN else Colors.RED
    }

    override suspend fun SContainer.sceneMain() {

        reloadPictures()

        if (UserSettings.autoStart) changeScene(true)


        offlinePlayButton = roundRect(Size(200, 100), corners, ThemeColors.whiteModeWhite).centerOnStage()
        offlinePlayButton.onClick {
            changeScene(true)
        }
        text("Play locally", 40, ThemeColors.whiteModeBlack).addTo(offlinePlayButton).centerOn(offlinePlayButton)

        val positioner = roundRect(Size(250, 150), corners).apply {
            centerOnStage()
            visible = false
        }
        slotBackground = roundRect(Size(DisplayConfig.screenWidth - 50, 150), corners) {
            centerXOnStage()
            alignBottomToTopOf(positioner, 30)
            visible = false
        }

        whiteQueen = roundRect(backgroundSize, corners, ThemeColors.whiteModeWhite).apply {
            centerYOnStage()
            positionX(DisplayConfig.screenWidth / 3)
            alignLeftToLeftOf(positioner, 10)
            addChild(Image(Images.whiteQueen!!).centerOn(this))
            onClick { changeScene(true) }
            visible = false
        }.addTo(this)

        blackQueen = roundRect(backgroundSize, corners, ThemeColors.whiteModeWhite).apply {
            centerYOnStage()

            alignRightToRightOf(positioner, 10)
            addChild(Image(Images.blackQueen!!).centerOn(this))
            onClick { changeScene(false) }
            visible = false
        }.addTo(this)


        onlinePlayButton = roundRect(backgroundSize, corners).apply { color = Colors.RED }
        text("Play\nOnline", 30).zIndex(5).centerOn(onlinePlayButton)

        if (UserSettings.autoOnlineMode) {
            Game.onlinePlay = true
            updateOnlinePlayButtonColors()
            updateOnline()
        }

        onlinePlayButton.onClick {
            Game.onlinePlay = !Game.onlinePlay
            updateOnlinePlayButtonColors()
            if (Game.onlinePlay) updateOnline() else removeSlots()
        }
    }

    private fun removeSlots() {
        for (slot in slots) slot.removeFromParent()
        slots.clear()
    }


    private fun Container.updateOnline() {
        launch {
            println("Trying to connect to server")
            val client = HttpClient()
            try {
                // This fails if the server is down
                client.endpoint("http$protocolSecurity://$serverAddress:$serverPort").request(Http.Method.GET, "check")
                Game.onlinePlay = true
                println("Online play enabled!")

            } catch (e: Throwable) {
                Game.onlinePlay = false
                println("Server offline, disabling online play: $e")
                removeSlots()
            }
        }.invokeOnCompletion {
            updateOnlinePlayButtonColors()
            whiteQueen.visible = Game.onlinePlay
            blackQueen.visible = Game.onlinePlay
            offlinePlayButton.visible = !Game.onlinePlay
            if (Game.onlinePlay) {
                for (integer in 1..maxSlots) {
                    Slot(RoundRect(backgroundSize, corners), integer).apply {
                        addTo(this@updateOnline)
                        val padding = ((slotBackground.width - maxSlots * width)) / (maxSlots + 1)
                        println(padding)
                        if (slots.size != 0) {
                            alignLeftToRightOf(slots.last(), padding)
                        } else {
                            alignLeftToLeftOf(slotBackground, padding)
                        }
                        centerYOn(slotBackground)
                        addTo(slots)
                        zIndex(5)
                    }
                }
                updateColors()
                for (slot in slots) {
                    slot.onClick {
                        Game.currentSlot = slot.number
                        updateSlots()
                    }
                }
                updateSlots()
            }
        }
    }

    private fun updateSlots() {
        updateColors()
        launch {
            val response = HttpClient().endpoint("http$protocolSecurity://$serverAddress:$serverPort")
                .request(Http.Method.GET, ("get_slot" + Game.currentSlot))
            val map: Map<*, *> = response.decode().fromJson() as Map<*, *>
            println("Slot map (Slot: ${Game.currentSlot}): $map")
            whiteQueen.visible = map["player1"] == null
            blackQueen.visible = map["player2"] == null
        }
    }

    private fun changeScene(isWhite: Boolean) {
        Game.userIsWhite = isWhite
        UserSettings.whiteOnBottom = isWhite
        Game.sceneContainer.launch { Game.sceneContainer.changeTo { GameScene() } }
    }
}

suspend fun HttpClient.Response.decode(): String {
    return this.content.readAll().decodeToString()
}
