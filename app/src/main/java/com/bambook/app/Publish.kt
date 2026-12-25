package com.bambook.app

/** Who publishes Pickbook and where it is found. The About pages and the privacy policy read everything from here. */
object Publish {
    const val OWNER = "melaik"
    const val EMAIL = "support@mktaps.com"

    /** The edition that is on Google Play; the owner's edition points there too. */
    const val PLAY_ID = "com.bambook.app.store"
    const val PLAY_PAGE = "https://play.google.com/store/apps/details?id=$PLAY_ID"

    /** The privacy policy on the owner's site (a copy of docs/privacy-policy.html). */
    const val POLICY_PAGE = "https://mktaps.com/pickbook/privacy"

    /** The day the policy and the terms last changed. */
    const val POLICY_YEAR = 2026
    const val POLICY_MONTH = 12
    const val POLICY_DAY = 25
}
