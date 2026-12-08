package com.cuppa.coffee.data.room

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * The library revision. Exactly one row exists, `id = 1`, inserted with
 * revision 0 when the database is created.
 */
@Entity(tableName = "library_meta")
data class LibraryMetaEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: Int,
    @ColumnInfo(name = "revision")
    val revision: Long,
)
