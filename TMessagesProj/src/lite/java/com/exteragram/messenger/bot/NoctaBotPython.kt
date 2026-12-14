/*

 This is the source of Nocta, a fork of exteraGram for Android.

 Based on exteraGram, Copyright @exteraGram, 2022-2026.
 Licensed under the GNU GPL v. 3 or later, with the additional terms
 in ADDITIONAL_TERMS.md at the root of the repository.

*/

package com.exteragram.messenger.bot

object NoctaBotPython {

    fun isAvailable(): Boolean = false

    fun prepare(): Boolean = false

    fun handle(code: String, text: String, chatId: Long): String? = null
}
