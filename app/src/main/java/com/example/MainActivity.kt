package com.example

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.UserRole
import com.example.data.repository.AuthRepository
import com.example.data.repository.SchoolReadRepository
import com.example.data.repository.SchoolWriteRepository
import com.example.data.repository.TransportTrackingRepository
import com.example.data.repository.UiState
import com.example.data.repository.authStateFlow
import com.example.data.repository.signOut
import com.example.location.DriverTrackingService
import com.example.ui.accounts.AccountsPortalScreen
import com.example.ui.admin.AdminPortalScreen
import com.example.ui.auth.AuthScreen
import com.example.ui.components.ErrorBanner
import com.example.ui.driver.DriverPortalScreen
import com.example.ui.parent.ParentPortalScreen
import com.example.ui.teacher.TeacherPortalScreen
import com.example.ui.theme.SchoolConnectTheme
import com.example.ui.viewmodel.SchoolViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(this)
        }
        enableEdgeToEdge()
        setContent {
            SchoolConnectTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    SchoolConnectRoot()
                }
            }
        }
    }
}

@Composable
private fun SchoolConnectRoot() {
    val auth = remember { Firebase.auth }
    val currentUser by remember(auth) { auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { /* Auth state listener updates automatically */ })
    } else {
        key(user.uid) {
            AuthenticatedSchoolApp(uid = user.uid)
        }
    }
}

@Composable
private fun AuthenticatedSchoolApp(uid: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val vm: SchoolViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as Application
                SchoolViewModel(
                    authRepo = AuthRepository(app),
                    readRepo = SchoolReadRepository(app),
                    writeRepo = SchoolWriteRepository(app),
                    currentUserId = uid,
                    transportRepo = TransportTrackingRepository(app)
                )
            }
        }
    )

    val sessionState by vm.sessionState.collectAsStateWithLifecycle()
    val dataState by vm.dataState.collectAsStateWithLifecycle()
    val selectedStudentId by vm.selectedStudentId.collectAsStateWithLifecycle()
    val adminPreviewRole by vm.adminPreviewRole.collectAsStateWithLifecycle()
    val feedbackMessage by vm.feedbackMessage.collectAsStateWithLifecycle()

    val performSignOut: () -> Unit = {
        DriverTrackingService.stopTracking(context)
        signOut(credentialManager = credentialManager, scope = scope)
    }

    when (val sess = sessionState) {
        is UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Verifying from the database of ST. John's School", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        is UiState.Error -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ErrorBanner(message = sess.message, onRetry = { vm.loadSessionAndStreams() })
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(onClick = performSignOut) {
                    Text("Sign Out")
                }
            }
        }
        is UiState.Success -> {
            val resolved = sess.data
            val verifiedRole = UserRole.fromKey(resolved.profile.role)
            val effectiveRole = if (verifiedRole == UserRole.ADMIN && adminPreviewRole != null) {
                adminPreviewRole!!
            } else {
                verifiedRole
            }
            val isPreview = verifiedRole == UserRole.ADMIN && adminPreviewRole != null

            when (effectiveRole) {
                UserRole.ADMIN -> AdminPortalScreen(
                    userProfile = resolved.profile,
                    dataState = dataState,
                    feedbackMessage = feedbackMessage,
                    vm = vm,
                    onSignOut = performSignOut
                )
                UserRole.TEACHER -> TeacherPortalScreen(
                    userProfile = resolved.profile,
                    teacherInvite = resolved.teacherInvite,
                    dataState = dataState,
                    feedbackMessage = feedbackMessage,
                    isAdminPreview = isPreview,
                    vm = vm,
                    onExitAdminPreview = { vm.setAdminPreviewRole(null) },
                    onSignOut = performSignOut
                )
                UserRole.ACCOUNTANT -> AccountsPortalScreen(
                    userProfile = resolved.profile,
                    accountantInvite = resolved.accountantInvite,
                    dataState = dataState,
                    feedbackMessage = feedbackMessage,
                    isAdminPreview = isPreview,
                    vm = vm,
                    onExitAdminPreview = { vm.setAdminPreviewRole(null) },
                    onSignOut = performSignOut
                )
                UserRole.PARENT -> ParentPortalScreen(
                    userProfile = resolved.profile,
                    dataState = dataState,
                    selectedStudentId = selectedStudentId,
                    feedbackMessage = feedbackMessage,
                    isAdminPreview = isPreview,
                    vm = vm,
                    onExitAdminPreview = { vm.setAdminPreviewRole(null) },
                    onSignOut = performSignOut
                )
                UserRole.DRIVER -> DriverPortalScreen(
                    userProfile = resolved.profile,
                    driverInvite = resolved.driverInvite,
                    dataState = dataState,
                    feedbackMessage = feedbackMessage,
                    isAdminPreview = isPreview,
                    vm = vm,
                    onExitAdminPreview = { vm.setAdminPreviewRole(null) },
                    onSignOut = performSignOut
                )
            }
        }
    }
}
