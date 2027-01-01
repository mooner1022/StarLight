package dev.mooner.starlight.ui.main

import android.view.View

/**
 * The main screen as its pages see it: the open page may put a bar of its own at the end of the window for as long as
 * it has something to do there, such as the home tab while its widgets are edited. In a narrow window that bar stands
 * in for the tabs; beside the rail of a wide one it floats over the page.
 */
interface PageBarHost {

    /** The bar of the open page, or null while the place is the tabs' own. */
    var pageBar: View?
}
