package app.marlboroadvance.mpvex.ui.preferences

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.preferences.HlsQuality
import app.marlboroadvance.mpvex.preferences.DownloadMode
import app.marlboroadvance.mpvex.preferences.NetworkPreferences
import app.marlboroadvance.mpvex.preferences.preference.collectAsState
import app.marlboroadvance.mpvex.presentation.Screen
import app.marlboroadvance.mpvex.ui.preferences.components.SwitchPreference
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import kotlinx.serialization.Serializable
import me.zhanghai.compose.preference.ListPreference
import me.zhanghai.compose.preference.ProvidePreferenceLocals
import org.koin.compose.koinInject

@Serializable
object NetworkPreferencesScreen : Screen {
  private val timeoutValues = listOf(10, 15, 30, 60)
  private val connectionValues = listOf(1, 2, 4, 8, 16, 32, 64)
  private val chunkValues = listOf(1, 2, 4, 8, 16, 32)

  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val context = LocalContext.current
    val preferences = koinInject<NetworkPreferences>()
    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            Text(
              text = stringResource(id = R.string.pref_network),
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.ExtraBold,
              color = MaterialTheme.colorScheme.primary,
            )
          },
          navigationIcon = {
            IconButton(onClick = backstack::removeLastOrNull) {
              Icon(
                Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
              )
            }
          },
        )
      },
    ) { padding ->
      ProvidePreferenceLocals {
        LazyColumn(
          modifier =
            Modifier
              .fillMaxSize()
              .padding(padding),
        ) {
          item {
            PreferenceSectionHeader(title = stringResource(R.string.pref_net_category_connection))
          }
          item {
            PreferenceCard {
              val timeout by preferences.timeoutSeconds.collectAsState()
              ListPreference(
                value = timeout,
                onValueChange = preferences.timeoutSeconds::set,
                values = timeoutValues,
                valueToText = { AnnotatedString(context.getString(R.string.pref_net_seconds, it)) },
                title = { Text(stringResource(R.string.pref_net_timeout)) },
                summary = {
                  Text(
                    text = stringResource(R.string.pref_net_timeout_summary, timeout),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
              PreferenceDivider()
              val connections by preferences.connections.collectAsState()
              ListPreference(
                value = connections,
                onValueChange = preferences.connections::set,
                values = connectionValues,
                valueToText = { AnnotatedString(if (it == 1) context.getString(R.string.pref_net_connections_off) else it.toString()) },
                title = { Text(stringResource(R.string.pref_net_connections)) },
                summary = {
                  Text(
                    text = stringResource(R.string.pref_net_connections_summary, connections),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
              PreferenceDivider()
              val mode by preferences.downloadMode.collectAsState()
              ListPreference(
                value = mode,
                onValueChange = preferences.downloadMode::set,
                values = DownloadMode.entries,
                valueToText = { AnnotatedString(context.getString(it.titleRes)) },
                title = { Text(stringResource(R.string.pref_net_mode)) },
                summary = {
                  Text(
                    text = stringResource(R.string.pref_net_mode_summary, stringResource(mode.titleRes)),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
              PreferenceDivider()
              val chunk by preferences.chunkMiB.collectAsState()
              ListPreference(
                value = chunk,
                onValueChange = preferences.chunkMiB::set,
                values = chunkValues,
                valueToText = { AnnotatedString(context.getString(R.string.pref_net_mib, it)) },
                title = { Text(stringResource(R.string.pref_net_chunk)) },
                summary = {
                  Text(
                    text = stringResource(R.string.pref_net_chunk_summary, chunk),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
              PreferenceDivider()
              val slow by preferences.replaceSlow.collectAsState()
              SwitchPreference(
                value = slow,
                onValueChange = preferences.replaceSlow::set,
                title = { Text(stringResource(R.string.pref_net_replace_slow)) },
                summary = {
                  Text(
                    text = stringResource(R.string.pref_net_replace_slow_summary),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
              PreferenceDivider()
              val buffer by preferences.bufferBeforeStart.collectAsState()
              SwitchPreference(
                value = buffer,
                onValueChange = preferences.bufferBeforeStart::set,
                title = { Text(stringResource(R.string.pref_net_buffer_before_start)) },
                summary = {
                  Text(
                    text = stringResource(R.string.pref_net_buffer_before_start_summary),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
              PreferenceDivider()
              val hls by preferences.hlsQuality.collectAsState()
              ListPreference(
                value = hls,
                onValueChange = preferences.hlsQuality::set,
                values = HlsQuality.entries,
                valueToText = { AnnotatedString(context.getString(it.titleRes)) },
                title = { Text(stringResource(R.string.pref_net_hls_quality)) },
                summary = {
                  Text(
                    text = stringResource(R.string.pref_net_hls_quality_summary, stringResource(hls.titleRes)),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
            }
          }

          item {
            PreferenceSectionHeader(title = stringResource(R.string.pref_net_category_advanced))
          }
          item {
            PreferenceCard {
              val seekable by preferences.forceSeekable.collectAsState()
              SwitchPreference(
                value = seekable,
                onValueChange = preferences.forceSeekable::set,
                title = { Text(stringResource(R.string.pref_net_force_seekable)) },
                summary = {
                  Text(
                    text = stringResource(R.string.pref_net_force_seekable_summary),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
              PreferenceDivider()
              val bigBuffer by preferences.largeStreamBuffer.collectAsState()
              SwitchPreference(
                value = bigBuffer,
                onValueChange = preferences.largeStreamBuffer::set,
                title = { Text(stringResource(R.string.pref_net_large_stream_buffer)) },
                summary = {
                  Text(
                    text = stringResource(R.string.pref_net_large_stream_buffer_summary),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
              PreferenceDivider()
              val probe by preferences.fastProbe.collectAsState()
              SwitchPreference(
                value = probe,
                onValueChange = preferences.fastProbe::set,
                title = { Text(stringResource(R.string.pref_net_fast_probe)) },
                summary = {
                  Text(
                    text = stringResource(R.string.pref_net_fast_probe_summary),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
              PreferenceDivider()
              val disk by preferences.cacheOnDisk.collectAsState()
              SwitchPreference(
                value = disk,
                onValueChange = preferences.cacheOnDisk::set,
                title = { Text(stringResource(R.string.pref_net_cache_on_disk)) },
                summary = {
                  Text(
                    text = stringResource(R.string.pref_net_cache_on_disk_summary),
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
            }
          }
        }
      }
    }
  }
}
