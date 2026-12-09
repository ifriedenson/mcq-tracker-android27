package com.mcq_tracker

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.core.content.ContextCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import android.net.Uri
import com.mcq_tracker.data.AppContainer
import com.mcq_tracker.data.AssignmentNoteStore
import com.mcq_tracker.data.ExamResourceStore
import com.mcq_tracker.data.NoteWriter
import com.mcq_tracker.domain.Agent
import com.mcq_tracker.domain.GenerationClient
import com.mcq_tracker.domain.PdfText
import com.mcq_tracker.domain.PracticeTools
import com.mcq_tracker.domain.Reminder
import com.mcq_tracker.domain.SessionMode
import com.mcq_tracker.reminder.ReminderNotifications
import com.mcq_tracker.reminder.ReminderScheduler
import com.mcq_tracker.ui.AssignmentsViewModel
import com.mcq_tracker.ui.ExamViewModel
import com.mcq_tracker.data.HttpProviderTransport
import com.mcq_tracker.data.ProviderKeyStore
import com.mcq_tracker.data.SyncStore
import com.mcq_tracker.ui.AgentViewModel
import com.mcq_tracker.ui.FlashcardsViewModel
import com.mcq_tracker.ui.FrqViewModel
import com.mcq_tracker.ui.MixedReviewViewModel
import com.mcq_tracker.ui.OcrProvider
import com.mcq_tracker.ui.OcrViewModel
import com.mcq_tracker.ui.PomodoroViewModel
import com.mcq_tracker.ui.ReviewCalendarViewModel
import com.mcq_tracker.ui.ReviewViewModel
import com.mcq_tracker.ui.WelcomeViewModel
import com.mcq_tracker.ui.WhatsNewViewModel
import com.mcq_tracker.ui.FilterViewModel
import com.mcq_tracker.ui.DataViewModel
import com.mcq_tracker.ui.ServiceImportViewModel
import com.mcq_tracker.ui.SessionViewModel
import com.mcq_tracker.ui.StudyStatsViewModel
import com.mcq_tracker.ui.StudyToolsViewModel
import com.mcq_tracker.ui.SyncViewModel
import com.mcq_tracker.ui.screens.SyncScreen
import com.mcq_tracker.ui.StudyViewModel
import com.mcq_tracker.ui.TrackerViewModel
import com.mcq_tracker.ui.screens.AssignmentsScreen
import com.mcq_tracker.ui.screens.AgentScreen
import com.mcq_tracker.ui.screens.DashboardScreen
import com.mcq_tracker.ui.screens.ExamScreen
import com.mcq_tracker.ui.screens.FlashcardsScreen
import com.mcq_tracker.ui.screens.FrqScreen
import com.mcq_tracker.ui.screens.MixedReviewScreen
import com.mcq_tracker.ui.screens.InsightsScreen
import com.mcq_tracker.ui.screens.OcrCaptureScreen
import com.mcq_tracker.ui.screens.PomodoroScreen
import com.mcq_tracker.ui.screens.ReviewCalendarScreen
import com.mcq_tracker.ui.screens.ReviewScreen
import com.mcq_tracker.ui.screens.WelcomeScreen
import com.mcq_tracker.ui.screens.WhatsNewScreen
import com.mcq_tracker.ui.screens.DataScreen
import com.mcq_tracker.ui.screens.ExportScreen
import com.mcq_tracker.ui.screens.FilterScreen
import com.mcq_tracker.ui.screens.HiddenItemsScreen
import com.mcq_tracker.ui.screens.ImportScreen
import com.mcq_tracker.ui.screens.PracticeScreen
import com.mcq_tracker.ui.screens.ReferenceScreen
import com.mcq_tracker.ui.screens.ServiceImportScreen
import com.mcq_tracker.ui.screens.SettingsScreen
import com.mcq_tracker.ui.screens.StudyScreen
import com.mcq_tracker.ui.screens.StudyStatsScreen
import com.mcq_tracker.ui.screens.StudyToolsScreen
import com.mcq_tracker.ui.screens.TodayScreen
import com.mcq_tracker.ui.screens.cropAndRotateJpeg
import com.mcq_tracker.ui.tokens.McqTrackerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = AppContainer.repository(applicationContext)
        val settingsStore = AppContainer.settings(applicationContext)
        val sessionStore = AppContainer.session(applicationContext)
        val pendingAttemptStore = AppContainer.pendingAttempts(applicationContext)
        val filterStore = AppContainer.filters(applicationContext)
        val examStore = AppContainer.exam(applicationContext)
        val reviewStore = AppContainer.review(applicationContext)
        val calendarStore = AppContainer.calendar(applicationContext)
        val pomodoroStore = AppContainer.pomodoro(applicationContext)
        val studyWorkspaceStore = AppContainer.studyWorkspace(applicationContext)
        val assignmentsStore = AppContainer.assignments(applicationContext)
        val flashcardsStore = AppContainer.flashcards(applicationContext)
        val readingPlanStore = AppContainer.readingPlans(applicationContext)
        ReminderNotifications.ensureChannel(applicationContext)
        setContent {
            McqTrackerTheme {
                val trackerFactory = viewModelFactory {
                    initializer {
                        TrackerViewModel(
                            applicationContext,
                            repo,
                            settingsStore,
                            assignmentsStore,
                            flashcardsStore,
                            studyWorkspaceStore,
                            readingPlanStore,
                            AppContainer.importedNotes(applicationContext),
                            AppContainer.frq(applicationContext),
                            AppContainer.classCalendar(applicationContext),
                            ExamResourceStore(applicationContext)
                        )
                    }
                }
                val sessionFactory = viewModelFactory {
                    initializer { SessionViewModel(repo, settingsStore, sessionStore, pendingAttemptStore) }
                }
                val filterFactory = viewModelFactory {
                    initializer { FilterViewModel(repo, filterStore) }
                }
                val syncViewModel: SyncViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            SyncViewModel(
                                SyncStore(applicationContext),
                                AppContainer.flashcards(applicationContext)
                            )
                        }
                    }
                )
                val examFactory = viewModelFactory {
                    initializer { ExamViewModel(repo, settingsStore, filterStore, examStore) }
                }
                val reviewFactory = viewModelFactory {
                    initializer { ReviewViewModel(repo, reviewStore, settingsStore) }
                }
                val calendarFactory = viewModelFactory {
                    initializer { ReviewCalendarViewModel(repo, calendarStore) }
                }
                val welcomeFactory = viewModelFactory {
                    initializer { WelcomeViewModel(repo) }
                }
                val pomodoroFactory = viewModelFactory {
                    initializer { PomodoroViewModel(repo, pomodoroStore) }
                }
                val appVersion = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
                val whatsNewFactory = viewModelFactory {
                    initializer { WhatsNewViewModel(repo, appVersion) }
                }
                val studyFactory = viewModelFactory {
                    initializer { StudyViewModel(studyWorkspaceStore, createSavedStateHandle()) }
                }
                val studyToolsFactory = viewModelFactory {
                    initializer { StudyToolsViewModel(studyWorkspaceStore) }
                }
                val studyStatsFactory = viewModelFactory {
                    initializer { StudyStatsViewModel(repo, flashcardsStore) }
                }
                val assignmentsFactory = viewModelFactory {
                    initializer {
                        val context = applicationContext
                        AssignmentsViewModel(
                            assignmentsStore,
                            AssignmentNoteStore(context),
                            readNote = { uri ->
                                runCatching {
                                    context.contentResolver.openInputStream(Uri.parse(uri))
                                        ?.use { it.readBytes().toString(Charsets.UTF_8) }
                                }.getOrNull()
                            },
                            writeNote = { uri, text ->
                                runCatching {
                                    context.contentResolver.openOutputStream(Uri.parse(uri), "wt")
                                        ?.use { out -> out.write(text.toByteArray()) } != null
                                }.getOrDefault(false)
                            }
                        )
                    }
                }
                val flashcardsFactory = viewModelFactory {
                    initializer {
                        // The generator uses the same provider settings, key store and
                        // transport the Agent panel uses; the settings are read at call time.
                        FlashcardsViewModel(
                            flashcardsStore,
                            generator = GenerationClient(
                                store = AppContainer.agent(applicationContext),
                                keys = ProviderKeyStore(applicationContext),
                                transport = HttpProviderTransport()
                            )
                        )
                    }
                }
                val agentFactory = viewModelFactory {
                    initializer {
                        AgentViewModel(
                            AppContainer.agent(applicationContext),
                            repo,
                            flashcardsStore,
                            transport = HttpProviderTransport(),
                            keys = ProviderKeyStore(applicationContext),
                            noteRead = { uri ->
                                runCatching {
                                    applicationContext.contentResolver.openInputStream(Uri.parse(uri))?.use {
                                        it.readBytes().toString(Charsets.UTF_8)
                                    }
                                }.getOrNull()
                            },
                            noteWrite = { uri, text ->
                                runCatching {
                                    applicationContext.contentResolver.openOutputStream(Uri.parse(uri), "wt")?.use {
                                        it.write(text.toByteArray(Charsets.UTF_8))
                                    }
                                    true
                                }.getOrDefault(false)
                            },
                            // The local PDF reader from row #52; a code the screen
                            // already has a sentence for travels back unchanged.
                            pdfRead = { bytes ->
                                val read = PdfText.read(bytes)
                                Agent.PdfRead(
                                    code = read.code,
                                    pages = if (read.ok) read.pages.map { it.text } else emptyList()
                                )
                            }
                        )
                    }
                }
                val serviceImportStore = AppContainer.importedNotes(applicationContext)
                val serviceImportFactory = viewModelFactory {
                    initializer { ServiceImportViewModel(applicationContext, serviceImportStore) }
                }
                val dataFactory = viewModelFactory {
                    initializer {
                        DataViewModel(
                            repo,
                            AppContainer.flashcards(applicationContext),
                            serviceImportStore,
                            appVersion,
                            NoteWriter(applicationContext.contentResolver),
                            applicationContext
                        )
                    }
                }
                val mixedFactory = viewModelFactory {
                    initializer { MixedReviewViewModel(repo, flashcardsStore, settingsStore) }
                }
                val frqFactory = viewModelFactory {
                    initializer { FrqViewModel(AppContainer.frq(applicationContext)) }
                }
                val tracker: TrackerViewModel = viewModel(factory = trackerFactory)
                val session: SessionViewModel = viewModel(factory = sessionFactory)
                val filterPicker: FilterViewModel = viewModel(factory = filterFactory)
                val exam: ExamViewModel = viewModel(factory = examFactory)
                val review: ReviewViewModel = viewModel(factory = reviewFactory)
                val calendar: ReviewCalendarViewModel = viewModel(factory = calendarFactory)
                val welcome: WelcomeViewModel = viewModel(factory = welcomeFactory)
                val pomodoro: PomodoroViewModel = viewModel(factory = pomodoroFactory)
                val whatsNew: WhatsNewViewModel = viewModel(factory = whatsNewFactory)
                val study: StudyViewModel = viewModel(factory = studyFactory)
                val studyTools: StudyToolsViewModel = viewModel(factory = studyToolsFactory)
                val studyStats: StudyStatsViewModel = viewModel(factory = studyStatsFactory)
                val assignments: AssignmentsViewModel = viewModel(factory = assignmentsFactory)
                val flashcards: FlashcardsViewModel = viewModel(factory = flashcardsFactory)
                val agent: AgentViewModel = viewModel(factory = agentFactory)
                // Row #53: the scan screen reads the page through the vision provider
                // and hands the finished note to the existing Quick add import.
                val ocrFactory = viewModelFactory {
                    initializer {
                        OcrViewModel(
                            transport = HttpProviderTransport(),
                            keyFor = { id -> ProviderKeyStore(applicationContext).key(id) },
                            provider = {
                                val settings = agent.state.value.settings.provider
                                OcrProvider(
                                    preset = settings.preset,
                                    baseUrl = settings.baseUrl,
                                    model = settings.model,
                                    backend = settings.backend
                                )
                            },
                            transform = { bytes, crop, rotation ->
                                cropAndRotateJpeg(bytes, crop, rotation)
                            },
                            onBuildNote = { text -> tracker.importQuickAdd(text) }
                        )
                    }
                }
                val ocr: OcrViewModel = viewModel(factory = ocrFactory)
                val serviceImport: ServiceImportViewModel = viewModel(factory = serviceImportFactory)
                val data: DataViewModel = viewModel(factory = dataFactory)
                val mixed: MixedReviewViewModel = viewModel(factory = mixedFactory)
                val frq: FrqViewModel = viewModel(factory = frqFactory)
                val trackerState by tracker.state.collectAsState()
                val classCalendar by tracker.classCalendar.collectAsState()
                val examResources by tracker.examResources.collectAsState()
                val readingNotice by tracker.readingNotice.collectAsState()
                val imports by tracker.imports.collectAsState()
                val sessionState by session.state.collectAsState()
                val pendingWrites by session.pendingWrites.collectAsState()
                val filterState by filterPicker.state.collectAsState()
                val examState by exam.state.collectAsState()
                val reviewState by review.state.collectAsState()
                val calendarState by calendar.state.collectAsState()
                val welcomeState by welcome.state.collectAsState()
                val pomodoroState by pomodoro.state.collectAsState()
                val whatsNewState by whatsNew.state.collectAsState()
                val studyState by study.state.collectAsState()
                val settings by settingsStore.settings.collectAsState()
                val focusNotice by tracker.focusNotice.collectAsState()
                var notificationsVersion by remember { mutableStateOf(0) }
                val notificationStatus = remember(notificationsVersion, settings.reminder.osNotifications) {
                    ReminderNotifications.statusText(applicationContext)
                }
                val notificationPermission = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { granted ->
                    notificationsVersion += 1
                    Toast.makeText(
                        applicationContext,
                        if (granted) "Android notifications are allowed."
                        else "Android notifications are blocked; the in-app reminder still works.",
                        Toast.LENGTH_SHORT
                    ).show()
                    ReminderScheduler.schedule(applicationContext)
                }
                val requestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else if (ReminderNotifications.canPost(applicationContext)) {
                        Toast.makeText(applicationContext, "Android notifications are allowed.", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(
                            applicationContext,
                            "Android notifications are blocked; the in-app reminder still works.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                LaunchedEffect(settings.reminder) {
                    ReminderScheduler.schedule(applicationContext, settings.reminder)
                }
                val reminderInfo = Reminder.info(
                    trackerState.reminder,
                    trackerState.reminderCounts,
                    java.time.LocalDateTime.now()
                )
                LaunchedEffect(reminderInfo.freshNudge, reminderInfo.text, trackerState.reminder.osNotifications, notificationsVersion) {
                    if (reminderInfo.freshNudge && trackerState.reminder.osNotifications) {
                        tracker.deliverReminderNotification()
                    }
                }
                LaunchedEffect(focusNotice) {
                    focusNotice?.let {
                        Toast.makeText(applicationContext, it, Toast.LENGTH_SHORT).show()
                        tracker.clearFocusNotice()
                    }
                }

                val nav = rememberNavController()
                val startSession: (SessionMode, Int, Int?, String?) -> Unit = { mode, limit, minutes, skill ->
                    session.start(mode, limit, minutes, skill)
                    nav.navigate("practice") { launchSingleTop = true }
                }
                val startQuick: (Int?, Int?) -> Unit = { minutes, count ->
                    session.startQuick(minutes, count)
                    nav.navigate("practice") { launchSingleTop = true }
                }
                val startIds: (List<String>, String) -> Unit = { ids, label ->
                    session.startIds(ids, label)
                    nav.navigate("practice") { launchSingleTop = true }
                }
                val reviewCards: (List<String>) -> Unit = { ids ->
                    flashcards.startIds(ids)
                    nav.navigate("flashcards") { launchSingleTop = true }
                }
                var whatsNewHandled by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(whatsNewState.show, welcomeState.show) {
                    if (whatsNewState.show && !welcomeState.show && !whatsNewHandled) {
                        whatsNewHandled = true
                        nav.navigate("whatsnew") { launchSingleTop = true }
                    }
                }

                LaunchedEffect(welcomeState.loading, welcomeState.state.seen, welcomeState.hasQuestions) {
                    if (welcomeState.show && nav.currentDestination?.route != "welcome") {
                        nav.navigate("welcome") { launchSingleTop = true }
                    }
                }

                val backstack by nav.currentBackStackEntryAsState()
                val route = backstack?.destination?.route
                val practiceFullscreen = route == "practice" &&
                    PracticeTools.fullscreen(sessionState.current != null, sessionState.finished)
                Scaffold(
                    bottomBar = {
                        if (route != "welcome" && !practiceFullscreen) {
                            NavigationBar {
                                val items = listOf(
                                    Triple("today", stringResource(R.string.nav_today), Icons.Outlined.Today),
                                    Triple("study", stringResource(R.string.nav_study), Icons.Outlined.Lightbulb),
                                    Triple("practice", stringResource(R.string.nav_practice), Icons.Outlined.School),
                                    Triple("dashboard", stringResource(R.string.nav_stats), Icons.Outlined.BarChart),
                                    Triple("reference", stringResource(R.string.nav_reference), Icons.Outlined.MenuBook)
                                )
                                items.forEach { (target, label, icon) ->
                                    NavigationBarItem(
                                        selected = route == target,
                                        onClick = { nav.navigate(target) { launchSingleTop = true } },
                                        label = {
                                            Text(
                                                label,
                                                maxLines = 1,
                                                softWrap = false,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        icon = { Icon(icon, contentDescription = label) }
                                    )
                                }
                            }
                        }
                    }
                ) { pad ->
                    NavHost(nav, startDestination = "today", modifier = Modifier.padding(pad)) {
                        composable("welcome") {
                            WelcomeScreen(
                                state = welcomeState,
                                onTryExample = welcome::tryExample,
                                onMarkAnswer = welcome::markAnswer,
                                onMarkReview = welcome::markReview,
                                onOpenPractice = {
                                    val id = welcomeState.exampleId
                                    welcome.finish()
                                    if (id != null) {
                                        session.startQuestion(id)
                                        nav.navigate("practice") {
                                            popUpTo("welcome") { inclusive = true }
                                        }
                                    }
                                },
                                onOpenToday = {
                                    welcome.finish()
                                    nav.navigate("today") {
                                        popUpTo("welcome") { inclusive = true }
                                    }
                                },
                                onFinish = {
                                    welcome.finish()
                                    nav.navigate("today") {
                                        popUpTo("welcome") { inclusive = true }
                                    }
                                }
                            )
                        }
                        composable("today") {
                            TodayScreen(
                                state = trackerState,
                                readingNotice = readingNotice,
                                onStart = startSession,
                                onQuickStart = startQuick,
                                onStartIds = startIds,
                                onReviewCards = reviewCards,
                                onImport = { nav.navigate("import") { launchSingleTop = true } },
                                onSettings = { nav.navigate("settings") { launchSingleTop = true } },
                                onHidden = { nav.navigate("hidden") { launchSingleTop = true } },
                                onFilters = { nav.navigate("filters") { launchSingleTop = true } },
                                onTimedTest = { nav.navigate("test") { launchSingleTop = true } },
                                onReview = { nav.navigate("review") { launchSingleTop = true } },
                                onPomodoro = { nav.navigate("pomodoro") { launchSingleTop = true } },
                                onWhatsNew = { nav.navigate("whatsnew") { launchSingleTop = true } },
                                onAssignments = { nav.navigate("assignments") { launchSingleTop = true } },
                                onFlashcards = { nav.navigate("flashcards") { launchSingleTop = true } },
                                onNewCard = {
                                    flashcards.startNew()
                                    nav.navigate("flashcards") { launchSingleTop = true }
                                },
                                onStudy = { nav.navigate("study") { launchSingleTop = true } },
                                onStartDaily = {
                                    tracker.startDailyQuiz { ids ->
                                        if (ids.isNotEmpty()) {
                                            session.startIds(ids, "Daily quiz", java.time.LocalDate.now().toString())
                                            nav.navigate("practice") { launchSingleTop = true }
                                        }
                                    }
                                },
                                onStartFocus = tracker::startFocus,
                                onPauseFocus = tracker::pauseFocus,
                                onResumeFocus = tracker::resumeFocus,
                                onFinishFocus = tracker::finishFocus,
                                onDiscardFocus = tracker::discardFocus,
                                onLogStudy = tracker::logStudy,
                                onAddReading = { source, done -> tracker.addReadingPlan(source, done) },
                                onUpdateReading = tracker::updateReadingProgress,
                                onDeleteReading = tracker::deleteReadingPlan,
                                onDismissReminder = {
                                    tracker.dismissReminder()
                                    Toast.makeText(applicationContext, "Reminder dismissed until tomorrow.", Toast.LENGTH_SHORT).show()
                                },
                                onClearReadingNotice = tracker::clearReadingNotice,
                                onMixedReview = {
                                    mixed.start()
                                    nav.navigate("mixedreview") { launchSingleTop = true }
                                },
                                onOpenFrq = { nav.navigate("frq") { launchSingleTop = true } },
                                calendar = classCalendar,
                                onSaveCalendar = tracker::saveClassCalendar,
                                examResources = examResources,
                                onAttachExamResource = { course, examDay, title, url ->
                                    tracker.attachExamResource(course, examDay, title, url)
                                },
                                onRemoveExamResource = { course, examDay, url ->
                                    tracker.removeExamResource(course, examDay, url)
                                }
                            )
                        }
                        composable("mixedreview") {
                            MixedReviewScreen(mixed, onClose = { nav.popBackStack() })
                        }
                        composable("frq") {
                            FrqScreen(frq, onBack = { nav.popBackStack() })
                        }
                        composable("practice") {
                            PracticeScreen(
                                state = sessionState,
                                onStart = startSession,
                                onQuickStart = startQuick,
                                onSubmit = session::submit,
                                onSelfGrade = session::selfGrade,
                                onNext = session::next,
                                onSkip = session::skip,
                                onSetStatus = session::setStudyStatus,
                                onTagMiss = session::tagMiss,
                                onFlag = session::toggleFlag,
                                onPause = session::togglePause,
                                onExit = session::exit,
                                onJump = session::jumpTo,
                                onImport = { nav.navigate("import") { launchSingleTop = true } },
                                onFilters = { nav.navigate("filters") { launchSingleTop = true } },
                                onTimedTest = { nav.navigate("test") { launchSingleTop = true } },
                                pendingWrites = pendingWrites,
                                onRetryWrites = session::retryPending
                            )
                        }
                        composable("study") {
                            StudyScreen(
                                state = studyState,
                                vm = study,
                                onOpenTools = { nav.navigate("studytools") { launchSingleTop = true } },
                                onOpenStats = { nav.navigate("studystats") { launchSingleTop = true } }
                            )
                        }
                        composable("studytools") {
                            StudyToolsScreen(
                                vm = studyTools,
                                onBack = { nav.popBackStack() },
                                onGeneratePractice = { text ->
                                    tracker.importQuickAdd(text)
                                    nav.navigate("import") { launchSingleTop = true }
                                }
                            )
                        }
                        composable("studystats") {
                            StudyStatsScreen(vm = studyStats, onBack = { nav.popBackStack() })
                        }
                        composable("reference") {
                            ReferenceScreen(onBack = { nav.popBackStack() })
                        }
                        composable("dashboard") {
                            DashboardScreen(
                                state = trackerState,
                                onPracticeWeak = { skill ->
                                    startSession(SessionMode.WEAK, 10, null, skill)
                                },
                                onExport = { nav.navigate("export") { launchSingleTop = true } },
                                onData = { nav.navigate("data") { launchSingleTop = true } },
                                onInsights = { nav.navigate("insights") { launchSingleTop = true } },
                                onAssignments = { nav.navigate("assignments") { launchSingleTop = true } },
                                onFlashcards = { nav.navigate("flashcards") { launchSingleTop = true } },
                                onAgent = { nav.navigate("agent") { launchSingleTop = true } }
                            )
                        }
                        composable("assignments") {
                            AssignmentsScreen(vm = assignments, onBack = { nav.popBackStack() })
                        }
                        composable("flashcards") {
                            FlashcardsScreen(vm = flashcards, onBack = { nav.popBackStack() })
                        }
                        composable("agent") {
                            AgentScreen(vm = agent, onBack = { nav.popBackStack() })
                        }
                        composable("ocr") {
                            OcrCaptureScreen(
                                vm = ocr,
                                onBack = { nav.popBackStack() },
                                onOpenImport = { nav.navigate("import") { launchSingleTop = true } }
                            )
                        }
                        composable("import") {
                            ImportScreen(
                                imports = imports,
                                questionCount = trackerState.overall.total,
                                onTree = tracker::importTree,
                                onDocuments = tracker::importDocuments,
                                onSamples = tracker::importSamples,
                                onText = tracker::importText,
                                onQuickAdd = tracker::importQuickAdd,
                                onConfirm = tracker::confirmImport,
                                onCancel = tracker::cancelImport,
                                onScan = tracker::scanBrokenNotes,
                                onStarterPack = tracker::importStarterPack,
                                onServiceImport = { nav.navigate("serviceimport") { launchSingleTop = true } },
                                onOcr = { nav.navigate("ocr") { launchSingleTop = true } }
                            )
                        }
                        composable("serviceimport") {
                            ServiceImportScreen(vm = serviceImport, onBack = { nav.popBackStack() })
                        }
                        composable("filters") {
                            FilterScreen(
                                state = trackerState,
                                filter = filterState,
                                onToggle = filterPicker::toggle,
                                onClearField = filterPicker::clearField,
                                onAddSet = filterPicker::addSet,
                                onRemoveSet = filterPicker::removeSet,
                                onMode = filterPicker::setMode,
                                onApplyPreset = filterPicker::applyPreset,
                                onSavePreset = filterPicker::savePreset,
                                onUpdatePreset = filterPicker::updatePreset,
                                onDeletePreset = filterPicker::deletePreset,
                                onStart = { mode, sets ->
                                    session.startFiltered(mode, 20, null, sets)
                                    nav.navigate("practice") { launchSingleTop = true }
                                },
                                onBack = { nav.popBackStack() }
                            )
                        }
                        composable("test") {
                            ExamScreen(
                                state = examState,
                                questions = trackerState.questions,
                                filters = filterState.sets,
                                today = trackerState.today,
                                confidenceLabels = settings.labels,
                                onStart = exam::start,
                                onSaveBlueprint = exam::saveBlueprint,
                                onGo = exam::go,
                                onSelect = exam::select,
                                onConfidence = exam::setConfidence,
                                onFlag = exam::toggleFlag,
                                onNextSection = exam::nextSection,
                                onRequestFinish = exam::requestFinish,
                                onConfirmFinish = exam::confirmFinish,
                                onCancelFinish = exam::cancelFinish,
                                onTagMiss = exam::tagMiss,
                                onNewTest = exam::newTest,
                                onBack = { nav.popBackStack() }
                            )
                        }
                        composable("whatsnew") {
                            WhatsNewScreen(
                                release = whatsNewState.release,
                                onSeen = whatsNew::markSeen,
                                onBack = { nav.popBackStack() }
                            )
                        }
                        composable("pomodoro") {
                            PomodoroScreen(
                                state = pomodoroState,
                                onToggle = pomodoro::toggle,
                                onReset = pomodoro::reset,
                                onSkip = pomodoro::skip,
                                onSaveSettings = pomodoro::saveSettings,
                                onBack = { nav.popBackStack() }
                            )
                        }
                        composable("insights") {
                            InsightsScreen(
                                state = trackerState,
                                onPracticeIds = { ids, label ->
                                    session.startIds(ids, label)
                                    nav.navigate("practice") { launchSingleTop = true }
                                },
                                onPracticeSkill = { skill ->
                                    session.start(SessionMode.WEAK, 10, null, skill)
                                    nav.navigate("practice") { launchSingleTop = true }
                                },
                                onPracticeMode = { mode, limit, _ ->
                                    session.start(mode, limit, null, null)
                                    nav.navigate("practice") { launchSingleTop = true }
                                },
                                onExport = { nav.navigate("export") { launchSingleTop = true } },
                                onBack = { nav.popBackStack() }
                            )
                        }
                        composable("review") {
                            ReviewScreen(
                                state = reviewState,
                                onSort = review::setSort,
                                onFilter = review::setFilter,
                                onUpcomingDays = review::setUpcomingDays,
                                onEstimates = review::setEstimates,
                                onOverride = review::setOverride,
                                onGrade = review::grade,
                                onPostpone = review::postpone,
                                onRemove = review::remove,
                                onCalendar = { nav.navigate("calendar") { launchSingleTop = true } },
                                onBack = { nav.popBackStack() }
                            )
                        }
                        composable("calendar") {
                            ReviewCalendarScreen(
                                state = calendarState,
                                onWeekStart = calendar::setWeekStart,
                                onNoteMinutes = calendar::setNoteMinutes,
                                onBack = { nav.popBackStack() }
                            )
                        }
                        composable("data") {
                            DataScreen(vm = data, onBack = { nav.popBackStack() })
                        }
                        composable("export") {
                            ExportScreen(
                                questions = trackerState.questions,
                                onBack = { nav.popBackStack() }
                            )
                        }
                        composable("hidden") {
                            HiddenItemsScreen(
                                items = trackerState.hidden,
                                onRestore = { id -> tracker.setStatus(id, "active") },
                                onBack = { nav.popBackStack() }
                            )
                        }
                        composable("settings") {
                            SettingsScreen(
                                settings = settings,
                                daily = trackerState.daily,
                                reminder = settings.reminder,
                                notificationStatus = notificationStatus,
                                onSave = settingsStore::save,
                                onDailyEnabled = { tracker.updateDaily(enabled = it) },
                                onDailyCount = { tracker.updateDaily(count = it) },
                                onDailyFreeze = { tracker.updateDaily(freezeEnabled = it) },
                                onReminderEnabled = tracker::setReminderEnabled,
                                onReminderHour = tracker::setReminderHour,
                                onReminderOs = { enabled ->
                                    tracker.setReminderOsNotifications(enabled)
                                    if (enabled) requestNotificationPermission()
                                },
                                onReminderDismiss = {
                                    tracker.dismissReminder()
                                    Toast.makeText(applicationContext, "Reminder dismissed until tomorrow.", Toast.LENGTH_SHORT).show()
                                },
                                onRequestNotificationPermission = requestNotificationPermission,
                                onReset = { settingsStore.reset() },
                                onData = { nav.navigate("data") { launchSingleTop = true } },
                                onSync = { nav.navigate("sync") { launchSingleTop = true } },
                                onBack = { nav.popBackStack() }
                            )
                        }
                        composable("sync") {
                            SyncScreen(
                                vm = syncViewModel,
                                onBack = { nav.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
