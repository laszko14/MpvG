package app.marlboroadvance.mpvex.ui.player

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.provider.MediaStore
import android.util.Log
import app.marlboroadvance.mpvex.BuildConfig
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The text file of a [DialogueTest]. Always in Polish and with fixed columns, because it is meant to be sent and
 * compared. The link and the title of the film stay out of it.
 */
object DialogueTestLog {
  private const val TAG = "DialogueTestLog"

  data class FilmInfo(
    val audio: String,
    val video: String,
    /** What the picture costs beside the decoding */
    val rendering: String,
  ) {
    companion object {
      fun read(property: (String) -> String?): FilmInfo {
        fun get(name: String) = property(name) ?: "?"
        return FilmInfo(
          audio = "${get("audio-codec-name")}, kanały: ${get("audio-params/channel-count")}, ${get("audio-params/samplerate")} Hz",
          video =
            property("video-params/w")?.let {
              "${get("video-format")} ${it}x${get("video-params/h")}, ${get("container-fps")} kl./s, dekoder: ${get("hwdec-current")}"
            } ?: "brak",
          rendering =
            "vo ${get("current-vo")}, hwdec ${get("hwdec")}, video-sync ${get("video-sync")}, " +
              "interpolacja ${get("interpolation")}, vf ${property("vf").orEmpty().ifEmpty { "brak" }}, " +
              "shadery: ${property("glsl-shaders").orEmpty().split(',', ':').count { it.isNotBlank() }}",
        )
      }
    }
  }

