package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.UserProfile
import com.example.model.UserRole
import com.example.model.ZANZIBAR_SUBJECTS
import com.example.ui.i18n.LocalAppStrings

@Composable
fun ProfileSetupScreen(
    initialName: String,
    initialProfile: UserProfile? = null,
    isSaving: Boolean,
    isOnboarding: Boolean,
    onSave: (
        displayName: String,
        role: UserRole,
        subject: String,
        school: String,
        bio: String,
        officeHours: String,
        availableNow: Boolean
    ) -> Unit
) {
    val strings = LocalAppStrings.current

    var displayName by remember(initialProfile, initialName) {
        mutableStateOf(initialProfile?.displayName?.ifBlank { initialName } ?: initialName)
    }
    var selectedRole by remember(initialProfile) {
        mutableStateOf(initialProfile?.parsedRole ?: UserRole.LEARNER)
    }
    var subject by remember(initialProfile) {
        mutableStateOf(initialProfile?.subject ?: "Mathematics")
    }
    var school by remember(initialProfile) {
        mutableStateOf(initialProfile?.school ?: "")
    }
    var bio by remember(initialProfile) {
        mutableStateOf(initialProfile?.bio ?: "")
    }
    var officeHours by remember(initialProfile) {
        mutableStateOf(initialProfile?.officeHours ?: "")
    }
    var availableNow by remember(initialProfile) {
        mutableStateOf(initialProfile?.availableNow ?: true)
    }
    var showOptionalDetails by remember(isOnboarding) {
        mutableStateOf(!isOnboarding)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (isOnboarding) "Karibu! Set up your profile" else strings.editProfile,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (isOnboarding) {
                        "Pick your role and name to start chatting right away."
                    } else {
                        "Update your profile details."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Role Selector Cards
            Text(
                text = "I am a…",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RoleOptionCard(
                    role = UserRole.LEARNER,
                    label = strings.roleLearner,
                    subtitle = "Ask questions & share work",
                    selected = selectedRole == UserRole.LEARNER,
                    onClick = { selectedRole = UserRole.LEARNER },
                    testTag = "role_select_learner",
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                RoleOptionCard(
                    role = UserRole.TUTOR,
                    label = strings.roleTutor,
                    subtitle = "Guide learners after class",
                    selected = selectedRole == UserRole.TUTOR,
                    onClick = { selectedRole = UserRole.TUTOR },
                    testTag = "role_select_tutor",
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            OutlinedTextField(
                value = displayName,
                onValueChange = { if (it.length <= 60) displayName = it },
                label = { Text("Full name") },
                placeholder = { Text("e.g. Amina Hassan or Mwalimu Juma") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_name_input")
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (selectedRole == UserRole.TUTOR) "Main subject you teach" else "Main subject",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ZANZIBAR_SUBJECTS) { item ->
                        FilterChip(
                            selected = subject.equals(item, ignoreCase = true),
                            onClick = { subject = item },
                            label = { Text(item, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }

            if (isOnboarding) {
                TextButton(
                    onClick = { showOptionalDetails = !showOptionalDetails },
                    modifier = Modifier.align(Alignment.Start)
                ) {
                    Text(if (showOptionalDetails) "Hide optional details" else "Add school or bio (optional)")
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = if (showOptionalDetails) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            AnimatedVisibility(visible = showOptionalDetails) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(
                        value = school,
                        onValueChange = { if (it.length <= 80) school = it },
                        label = { Text("School (optional)") },
                        placeholder = { Text("e.g. Lumumba Secondary, SUZA") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_school_input")
                    )

                    OutlinedTextField(
                        value = officeHours,
                        onValueChange = { if (it.length <= 60) officeHours = it },
                        label = { Text("${strings.officeHoursLabel} (optional)") },
                        placeholder = { Text("e.g. Mon–Fri, 4:00–8:00 PM") },
                        leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_office_hours_input")
                    )

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (availableNow) strings.availableNow else strings.unavailableNow,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (selectedRole == UserRole.TUTOR) {
                                        "Show learners you are ready to help"
                                    } else {
                                        "Show others you are active"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = availableNow,
                                onCheckedChange = { availableNow = it },
                                modifier = Modifier.testTag("profile_availability_switch")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = bio,
                        onValueChange = { if (it.length <= 200) bio = it },
                        label = { Text("Short bio (optional)") },
                        placeholder = {
                            Text(
                                if (selectedRole == UserRole.TUTOR) "e.g. Form 4 & A-Level Maths tutor"
                                else "e.g. Form 4 student"
                            )
                        },
                        minLines = 2,
                        maxLines = 4,
                        supportingText = { Text("${bio.length}/200") },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_bio_input")
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = {
                    onSave(displayName, selectedRole, subject, school, bio, officeHours, availableNow)
                },
                enabled = !isSaving && displayName.isNotBlank(),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("profile_save_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = if (isOnboarding) "Start Using Mwalimu Q&A Zanzibar" else strings.save,
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}

@Composable
private fun RoleOptionCard(
    role: UserRole,
    label: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val isTutor = role == UserRole.TUTOR
    val container = if (selected) {
        if (isTutor) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val borderColor = if (selected) {
        if (isTutor) MaterialTheme.colorScheme.secondary
        else MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val iconTint = if (selected) {
        if (isTutor) MaterialTheme.colorScheme.onSecondaryContainer
        else MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        color = container,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isTutor) Icons.Rounded.School else Icons.Rounded.AutoStories,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(26.dp)
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Selected",
                        tint = borderColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
