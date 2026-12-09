package com.mcq_tracker.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        QuestionEntity::class,
        AttemptEntity::class,
        FilterPresetEntity::class,
        TestBlueprintEntity::class,
        NoteReviewEntity::class,
        WelcomeStateEntity::class,
        PomodoroStateEntity::class,
        WhatsNewStateEntity::class,
        DailyQuizStateEntity::class,
        StudySessionEntity::class,
        FocusSessionEntity::class,
        ReferenceGraphStateEntity::class,
        ReferenceStudioStateEntity::class,
        StudyWorkspaceEntity::class,
        AssignmentEntity::class,
        AssignmentSettingsEntity::class,
        FlashcardEntity::class,
        FlashcardSettingsEntity::class,
        AgentSessionEntity::class,
        AgentStateEntity::class,
        ImportedNoteEntity::class,
        ReadingPlanEntity::class,
        FrqPromptEntity::class,
        FrqAttemptEntity::class
    ],
    version = 28,
    exportSchema = false
)
abstract class McqDatabase : RoomDatabase() {
    abstract fun questionDao(): QuestionDao

    abstract fun referenceGraphDao(): ReferenceGraphDao

    abstract fun referenceStudioDao(): ReferenceStudioDao

    abstract fun studyWorkspaceDao(): StudyWorkspaceDao

    abstract fun assignmentDao(): AssignmentDao

    abstract fun flashcardDao(): FlashcardDao

    abstract fun agentDao(): AgentDao

    abstract fun importedNoteDao(): ImportedNoteDao

    abstract fun readingPlanDao(): ReadingPlanDao

    abstract fun frqDao(): FrqDao

