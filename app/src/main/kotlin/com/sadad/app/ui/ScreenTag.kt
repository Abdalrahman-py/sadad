package com.sadad.app.ui

// Stable handles the Compose tests use to find the bottom-bar items. Screens keep their own tags
// in a `<Feature>Tags` object in their folder.
object ScreenTag {
  const val NAV_BAR = "shell:bar"
  const val NAV_RAIL = "shell:rail"
  const val NO_PERSON = "people:no-person"
  const val NAV_HOME = "nav:home"
  const val NAV_PEOPLE = "nav:people"
  const val NAV_RECORD = "nav:record"
  const val NAV_ACTIVITY = "nav:activity"
  const val NAV_STORE = "nav:store"
  const val SYNC_PENDING = "nav:store:sync-pending"
  const val SYNC_OFFLINE = "nav:store:sync-offline"
}
