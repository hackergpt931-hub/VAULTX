package com.example.vaultx.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.VaultMonoTextStyle
import com.example.vaultx.crypto.PasswordGenOptions
import com.example.vaultx.crypto.PasswordStrengthResult
import com.example.vaultx.ui.components.StrengthMeterBar
import com.example.vaultx.ui.components.VaultTopBar
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordGeneratorScreen(
    options: PasswordGenOptions,
    generatedPassword: String,
    strength: PasswordStrengthResult,
    onOptionsChange: (PasswordGenOptions) -> Unit,
    onRegenerate: () -> Unit,
    onCopyPassword: (String) -> Unit,
    onBack: (() -> Unit)? = null,
    onLockNow: () -> Unit,
) {
    if (onBack != null) BackHandler(onBack = onBack)
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
    ) {
        VaultTopBar(
            title = "Password Generator",
            subtitle = "CSPRNG · SecureRandom",
            onNavigateBack = onBack,
            onLockNow = onLockNow,
            scrollBehavior = scrollBehavior,
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.widthIn(max = 600.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = generatedPassword,
                            style = VaultMonoTextStyle,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("generated_password_text"),
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        StrengthMeterBar(strength = strength)
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onRegenerate,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("regenerate_password_button"),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Regenerate", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { onCopyPassword(generatedPassword) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("copy_generated_password_button"),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                // Length slider
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Password Length", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${options.length} chars",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = options.length.toFloat(),
                            onValueChange = {
                                onOptionsChange(options.copy(length = it.roundToInt()))
                            },
                            valueRange = 8f..64f,
                            steps = 55,
                            modifier = Modifier.testTag("generator_length_slider"),
                        )
                    }
                }

                // Character Set Toggles
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(16.dp),
                    ) {
                        GeneratorToggleRow(
                            label = "Uppercase (A-Z)",
                            checked = options.includeUppercase,
                            enabled = options.customCharset.isBlank(),
                            onCheckedChange = { onOptionsChange(options.copy(includeUppercase = it)) },
                        )
                        GeneratorToggleRow(
                            label = "Lowercase (a-z)",
                            checked = options.includeLowercase,
                            enabled = options.customCharset.isBlank(),
                            onCheckedChange = { onOptionsChange(options.copy(includeLowercase = it)) },
                        )
                        GeneratorToggleRow(
                            label = "Numbers (0-9)",
                            checked = options.includeDigits,
                            enabled = options.customCharset.isBlank(),
                            onCheckedChange = { onOptionsChange(options.copy(includeDigits = it)) },
                        )
                        GeneratorToggleRow(
                            label = "Special Characters (!@#$...)",
                            checked = options.includeSymbols,
                            enabled = options.customCharset.isBlank(),
                            onCheckedChange = { onOptionsChange(options.copy(includeSymbols = it)) },
                        )
                        GeneratorToggleRow(
                            label = "Exclude Ambiguous (0 O o 1 l I |)",
                            checked = options.excludeAmbiguous,
                            enabled = true,
                            onCheckedChange = { onOptionsChange(options.copy(excludeAmbiguous = it)) },
                        )
                    }
                }

                OutlinedTextField(
                    value = options.customCharset,
                    onValueChange = { onOptionsChange(options.copy(customCharset = it)) },
                    label = { Text("Custom Character Set (optional override)") },
                    placeholder = { Text("Leave blank to use standard sets above") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(64.dp))
            }
        }
    }
}

@Composable
private fun GeneratorToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
        )
    }
}