    companion object {
        /** Keeps the imported note text so the knowledge record can index the note behind a question. */
        val MIGRATION_27_28 = object : Migration(27, 28) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `questions` ADD COLUMN `noteBody` TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Keeps the picked document URI per question so the source note can be updated in place. */
        val MIGRATION_26_27 = object : Migration(26, 27) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `questions` ADD COLUMN `sourceUri` TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Adds the local FRQ prompts and their saved attempts. */
        val MIGRATION_25_26 = object : Migration(25, 26) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `frq_prompts` (" +
                        "`id` TEXT NOT NULL PRIMARY KEY, " +
                        "`courseId` TEXT NOT NULL, " +
                        "`course` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`kind` TEXT NOT NULL, " +
                        "`question` TEXT NOT NULL, " +
                        "`stimulus` TEXT NOT NULL, " +
                        "`rubricJson` TEXT NOT NULL, " +
                        "`sampleAnswer` TEXT NOT NULL, " +
                        "`rubricSource` TEXT NOT NULL, " +
                        "`attempts` INTEGER NOT NULL, " +
                        "`lastPercent` REAL, " +
                        "`missedJson` TEXT NOT NULL, " +
                        "`lastRating` TEXT NOT NULL, " +
                        "`gradedBy` TEXT NOT NULL, " +
                        "`gradedOn` TEXT NOT NULL, " +
                        "`intervalDays` INTEGER NOT NULL, " +
                        "`nextReview` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `frq_attempts` (" +
                        "`id` TEXT NOT NULL PRIMARY KEY, " +
                        "`promptId` TEXT NOT NULL, " +
                        "`takenOn` TEXT NOT NULL, " +
                        "`earned` REAL NOT NULL, " +
                        "`maxPoints` REAL NOT NULL, " +
                        "`percent` REAL NOT NULL, " +
                        "`rating` TEXT NOT NULL, " +
                        "`gradedBy` TEXT NOT NULL, " +
                        "`missedJson` TEXT NOT NULL, " +
                        "`scoresJson` TEXT NOT NULL, " +
                        "`answer` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_frq_attempts_promptId` ON `frq_attempts` (`promptId`)")
            }
        }

        /** Adds the local reading-plan schedules used by Today. */
        val MIGRATION_24_25 = object : Migration(24, 25) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reading_plans` (" +
                        "`id` TEXT NOT NULL PRIMARY KEY, " +
                        "`source` TEXT NOT NULL, " +
                        "`read` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
            }
        }

        /** Adds local notes imported from Evernote, Keep, Airtable, Notion, Bear and Roam exports. */
        val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `imported_notes` (" +
                        "`id` TEXT NOT NULL PRIMARY KEY, " +
                        "`path` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`body` TEXT NOT NULL, " +
                        "`tagsJson` TEXT NOT NULL, " +
                        "`created` TEXT NOT NULL, " +
                        "`service` TEXT NOT NULL, " +
                        "`url` TEXT NOT NULL, " +
                        "`folder` TEXT NOT NULL, " +
                        "`importedAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_imported_notes_path` ON `imported_notes` (`path`)")
            }
        }

        /** Adds the local Study agent transcript, settings and bounded edit journal. */
        val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `agent_sessions` (" +
                        "`id` TEXT NOT NULL PRIMARY KEY, " +
                        "`title` TEXT NOT NULL, " +
                        "`messagesJson` TEXT NOT NULL, " +
                        "`model` TEXT NOT NULL, " +
                        "`project` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "`pinned` INTEGER NOT NULL, " +
                        "`archived` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `agent_state` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY, " +
                        "`stateJson` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
            }
        }

        /** Adds the local flashcard library and its one settings row. */
        val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `flashcards` (" +
                        "`id` TEXT NOT NULL PRIMARY KEY, " +
                        "`title` TEXT NOT NULL, " +
                        "`deck` TEXT NOT NULL, " +
                        "`course` TEXT NOT NULL, " +
                        "`kind` TEXT NOT NULL, " +
                        "`cardType` TEXT NOT NULL, " +
                        "`front` TEXT NOT NULL, " +
                        "`back` TEXT NOT NULL, " +
                        "`studyStatus` TEXT NOT NULL, " +
                        "`attempts` INTEGER NOT NULL, " +
                        "`correctCount` INTEGER NOT NULL, " +
                        "`streak` INTEGER NOT NULL, " +
                        "`nextReview` TEXT NOT NULL, " +
                        "`nextReviewAt` TEXT NOT NULL, " +
                        "`intervalDays` INTEGER NOT NULL, " +
                        "`sm2` TEXT NOT NULL, " +
                        "`fsrs` TEXT NOT NULL, " +
                        "`dataJson` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `flashcard_settings` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY, " +
                        "`stateJson` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
            }
        }

        /** Adds local assignments and their one settings row without touching existing work. */
        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `assignments` (" +
                        "`id` TEXT NOT NULL PRIMARY KEY, " +
                        "`title` TEXT NOT NULL, " +
                        "`course` TEXT NOT NULL, " +
                        "`type` TEXT NOT NULL, " +
                        "`category` TEXT NOT NULL, " +
                        "`due` TEXT NOT NULL, " +
                        "`examTime` TEXT NOT NULL, " +
                        "`topicsJson` TEXT NOT NULL, " +
                        "`estimate` INTEGER NOT NULL, " +
                        "`weight` REAL NOT NULL, " +
                        "`status` TEXT NOT NULL, " +
                        "`points` REAL, " +
                        "`earned` REAL, " +
                        "`percentInput` REAL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `assignment_settings` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY, " +
                        "`stateJson` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
            }
        }

        /** Adds the one local Study workspace row (Feynman, planner, subjects, tasks). */
        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `study_workspace_state` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY, " +
                        "`stateJson` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
            }
        }

        /** Adds the note's time target and the skip counters without losing tracking. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE questions ADD COLUMN targetSeconds INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE questions ADD COLUMN skipCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE questions ADD COLUMN lastSkipped TEXT")
            }
        }

        /** Adds the study-status dates and snooze length, preserving all tracking. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE questions ADD COLUMN knownDays INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE questions ADD COLUMN excludedOn TEXT")
                db.execSQL("ALTER TABLE questions ADD COLUMN excludedReason TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE questions ADD COLUMN suspendedOn TEXT")
            }
        }

        /** Adds the note path and provenance the CSV export writes. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE questions ADD COLUMN path TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE questions ADD COLUMN sourceLabel TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE questions ADD COLUMN sourceLink TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Saved practice-filter presets, preserving all questions and tracking. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `filter_presets` (" +
                        "`id` TEXT NOT NULL PRIMARY KEY, " +
                        "`name` TEXT NOT NULL, " +
                        "`sets` TEXT NOT NULL, " +
                        "`mode` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
            }
        }

        /** Saved timed-test blueprints, preserving all questions and tracking. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `test_blueprints` (" +
                        "`name` TEXT NOT NULL PRIMARY KEY, " +
                        "`sections` TEXT NOT NULL, " +
                        "`fromQ` INTEGER NOT NULL, " +
                        "`toQ` INTEGER NOT NULL, " +
                        "`mode` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
            }
        }

        /** Adds the optional pass mark the timed-test review reports. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE test_blueprints ADD COLUMN passScore INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Adds the logged study sessions and the one in-flight focus session. */
        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `study_sessions` (" +
                        "`id` TEXT NOT NULL PRIMARY KEY, " +
                        "`date` TEXT NOT NULL, " +
                        "`minutes` INTEGER NOT NULL, " +
                        "`seconds` INTEGER NOT NULL, " +
                        "`course` TEXT NOT NULL, " +
                        "`note` TEXT NOT NULL, " +
                        "`source` TEXT NOT NULL, " +
                        "`startedAt` INTEGER NOT NULL, " +
                        "`endedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `focus_session` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY, " +
                        "`sessionId` TEXT NOT NULL, " +
                        "`course` TEXT NOT NULL, " +
                        "`task` TEXT NOT NULL, " +
                        "`targetMinutes` INTEGER NOT NULL, " +
                        "`startedAt` INTEGER NOT NULL, " +
                        "`runningSince` INTEGER, " +
                        "`accumulatedMs` INTEGER NOT NULL)"
                )
            }
        }

        /** Adds the one Reference graph row: folders, image calibration and bounded history. */
        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reference_graph_state` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY, " +
                        "`stateJson` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
            }
        }

        /** Adds the geometry, 3D and vector-field workspace rows for Reference batch 5. */
        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reference_studio_state` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY, " +
                        "`stateJson` TEXT NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
            }
        }

        /** Adds the adaptive-mastery facets the note importer already reads. */
        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `questions` ADD COLUMN `topic` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `questions` ADD COLUMN `subtopic` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `questions` ADD COLUMN `exam` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `questions` ADD COLUMN `tagsJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `questions` ADD COLUMN `declaredType` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `questions` ADD COLUMN `sourceNote` TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Adds the opt-in daily quiz's cached set, streak and freeze ledger. */
        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `daily_quiz_state` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY, " +
                        "`enabled` INTEGER NOT NULL, " +
                        "`count` INTEGER NOT NULL, " +
                        "`freezeEnabled` INTEGER NOT NULL, " +
                        "`freezeEvery` INTEGER NOT NULL, " +
                        "`freezes` INTEGER NOT NULL, " +
                        "`completions` INTEGER NOT NULL, " +
                        "`lastDate` TEXT NOT NULL, " +
                        "`ids` TEXT NOT NULL, " +
                        "`streak` INTEGER NOT NULL, " +
                        "`best` INTEGER NOT NULL, " +
                        "`lastCompleted` TEXT NOT NULL)"
                )
            }
        }

        /** Keeps the raw source-note path so concepts can be grouped per note. */
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `questions` ADD COLUMN `sourcePath` TEXT NOT NULL DEFAULT ''")
            }
        }

        /** Adds the seen release version; existing installs start from 0.12.0 so this update shows once. */
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `whats_new_state` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY, " +
                        "`seenVersion` TEXT NOT NULL, " +
                        "`seenAt` TEXT NOT NULL)"
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO `whats_new_state` (`id`, `seenVersion`, `seenAt`) " +
                        "SELECT 1, '0.12.0', '' WHERE EXISTS (" +
                        "SELECT 1 FROM `welcome_state` WHERE `id` = 1 AND `seenVersion` <> '')"
                )
            }
        }

        /** Adds the saved Pomodoro clock so a backgrounded app resumes honestly. */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `pomodoro_state` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY, " +
                        "`phase` TEXT NOT NULL, " +
                        "`remainingSec` INTEGER NOT NULL, " +
                        "`running` INTEGER NOT NULL, " +
                        "`startedAt` INTEGER NOT NULL, " +
                        "`workSessions` INTEGER NOT NULL, " +
                        "`completed` INTEGER NOT NULL, " +
                        "`skipped` INTEGER NOT NULL, " +
                        "`lastCompleted` TEXT NOT NULL)"
                )
            }
        }

        /** Adds the note's date attempted, which orders the error log. */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE questions ADD COLUMN dateAttempted TEXT")
            }
        }

        /** Adds the first-run guide's once-per-install state. */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `welcome_state` (" +
                        "`id` INTEGER NOT NULL PRIMARY KEY, " +
                        "`seenVersion` TEXT NOT NULL, " +
                        "`dismissed` INTEGER NOT NULL, " +
                        "`completed` TEXT NOT NULL)"
                )
            }
        }

        /** Indexes the due date the review calendar scans. */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_reviews_due` ON `note_reviews` (`due`)")
            }
        }

        /** Adds the whole-note review queue the review sidebar lists. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `note_reviews` (" +
                        "`path` TEXT NOT NULL PRIMARY KEY, " +
                        "`title` TEXT NOT NULL, " +
                        "`set` TEXT NOT NULL, " +
                        "`priority` TEXT NOT NULL, " +
                        "`due` TEXT, " +
                        "`attempts` INTEGER NOT NULL, " +
                        "`correctCount` INTEGER NOT NULL, " +
                        "`streak` INTEGER NOT NULL, " +
                        "`intervalDays` INTEGER NOT NULL, " +
                        "`timeSpentTotal` INTEGER NOT NULL, " +
                        "`lastConfidence` INTEGER NOT NULL, " +
                        "`historyJson` TEXT NOT NULL, " +
                        "`studyStatus` TEXT NOT NULL, " +
                        "`knownUntil` TEXT, " +
                        "`buriedUntil` TEXT, " +
                        "`excluded` INTEGER NOT NULL, " +
                        "`minutes` REAL NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
            }
        }
    }
}
