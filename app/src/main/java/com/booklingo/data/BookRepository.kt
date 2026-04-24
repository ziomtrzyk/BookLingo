package com.booklingo.data

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class Book(
    val id: String,
    val title: String,
    val uri: Uri,
)

data class ReadingProgress(
    val bookId: String,
    val currentPage: Int,
    val totalPages: Int,
    val scrollOffset: Float = 0f
) {
    val percentage: Int
        get() = if (totalPages > 0) ((currentPage.toFloat() / totalPages) * 100).toInt() else 0
}

val Context.progressDataStore: DataStore<Preferences> by preferencesDataStore(name = "reading_progress")

class ProgressRepository(private val context: Context) {

    private fun pageKey(bookId: String)   = intPreferencesKey("page_$bookId")
    private fun totalKey(bookId: String)  = intPreferencesKey("total_$bookId")
    private fun scrollKey(bookId: String) = floatPreferencesKey("scroll_$bookId")
    private fun titleKey(bookId: String)  = stringPreferencesKey("title_$bookId")
    private fun uriKey(bookId: String)    = stringPreferencesKey("uri_$bookId")
    private val bookIdsKey                = stringPreferencesKey("book_ids")

    suspend fun saveProgress(progress: ReadingProgress) {
        context.progressDataStore.edit { prefs ->
            prefs[pageKey(progress.bookId)]   = progress.currentPage
            prefs[totalKey(progress.bookId)]  = progress.totalPages
            prefs[scrollKey(progress.bookId)] = progress.scrollOffset
        }
    }

    fun getProgress(bookId: String): Flow<ReadingProgress> =
        context.progressDataStore.data.map { prefs ->
            ReadingProgress(
                bookId      = bookId,
                currentPage = prefs[pageKey(bookId)]   ?: 0,
                totalPages  = prefs[totalKey(bookId)]  ?: 0,
                scrollOffset = prefs[scrollKey(bookId)] ?: 0f
            )
        }

    suspend fun saveBook(book: Book) {
        context.progressDataStore.edit { prefs ->
            prefs[titleKey(book.id)] = book.title
            prefs[uriKey(book.id)]   = book.uri.toString()
            val currentIds = prefs[bookIdsKey] ?: ""
            if (!currentIds.contains(book.id)) {
                prefs[bookIdsKey] = if (currentIds.isEmpty()) book.id else "$currentIds,${book.id}"
            }
        }
    }

    fun getAllBooks(): Flow<List<Book>> =
        context.progressDataStore.data.map { prefs ->
            val ids = prefs[bookIdsKey] ?: ""
            if (ids.isEmpty()) return@map emptyList()
            ids.split(",").mapNotNull { id ->
                val title  = prefs[titleKey(id)] ?: return@mapNotNull null
                val uriStr = prefs[uriKey(id)]   ?: return@mapNotNull null
                Book(id = id, title = title, uri = Uri.parse(uriStr))
            }
        }

    suspend fun removeBook(bookId: String) {
        context.progressDataStore.edit { prefs ->
            prefs.remove(titleKey(bookId))
            prefs.remove(uriKey(bookId))
            prefs.remove(pageKey(bookId))
            prefs.remove(totalKey(bookId))
            val currentIds = prefs[bookIdsKey] ?: ""
            prefs[bookIdsKey] = currentIds.split(",").filter { it != bookId }.joinToString(",")
        }
    }
}
