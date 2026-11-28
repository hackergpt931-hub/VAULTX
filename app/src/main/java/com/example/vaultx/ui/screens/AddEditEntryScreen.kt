package com.example.vaultx.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.vaultx.crypto.PasswordGenOptions
import com.example.vaultx.crypto.PasswordGenerator
import com.example.vaultx.domain.model.BuiltInCategory
import com.example.vaultx.domain.model.CustomField
import com.example.vaultx.domain.model.DecryptedEntryPayload
import com.example.vaultx.domain.model.VaultCategoryItem
import com.example.vaultx.domain.model.VaultEntry
import com.example.vaultx.domain.model.VaultFolder
import com.example.vaultx.ui.components.StrengthMeterBar
import com.example.vaultx.ui.components.VaultTopBar
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AddEditEntryScreen(
    existingEntry: VaultEntry?,
    initialCategoryId: String?,
    categories: List<VaultCategoryItem>,
    folders: List<VaultFolder>,
    onSave: (VaultEntry) -> Unit,
    onBack: () -> Unit,
    onLockNow: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val p = existingEntry?.payload ?: DecryptedEntryPayload()
    var categoryId by remember {
        mutableStateOf(existingEntry?.categoryId ?: initialCategoryId ?: BuiltInCategory.LOGINS.id)
    }
    var folderId by remember { mutableStateOf(existingEntry?.folderId) }
    var isFavorite by remember { mutableStateOf(existingEntry?.isFavorite ?: false) }

    var title by remember { mutableStateOf(p.title) }
    var websiteName by remember { mutableStateOf(p.websiteName) }
    var websiteUrl by remember { mutableStateOf(p.websiteUrl) }
    var username by remember { mutableStateOf(p.username) }
    var email by remember { mutableStateOf(p.email) }
    var password by remember { mutableStateOf(p.password) }
    var notes by remember { mutableStateOf(p.notes) }

    // API
    var apiProvider by remember { mutableStateOf(p.apiProvider) }
    var keyName by remember { mutableStateOf(p.keyName) }
    var secretKey by remember { mutableStateOf(p.secretKey) }
    var apiEndpoint by remember { mutableStateOf(p.apiEndpoint) }
    var projectId by remember { mutableStateOf(p.projectId) }
    var environment by remember { mutableStateOf(p.environment) }

    // TOTP & Codes
    var totpIssuer by remember { mutableStateOf(p.totpIssuer) }
    var totpAccount by remember { mutableStateOf(p.totpAccountName) }
    var totpSecret by remember { mutableStateOf(p.totpSecret) }
    var totpAlgorithm by remember { mutableStateOf(p.totpAlgorithm) }
    var totpDigits by remember { mutableStateOf(p.totpDigits.toString()) }
    var totpPeriod by remember { mutableStateOf(p.totpPeriod.toString()) }
    var backupCodesText by remember { mutableStateOf(p.backupCodes.joinToString("\n")) }
    var recoveryCodesText by remember { mutableStateOf(p.recoveryCodes.joinToString("\n")) }

    // Secure Note
    var noteContent by remember { mutableStateOf(p.noteContent) }

    // Wi-Fi
    var wifiSsid by remember { mutableStateOf(p.wifiSsid) }
    var wifiPassword by remember { mutableStateOf(p.wifiPassword) }
    var wifiSecurity by remember { mutableStateOf(p.wifiSecurityType) }

    // SSH
    var sshHost by remember { mutableStateOf(p.sshHost) }
    var sshUser by remember { mutableStateOf(p.sshUsername) }
    var sshPublic by remember { mutableStateOf(p.sshPublicKey) }
    var sshPrivate by remember { mutableStateOf(p.sshPrivateKey) }
    var sshPassphrase by remember { mutableStateOf(p.sshPassphrase) }

    // License
    var softwareName by remember { mutableStateOf(p.softwareName) }
    var licenseKey by remember { mutableStateOf(p.licenseKey) }
    var licensedTo by remember { mutableStateOf(p.licensedTo) }
    var expirationDate by remember { mutableStateOf(p.expirationDate) }

    // Payment
    var cardholderName by remember { mutableStateOf(p.cardholderName) }
    var cardNumber by remember { mutableStateOf(p.cardNumber) }
    var expiryDate by remember { mutableStateOf(p.expiryDate) }
    var cvv by remember { mutableStateOf(p.cvv) }

    // Identity
    var fullName by remember { mutableStateOf(p.fullName) }
    var idType by remember { mutableStateOf(p.idType) }
    var idNumber by remember { mutableStateOf(p.idNumber) }
    var phone by remember { mutableStateOf(p.phone) }
    var address by remember { mutableStateOf(p.address) }

    val tags = remember(existingEntry?.id) { mutableStateListOf<String>().apply { addAll(p.tags) } }
    var newTagInput by remember { mutableStateOf("") }
    val customFields = remember(existingEntry?.id) { mutableStateListOf<CustomField>().apply { addAll(p.customFields) } }

    var showSecret by remember { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
    ) {
        VaultTopBar(
            title = if (existingEntry == null) "New Vault Entry" else "Edit Entry",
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
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.widthIn(max = 640.dp),
            ) {
                Text("Category", style = MaterialTheme.typography.labelLarge)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = categoryId == cat.id,
                            onClick = { categoryId = cat.id },
                            label = { Text(cat.name) },
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("entry_title_input"),
                )

                // Category-Specific Fields
                when (categoryId) {
                    BuiltInCategory.LOGINS.id,
                    BuiltInCategory.EMAIL_ACCOUNTS.id -> {
                        OutlinedTextField(value = websiteName, onValueChange = { websiteName = it }, label = { Text("Website / Service Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = websiteUrl, onValueChange = { websiteUrl = it }, label = { Text("Website URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("entry_username_input"))
                        OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        PasswordInputWithGenerate(
                            label = "Password",
                            value = password,
                            onValueChange = { password = it },
                            showSecret = showSecret,
                            onToggleShow = { showSecret = !showSecret },
                            onGenerate = { password = PasswordGenerator.generate(PasswordGenOptions(length = 20)) },
                        )
                    }

                    BuiltInCategory.API_KEYS.id -> {
                        OutlinedTextField(value = apiProvider, onValueChange = { apiProvider = it }, label = { Text("API Provider") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = keyName, onValueChange = { keyName = it }, label = { Text("Key Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        PasswordInputWithGenerate(
                            label = "Secret Key / Token",
                            value = secretKey,
                            onValueChange = { secretKey = it },
                            showSecret = showSecret,
                            onToggleShow = { showSecret = !showSecret },
                            onGenerate = { secretKey = PasswordGenerator.generate(PasswordGenOptions(length = 32)) },
                        )
                        OutlinedTextField(value = apiEndpoint, onValueChange = { apiEndpoint = it }, label = { Text("API Endpoint") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = projectId, onValueChange = { projectId = it }, label = { Text("Project ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = environment, onValueChange = { environment = it }, label = { Text("Environment (prod/staging/dev)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }

                    BuiltInCategory.TWO_FACTOR_SECRETS.id -> {
                        OutlinedTextField(value = totpIssuer, onValueChange = { totpIssuer = it }, label = { Text("Issuer") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = totpAccount, onValueChange = { totpAccount = it }, label = { Text("Account Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = totpSecret, onValueChange = { totpSecret = it }, label = { Text("TOTP Secret Key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = websiteUrl, onValueChange = { websiteUrl = it }, label = { Text("Associated Website") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = totpAlgorithm, onValueChange = { totpAlgorithm = it }, label = { Text("Algorithm") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = totpDigits, onValueChange = { totpDigits = it }, label = { Text("Digits") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = totpPeriod, onValueChange = { totpPeriod = it }, label = { Text("Period (s)") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }

                    BuiltInCategory.BACKUP_CODES.id -> {
                        OutlinedTextField(value = websiteName, onValueChange = { websiteName = it }, label = { Text("Associated Service") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(
                            value = backupCodesText,
                            onValueChange = { backupCodesText = it },
                            label = { Text("Backup Codes (one per line)") },
                            minLines = 4,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = recoveryCodesText,
                            onValueChange = { recoveryCodesText = it },
                            label = { Text("Recovery Codes (one per line)") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    BuiltInCategory.SECURE_NOTES.id -> {
                        OutlinedTextField(
                            value = noteContent,
                            onValueChange = { noteContent = it },
                            label = { Text("Encrypted Note Content") },
                            minLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("entry_note_content_input"),
                        )
                    }

                    BuiltInCategory.WIFI_CREDENTIALS.id -> {
                        OutlinedTextField(value = wifiSsid, onValueChange = { wifiSsid = it }, label = { Text("Network SSID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = wifiSecurity, onValueChange = { wifiSecurity = it }, label = { Text("Security (WPA3/WPA2/WEP)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        PasswordInputWithGenerate(
                            label = "Wi-Fi Password",
                            value = wifiPassword,
                            onValueChange = { wifiPassword = it },
                            showSecret = showSecret,
                            onToggleShow = { showSecret = !showSecret },
                            onGenerate = { wifiPassword = PasswordGenerator.generate(PasswordGenOptions(length = 24)) },
                        )
                    }

                    BuiltInCategory.SSH_CREDENTIALS.id -> {
                        OutlinedTextField(value = sshHost, onValueChange = { sshHost = it }, label = { Text("Host / IP") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = sshUser, onValueChange = { sshUser = it }, label = { Text("SSH Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = sshPublic, onValueChange = { sshPublic = it }, label = { Text("Public Key") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = sshPrivate, onValueChange = { sshPrivate = it }, label = { Text("Private Key") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = sshPassphrase, onValueChange = { sshPassphrase = it }, label = { Text("Passphrase") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }

                    BuiltInCategory.SOFTWARE_LICENSES.id -> {
                        OutlinedTextField(value = softwareName, onValueChange = { softwareName = it }, label = { Text("Software Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = licenseKey, onValueChange = { licenseKey = it }, label = { Text("License Key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = licensedTo, onValueChange = { licensedTo = it }, label = { Text("Licensed To") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = expirationDate, onValueChange = { expirationDate = it }, label = { Text("Expiration Date") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }

                    BuiltInCategory.PAYMENT_INFO.id -> {
                        OutlinedTextField(value = cardholderName, onValueChange = { cardholderName = it }, label = { Text("Cardholder Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = cardNumber, onValueChange = { cardNumber = it }, label = { Text("Card Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = expiryDate, onValueChange = { expiryDate = it }, label = { Text("Expiry (MM/YY)") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = cvv, onValueChange = { cvv = it }, label = { Text("CVV") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }

                    BuiltInCategory.IDENTITY_INFO.id -> {
                        OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Legal Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = idType, onValueChange = { idType = it }, label = { Text("ID Type (Passport / National ID)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = idNumber, onValueChange = { idNumber = it }, label = { Text("ID Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    }

                    else -> {
                        OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Identifier / Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        PasswordInputWithGenerate(
                            label = "Secret / Password",
                            value = password,
                            onValueChange = { password = it },
                            showSecret = showSecret,
                            onToggleShow = { showSecret = !showSecret },
                            onGenerate = { password = PasswordGenerator.generate(PasswordGenOptions(length = 20)) },
                        )
                    }
                }

                // Folder Selector
                if (folders.isNotEmpty()) {
                    Text("Folder", style = MaterialTheme.typography.labelLarge)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        FilterChip(
                            selected = folderId == null,
                            onClick = { folderId = null },
                            label = { Text("Unfiled") },
                        )
                        folders.forEach { folder ->
                            FilterChip(
                                selected = folderId == folder.id,
                                onClick = { folderId = folder.id },
                                label = { Text(folder.name) },
                            )
                        }
                    }
                }

                // Tags
                Text("Tags", style = MaterialTheme.typography.labelLarge)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = newTagInput,
                        onValueChange = { newTagInput = it },
                        label = { Text("Add tag") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        enabled = newTagInput.isNotBlank(),
                        onClick = {
                            val clean = newTagInput.trim().removePrefix("#")
                            if (clean.isNotEmpty() && clean !in tags) tags.add(clean)
                            newTagInput = ""
                        },
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add tag", modifier = Modifier.size(18.dp))
                    }
                }
                if (tags.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        tags.forEach { tag ->
                            InputChip(
                                selected = false,
                                onClick = { tags.remove(tag) },
                                label = { Text("#$tag") },
                                trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp)) },
                            )
                        }
                    }
                }

                // Custom Fields
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Custom Fields", style = MaterialTheme.typography.labelLarge)
                    OutlinedButton(
                        onClick = {
                            customFields.add(CustomField(UUID.randomUUID().toString(), "", "", isSecret = false))
                        },
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Field")
                    }
                }
                customFields.forEach { cf ->
                    key(cf.id) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = cf.label,
                                        onValueChange = { updatedLabel ->
                                            val index = customFields.indexOfFirst { it.id == cf.id }
                                            if (index >= 0) customFields[index] = customFields[index].copy(label = updatedLabel)
                                        },
                                        label = { Text("Field Label") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = { customFields.removeAll { it.id == cf.id } }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove custom field")
                                    }
                                }
                                OutlinedTextField(
                                    value = cf.value,
                                    onValueChange = { updatedValue ->
                                        val index = customFields.indexOfFirst { it.id == cf.id }
                                        if (index >= 0) customFields[index] = customFields[index].copy(value = updatedValue)
                                    },
                                    label = { Text("Value") },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = cf.isSecret,
                                        onCheckedChange = { updatedSecret ->
                                            val index = customFields.indexOfFirst { it.id == cf.id }
                                            if (index >= 0) customFields[index] = customFields[index].copy(isSecret = updatedSecret)
                                        },
                                    )
                                    Text("Mask as sensitive field", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Additional Notes") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Mark as Favorite", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isFavorite, onCheckedChange = { isFavorite = it })
                }

                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    enabled = title.isNotBlank(),
                    onClick = {
                        val payload = DecryptedEntryPayload(
                            title = title.trim(),
                            websiteName = websiteName.trim(),
                            websiteUrl = websiteUrl.trim(),
                            username = username.trim(),
                            email = email.trim(),
                            password = password,
                            notes = notes,
                            tags = tags.toList(),
                            customFields = customFields.filter { it.label.isNotBlank() || it.value.isNotBlank() },
                            apiProvider = apiProvider.trim(),
                            keyName = keyName.trim(),
                            secretKey = secretKey,
                            apiEndpoint = apiEndpoint.trim(),
                            projectId = projectId.trim(),
                            environment = environment.trim(),
                            totpSecret = totpSecret.trim(),
                            totpIssuer = totpIssuer.trim(),
                            totpAccountName = totpAccount.trim(),
                            totpAlgorithm = totpAlgorithm.trim().ifBlank { "SHA1" },
                            totpDigits = totpDigits.toIntOrNull() ?: 6,
                            totpPeriod = totpPeriod.toIntOrNull() ?: 30,
                            backupCodes = backupCodesText.lines().map { it.trim() }.filter { it.isNotBlank() },
                            recoveryCodes = recoveryCodesText.lines().map { it.trim() }.filter { it.isNotBlank() },
                            noteContent = noteContent,
                            wifiSsid = wifiSsid.trim(),
                            wifiPassword = wifiPassword,
                            wifiSecurityType = wifiSecurity.trim(),
                            sshHost = sshHost.trim(),
                            sshUsername = sshUser.trim(),
                            sshPublicKey = sshPublic.trim(),
                            sshPrivateKey = sshPrivate,
                            sshPassphrase = sshPassphrase,
                            softwareName = softwareName.trim(),
                            licenseKey = licenseKey.trim(),
                            licensedTo = licensedTo.trim(),
                            expirationDate = expirationDate.trim(),
                            cardholderName = cardholderName.trim(),
                            cardNumber = cardNumber.trim(),
                            expiryDate = expiryDate.trim(),
                            cvv = cvv.trim(),
                            fullName = fullName.trim(),
                            idType = idType.trim(),
                            idNumber = idNumber.trim(),
                            phone = phone.trim(),
                            address = address.trim(),
                        )
                        val entry = VaultEntry(
                            id = existingEntry?.id ?: UUID.randomUUID().toString(),
                            categoryId = categoryId,
                            folderId = folderId,
                            isFavorite = isFavorite,
                            createdAt = existingEntry?.createdAt ?: 0L,
                            updatedAt = 0L,
                            lastAccessedAt = existingEntry?.lastAccessedAt ?: 0L,
                            keyVersion = existingEntry?.keyVersion ?: 1,
                            syncVersion = existingEntry?.syncVersion ?: 0L,
                            payload = payload,
                        )
                        onSave(entry)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("save_entry_button"),
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Encrypt & Save Entry")
                }
                Spacer(modifier = Modifier.height(40.dp))
            }
        }
    }
}

@Composable
private fun PasswordInputWithGenerate(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    showSecret: Boolean,
    onToggleShow: () -> Unit,
    onGenerate: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            singleLine = true,
            visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                Row {
                    IconButton(onClick = onGenerate) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = "Generate strong password")
                    }
                    IconButton(onClick = onToggleShow) {
                        Icon(
                            imageVector = if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Toggle visibility",
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("entry_password_input"),
        )
        if (value.isNotEmpty()) {
            StrengthMeterBar(PasswordGenerator.analyzeStrength(value))
        }
    }
}
