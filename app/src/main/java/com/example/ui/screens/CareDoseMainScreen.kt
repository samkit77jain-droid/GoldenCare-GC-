package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.alarm.CareDoseAlarmScheduler
import com.example.auth.signOut
import com.example.data.CareDoseDataSource
import com.example.data.CareDoseRepository
import com.example.local.LocalCareDatabase
import com.example.local.LocalCareDoseDataSource
import com.example.model.AppCopy
import com.example.model.Caretaker
import com.example.model.Medication
import com.example.model.PatientProfile
import com.example.model.UiState
import com.example.viewmodel.CareDoseDashboardData
import com.example.viewmodel.CareDoseViewModel
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_TODAY = "today"
const val ROUTE_MEDS = "medicines"
const val ROUTE_CARETAKERS = "caretakers"
const val ROUTE_PROFILE = "profile"

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
fun CareDoseMainScreen(
    currentUserId: String,
    isGuestMode: Boolean,
    userDisplayName: String?,
    userEmail: String?,
    onSignedOut: () -> Unit,
    onGoogleSignInSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: CareDoseViewModel = viewModel(
        key = "${currentUserId}_$isGuestMode",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dataSource: CareDoseDataSource = if (isGuestMode) {
                    LocalCareDoseDataSource(LocalCareDatabase.getInstance(app).localCareDao())
                } else {
                    val dbId = app.getString(R.string.firestore_database_id)
                    CareDoseRepository(FirebaseFirestore.getInstance(dbId))
                }
                CareDoseViewModel(
                    repository = dataSource,
                    currentUserId = currentUserId,
                    appContext = app.applicationContext,
                    initialDisplayName = userDisplayName
                )
            }
        }
    )

    val uiState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var hasNotificationPerm by remember {
        mutableStateOf(CareDoseAlarmScheduler.hasPostNotificationsPermission(context))
    }
    var hasSmsPerm by remember {
        mutableStateOf(CareDoseAlarmScheduler.hasSendSmsPermission(context))
    }
    var hasCallPerm by remember {
        mutableStateOf(CareDoseAlarmScheduler.hasCallPhonePermission(context))
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPerm = granted
        if (!granted) viewModel.showFeedback("Notification permission denied — enable in settings for reminders.")
    }
    val smsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasSmsPerm = granted
        viewModel.showFeedback(
            if (granted) "Auto SMS permission granted" else "SMS permission denied — alerts will use quick SMS notification"
        )
    }
    val callLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCallPerm = granted
        viewModel.showFeedback(
            if (granted) "Direct Call permission granted" else "Call permission denied — alerts will open dialer"
        )
    }

    LaunchedEffect(feedback) {
        val msg = feedback
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    var editingMed by remember { mutableStateOf<Medication?>(null) }
    var showMedEditor by remember { mutableStateOf(false) }

    var editingCaretaker by remember { mutableStateOf<Caretaker?>(null) }
    var showCaretakerEditor by remember { mutableStateOf(false) }

    var editingPatient by remember { mutableStateOf<PatientProfile?>(null) }
    var showPatientEditor by remember { mutableStateOf(false) }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_TODAY

    val lang = (uiState as? UiState.Success)?.data?.profile?.languageCode ?: "en"
    val tabs = remember(lang) {
        listOf(
            NavTab(ROUTE_TODAY, AppCopy.navToday(lang), Icons.Rounded.Home, Icons.Outlined.Home),
            NavTab(ROUTE_MEDS, AppCopy.navMedicines(lang), Icons.Rounded.Medication, Icons.Outlined.Medication),
            NavTab(ROUTE_CARETAKERS, AppCopy.navCaretakers(lang), Icons.Rounded.Shield, Icons.Outlined.Shield),
            NavTab(ROUTE_PROFILE, AppCopy.navProfile(lang), Icons.Rounded.Person, Icons.Outlined.Person)
        )
    }

    val navigateTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(ROUTE_TODAY) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isWide) {
                    NavigationBar {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_tab_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWide) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        Spacer(Modifier.size(16.dp))
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_rail_${tab.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize()) {
                        when (val state = uiState) {
                            is UiState.Loading -> {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        CircularProgressIndicator()
                                        Spacer(Modifier.size(12.dp))
                                        Text("Loading your Goldencare schedule...")
                                    }
                                }
                            }
                            is UiState.Error -> {
                                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = state.message,
                                            color = MaterialTheme.colorScheme.error,
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        Spacer(Modifier.size(12.dp))
                                        Button(onClick = {
                                            signOut(context, credentialManager, scope, onSignedOut)
                                        }) {
                                            Text("Sign Out & Retry")
                                        }
                                    }
                                }
                            }
                            is UiState.Success<CareDoseDashboardData> -> {
                                val data = state.data
                                NavHost(
                                    navController = navController,
                                    startDestination = ROUTE_TODAY
                                ) {
                                    composable(ROUTE_TODAY) {
                                        TodayDashboardScreen(
                                            data = data,
                                            hasNotificationPermission = hasNotificationPerm,
                                            onRequestNotificationPermission = {
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                }
                                            },
                                            onSelectPatient = { patientId ->
                                                viewModel.selectPatient(patientId, data.patients)
                                            },
                                            onAddPatient = {
                                                editingPatient = null
                                                showPatientEditor = true
                                            },
                                            onSelectDate = viewModel::selectDate,
                                            onMarkDose = viewModel::markDoseStatus,
                                            onEscalateMissedNow = { item ->
                                                viewModel.triggerMissedDoseEscalation(
                                                    med = item.medication,
                                                    timeSlot = item.scheduledTime,
                                                    dateKey = item.dateKey,
                                                    profile = data.profile,
                                                    caretakers = data.caretakers
                                                )
                                            },
                                            onTestPatientReminder = {
                                                if (!hasNotificationPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                } else {
                                                    viewModel.triggerPatientReminderTest(data)
                                                }
                                            },
                                            onOpenAddMedicine = {
                                                editingMed = null
                                                showMedEditor = true
                                            },
                                            onOpenCaretakersTab = { navigateTab(ROUTE_CARETAKERS) },
                                            onOpenProfileTab = { navigateTab(ROUTE_PROFILE) }
                                        )
                                    }

                                    composable(ROUTE_MEDS) {
                                        MedicationsScreen(
                                            medications = data.medications,
                                            lang = data.profile.languageCode,
                                            onAddClick = {
                                                editingMed = null
                                                showMedEditor = true
                                            },
                                            onEditClick = { med ->
                                                editingMed = med
                                                showMedEditor = true
                                            },
                                            onToggleActive = viewModel::toggleMedicationActive,
                                            onRefill = { med -> viewModel.refillMedication(med, 10L) },
                                            onDelete = viewModel::deleteMedication
                                        )
                                    }

                                    composable(ROUTE_CARETAKERS) {
                                        CaretakersScreen(
                                            data = data,
                                            hasSmsPermission = hasSmsPerm,
                                            hasCallPermission = hasCallPerm,
                                            onRequestSmsPermission = {
                                                smsLauncher.launch(Manifest.permission.SEND_SMS)
                                            },
                                            onRequestCallPermission = {
                                                callLauncher.launch(Manifest.permission.CALL_PHONE)
                                            },
                                            onAddCaretaker = {
                                                editingCaretaker = null
                                                showCaretakerEditor = true
                                            },
                                            onEditCaretaker = { ct ->
                                                editingCaretaker = ct
                                                showCaretakerEditor = true
                                            },
                                            onDeleteCaretaker = viewModel::deleteCaretaker,
                                            onSaveEscalationSettings = { updated ->
                                                viewModel.savePatient(updated, data.patients)
                                            },
                                            onTestEscalationNow = { med ->
                                                viewModel.triggerMissedDoseEscalation(
                                                    med = med,
                                                    timeSlot = med.scheduleTimes.firstOrNull() ?: "08:00",
                                                    dateKey = data.selectedDateKey,
                                                    profile = data.profile,
                                                    caretakers = data.caretakers
                                                )
                                            }
                                        )
                                    }

                                    composable(ROUTE_PROFILE) {
                                        ProfileSettingsScreen(
                                            patients = data.patients,
                                            profile = data.profile,
                                            isGuestMode = isGuestMode,
                                            userEmail = userEmail,
                                            hasNotificationPermission = hasNotificationPerm,
                                            hasSmsPermission = hasSmsPerm,
                                            hasCallPermission = hasCallPerm,
                                            onSelectPatient = { patientId ->
                                                viewModel.selectPatient(patientId, data.patients)
                                            },
                                            onAddNewPatient = {
                                                editingPatient = null
                                                showPatientEditor = true
                                            },
                                            onDeletePatient = { patientId ->
                                                viewModel.deletePatient(patientId, data.patients)
                                            },
                                            onRequestNotifications = {
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                }
                                            },
                                            onRequestSms = { smsLauncher.launch(Manifest.permission.SEND_SMS) },
                                            onRequestCall = { callLauncher.launch(Manifest.permission.CALL_PHONE) },
                                            onSaveProfile = { updated ->
                                                viewModel.savePatient(updated, data.patients)
                                            },
                                            onGoogleSignInSuccess = onGoogleSignInSuccess,
                                            onSignOut = {
                                                if (isGuestMode) {
                                                    onSignedOut()
                                                } else {
                                                    signOut(context, credentialManager, scope, onSignedOut)
                                                }
                                            }
                                        )
                                    }
                                }

                                if (showMedEditor) {
                                    MedicationEditorSheet(
                                        initialMedication = editingMed,
                                        defaultDoctorName = data.profile.doctorName,
                                        defaultConditionTag = data.profile.conditionName,
                                        onDismiss = { showMedEditor = false },
                                        onSave = { med ->
                                            viewModel.saveMedication(med, data.profile.id) {
                                                showMedEditor = false
                                            }
                                        }
                                    )
                                }

                                if (showCaretakerEditor) {
                                    CaretakerEditorSheet(
                                        initialCaretaker = editingCaretaker,
                                        onDismiss = { showCaretakerEditor = false },
                                        onSave = { ct ->
                                            viewModel.saveCaretaker(ct, data.profile.id, data.caretakers) {
                                                showCaretakerEditor = false
                                            }
                                        }
                                    )
                                }

                                if (showPatientEditor) {
                                    PatientEditorSheet(
                                        initialPatient = editingPatient,
                                        onDismiss = { showPatientEditor = false },
                                        onSave = { p ->
                                            viewModel.savePatient(p, data.patients) {
                                                showPatientEditor = false
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
