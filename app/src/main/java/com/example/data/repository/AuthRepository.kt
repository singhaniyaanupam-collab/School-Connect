package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.data.model.AccountantInvite
import com.example.data.model.BOOTSTRAP_ADMIN_EMAIL
import com.example.data.model.DriverInvite
import com.example.data.model.ParentLinkRequest
import com.example.data.model.SCHOOL_ID_MAIN
import com.example.data.model.TeacherInvite
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class ResolvedSession(
    val profile: UserProfile,
    val teacherInvite: TeacherInvite? = null,
    val accountantInvite: AccountantInvite? = null,
    val driverInvite: DriverInvite? = null
)

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(context, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val activity = context.findActivity()
    if (activity == null) {
        onAuthError("Unable to find host Activity for Google Sign-In")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned by Credential Manager")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed")
        }
    }
}

fun signOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

class AuthRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUser(): FirebaseUser =
        auth.currentUser ?: throw IllegalStateException("User must be signed in with Google.")

    suspend fun resolveAndSyncSession(): Result<ResolvedSession> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val emailLower = (user.email ?: "").trim().lowercase()
        val displayName = user.displayName?.takeIf { it.isNotBlank() }
            ?: emailLower.substringBefore("@").ifBlank { "ST. John's School User" }

        return try {
            val isBootstrapAdmin = emailLower == BOOTSTRAP_ADMIN_EMAIL && user.isEmailVerified
            val adminRef = db.collection("admins").document(uid)
            var isAdmin = false

            if (isBootstrapAdmin) {
                val adminSnap = adminRef.get().await()
                if (!adminSnap.exists()) {
                    adminRef.set(
                        mapOf(
                            "uid" to uid,
                            "email" to emailLower,
                            "displayName" to displayName,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                isAdmin = true
            } else {
                val adminSnap = adminRef.get().await()
                isAdmin = adminSnap.exists()
            }

            var teacherInvite: TeacherInvite? = null
            if (!isAdmin && emailLower.isNotBlank() && user.isEmailVerified) {
                val inviteSnap = db.collection("teacherInvites").document(emailLower).get().await()
                if (inviteSnap.exists()) {
                    val parsed = inviteSnap.toObject(TeacherInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (parsed != null && parsed.active) {
                        teacherInvite = parsed
                    }
                }
            }

            var accountantInvite: AccountantInvite? = null
            if (!isAdmin && teacherInvite == null && emailLower.isNotBlank() && user.isEmailVerified) {
                val accInviteSnap = db.collection("accountantInvites").document(emailLower).get().await()
                if (accInviteSnap.exists()) {
                    val parsed = accInviteSnap.toObject(AccountantInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (parsed != null && parsed.active) {
                        accountantInvite = parsed
                    }
                }
            }

            var driverInvite: DriverInvite? = null
            if (!isAdmin && teacherInvite == null && accountantInvite == null && emailLower.isNotBlank() && user.isEmailVerified) {
                val drvInviteSnap = db.collection("driverInvites").document(emailLower).get().await()
                if (drvInviteSnap.exists()) {
                    val parsed = drvInviteSnap.toObject(DriverInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (parsed != null && parsed.active) {
                        driverInvite = parsed
                    }
                }
            }

            val resolvedRole = when {
                isAdmin -> UserRole.ADMIN.key
                teacherInvite != null -> UserRole.TEACHER.key
                accountantInvite != null -> UserRole.ACCOUNTANT.key
                driverInvite != null -> UserRole.DRIVER.key
                else -> UserRole.PARENT.key
            }

            val userRef = db.collection("users").document(uid)
            val existingUserSnap = userRef.get().await()
            val assignedClassIds = teacherInvite?.assignedClassIds ?: emptyList()
            val assignedSubjects = teacherInvite?.assignedSubjects ?: emptyList()
            val resolvedSchoolId = driverInvite?.schoolId?.ifBlank { SCHOOL_ID_MAIN } ?: SCHOOL_ID_MAIN
            val resolvedAssignedBusId = driverInvite?.assignedBusId.orEmpty()

            if (!existingUserSnap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "email" to emailLower,
                    "displayName" to displayName,
                    "phoneNumber" to (user.phoneNumber ?: ""),
                    "role" to resolvedRole,
                    "assignedClassIds" to assignedClassIds,
                    "assignedSubjects" to assignedSubjects,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (driverInvite != null) {
                    payload["schoolId"] = resolvedSchoolId
                    payload["assignedBusId"] = resolvedAssignedBusId
                }
                userRef.set(payload).await()
            } else {
                val existingRole = existingUserSnap.getString("role") ?: UserRole.PARENT.key
                val needsSync = existingRole != resolvedRole ||
                    (teacherInvite != null && (
                        existingUserSnap.get("assignedClassIds") != assignedClassIds ||
                            existingUserSnap.get("assignedSubjects") != assignedSubjects
                        )) ||
                    (driverInvite != null && (
                        existingUserSnap.getString("assignedBusId") != resolvedAssignedBusId ||
                            existingUserSnap.getString("schoolId") != resolvedSchoolId
                        ))
                if (needsSync) {
                    val updates = mutableMapOf<String, Any>(
                        "role" to resolvedRole,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (driverInvite != null) {
                        updates["schoolId"] = resolvedSchoolId
                        updates["assignedBusId"] = resolvedAssignedBusId
                    } else {
                        updates["assignedClassIds"] = assignedClassIds
                        updates["assignedSubjects"] = assignedSubjects
                    }
                    userRef.update(updates).await()
                }
            }

            val loadedProfile = userRef.get().await()
                .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: UserProfile(
                    id = uid,
                    userId = uid,
                    email = emailLower,
                    displayName = displayName,
                    schoolId = resolvedSchoolId,
                    assignedBusId = resolvedAssignedBusId,
                    role = resolvedRole,
                    assignedClassIds = assignedClassIds,
                    assignedSubjects = assignedSubjects
                )

            Result.success(
                ResolvedSession(
                    profile = loadedProfile.copy(role = resolvedRole),
                    teacherInvite = teacherInvite,
                    accountantInvite = accountantInvite,
                    driverInvite = driverInvite
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updatePhoneNumber(phone: String): Result<Unit> =
        updateParentProfile(displayName = null, phone = phone)

    suspend fun updateParentProfile(displayName: String?, phone: String): Result<Unit> {
        val user = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanPhone = phone.trim()
        if (cleanPhone.length !in 5..20) {
            return Result.failure(IllegalArgumentException("Enter a valid mobile number (5–20 digits)."))
        }
        val cleanName = displayName?.trim()?.take(120)
        if (displayName != null && cleanName.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Enter a valid parent name."))
        }
        val path = "users/${user.uid}"
        return try {
            val updates = mutableMapOf<String, Any>(
                "phoneNumber" to cleanPhone,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!cleanName.isNullOrBlank()) {
                updates["displayName"] = cleanName
            }
            db.collection("users").document(user.uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitParentLinkRequest(
        parentName: String,
        phone: String,
        admissionNumber: String
    ): Result<Unit> {
        val docRef = db.collection("parentLinkRequests").document()
        return try {
            val user = requireUser()
            val cleanPhone = phone.trim()
            val cleanAdm = admissionNumber.trim()
            require(cleanPhone.length in 5..20) { "Valid mobile number is required." }
            require(cleanAdm.length in 2..30) { "Valid student admission number is required." }

            docRef.set(
                mapOf(
                    "parentUid" to user.uid,
                    "parentName" to parentName.ifBlank { user.displayName ?: "Parent" }.take(80),
                    "parentEmail" to (user.email ?: "").trim().lowercase(),
                    "parentPhone" to cleanPhone.take(20),
                    "admissionNumber" to cleanAdm.take(30),
                    "status" to "pending",
                    "resolvedStudentId" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeMyParentLinkRequests(uid: String): Flow<List<ParentLinkRequest>> =
        db.collection("parentLinkRequests")
            .whereEqualTo("parentUid", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(ParentLinkRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .catch { error ->
                val root = unwrapFirestoreError(error)
                if (auth.currentUser != null) {
                    handleFirestoreError(root, OperationType.LIST, "parentLinkRequests")
                }
                throw root
            }

    fun observeReadNotificationIds(uid: String): Flow<Set<String>> =
        db.collection("users").document(uid)
            .collection("readNotifications")
            .snapshots()
            .map { snap -> snap.documents.map { it.id }.toSet() }
            .catch { error ->
                val root = unwrapFirestoreError(error)
                if (auth.currentUser != null) {
                    handleFirestoreError(root, OperationType.LIST, "users/$uid/readNotifications")
                }
                throw root
            }

    suspend fun markNotificationRead(uid: String, notifId: String) {
        if (uid.isBlank() || notifId.isBlank()) return
        runCatching {
            db.collection("users").document(uid)
                .collection("readNotifications").document(notifId)
                .set(mapOf("readAt" to FieldValue.serverTimestamp()))
                .await()
        }
    }

    fun observeTeacherInvite(email: String): Flow<TeacherInvite?> {
        val emailLower = email.trim().lowercase()
        if (emailLower.isBlank()) return kotlinx.coroutines.flow.flowOf(null)
        return db.collection("teacherInvites").document(emailLower)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(TeacherInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { emit(null) }
    }

    fun observeAccountantInvite(email: String): Flow<AccountantInvite?> {
        val emailLower = email.trim().lowercase()
        if (emailLower.isBlank()) return kotlinx.coroutines.flow.flowOf(null)
        return db.collection("accountantInvites").document(emailLower)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(AccountantInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { emit(null) }
    }

    fun observeDriverInvite(email: String): Flow<DriverInvite?> {
        val emailLower = email.trim().lowercase()
        if (emailLower.isBlank()) return kotlinx.coroutines.flow.flowOf(null)
        return db.collection("driverInvites").document(emailLower)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(DriverInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { emit(null) }
    }
}
