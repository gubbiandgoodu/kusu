package com.example.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.BabyProfileEntity
import com.example.ui.components.BabyAvatarImage
import com.example.ui.components.BalyaCard
import com.example.ui.components.BalyaDateField
import com.example.ui.components.BalyaTopBar
import com.example.util.Formatters
import com.example.viewmodel.BalyaViewModel

/**
 * Dedicated Baby Profile screen containing strictly baby profile details,
 * with no additional application settings options.
 */
@Composable
fun BabyProfileScreen(
    viewModel: BalyaViewModel,
    onNavigateBack: () -> Unit
) {
    val profile by viewModel.babyProfile.collectAsStateWithLifecycle()

    var name by remember(profile) { mutableStateOf(profile.name) }
    var gender by remember(profile) { mutableStateOf(profile.gender) }
    var dobMillis by remember(profile) { mutableStateOf(profile.dateOfBirthMillis) }
    var birthWeight by remember(profile) { mutableStateOf(profile.birthWeightKg?.toString().orEmpty()) }
    var birthHeight by remember(profile) { mutableStateOf(profile.birthHeightCm?.toString().orEmpty()) }
    var bloodGroup by remember(profile) { mutableStateOf(profile.bloodGroup) }
    var pediatrician by remember(profile) { mutableStateOf(profile.pediatricianName) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.updateProfilePhoto(it) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 80.dp)
    ) {
        item {
            BalyaTopBar(
                onNavigateBack = onNavigateBack
            )
        }

        item {
            BalyaCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BabyAvatarImage(photoPath = profile.profilePhotoPath, size = 76.dp)
                        Spacer(Modifier.width(16.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            dobMillis?.let { dob ->
                                Text(
                                    text = Formatters.formatAgeFromDob(dob),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("pick_profile_photo_button")
                                ) {
                                    Icon(Icons.Rounded.Photo, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Choose Photo")
                                }
                            }
                            if (profile.profilePhotoPath != null) {
                                TextButton(onClick = { viewModel.clearProfilePhoto() }) {
                                    Text("Remove Photo", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Baby's Name") },
                        placeholder = { Text("e.g. Aarav or Ananya") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_name_input")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Gender (used for WHO growth standards)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Girl", "Boy", "Other").forEach { g ->
                                FilterChip(
                                    selected = gender == g,
                                    onClick = { gender = g },
                                    label = { Text(g) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    BalyaDateField(
                        label = "Date of Birth",
                        selectedMillis = dobMillis,
                        onDateSelected = { dobMillis = it }
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = birthWeight,
                            onValueChange = { birthWeight = it },
                            label = { Text("Birth Weight (kg)") },
                            placeholder = { Text("3.20") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = birthHeight,
                            onValueChange = { birthHeight = it },
                            label = { Text("Birth Height (cm)") },
                            placeholder = { Text("49.5") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = bloodGroup,
                            onValueChange = { bloodGroup = it },
                            label = { Text("Blood Group") },
                            placeholder = { Text("O+") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = pediatrician,
                            onValueChange = { pediatrician = it },
                            label = { Text("Pediatrician") },
                            placeholder = { Text("Dr. Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    Button(
                        onClick = {
                            viewModel.saveBabyProfile(
                                BabyProfileEntity(
                                    id = 1,
                                    name = name.trim(),
                                    dateOfBirthMillis = dobMillis,
                                    gender = gender,
                                    birthWeightKg = birthWeight.toDoubleOrNull(),
                                    birthHeightCm = birthHeight.toDoubleOrNull(),
                                    birthHeadCircumferenceCm = profile.birthHeadCircumferenceCm,
                                    bloodGroup = bloodGroup.trim(),
                                    pediatricianName = pediatrician.trim(),
                                    profilePhotoPath = profile.profilePhotoPath
                                )
                            )
                            onNavigateBack()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_profile_button")
                    ) {
                        Text("Save Profile")
                    }
                }
            }
        }
    }
}
