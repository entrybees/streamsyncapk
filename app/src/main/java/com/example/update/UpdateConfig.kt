package com.example.update

/**
 * Configuration for Sideload / Fire TV update checks via GitHub Releases.
 *
 * Replace the blank value below with your GitHub repository in "owner/repo" format,
 * for example:
 *
 *     const val GITHUB_UPDATE_REPO: String = "entrybees/streamsyncapk"
 *
 * Leave blank ("") to disable automatic startup update checks until your repo is published.
 */
object UpdateConfig {
    const val GITHUB_UPDATE_REPO: String = "entrybees/streamsyncapk"
}
