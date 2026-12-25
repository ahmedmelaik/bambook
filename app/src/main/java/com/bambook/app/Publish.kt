package com.bambook.app

/** Who publishes Pickbook and where it is found. The About pages and the privacy policy read everything from here. */
object Publish {
    const val OWNER = "melaik"
    const val EMAIL = "bam.appps@gmail.com"

    /** The edition that is on Google Play; the owner's edition points there too. */
    const val PLAY_ID = "com.bambook.app.store"
    const val PLAY_PAGE = "https://play.google.com/store/apps/details?id=$PLAY_ID"

    /** The privacy policy on the owner's site. Empty until it is up; the app then shows only its own copy. */
    const val POLICY_PAGE = ""

    /** The day the policy and the terms last changed. */
    const val POLICY_YEAR = 2026
    const val POLICY_MONTH = 12
    const val POLICY_DAY = 22
}
