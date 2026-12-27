package com.example.core.engine

import com.example.core.model.MediaTypeBucket
import com.example.core.model.ParsedSearchQuery
import com.example.core.model.ScannedFile
import com.example.core.model.SearchChipKind
import com.example.core.model.SearchFilterChip
import java.util.concurrent.TimeUnit

/**
 * Deterministic local search query grammar parser.
 * Examples supported:
 *  - "videos over 500 MB"
 *  - "screenshots older than 90 days"
 *  - "duplicates in Downloads"
 *  - "apks larger than 20 MB"
 * Shows parsed editable chips and reports unrecognized tokens without guessing.
 * Search can only filter — never triggers destructive actions.
 */
object LocalSearchParser {

  private val SIZE_REGEX = Regex("""(?:over|above|larger\s+than|>\s*)\s*(\d+(?:\.\d+)?)\s*(kb|mb|gb)""", RegexOption.IGNORE_CASE)
  private val AGE_REGEX = Regex("""(?:older\s+than|before)\s*(\d+)\s*(day|days|d|month|months|mo|year|years|y)""", RegexOption.IGNORE_CASE)
  private val IN_FOLDER_REGEX = Regex("""in\s+([a-zA-Z0-9_/-]+)""", RegexOption.IGNORE_CASE)

  fun parse(rawQuery: String): ParsedSearchQuery {
    val trimmed = rawQuery.trim()
    if (trimmed.isEmpty()) return ParsedSearchQuery("", emptyList(), emptyList())

    val chips = mutableListOf<SearchFilterChip>()
    var remaining = trimmed

    // Size constraint
    SIZE_REGEX.find(remaining)?.let { match ->
      val num = match.groupValues[1].toDoubleOrNull() ?: 0.0
      val unit = match.groupValues[2].uppercase()
      val bytes = when (unit) {
        "KB" -> (num * 1_000.0).toLong()
        "MB" -> (num * 1_000_000.0).toLong()
        "GB" -> (num * 1_000_000_000.0).toLong()
        else -> 0L
      }
      if (bytes > 0L) {
        chips.add(
          SearchFilterChip(
            id = "size_$bytes",
            label = "≥ ${match.groupValues[1]} $unit",
            kind = SearchChipKind.MIN_SIZE_BYTES,
            valueText = bytes.toString()
          )
        )
        remaining = remaining.replaceRange(match.range, " ")
      }
    }

    // Age constraint
    AGE_REGEX.find(remaining)?.let { match ->
      val count = match.groupValues[1].toIntOrNull() ?: 0
      val unit = match.groupValues[2].lowercase()
      val days = when {
        unit.startsWith("y") -> count * 365
        unit.startsWith("mo") -> count * 30
        else -> count
      }
      if (days > 0) {
        chips.add(
          SearchFilterChip(
            id = "age_$days",
            label = "Older than ${days}d",
            kind = SearchChipKind.MIN_AGE_DAYS,
            valueText = days.toString()
          )
        )
        remaining = remaining.replaceRange(match.range, " ")
      }
    }

    // Folder scope
    IN_FOLDER_REGEX.find(remaining)?.let { match ->
      val folder = match.groupValues[1]
      chips.add(
        SearchFilterChip(
          id = "folder_${folder.lowercase()}",
          label = "Folder: $folder",
          kind = SearchChipKind.FOLDER_CONTAINS,
          valueText = folder
        )
      )
      remaining = remaining.replaceRange(match.range, " ")
    }

    val tokens = remaining.split(Regex("\\s+")).filter { it.isNotBlank() }
    val unrecognized = mutableListOf<String>()

    for (tok in tokens) {
      when (tok.lowercase()) {
        "video", "videos", "mp4", "mov" -> addOnce(
          chips,
          SearchFilterChip("type_video", "Type: Videos", SearchChipKind.MEDIA_TYPE, MediaTypeBucket.VIDEO.name)
        )
        "photo", "photos", "image", "images", "jpg", "png" -> addOnce(
          chips,
          SearchFilterChip("type_image", "Type: Photos", SearchChipKind.MEDIA_TYPE, MediaTypeBucket.IMAGE.name)
        )
        "audio", "music", "mp3", "voice" -> addOnce(
          chips,
          SearchFilterChip("type_audio", "Type: Audio", SearchChipKind.MEDIA_TYPE, MediaTypeBucket.AUDIO.name)
        )
        "apk", "apks", "archive", "archives", "zip", "installers" -> addOnce(
          chips,
          SearchFilterChip("type_archive", "Type: APKs/Archives", SearchChipKind.MEDIA_TYPE, MediaTypeBucket.ARCHIVE_APK.name)
        )
        "pdf", "pdfs", "doc", "docs", "document", "documents" -> addOnce(
          chips,
          SearchFilterChip("type_doc", "Type: Documents", SearchChipKind.MEDIA_TYPE, MediaTypeBucket.DOCUMENT.name)
        )
        "screenshot", "screenshots" -> addOnce(
          chips,
          SearchFilterChip("screenshots", "Screenshots", SearchChipKind.SCREENSHOTS_ONLY, "true")
        )
        "duplicate", "duplicates", "dup", "dups" -> addOnce(
          chips,
          SearchFilterChip("duplicates", "Exact duplicates", SearchChipKind.DUPLICATES_ONLY, "true")
        )
        "and", "with", "files" -> { /* harmless connector */ }
        else -> {
          if (tok.length >= 2 && tok.all { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' }) {
            chips.add(
              SearchFilterChip("kw_${tok.lowercase()}", "Name: $tok", SearchChipKind.KEYWORD, tok.lowercase())
            )
          } else {
            unrecognized.add(tok)
          }
        }
      }
    }

    return ParsedSearchQuery(rawQuery = trimmed, chips = chips, unrecognizedTokens = unrecognized)
  }

  private fun addOnce(list: MutableList<SearchFilterChip>, chip: SearchFilterChip) {
    if (list.none { it.id == chip.id }) list.add(chip)
  }

  fun matchesAll(
    file: ScannedFile,
    chips: List<SearchFilterChip>,
    nowMs: Long = System.currentTimeMillis()
  ): Boolean {
    if (chips.isEmpty()) return true
    return chips.all { chip ->
      when (chip.kind) {
        SearchChipKind.MEDIA_TYPE -> file.mediaTypeBucket.name == chip.valueText
        SearchChipKind.MIN_SIZE_BYTES -> file.isSizeKnown && file.sizeBytes >= (chip.valueText.toLongOrNull() ?: 0L)
        SearchChipKind.MIN_AGE_DAYS -> {
          val days = chip.valueText.toLongOrNull() ?: 0L
          val cutoff = nowMs - TimeUnit.DAYS.toMillis(days)
          file.lastModifiedMs in 1..cutoff
        }
        SearchChipKind.DUPLICATES_ONLY -> file.isByteVerifiedDuplicate && file.duplicateGroupSize >= 2
        SearchChipKind.FOLDER_CONTAINS -> file.relativeFolder.contains(chip.valueText, ignoreCase = true)
        SearchChipKind.SCREENSHOTS_ONLY -> file.isScreenshot
        SearchChipKind.KEYWORD -> file.displayName.contains(chip.valueText, ignoreCase = true) ||
          file.relativeFolder.contains(chip.valueText, ignoreCase = true)
      }
    }
  }
}
