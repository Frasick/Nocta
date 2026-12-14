/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.bot

import com.exteragram.messenger.botToken

/**
 * The object user Python code sees as "nocta":
 *
 *   nocta.send(chat_id, "text")
 *   nocta.log("something")
 *   nocta.token()
 */
object NoctaBotBridge {

    fun send(chatId: Long, text: String) {
        NoctaBot.sendMessage(chatId, text)
    }

    fun log(text: String) {
        NoctaBot.addExternalLog(text)
    }

    fun token(): String = botToken
}
