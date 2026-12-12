package io.github.pixelrick420.papyrus.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

// [label] is typed or positional, never an excerpt: an unlocked document leaks no text.
@Entity(
    tableName = "bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["documentId"])],
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val locationKind: Int,
    val locationUnit: Int,
    val locationFraction: Float,
    val label: String,
    val createdAt: Long,
)

@Dao
interface BookmarkDao {

    // The screen re-orders with [forFormat], which also drops rows of a foreign kind.
    @Query(
        "SELECT * FROM bookmarks WHERE documentId = :documentId " +
            "ORDER BY locationUnit, locationFraction, createdAt, id",
    )
    fun observe(documentId: Long): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE documentId = :documentId")
    suspend fun getAll(documentId: Long): List<BookmarkEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM documents WHERE id = :documentId)")
    suspend fun documentExists(documentId: Long): Boolean

    /** Fails with a foreign-key error for a document that is gone; [addIfAllowed] checks first. */
    @Insert
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Query("UPDATE bookmarks SET label = :label WHERE id = :id")
    suspend fun rename(id: Long, label: String)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun delete(id: Long)

    // WHERE EXISTS makes a since-removed document a no-op, not an FK failure; OR IGNORE covers an id that is back already.
    @Query(
        "INSERT OR IGNORE INTO bookmarks (id, documentId, locationKind, locationUnit, locationFraction, label, createdAt) " +
            "SELECT :id, :documentId, :locationKind, :locationUnit, :locationFraction, :label, :createdAt " +
            "WHERE EXISTS (SELECT 1 FROM documents WHERE id = :documentId)",
    )
    suspend fun restore(
        id: Long,
        documentId: Long,
        locationKind: Int,
        locationUnit: Int,
        locationFraction: Float,
        label: String,
        createdAt: Long,
    )

    // One transaction, so two quick taps cannot both pass the check.
    @Transaction
    suspend fun addIfAllowed(
        documentId: Long,
        location: ReadingLocation,
        label: String,
        createdAt: Long,
        limit: Int,
    ): BookmarkAdd {
        // The document may have been removed while the viewer stayed open; inserting would fail the foreign key.
        if (!documentExists(documentId)) return BookmarkAdd.NotInLibrary
        val existing = getAll(documentId).mapNotNull { it.toLocation() }
        return when (decideBookmark(existing, location, limit)) {
            BookmarkDecision.ALREADY_BOOKMARKED -> BookmarkAdd.AlreadyBookmarked
            BookmarkDecision.LIMIT_REACHED -> BookmarkAdd.LimitReached
            BookmarkDecision.ADD -> {
                val row = BookmarkEntity(
                    documentId = documentId,
                    locationKind = location.kind.code,
                    locationUnit = location.unit,
                    locationFraction = location.fraction,
                    label = label,
                    createdAt = createdAt,
                )
                BookmarkAdd.Added(row.copy(id = insert(row)))
            }
        }
    }
}
