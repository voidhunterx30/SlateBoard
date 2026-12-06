package com.example.data

import android.content.Context
import com.example.model.BoardSummary
import com.example.model.CanvasSurface
import com.example.model.GridPattern
import com.example.model.SlideContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class LoadedBoard(
    val id: String,
    val title: String,
    val defaultSurface: CanvasSurface,
    val defaultGrid: GridPattern,
    val activeSlideIndex: Int,
    val slides: List<SlideContent>
)

class BoardRepository(
    private val context: Context,
    private val dao: BoardDao
) {

    fun observeBoards(): Flow<List<BoardSummary>> =
        dao.observeBoardSummaries().map { rows ->
            rows.map { row ->
                BoardSummary(
                    id = row.id,
                    title = row.title,
                    defaultSurface = CanvasSurface.fromName(row.defaultSurface),
                    defaultGrid = GridPattern.fromName(row.defaultGrid),
                    slideCount = row.slideCount.coerceAtLeast(1),
                    activeSlideIndex = row.activeSlideIndex,
                    updatedAt = row.updatedAt,
                    previewImagePath = row.previewImagePath
                )
            }
        }

    fun boardMediaDir(boardId: String): File {
        val dir = File(context.filesDir, "boards/$boardId")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun loadBoard(boardId: String): LoadedBoard? = withContext(Dispatchers.IO) {
        val entity = dao.getBoardById(boardId) ?: return@withContext null
        val slideEntities = dao.getSlidesForBoard(boardId)
        val slides = if (slideEntities.isEmpty()) {
            val blank = SlideContent(boardId = boardId, orderIndex = 0)
            dao.upsertSlide(blank.toEntity())
            listOf(blank)
        } else {
            slideEntities.map { it.toDomain() }
        }
        LoadedBoard(
            id = entity.id,
            title = entity.title,
            defaultSurface = CanvasSurface.fromName(entity.defaultSurface),
            defaultGrid = GridPattern.fromName(entity.defaultGrid),
            activeSlideIndex = entity.activeSlideIndex.coerceIn(0, slides.lastIndex),
            slides = slides
        )
    }

    suspend fun loadOrCreateInitialBoard(preferredBoardId: String?): LoadedBoard =
        withContext(Dispatchers.IO) {
            if (!preferredBoardId.isNullOrBlank()) {
                loadBoard(preferredBoardId)?.let { return@withContext it }
            }
            val recent = dao.getMostRecentBoard()
            if (recent != null) {
                loadBoard(recent.id)?.let { return@withContext it }
            }
            createBoard(
                title = "Live Session 1",
                surface = CanvasSurface.STUDIO_CHALK,
                grid = GridPattern.DOTS
            )
        }

    suspend fun createBoard(
        title: String,
        surface: CanvasSurface = CanvasSurface.STUDIO_CHALK,
        grid: GridPattern = GridPattern.DOTS
    ): LoadedBoard = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        val board = BoardEntity(
            id = id,
            title = title.trim().ifEmpty { "Untitled Board" },
            defaultSurface = surface.name,
            defaultGrid = grid.name,
            activeSlideIndex = 0,
            updatedAt = now,
            createdAt = now
        )
        val firstSlide = SlideContent(
            id = UUID.randomUUID().toString(),
            boardId = id,
            orderIndex = 0
        )
        dao.upsertBoard(board)
        dao.upsertSlide(firstSlide.toEntity(now))
        LoadedBoard(
            id = id,
            title = board.title,
            defaultSurface = surface,
            defaultGrid = grid,
            activeSlideIndex = 0,
            slides = listOf(firstSlide)
        )
    }

    suspend fun duplicateBoard(sourceBoardId: String): LoadedBoard? = withContext(Dispatchers.IO) {
        val source = loadBoard(sourceBoardId) ?: return@withContext null
        val now = System.currentTimeMillis()
        val newId = UUID.randomUUID().toString()
        val targetDir = boardMediaDir(newId)

        val copiedFileMap = mutableMapOf<String, String>()
        fun copyMediaIfNeeded(path: String?): String? {
            if (path.isNullOrBlank()) return null
            copiedFileMap[path]?.let { return it }
            val src = File(path)
            if (!src.exists()) return null
            val ext = src.extension.ifEmpty { "png" }
            val dst = File(targetDir, "${UUID.randomUUID()}.$ext")
            return runCatching {
                src.copyTo(dst, overwrite = true)
                dst.absolutePath.also { copiedFileMap[path] = it }
            }.getOrNull()
        }

        val newSlides = source.slides.mapIndexed { idx, slide ->
            slide.copy(
                id = UUID.randomUUID().toString(),
                boardId = newId,
                orderIndex = idx,
                backgroundImagePath = copyMediaIfNeeded(slide.backgroundImagePath),
                images = slide.images.map { img ->
                    img.copy(
                        id = UUID.randomUUID().toString(),
                        filePath = copyMediaIfNeeded(img.filePath) ?: img.filePath
                    )
                }
            )
        }

        val newTitle = "${source.title} (Copy)"
        dao.upsertBoard(
            BoardEntity(
                id = newId,
                title = newTitle,
                defaultSurface = source.defaultSurface.name,
                defaultGrid = source.defaultGrid.name,
                activeSlideIndex = 0,
                updatedAt = now,
                createdAt = now
            )
        )
        dao.upsertSlides(newSlides.map { it.toEntity(now) })

        LoadedBoard(
            id = newId,
            title = newTitle,
            defaultSurface = source.defaultSurface,
            defaultGrid = source.defaultGrid,
            activeSlideIndex = 0,
            slides = newSlides
        )
    }

    suspend fun saveSlide(slide: SlideContent) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        dao.upsertSlide(slide.toEntity(now))
        dao.touchBoard(slide.boardId, now)
    }

    suspend fun saveAllSlides(boardId: String, slides: List<SlideContent>) =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val normalized = slides.mapIndexed { idx, s -> s.copy(orderIndex = idx).toEntity(now) }
            dao.replaceBoardSlides(boardId, normalized, now)
        }

    suspend fun renameBoard(boardId: String, newTitle: String) = withContext(Dispatchers.IO) {
        dao.renameBoard(boardId, newTitle.trim().ifEmpty { "Untitled Board" }, System.currentTimeMillis())
    }

    suspend fun updateBoardStyle(boardId: String, surface: CanvasSurface, grid: GridPattern) =
        withContext(Dispatchers.IO) {
            dao.updateBoardStyle(boardId, surface.name, grid.name, System.currentTimeMillis())
        }

    suspend fun updateActiveSlideIndex(boardId: String, index: Int) = withContext(Dispatchers.IO) {
        dao.updateActiveSlideIndex(boardId, index, System.currentTimeMillis())
    }

    suspend fun deleteBoard(boardId: String) = withContext(Dispatchers.IO) {
        dao.deleteBoardById(boardId)
        val dir = File(context.filesDir, "boards/$boardId")
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }

    private fun SlideContent.toEntity(timestamp: Long = System.currentTimeMillis()): SlideEntity =
        SlideEntity(
            id = id,
            boardId = boardId,
            orderIndex = orderIndex,
            title = title,
            backgroundImagePath = backgroundImagePath,
            surfaceOverride = surfaceOverride?.name,
            gridOverride = gridOverride?.name,
            payloadJson = SlideJsonCodec.encode(this),
            updatedAt = timestamp
        )

    private fun SlideEntity.toDomain(): SlideContent {
        val decoded = SlideJsonCodec.decode(payloadJson)
        return SlideContent(
            id = id,
            boardId = boardId,
            orderIndex = orderIndex,
            title = title,
            backgroundImagePath = backgroundImagePath,
            surfaceOverride = surfaceOverride?.let { CanvasSurface.fromName(it) },
            gridOverride = gridOverride?.let { GridPattern.fromName(it) },
            strokes = decoded.strokes,
            shapes = decoded.shapes,
            texts = decoded.texts,
            images = decoded.images
        )
    }
}
