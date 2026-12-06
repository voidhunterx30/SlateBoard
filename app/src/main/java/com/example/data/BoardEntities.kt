package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "boards")
data class BoardEntity(
    @PrimaryKey val id: String,
    val title: String,
    val defaultSurface: String,
    val defaultGrid: String,
    val activeSlideIndex: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "slides",
    foreignKeys = [
        ForeignKey(
            entity = BoardEntity::class,
            parentColumns = ["id"],
            childColumns = ["boardId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("boardId")]
)
data class SlideEntity(
    @PrimaryKey val id: String,
    val boardId: String,
    val orderIndex: Int,
    val title: String = "",
    val backgroundImagePath: String? = null,
    val surfaceOverride: String? = null,
    val gridOverride: String? = null,
    val payloadJson: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

data class BoardWithMetaRow(
    val id: String,
    val title: String,
    val defaultSurface: String,
    val defaultGrid: String,
    val activeSlideIndex: Int,
    val updatedAt: Long,
    val slideCount: Int,
    val previewImagePath: String?
)
