package ch.idrecherche.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray

const val SITE = "https://www.interdiscount.ch"

/** Recherche Google limitée aux pages françaises d'interdiscount.ch. */
fun searchUrl(query: String): String =
    "https://www.google.ch/search?hl=fr&q=" + Uri.encode(query.trim() + " site:interdiscount.ch/fr")

/** Sites qui s'ouvrent dans l'appli (Interdiscount + Google). */
fun isInAppHost(host: String): Boolean =
    host.endsWith("interdiscount.ch") ||
        host == "google.ch" || host.endsWith(".google.ch") ||
        host == "google.com" || host.endsWith(".google.com")

private val IdRed = Color(0xFFC8102E)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = isSystemInDarkTheme()
            val scheme = if (dark) darkColorScheme(primary = Color(0xFFFF6B7F))
            else lightColorScheme(primary = IdRed)
            MaterialTheme(colorScheme = scheme) {
                SearchApp()
            }
        }
    }
}

/** Historique des recherches, gardé sur le téléphone. */
class History(context: Context) {
    private val prefs = context.getSharedPreferences("history", Context.MODE_PRIVATE)

    fun load(): List<String> = try {
        val arr = JSONArray(prefs.getString("items", "[]"))
        (0 until arr.length()).map { arr.getString(it) }
    } catch (e: Exception) {
        emptyList()
    }

    fun save(items: List<String>) {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        prefs.edit().putString("items", arr.toString()).apply()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SearchApp() {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val history = remember { History(context) }

    var text by rememberSaveable { mutableStateOf("") }
    var recent by remember { mutableStateOf(history.load()) }
    var showingResults by rememberSaveable { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(1f) }

    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progress = newProgress / 100f
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    val host = uri.host ?: ""
                    if (uri.scheme == "http" || uri.scheme == "https") {
                        // Google et Interdiscount restent dans l'appli, le reste s'ouvre dans le navigateur.
                        if (isInAppHost(host)) return false
                    }
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                    } catch (e: Exception) {
                        // aucune appli pour ouvrir ce lien
                    }
                    return true
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    progress = 0.1f
                }
            }
        }
    }

    fun runSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        text = q
        focus.clearFocus()
        recent = (listOf(q) + recent.filterNot { it.equals(q, ignoreCase = true) }).take(30)
        history.save(recent)
        webView.loadUrl(searchUrl(q))
        showingResults = true
    }

    fun openHome() {
        focus.clearFocus()
        webView.loadUrl("$SITE/fr")
        showingResults = true
    }

    BackHandler(enabled = showingResults) {
        if (webView.canGoBack()) webView.goBack() else showingResults = false
    }

    Scaffold { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            // Barre de recherche
            Surface(shadowElevation = 3.dp) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        if (showingResults) {
                            IconButton(onClick = {
                                if (webView.canGoBack()) webView.goBack() else showingResults = false
                            }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                            }
                        }
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            placeholder = { Text("Rechercher sur Interdiscount") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (text.isNotEmpty()) {
                                    IconButton(onClick = { text = ""; showingResults = false }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Effacer")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(28.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { runSearch(text) }),
                            modifier = Modifier.weight(1f),
                        )
                        if (showingResults) {
                            IconButton(onClick = { webView.reload() }) {
                                Icon(Icons.Filled.Refresh, contentDescription = "Actualiser")
                            }
                            IconButton(onClick = {
                                webView.url?.let { url ->
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, url)
                                    }
                                    context.startActivity(Intent.createChooser(send, "Partager"))
                                }
                            }) {
                                Icon(Icons.Filled.Share, contentDescription = "Partager")
                            }
                        }
                    }
                    if (showingResults && progress < 1f) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                        )
                    }
                }
            }

            Box(Modifier.fillMaxSize()) {
                // La page web reste chargée en mémoire, même quand on revient à l'historique.
                AndroidView(
                    factory = { webView },
                    modifier = Modifier.fillMaxSize(),
                )
                if (!showingResults) {
                    Surface(Modifier.fillMaxSize()) {
                        HomePanel(
                            recent = recent,
                            onPick = { runSearch(it) },
                            onRemove = {
                                recent = recent - it
                                history.save(recent)
                            },
                            onClear = {
                                recent = emptyList()
                                history.save(recent)
                            },
                            onOpenSite = { openHome() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HomePanel(
    recent: List<String>,
    onPick: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
    onOpenSite: () -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenSite)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                Icon(Icons.Filled.Home, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(16.dp))
                Text("Ouvrir l'accueil Interdiscount", style = MaterialTheme.typography.bodyLarge)
            }
            HorizontalDivider()
        }
        if (recent.isEmpty()) {
            item {
                Text(
                    "Tape un produit, une marque ou une référence, puis appuie sur la loupe du clavier. La recherche passe par Google, uniquement sur interdiscount.ch.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }
        } else {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp),
                ) {
                    Text("Recherches récentes", fontWeight = FontWeight.Bold)
                    TextButton(onClick = onClear) { Text("Tout effacer") }
                }
            }
            items(recent, key = { it }) { q ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(q) }
                        .padding(start = 20.dp, end = 4.dp),
                ) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(16.dp))
                    Text(q, modifier = Modifier.weight(1f).padding(vertical = 14.dp))
                    IconButton(onClick = { onRemove(q) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Retirer")
                    }
                }
            }
        }
    }
}
