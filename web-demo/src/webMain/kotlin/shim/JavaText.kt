@file:Suppress("PackageDirectoryMismatch")
package java.text

import shim.Js

object Normalizer {
    enum class Form { NFD }
    fun normalize(text: String, form: Form) = Js.decompose(text)
}

class CollationKey(private val text: String) : Comparable<CollationKey> {
    override fun compareTo(other: CollationKey) = Js.compare(text, other.text)
}

class Collator {
    var strength = PRIMARY
    fun getCollationKey(text: String) = CollationKey(text)
    companion object {
        const val PRIMARY = 0
        fun getInstance() = Collator()
    }
}
