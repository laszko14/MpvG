package app.marlboroadvance.mpvex.ui.preferences

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R

/** Otwarty folder ustawień i rozwinięta w nim grupa. Pusta ścieżka to lista folderów. */
class SettingsPages {
    private var path by mutableStateOf<List<String>>(emptyList())
    private var openGroup by mutableStateOf("")
    private val scrolls = mutableMapOf<String, ScrollState>()

    val current: String get() = path.lastOrNull().orEmpty()
    val isRoot: Boolean get() = path.isEmpty()

    fun open(page: String) {
        if (page == current) return
        scrolls.remove(page)
        path = path + page
        openGroup = ""
    }

    /** Zmienia otwartą stronę bez dokładania kroku do powrotu. */
    fun replace(page: String) {
        if (page == current) return
        scrolls.remove(page)
        path = path.dropLast(1) + page
        openGroup = ""
    }

    fun back() {
        path = path.dropLast(1)
        openGroup = ""
    }

    fun isGroupOpen(id: String): Boolean = openGroup == id

    fun toggleGroup(id: String) {
        openGroup = if (openGroup == id) "" else id
    }

    internal fun scroll(): ScrollState = scrolls.getOrPut(current) { ScrollState(0) }
}

/**
 * Strona ustawień z [pages]. Podgląd [preview] stoi na górze, a przy telefonie trzymanym poziomo przewija się razem z resztą,
 * bo zająłby cały ekran.
 */
@Composable
fun PagedSettings(
    pages: SettingsPages,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    preview: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(enabled = !pages.isRoot) { pages.back() }
    val window = LocalWindowInfo.current.containerSize
    val pinned = preview != null && window.height > window.width
    Column(modifier.padding(contentPadding).padding(horizontal = 12.dp)) {
        if (pinned) preview()
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(pages.scroll()).padding(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!pinned) preview?.invoke()
            content()
        }
    }
}

/** Nagłówek panelu w odtwarzaczu: wstecz w folderze, tytuł i zamknięcie. */
@Composable
fun PagedPanelHeader(title: String, pages: SettingsPages, onClose: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(start = if (pages.isRoot) 16.dp else 4.dp, end = 8.dp),
    ) {
        if (!pages.isRoot) {
            IconButton(onClick = pages::back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) }
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onClose) {
            Icon(Icons.Default.Close, stringResource(R.string.close), modifier = Modifier.size(32.dp))
        }
    }
}

@Composable
private fun RowHeader(icon: ImageVector, title: String, summary: String?, arrowRotation: Float, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            if (!summary.isNullOrBlank()) {
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.rotate(arrowRotation),
        )
    }
}

@Composable
fun SettingsCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        content = content,
    )
}

/** Wiersz otwierający folder. */
@Composable
fun FolderRow(icon: ImageVector, title: String, summary: String?, onClick: () -> Unit) {
    SettingsCard { RowHeader(icon, title, summary, 0f, onClick) }
}

/** Grupa ustawień rozwijana na miejscu; otwarta jest najwyżej jedna naraz. */
@Composable
fun SettingsGroup(
    pages: SettingsPages,
    id: String,
    icon: ImageVector,
    title: String,
    summary: String?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val open = pages.isGroupOpen(id)
    SettingsCard {
        RowHeader(icon, title, summary, if (open) 90f else 0f) { pages.toggleGroup(id) }
        AnimatedVisibility(visible = open) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
    }
}

@Composable
fun SettingsLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
    )
}

@Composable
fun SettingsNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
