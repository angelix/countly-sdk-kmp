// The example values the sample's fields start with and its "run every action" uses, so both send the
// same data to the dashboard.
package ly.count.kmp.sample

internal object Examples {
    const val EVENT_KEY = "purchase"
    const val EVENT_SEGMENTATION = "item=premium, tier=2"
    const val EVENT_COUNT = 1
    const val EVENT_SUM = 9.99
    const val TIMED_EVENT_KEY = "level"
    const val TIMED_EVENT_SEGMENTATION = "result=won"
    const val VIEW_NAME = "Settings"
    const val VIEW_SEGMENTATION = "opened_from=menu"
    const val BREADCRUMB = "profile screen opened"
    const val PROFILE_NAME = "Jane Doe"
    const val PROFILE_EMAIL = "jane@example.com"
    const val PROFILE_CUSTOM = "plan=pro"
    const val PROFILE_COUNTER = "logins"
    const val DEVICE_ID = "user-42"
    const val TRACE = "image_processing"
    const val TRACE_METRICS = "images=12"
    const val NETWORK_REQUEST = "api_profile"
    const val RESPONSE_CODE = 200
    const val COUNTRY_CODE = "GR"
    const val CITY = "Athens"
    const val GPS = "37.98,23.73"
}
