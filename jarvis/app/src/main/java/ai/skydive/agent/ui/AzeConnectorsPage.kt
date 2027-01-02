package ai.skydive.agent.ui

import ai.skydive.agent.connectors.ConnectorAgent
import ai.skydive.agent.connectors.Connectors
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val GITHUB_TOKEN_PAGE = "https://github.com/settings/personal-access-tokens/new"

/** Connect outside services. Aze talks to them over MCP. */
@Composable
internal fun AzeConnectorsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    var revision by remember { mutableIntStateOf(0) }
    val connected = remember(revision) { Connectors.all(app) }
    var adding by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun open(kind: String) {
        adding = kind
        name = if (kind == "github") Connectors.GITHUB_NAME else ""
        url = if (kind == "github") Connectors.GITHUB_URL else "https://"
        token = ""
        message = null
    }

    AzePage("Connections", onBack) {
        AzeNote(
            "Ask things like \"GitHub: list my open issues\". Aze asks before changing anything. " +
                "You need a free online AI key, and what a service returns is sent to that AI.",
        )
        if (connected.isNotEmpty()) AzeSection("Connected")
        connected.forEach { connector ->
            AzeRow(connector.name, icon = Icons.Rounded.CheckCircle, detail = "${connector.tools.size} tools") {
                TextButton(onClick = { Connectors.remove(app, connector.name); revision++ }) { Text("Remove") }
            }
        }
        AzeSection("Add")
        if (connected.none { it.name == Connectors.GITHUB_NAME }) {
            AzeRow("GitHub", icon = Icons.Rounded.Code, detail = "Repositories, issues, pull requests", onClick = { open("github") })
        }
        AzeRow("Custom MCP server", icon = Icons.Rounded.Add, detail = "Any service with an MCP address", onClick = { open("custom") })

        if (adding == "github") {
            AzeNote(
                "Create a token on GitHub, choose only the repositories and permissions you want Aze to have, " +
                    "then paste it here. It is stored encrypted on this phone.",
            )
            OutlinedButton(onClick = { openWeb(context, GITHUB_TOKEN_PAGE) }) { Text("Create a GitHub token") }
        }
        if (adding == "custom") {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(url, { url = it }, label = { Text("MCP address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        if (adding != null) {
            OutlinedTextField(
                token, { token = it },
                label = { Text(if (adding == "github") "GitHub token" else "Access token (if needed)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                enabled = !busy && name.isNotBlank() && (adding != "github" || token.isNotBlank()),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    busy = true
                    message = "Connecting…"
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { Connectors.connect(app, name, url, token) }
                        busy = false
                        result.onSuccess {
                            adding = null
                            token = ""
                            message = "${it.name} connected with ${it.tools.size} tools."
                            revision++
                        }.onFailure { message = it.message ?: "Couldn't connect." }
                    }
                },
            ) { Text("Connect") }
        }
        message?.let { AzeNote(it) }
    }
}

/** Shown over any screen when a connected service is about to change something. */
@Composable
internal fun ConnectorApprovalDialog() {
    val request by ConnectorAgent.approval.collectAsState()
    request?.let { approval ->
        AlertDialog(
            onDismissRequest = { ConnectorAgent.answer(approval.id, false) },
            title = { Text("Allow ${approval.connector} to ${approval.tool}?") },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    Text(approval.details)
                }
            },
            confirmButton = { TextButton(onClick = { ConnectorAgent.answer(approval.id, true) }) { Text("Allow once") } },
            dismissButton = { TextButton(onClick = { ConnectorAgent.answer(approval.id, false) }) { Text("Don't allow") } },
        )
    }
}