  data class Heat(
    val battery: Double?,
    /** 0 = none .. 6 = shutdown, see [PowerManager]; null before Android 10 */
    val thermalStatus: Int?,
  ) {
    companion object {
      fun read(context: Context) =
        Heat(
          battery = batteryTemperature(context),
          thermalStatus =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
              context.getSystemService(PowerManager::class.java)?.currentThermalStatus
            } else {
              null
            },
        )
    }
  }

  private fun Heat.text() = "bateria ${number(battery, 1)} °C, nagrzanie telefonu ${thermalStatus ?: "?"} z 6"

  /** Returns the name of the file in Downloads, or null when it could not be written. */
  fun save(
    context: Context,
    film: FilmInfo,
    settings: DialogueEnhancer.Settings,
    steps: List<DialogueTest.StepResult>,
    before: Heat,
    after: Heat,
  ): String? {
    val now = Date()
    val name = "MpvG-test-dialogi_${SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(now)}.txt"
    val header =
      listOf(
        "MpvG ${BuildConfig.VERSION_NAME}, ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}",
        "Data: ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(now)}",
      )
    val content = text(header, film, settings, steps, before, after)
    return try {
      write(context, name, content)
      name
    } catch (e: Exception) {
      Log.e(TAG, "Could not save the result", e)
      null
    }
  }

  private fun write(
    context: Context,
    name: String,
    content: String,
  ) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val values =
        ContentValues().apply {
          put(MediaStore.Downloads.DISPLAY_NAME, name)
          put(MediaStore.Downloads.MIME_TYPE, "text/plain")
        }
      val resolver = context.contentResolver
      val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw IOException("No entry")
      val stream = resolver.openOutputStream(uri) ?: throw IOException("No stream")
      stream.use { it.write(content.toByteArray()) }
    } else {
      val folder = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
      folder.mkdirs()
      File(folder, name).writeText(content)
    }
  }

  internal fun text(
    header: List<String>,
    film: FilmInfo,
    settings: DialogueEnhancer.Settings,
    steps: List<DialogueTest.StepResult>,
    before: Heat,
    after: Heat,
  ): String =
    buildString {
      header.forEach(::appendLine)
      appendLine("Dźwięk: ${film.audio}")
      appendLine("Obraz: ${film.video}")
      appendLine("Wyświetlanie: ${film.rendering}")
      appendLine(
        "Twoje ustawienia: brzmienie ${if (settings.classic) "klasyczne" else "nowe"} | głos ${tenths(settings.voiceStrength)} | głośność poziom ${settings.loudnessLevel}, " +
          "+${settings.boostDb} dB | mowa ${tenths(settings.clarityStrength)} | szum ${settings.noiseDb} dB, " +
          "oszczędzanie muzyki: ${if (settings.protectMusic) "tak" else "nie"}",
      )
      appendLine("Przed testem: ${before.text()}. Po teście: ${after.text()}.")
      appendLine()
      val rows =
        listOf(
          listOf(
            "Krok", "Wynik", "Głośność przed", "po", "Barwa", "Zacięcia", "Klatki", "Procesor", "Model", "Wstrzymany",
            "Rozjazd", "Zapas", "Sieć",
          ),
        ) + steps.mapIndexed(::row)
      appendTable(rows)
      appendLine()
      appendTable(
        listOf(listOf("Krok", "Czas", "Rozjazd max", "Zastój", "Niezdekodowane", "Najbardziej zajęte wątki")) +
          steps.mapIndexed(::detailRow),
      )
      appendLine()
      appendLine("Głośność: średnia w dB przed ulepszaczami i po nich. Różnice w kroku 1 to dokładność pomiaru.")
      appendLine("Słabo, średnio i mocno to wartości z przycisków w oknie, podbicie głośności jest zawsze z suwaka.")
      appendLine("Kroki bez tego dopisku używają Twoich ustawień.")
      appendLine("Przy 2x i 3x głośność nie jest mierzona, bo sam pomiar obciążałby telefon.")
      appendLine("Barwa: o ile dB zmienił się udział wysokich tonów (powyżej 2 kHz). Plus = jaśniej i ostrzej.")
      appendLine("Zacięcia: ile razy zabrakło dźwięku. Klatki: ile klatek obrazu wypadło i jaka to część filmu.")
      appendLine("Przy 2x i 3x porównaj klatki z krokiem „Bez ulepszaczy” przy tej samej prędkości.")
      appendLine("Procesor: cała aplikacja, 100% to jeden cały rdzeń.")
      appendLine("Model: ile dostępnego czasu zajmuje oddzielanie głosu od tła. Powyżej 80% samo się wstrzymuje.")
      appendLine("Wstrzymany: przez jaką część kroku model odpoczywał.")
      appendLine("Czas: ile sekund kroku policzono. Zastój: najdłuższe oczekiwanie na odpowiedź głównego wątku odtwarzania.")
      appendLine("Niezdekodowane: klatki pominięte już przy dekodowaniu, są też wliczone w kolumnę Klatki.")
      appendLine("Wątki: części aplikacji, 100% to jeden cały rdzeń.")
      appendLine("Rozjazd: średnia odległość dźwięku od obrazu. Zapas: najmniej pobranego filmu.")
      appendLine("Sieć: ile razy film stanął, bo zabrakło danych. (2) = krok powtórzony z tego powodu.")
    }

  private fun StringBuilder.appendTable(rows: List<List<String>>) {
    val widths = rows.first().indices.map { column -> rows.maxOf { it[column].length } }
    rows.forEach { row -> appendLine(row.mapIndexed { i, cell -> cell.padEnd(widths[i]) }.joinToString("  ").trimEnd()) }
  }

  private fun detailRow(
    index: Int,
    result: DialogueTest.StepResult,
  ) = listOf(
    "${index + 1} ${stepName(result.step)}",
    "${number(result.seconds, 1)} s",
    milliseconds(result.maxAvSync),
    "${result.longestBlock} ms",
    "${result.undecodedFrames}",
    result.busiestThreads.joinToString(", ") { (name, share) -> "$name ${percent(share)}" },
  )

  private fun row(
    index: Int,
    result: DialogueTest.StepResult,
  ): List<String> {
    val before = result.before
    val after = result.after
    val color =
      if (before?.high != null && after?.high != null) (after.high - after.all) - (before.high - before.all) else null
    return listOf(
      "${index + 1} ${stepName(result.step)}",
      verdictName(result.verdict),
      number(before?.all, 1),
      number(after?.all, 1),
      color?.let { String.format(Locale.US, "%+.1f", it) } ?: "-",
      "${result.audioBreaks}",
      "${result.droppedFrames}${result.droppedShare?.let { " (${percent(it)})" }.orEmpty()}",
      percent(result.cpu),
      result.noiseLoad?.let(::percent) ?: "-",
      if (result.usesModel) percent(result.noisePausedShare) else "-",
      milliseconds(result.avSync),
      result.minCache?.let { "${it.roundToInt()} s" } ?: "-",
      "${result.networkStalls}${if (result.repeated) " (2)" else ""}",
    )
  }

  private fun stepName(step: DialogueTest.Step): String {
    val kind =
      when (step.kind) {
        DialogueTest.Kind.NONE -> "Bez ulepszaczy"
        DialogueTest.Kind.VOICE -> "Głos na wierzch"
        DialogueTest.Kind.LOUDNESS -> "Równa głośność"
        DialogueTest.Kind.CLARITY -> "Czytelna mowa"
        DialogueTest.Kind.NOISE -> "Usuń szum"
        DialogueTest.Kind.ALL -> "Wszystkie"
      }
    val level = step.level?.let { listOf("słabo", "średnio", "mocno")[it - 1] }
    return listOfNotNull(kind, level, "${step.speed.toInt()}x".takeIf { step.speed > 1 }).joinToString(", ")
  }

  private fun verdictName(verdict: DialogueTest.Verdict) =
    when (verdict) {
      DialogueTest.Verdict.OK -> "płynnie"
      DialogueTest.Verdict.NOT_ACTIVE -> "NIE WŁĄCZYŁ SIĘ"
      DialogueTest.Verdict.AUDIO_BREAKS -> "ZACINA SIĘ"
      DialogueTest.Verdict.NOISE_PAUSED -> "MODEL WSTRZYMANY"
      DialogueTest.Verdict.NETWORK -> "SŁABA SIEĆ"
      DialogueTest.Verdict.OUT_OF_SYNC -> "ROZJAZD Z OBRAZEM"
      DialogueTest.Verdict.FRAMES -> "GUBI KLATKI"
    }

  private fun milliseconds(seconds: Double?) = seconds?.let { "${(it * 1000).roundToInt()} ms" } ?: "-"

  private fun tenths(value: Int?) = number(value?.let { it / 10.0 }, 1)

  private fun percent(share: Double) = "${(share * 100).roundToInt()}%"

  private fun number(
    value: Double?,
    digits: Int,
  ) = value?.let { String.format(Locale.US, "%.${digits}f", it) } ?: "-"
}
