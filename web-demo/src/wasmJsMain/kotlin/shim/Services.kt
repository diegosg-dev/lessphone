@file:Suppress("PackageDirectoryMismatch")
package app.lessphone.service

import app.lessphone.core.Note

class Held(val key: String, val pkg: String, val title: String, val text: String, val at: Long, val open: Any?) {
    val who: String get() = Note(pkg, title).who
}

object LessPhoneService { val canLock = true }
