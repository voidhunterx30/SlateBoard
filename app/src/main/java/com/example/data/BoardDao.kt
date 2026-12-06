package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface BoardDao {

    @Query(
        """
        SELECT b.id, b.title, b.defaultSurface, b.defaultGrid, b.activeSlideIndex, b.updatedAt,
               COUNT(s.id) AS slideCount,
               (SELECT s2.backgroundImagePath FROM slides s2
                WHERE s2.boardId = b.id AND s2.backgroundImagePath IS NOT NULL
                ORDER BY s2.orderIndex ASC LIMIT 1) AS previewImagePath
        FROM boards b
        LEFT JOIN slides s ON s.boardId = b.id
        GROUP BY b.id
        ORDER BY b.updatedAt DESC
        """
    )
    fun observeBoardSummaries(): Flow<List<BoardWithMetaRow>>

    @Query("SELECT * FROM boards WHERE id = :boardId LIMIT 1")
    suspend fun getBoardById(boardId: String): BoardEntity?

    @Query("SELECT * FROM boards ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getMostRecentBoard(): BoardEntity?

    @Query("SELECT * FROM slides WHERE boardId = :boardId ORDER BY orderIndex ASC")
    suspend fun getSlidesForBoard(boardId: String): List<SlideEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBoard(board: BoardEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSlide(slide: SlideEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSlides(slides: List<SlideEntity>)

    @Query("UPDATE boards SET title = :title, updatedAt = :updatedAt WHERE id = :boardId")
    suspend fun renameBoard(boardId: String, title: String, updatedAt: Long)

    @Query(
        "UPDATE boards SET defaultSurface = :surface, defaultGrid = :grid, updatedAt = :updatedAt WHERE id = :boardId"
    )
    suspend fun updateBoardStyle(boardId: String, surface: String, grid: String, updatedAt: Long)

    @Query("UPDATE boards SET activeSlideIndex = :index, updatedAt = :updatedAt WHERE id = :boardId")
    suspend fun updateActiveSlideIndex(boardId: String, index: Int, updatedAt: Long)

    @Query("UPDATE boards SET updatedAt = :updatedAt WHERE id = :boardId")
    suspend fun touchBoard(boardId: String, updatedAt: Long)

    @Query("DELETE FROM slides WHERE id = :slideId")
    suspend fun deleteSlideById(slideId: String)

    @Query("DELETE FROM slides WHERE boardId = :boardId")
    suspend fun deleteSlidesForBoard(boardId: String)

    @Query("DELETE FROM boards WHERE id = :boardId")
    suspend fun deleteBoardById(boardId: String)

    @Transaction
    suspend fun replaceBoardSlides(boardId: String, slides: List<SlideEntity>, updatedAt: Long) {
        deleteSlidesForBoard(boardId)
        upsertSlides(slides)
        touchBoard(boardId, updatedAt)
    }
}
