package com.quranwords.ui.navigation

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/**
 * Type-safe navigation routes (AGENTS §11, Decision 11). Params are non-null
 * by construction — no string parsing, no silent `?: 1` fallbacks.
 */
@Serializable
data object Home

@Serializable
data object SurahIndex

/**
 * How a surah screen enters: `Normal` keeps the standard horizontal
 * transition; `FromNext`/`FromPrev` mark an adjacent-surah switch so
 * `AppNavigation` plays the Telegram-style vertical slide instead.
 */
// Navigation 2.8.9 resolves enum route arguments by serialized class name.
@Keep
@Serializable
enum class SurahEnter { Normal, FromNext, FromPrev }

@Serializable
data class SurahDetail(
    val surahId: Int,
    val ayah: Int = 1,
    val enter: SurahEnter = SurahEnter.Normal,
    /** External entries leave this false; internal surah switches carry the
     * reader's current immersive state so the top bar does not pop back. */
    val initialImmersive: Boolean = false
)

@Serializable
data object Roots

@Serializable
data class RootDetail(val rootId: Int)

@Serializable
data class WordAyat(val rootId: Int, val wordId: Int)

/**
 * `autoFocus` opens the keyboard immediately (Home search bar entry);
 * bottom-nav entries leave it false so the field waits for a tap.
 */
@Serializable
data class Search(val autoFocus: Boolean = false)

@Serializable
data object Settings

@Serializable
data object Guide

@Serializable
data object Setup

@Serializable
data object Bookmarks