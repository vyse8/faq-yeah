package app.faqyeah

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Lets any launcher or emulator say what is being played: action app.faqyeah.PLAYING, with the text extra "game". */
class PlayingReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val game = i.getStringExtra("game")?.take(200)?.trim().orEmpty(); if (game.isEmpty()) return
        ReaderActivity.current?.playing(game, "your launcher")
    }
}
