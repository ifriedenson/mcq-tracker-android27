package com.mcq_tracker.data

import android.content.Context
import androidx.room.Room

/** Builds the app's single database, repository, settings and session store. */
object AppContainer {
    @Volatile
    private var database: McqDatabase? = null

    @Volatile
    private var repository: McqRepository? = null

    @Volatile
    private var settings: SettingsStore? = null

    @Volatile
    private var session: SessionStore? = null

    @Volatile
    private var pendingAttempts: PendingAttemptStore? = null

    @Volatile
    private var filters: FilterStore? = null

    @Volatile
    private var exam: ExamStore? = null

    @Volatile
    private var review: ReviewStore? = null

    @Volatile
    private var calendar: CalendarStore? = null

    @Volatile
    private var pomodoro: PomodoroStore? = null

    @Volatile
    private var graph: ReferenceGraphStore? = null

    @Volatile
    private var studio: ReferenceStudioStore? = null

    @Volatile
    private var studyWorkspace: StudyWorkspaceStore? = null

    @Volatile
    private var assignments: AssignmentsStore? = null

    @Volatile
    private var flashcards: FlashcardsStore? = null

    @Volatile
    private var agent: AgentStore? = null

    @Volatile
    private var classCalendar: ClassCalendarStore? = null

    @Volatile
    private var importedNotes: ImportedNoteStore? = null

    @Volatile
    private var readingPlans: ReadingPlanStore? = null

    @Volatile
    private var frq: FrqStore? = null

    fun database(context: Context): McqDatabase {
        return database ?: synchronized(this) {
            database ?: Room.databaseBuilder(
                context.applicationContext,
                McqDatabase::class.java,
                "mcq-tracker.db"
            )
                .addMigrations(
                    McqDatabase.MIGRATION_1_2,
                    McqDatabase.MIGRATION_2_3,
                    McqDatabase.MIGRATION_3_4,
                    McqDatabase.MIGRATION_4_5,
                    McqDatabase.MIGRATION_5_6,
                    McqDatabase.MIGRATION_6_7,
                    McqDatabase.MIGRATION_7_8,
                    McqDatabase.MIGRATION_8_9,
                    McqDatabase.MIGRATION_9_10,
                    McqDatabase.MIGRATION_10_11,
                    McqDatabase.MIGRATION_11_12,
                    McqDatabase.MIGRATION_12_13,
                    McqDatabase.MIGRATION_13_14,
                    McqDatabase.MIGRATION_14_15,
                    McqDatabase.MIGRATION_15_16,
                    McqDatabase.MIGRATION_16_17,
                    McqDatabase.MIGRATION_17_18,
                    McqDatabase.MIGRATION_18_19,
                    McqDatabase.MIGRATION_19_20,
                    McqDatabase.MIGRATION_20_21,
                    McqDatabase.MIGRATION_21_22,
                    McqDatabase.MIGRATION_22_23,
                    McqDatabase.MIGRATION_23_24,
                    McqDatabase.MIGRATION_24_25,
                    McqDatabase.MIGRATION_25_26,
                    McqDatabase.MIGRATION_26_27,
                    McqDatabase.MIGRATION_27_28
                )
                .build()
                .also { database = it }
        }
    }

    fun repository(context: Context): McqRepository {
        return repository ?: synchronized(this) {
            repository ?: McqRepository(database(context).questionDao()).also { repository = it }
        }
    }

    fun graph(context: Context): ReferenceGraphStore {
        return graph ?: synchronized(this) {
            graph ?: ReferenceGraphStore(database(context).referenceGraphDao()).also { graph = it }
        }
    }

    fun studio(context: Context): ReferenceStudioStore {
        return studio ?: synchronized(this) {
            studio ?: ReferenceStudioStore(database(context).referenceStudioDao()).also { studio = it }
        }
    }

    fun studyWorkspace(context: Context): StudyWorkspaceStore {
        return studyWorkspace ?: synchronized(this) {
            studyWorkspace ?: StudyWorkspaceStore(database(context).studyWorkspaceDao()).also { studyWorkspace = it }
        }
    }

    fun flashcards(context: Context): FlashcardsStore {
        return flashcards ?: synchronized(this) {
            flashcards ?: FlashcardsStore(database(context).flashcardDao()).also { flashcards = it }
        }
    }

    fun agent(context: Context): AgentStore {
        return agent ?: synchronized(this) {
            agent ?: AgentStore(database(context).agentDao()).also { agent = it }
        }
    }

    fun importedNotes(context: Context): ImportedNoteStore {
        return importedNotes ?: synchronized(this) {
            importedNotes ?: ImportedNoteStore(database(context).importedNoteDao()).also { importedNotes = it }
        }
    }

    fun readingPlans(context: Context): ReadingPlanStore {
        return readingPlans ?: synchronized(this) {
            readingPlans ?: ReadingPlanStore(database(context).readingPlanDao()).also { readingPlans = it }
        }
    }

    fun frq(context: Context): FrqStore {
        return frq ?: synchronized(this) {
            frq ?: FrqStore(database(context).frqDao()).also { frq = it }
        }
    }

    fun assignments(context: Context): AssignmentsStore {
        return assignments ?: synchronized(this) {
            assignments ?: AssignmentsStore(database(context).assignmentDao()).also { assignments = it }
        }
    }

    fun settings(context: Context): SettingsStore {
        return settings ?: synchronized(this) {
            settings ?: SettingsStore(context).also { settings = it }
        }
    }

    fun session(context: Context): SessionStore {
        return session ?: synchronized(this) {
            session ?: SessionStore(context).also { session = it }
        }
    }

    fun pendingAttempts(context: Context): PendingAttemptStore {
        return pendingAttempts ?: synchronized(this) {
            pendingAttempts ?: PendingAttemptStore(context).also { pendingAttempts = it }
        }
    }

    fun filters(context: Context): FilterStore {
        return filters ?: synchronized(this) {
            filters ?: FilterStore(context).also { filters = it }
        }
    }

    fun exam(context: Context): ExamStore {
        return exam ?: synchronized(this) {
            exam ?: ExamStore(context).also { exam = it }
        }
    }

    fun review(context: Context): ReviewStore {
        return review ?: synchronized(this) {
            review ?: ReviewStore(context).also { review = it }
        }
    }

    fun classCalendar(context: Context): ClassCalendarStore {
        return classCalendar ?: synchronized(this) {
            classCalendar ?: ClassCalendarStore(context).also { classCalendar = it }
        }
    }

    fun calendar(context: Context): CalendarStore {
        return calendar ?: synchronized(this) {
            calendar ?: CalendarStore(context).also { calendar = it }
        }
    }

    fun pomodoro(context: Context): PomodoroStore {
        return pomodoro ?: synchronized(this) {
            pomodoro ?: PomodoroStore(context).also { pomodoro = it }
        }
    }
}
