package com.thefirmwarehub.fm1.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [LibraryEntryEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class FirmwareHubDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
}