@file:Suppress("UNUSED_PARAMETER")
package android.app

import android.content.Context
import com.multilingo.app.Permissions

open class Application : Context()

/** The one screen of the iOS app. */
open class Activity : Context() {
    /** iOS asks once: after a "no", only its Settings can change it. */
    fun shouldShowRequestPermissionRationale(permission: String) = Permissions.canAsk(permission)
}
