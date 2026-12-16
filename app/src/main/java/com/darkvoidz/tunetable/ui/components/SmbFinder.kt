package com.darkvoidz.tunetable.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.data.smb.SmbConnection
import com.darkvoidz.tunetable.data.smb.SmbDiscovery
import com.darkvoidz.tunetable.data.smb.SmbRepository
import com.darkvoidz.tunetable.data.settings.AppSettings
import com.hierynomus.mserref.NtStatus
import com.hierynomus.mssmb2.SMBApiException
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The SMB row's editor. With nothing set up yet it opens on [SmbFinder]; what
 * that picks, or "Enter manually", lands in the five-field editor to test and
 * save, which is also what an existing configuration opens on.
 */
@Composable
fun SmbSetup(hazeState: HazeState, onClose: () -> Unit) {
    var finding by remember { mutableStateOf(AppSettings.smbHost.value.isBlank()) }
    var picked by remember { mutableStateOf<List<String>?>(null) }
    if (finding) {
        SmbFinder(
            hazeState = hazeState,
            onPicked = {
                picked = it
                finding = false
            },
            onManual = { finding = false },
            onDismiss = onClose,
        )
        return
    }
    val smb1Only = stringResource(R.string.smb_smb1_only)
    val saved = listOf(AppSettings.smbHost, AppSettings.smbShare, AppSettings.smbBasePath, AppSettings.smbUsername, AppSettings.smbPassword)
    val initial = picked ?: saved.map { it.value }
    ServerEditorHost(
        hazeState = hazeState,
        title = stringResource(R.string.smb),
        description = stringResource(R.string.smb_description),
        fields = listOf(
            FieldConfig(initial[0], stringResource(R.string.smb_server_hint), KeyboardType.Uri),
            FieldConfig(initial[1], stringResource(R.string.smb_share_hint)),
            FieldConfig(initial[2], stringResource(R.string.smb_folder_hint)),
            FieldConfig(initial[3], stringResource(R.string.username)),
            FieldConfig(initial[4], stringResource(R.string.password), KeyboardType.Password, isPassword = true),
        ),
        canSubmit = { it[0].isNotBlank() && it[1].isNotBlank() },
        testFailedRes = R.string.smb_test_failed,
        onTest = { (host, share, folder, username, password) ->
            SmbRepository.testConnection(host.trim(), share.trim(), folder.trim(), username.trim(), password)
                .recoverCatching { throw if (it is SmbConnection.Smb1OnlyException) Exception(smb1Only) else it }
        },
        onSave = { (host, share, folder, username, password) ->
            AppSettings.setSmbHost(host.trim())
            AppSettings.setSmbShare(share.trim())
            AppSettings.setSmbBasePath(folder.trim())
            AppSettings.setSmbUsername(username.trim())
            AppSettings.setSmbPassword(password)
            onClose()
        },
        onDismiss = onClose,
    )
}

/**
 * Setting up SMB without typing an address: pick a server found on this
 * network, sign in if it wants that, pick a share, then a folder. What comes
 * out is handed to the ordinary editor ([onPicked]: server, share, folder,
 * username, password) to test and save, and "Enter manually" goes straight
 * there.
 */
