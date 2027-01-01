package app.lessphone.data

/** As in LauncherModel, which is not compiled for the browser. */
class BackupRestore(val needsWait: Boolean, val apply: () -> Unit)
