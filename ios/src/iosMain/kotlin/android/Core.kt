@file:Suppress("UNUSED_PARAMETER")
package androidx.core.content

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import com.multilingo.app.Permissions

object ContextCompat {
    fun checkSelfPermission(context: Context, permission: String) =
        if (Permissions.granted(permission)) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
}

inline fun SharedPreferences.edit(action: SharedPreferences.Editor.() -> Unit) { edit().action() }