@Composable
fun SmbFinder(
    hazeState: HazeState,
    onPicked: (List<String>) -> Unit,
    onManual: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var round by remember { mutableIntStateOf(0) }
    var scanning by remember { mutableStateOf(true) }
    var hosts by remember { mutableStateOf(emptyList<SmbDiscovery.Host>()) }
    var host by remember { mutableStateOf<SmbDiscovery.Host?>(null) }
    var signIn by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var shares by remember { mutableStateOf<List<String>?>(null) }
    var typedShare by remember { mutableStateOf("") }
    var share by remember { mutableStateOf<String?>(null) }
    var path by remember { mutableStateOf("") }
    var folders by remember { mutableStateOf<List<String>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(round) {
        scanning = true
        hosts = emptyList()
        withTimeoutOrNull(8_000) { SmbDiscovery.scan().catch { }.collect { hosts = it } }
        scanning = false
    }

    fun describe(e: Throwable): String = when (e) {
        is SmbConnection.Smb1OnlyException -> context.getString(R.string.smb_smb1_only)
        else -> context.getString(R.string.smb_test_failed, e.message ?: context.getString(R.string.failed))
    }

    fun loadShares(target: SmbDiscovery.Host) {
        if (busy) return
        host = target
        busy = true
        error = null
        scope.launch {
            runCatching { SmbDiscovery.listShares(target.address, username, password) }
                .onSuccess { shares = it }
                .onFailure { e ->
                    when {
                        e is SmbConnection.Smb1OnlyException -> error = describe(e)
                        // Refused, or not shown the list, as guest: the usual
                        // answer from Windows. Ask, once.
                        (e is SMBApiException || e is SmbConnection.SmbException) && !signIn -> signIn = true
                        // Signed in, but no list: let the share be typed.
                        e is SmbConnection.SmbException -> {
                            shares = emptyList()
                            error = describe(e)
                        }
                        else -> error = describe(e)
                    }
                }
            busy = false
        }
    }

    fun openFolder(target: SmbDiscovery.Host, inShare: String, at: String) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            runCatching { SmbDiscovery.listFolders(target.address, inShare, at, username, password) }
                .onSuccess {
                    share = inShare
                    path = at
                    folders = it
                }
                .onFailure {
                    // A share guests may not open: sign in, then pick again.
                    if (it is SMBApiException && it.status == NtStatus.STATUS_ACCESS_DENIED && !signIn) {
                        signIn = true
                        shares = null
                    } else {
                        error = describe(it)
                    }
                }
            busy = false
        }
    }

    // Back steps out of the folder, the share, then the server, which
    // forgets the sign-in so the next server starts as guest again.
    BackHandler(enabled = host != null && !busy) {
        error = null
        when {
            share != null && path.isNotEmpty() -> openFolder(host!!, share!!, path.substringBeforeLast('/', ""))
            share != null -> {
                share = null
                folders = null
            }
            else -> {
                host = null
                shares = null
                signIn = false
                username = ""
                password = ""
                typedShare = ""
            }
        }
    }

    val description = when {
        error != null -> error!!
        host == null -> stringResource(if (!scanning && hosts.isEmpty()) R.string.lan_nothing_found else R.string.smb_finding)
        share != null -> stringResource(R.string.smb_choose_folder) + if (path.isNotEmpty()) "\n/$path" else ""
        shares?.isEmpty() == true -> stringResource(R.string.smb_type_share)
        shares != null -> stringResource(R.string.smb_choose_share)
        signIn -> stringResource(R.string.smb_sign_in, host!!.name)
        else -> stringResource(R.string.cast_device_connecting)
    }

    AlertScaffold(hazeState = hazeState, onDismiss = { if (!busy) onDismiss() }) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 19.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = host?.name ?: stringResource(R.string.smb),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = description,
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (host != null && signIn && shares == null) {
                Spacer(Modifier.height(14.dp))
                PillTextField(value = username, onValueChange = { username = it }, placeholder = stringResource(R.string.username), enabled = !busy)
                Spacer(Modifier.height(8.dp))
                PillTextField(
                    value = password,
                    onValueChange = { password = it },
                    placeholder = stringResource(R.string.password),
                    enabled = !busy,
                    isPassword = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
            if (shares?.isEmpty() == true && share == null) {
                Spacer(Modifier.height(14.dp))
                PillTextField(value = typedShare, onValueChange = { typedShare = it }, placeholder = stringResource(R.string.smb_share_hint), enabled = !busy)
            }
        }
        Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
            val target = host
            when {
                target == null -> hosts.forEach { found ->
                    AlertRule()
                    AlertAction(label = found.name, emphasised = false, enabled = !busy, onClick = { loadShares(found) })
                }
                share != null -> (listOfNotNull("..".takeIf { path.isNotEmpty() }) + folders.orEmpty()).forEach { folder ->
                    AlertRule()
                    AlertAction(label = folder, emphasised = false, enabled = !busy, onClick = {
                        val next = when {
                            folder == ".." -> path.substringBeforeLast('/', "")
                            path.isEmpty() -> folder
                            else -> "$path/$folder"
                        }
                        openFolder(target, share!!, next)
                    })
                }
                shares != null -> shares!!.forEach { name ->
                    AlertRule()
                    AlertAction(label = name, emphasised = false, enabled = !busy, onClick = { openFolder(target, name, "") })
                }
            }
        }
        val target = host
        when {
            target == null -> {
                AlertRule()
                AlertAction(
                    label = stringResource(if (scanning) R.string.smb_finding_short else R.string.smb_scan_again),
                    emphasised = false,
                    enabled = !scanning,
                    onClick = { round++ },
                )
                AlertRule()
                AlertAction(label = stringResource(R.string.smb_enter_manually), emphasised = false, onClick = onManual)
            }
            share != null -> {
                AlertRule()
                AlertAction(
                    label = stringResource(R.string.smb_use_folder),
                    emphasised = true,
                    enabled = !busy,
                    onClick = { onPicked(listOf(target.saveAs, share!!, path, username.trim(), password)) },
                )
            }
            shares?.isEmpty() == true -> {
                AlertRule()
                AlertAction(
                    label = stringResource(R.string.smb_continue),
                    emphasised = true,
                    enabled = !busy && typedShare.isNotBlank(),
                    onClick = { openFolder(target, typedShare.trim().trim('/', '\\'), "") },
                )
            }
            shares == null && signIn -> {
                AlertRule()
                AlertAction(
                    label = stringResource(R.string.smb_continue),
                    emphasised = true,
                    enabled = !busy && username.isNotBlank(),
                    onClick = { loadShares(target) },
                )
            }
        }
        AlertRule()
        AlertAction(label = stringResource(R.string.cancel), emphasised = false, enabled = !busy, onClick = onDismiss)
    }
}
