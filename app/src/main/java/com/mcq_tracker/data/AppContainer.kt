package com.mcq_tracker.data

import android.content.Context
import androidx.room.Room

/** Builds the app's single database and repository. */
object AppContainer {
    @Volatile
    private var repository: McqRepository? = null

    fun repository(context: Context): McqRepository {
        return repository ?: synchronized(this) {
            repository ?: McqRepository(
                Room.databaseBuilder(
                    context.applicationContext,
                    McqDatabase::class.java,
                    "mcq-tracker.db"
                ).build().questionDao()
            ).also { repository = it }
        }
    }
}
