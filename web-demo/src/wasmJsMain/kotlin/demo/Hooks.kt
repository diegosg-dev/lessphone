package demo

/** Set by the launcher's screen, see build.py. For the tour: where the user is, and ways to take them somewhere. */
object Hooks {
    var page: () -> String = { "" }
    var folder: () -> String = { "" }
    var clear: () -> Unit = {}
    var open: (List<String>) -> Unit = {}
    var menu: (String) -> Unit = {}
    var list: (Boolean) -> Unit = {}
}
