package port.sims3

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.Bundle

/** Gives the stored lives to the "own" build, and only to be read. It does not start the game. */
class LivesProvider : ContentProvider() {
    override fun onCreate() = true
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        // the system does not check the permission of a call by itself
        context!!.enforceCallingPermission("port.sims3.permission.READ_LIVES", null)
        if (method != "read") return null
        return Bundle().apply { putByteArray("sdk", Stores(context!!).load("sdk")) }
    }
    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, order: String?) = null
    override fun getType(uri: Uri) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, selection: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
}
