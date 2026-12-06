package com.cuppa.coffee.data.room

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [CustomRecipeEntity::class, FavoriteEntity::class, LibraryMetaEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class CuppaDatabase : RoomDatabase() {

    abstract fun libraryDao(): LibraryDao

    companion object {

        const val NAME = "cuppa.db"

        /** The `library_meta` singleton every builder installs. */
        private val metaCallback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("INSERT INTO library_meta (id, revision) VALUES (1, 0)")
            }
        }

        /**
         * No `fallbackToDestructiveMigration`: a schema change must ship a
         * migration, never silently replace the user's library.
         */
        fun build(context: Context): CuppaDatabase =
            Room.databaseBuilder(context, CuppaDatabase::class.java, NAME)
                .addCallback(metaCallback)
                .build()

        /** The instrumented tests' database, with the same callback as production. */
        fun inMemory(context: Context): CuppaDatabase =
            Room.inMemoryDatabaseBuilder(context, CuppaDatabase::class.java)
                .addCallback(metaCallback)
                .allowMainThreadQueries()
                .build()
    }
}
