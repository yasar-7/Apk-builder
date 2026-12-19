package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProjectEntity::class,
        InspectionReportEntity::class,
        ProjectIssueEntity::class,
        WorkflowPromptEntity::class,
        BuildRecordEntity::class,
        BackupSnapshotEntity::class,
        UiThemeEntity::class,
        AiMessageEntity::class,
        ImportHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SonicDatabase : RoomDatabase() {
    abstract fun dao(): SonicDao

    companion object {
        @Volatile
        private var INSTANCE: SonicDatabase? = null

        fun getInstance(context: Context): SonicDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SonicDatabase::class.java,
                    "sonic_builder.db"
                ).build().also { INSTANCE = it }
            }
    }
}
