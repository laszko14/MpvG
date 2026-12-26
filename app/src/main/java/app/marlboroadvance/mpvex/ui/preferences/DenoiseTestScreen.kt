package app.marlboroadvance.mpvex.ui.preferences

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.marlboroadvance.mpvex.R
import app.marlboroadvance.mpvex.presentation.Screen
import app.marlboroadvance.mpvex.ui.player.DenoiseBenchmark
import app.marlboroadvance.mpvex.ui.player.DenoiseBenchmark.Progress
import app.marlboroadvance.mpvex.ui.player.DenoiseBenchmark.Verdict
import app.marlboroadvance.mpvex.ui.utils.LocalBackStack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.roundToInt

/** Checks whether the phone is fast enough for DeepFilterNet3, see [DenoiseBenchmark]. Leaving the screen stops it. */
@Serializable
object DenoiseTestScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val resources = LocalResources.current
    val backstack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    var job by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableStateOf<Progress?>(null) }
    // Lines of text, so that the results survive a rotation
    var results by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val running = job != null

    // A dark screen would slow the processor down and spoil the measurement
    DisposableEffect(running) {
      view.keepScreenOn = running
      onDispose { view.keepScreenOn = false }
    }

    fun start() {
      results = emptyList()
      progress = Progress.Loading
      job =
        scope.launch {
          try {
            val result = DenoiseBenchmark(context).run { progress = it }
            results = describe(result) { id, args -> resources.getString(id, *args) }
          } catch (e: CancellationException) {
            throw e
          } catch (e: DenoiseBenchmark.LoadException) {
            results =
              listOf(
                resources.getString(R.string.denoise_test_failed, resources.getString(R.string.denoise_test_load_failed)),
              )
          } catch (e: Exception) {
            results = listOf(resources.getString(R.string.denoise_test_failed, e.message ?: e.javaClass.simpleName))
          } finally {
            job = null
            progress = null
          }
        }
    }

    Scaffold(
      topBar = {
        TopAppBar(
          title = {
            Text(
              text = stringResource(R.string.denoise_test_title),
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.ExtraBold,
              color = MaterialTheme.colorScheme.primary,
            )
          },
          navigationIcon = {
            IconButton(onClick = backstack::removeLastOrNull) {
              Icon(
                Icons.AutoMirrored.Default.ArrowBack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
              )
            }
          },
        )
      },
    ) { padding ->
      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .padding(padding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Text(stringResource(R.string.denoise_test_intro))
        if (running) {
          Text(
            text =
              when (val step = progress) {
                is Progress.Speed ->
                  stringResource(
                    if (step.long) R.string.denoise_test_step_long else R.string.denoise_test_step_speed,
                    "${step.speed}×",
                    step.secondsLeft,
                  )
                Progress.TopSpeed -> stringResource(R.string.denoise_test_step_max)
                else -> stringResource(R.string.denoise_test_loading)
              },
            style = MaterialTheme.typography.titleMedium,
          )
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
          OutlinedButton(onClick = { job?.cancel() }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.denoise_test_stop))
          }
        } else {
          Button(onClick = ::start, modifier = Modifier.fillMaxWidth()) {
            Text(
              stringResource(if (results.isEmpty()) R.string.denoise_test_start else R.string.denoise_test_again),
            )
          }
        }
        results.forEach { block ->
          Text(block, style = MaterialTheme.typography.bodyLarge)
        }
      }
    }
  }

  private fun describe(
    result: DenoiseBenchmark.Result,
    text: (Int, Array<out Any>) -> String,
  ): List<String> {
    fun t(
      id: Int,
      vararg args: Any,
    ) = text(id, args)

    fun percent(load: Double) = (load * 100).roundToInt()

    fun decimal(value: Double) = String.format(Locale.getDefault(), "%.1f", value)

    fun verdict(verdict: Verdict) =
      t(
        when (verdict) {
          Verdict.OK -> R.string.denoise_test_row_ok
          Verdict.TIGHT -> R.string.denoise_test_row_tight
          Verdict.FAIL -> R.string.denoise_test_row_fail
        },
      )

    fun lag(ms: Long) = t(R.string.denoise_test_lag, ms)

    val speeds =
      result.speeds.map { t(R.string.denoise_test_row, "${it.speed}×", percent(it.load), verdict(it.verdict)) }
    val long = result.longRun
    return buildList {
      add(
        (listOf(t(R.string.denoise_test_head_speed)) + speeds + lag(result.speeds.maxOf { it.maxLagMs }))
          .joinToString("\n"),
      )
      add(
        if (long == null) {
          t(R.string.denoise_test_long_none)
        } else {
          listOf(
            t(R.string.denoise_test_head_long, "${long.whole.speed}×"),
            t(
              R.string.denoise_test_long,
              percent(long.startLoad),
              percent(long.endLoad),
              verdict(long.whole.verdict),
            ),
            lag(long.whole.maxLagMs),
          ).joinToString("\n")
        },
      )
      add(
        listOfNotNull(
          t(R.string.denoise_test_max, decimal(result.topSpeed)),
          t(R.string.denoise_test_load_time, decimal(result.loadSeconds)),
          if (result.batteryBefore != null && result.batteryAfter != null) {
            t(R.string.denoise_test_temp, decimal(result.batteryBefore), decimal(result.batteryAfter))
          } else {
            null
          },
        ).joinToString("\n"),
      )
      add(t(R.string.denoise_test_send))
    }
  }
}
