@file:Suppress("PackageDirectoryMismatch")
package app.lessphone.ui

import android.text.format.DateFormat
import java.util.Date
import shim.Context

fun clockTimeOf(at: Long) = DateFormat.getTimeFormat(Context).format(Date(at))
