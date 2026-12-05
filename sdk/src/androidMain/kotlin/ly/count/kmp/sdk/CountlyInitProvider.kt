// The content provider Android starts before the app's Application.onCreate. It registers the SDK's lifecycle
// callbacks then, before any activity can start, so the SDK counts the started activities exactly and knows the
// current activity even when the app initialises the SDK after it started. It serves no content.
package ly.count.kmp.sdk

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri

/** Registers the SDK's lifecycle callbacks before the app's first activity; the SDK's manifest declares it. */
internal class CountlyInitProvider : ContentProvider() {
    override fun onCreate(): Boolean {
        val application = context?.applicationContext as? Application ?: return false
        //content providers start before Application.onCreate, so no activity can have started yet
        AndroidLifecycleBridge.register(application, fromProvider = true)
        return false
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
