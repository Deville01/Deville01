package com.beta.assistant.assistant

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import com.beta.assistant.ui.AssistActivity

class BetaSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = Session(this)

    private class Session(c: Context) : VoiceInteractionSession(c) {
        override fun onShow(args: Bundle?, showFlags: Int) {
            super.onShow(args, showFlags)
            // Hand over to our own listening screen (works over the lock screen too).
            val i = Intent(context, AssistActivity::class.java)
            if (Build.VERSION.SDK_INT >= 29) startAssistantActivity(i)
            else context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            hide()
        }
    }
}
