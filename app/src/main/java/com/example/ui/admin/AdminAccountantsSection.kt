package com.example.ui.admin

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.Accountant
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SchoolSectionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.StudentAvatar
import com.example.ui.theme.AbsentRed
import com.example.ui.theme.RoyalBlue
import com.example.ui.viewmodel.SchoolAppState
import com.example.ui.viewmodel.SchoolViewModel
import com.example.util.MediaAndPdfUtils

@Composable
internal fun AdminAccountantsSection(state: SchoolAppState, vm: SchoolViewModel) {
    val context = LocalContext.current
    var editingAccountant by remember { mutableStateOf<Accountant?>(null) }
    var accountantToDelete by remember { mutableStateOf<Accountant?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    AdminAccountantsBody(
        accountants = state.accountants,
        onAddClick = {
            editingAccountant = null
            showDialog = true
        },
        onEditClick = { accountant ->
            editingAccountant = accountant
            showDialog = true
        },
        onDeleteClick = { accountant ->
            accountantToDelete = accountant
        }
    )

    accountantToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { accountantToDelete = null },
            title = { Text("Delete Accountant?") },
            text = {
                Text("Are you sure you want to remove ${target.name} (${target.email})? This will also revoke their Accounts Dashboard access.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.deleteAccountant(target)
                        accountantToDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_accountant")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { accountantToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showDialog) {
        val base = editingAccountant
        var name by remember { mutableStateOf(base?.name ?: "") }
        var email by remember { mutableStateOf(base?.email ?: "") }
        var phone by remember { mutableStateOf(base?.phone ?: "") }
        var qualification by remember { mutableStateOf(base?.qualification ?: "B.Com, Tally") }
        var photoData by remember { mutableStateOf(base?.photoData ?: "") }
        var active by remember { mutableStateOf(base?.active ?: true) }

        val pickAccountantPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                MediaAndPdfUtils.encodeImageUriToDataUrl(context, uri, 512).onSuccess { photoData = it }
            }
        }

        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text(if (base == null) "Add Accountant" else "Edit Accountant") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StudentAvatar(photoData = photoData, name = name.ifBlank { "Accountant" }, size = 52.dp)
                        OutlinedButton(
                            onClick = {
                                pickAccountantPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        ) {
                            Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (photoData.isBlank()) "Select Accountant Photo" else "Photo Ready ✓")
                        }
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Accountant Full Name") },
                        singleLine = true,
                        modifier = Modifier.testTag("accountant_name_input")
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Google Email (Role Invite)") },
                        singleLine = true,
                        modifier = Modifier.testTag("accountant_email_input")
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Phone Number") },
                        singleLine = true,
                        modifier = Modifier.testTag("accountant_phone_input")
                    )
                    OutlinedTextField(
                        value = qualification,
                        onValueChange = { qualification = it },
                        label = { Text("Qualification") },
                        singleLine = true,
                        modifier = Modifier.testTag("accountant_qual_input")
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Active Accounts Access", modifier = Modifier.weight(1f))
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.saveAccountant(
                            Accountant(
                                id = base?.id ?: "",
                                userId = base?.userId ?: "",
                                email = email,
                                name = name,
                                phone = phone,
                                qualification = qualification,
                                active = active,
                                photoData = photoData
                            )
                        )
                        showDialog = false
                    },
                    modifier = Modifier.testTag("save_accountant_button")
                ) { Text("Save Accountant") }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
internal fun AdminAccountantsBody(
    accountants: List<Accountant>,
    onAddClick: () -> Unit,
    onEditClick: (Accountant) -> Unit,
    onDeleteClick: (Accountant) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = onAddClick,
                modifier = Modifier.fillMaxWidth().testTag("admin_add_accountant_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Accountant Profile")
            }
        }
        if (accountants.isEmpty()) {
            item {
                EmptyStateCard(
                    "No Accountants Added",
                    "Add accountant Google emails here to grant role-verified Accounts Dashboard access (Assign Fees & Verify Payments)."
                )
            }
        } else {
            items(accountants, key = { it.id }) { a ->
                SchoolSectionCard(modifier = Modifier.testTag("accountant_card_${a.id}")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudentAvatar(photoData = a.photoData, name = a.name, size = 48.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(a.name, style = MaterialTheme.typography.titleMedium)
                                StatusPill(
                                    if (a.active) "ACTIVE" else "INACTIVE",
                                    if (a.active) "verified" else "pending"
                                )
                            }
                            Text("${a.email} • ${a.phone}", style = MaterialTheme.typography.bodySmall)
                            if (a.qualification.isNotBlank()) {
                                Text(
                                    "Qualification: ${a.qualification}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RoyalBlue
                                )
                            }
                        }
                        IconButton(
                            onClick = { onEditClick(a) },
                            modifier = Modifier.testTag("edit_accountant_${a.id}")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit accountant")
                        }
                        IconButton(
                            onClick = { onDeleteClick(a) },
                            modifier = Modifier.testTag("delete_accountant_${a.id}")
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete accountant", tint = AbsentRed)
                        }
                    }
                }
            }
        }
    }
}
