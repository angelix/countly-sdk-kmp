// The requests the Countly Android SDK queues in its request scenarios, as the records of its sdk/api/requests keep
// them: each with its path and parameters, the values that change from run to run masked, JSON parameters parsed and
// the keys of every object sorted. The SDK name and the platform segment of views are this platform's.
package ly.count.kmp.sdk

/** The record of each request scenario of scRQ_RequestScenarioTests. */
internal object RequestRecords {
    /** The requests of the parity scenario. */
    val parity: String = """[
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "begin_session": "1",
      "device_id": "parity-device-001",
      "dow": "<masked>",
      "hour": "<masked>",
      "metrics": {
        "_app_version": "<masked>",
        "_carrier": "<masked>",
        "_density": "<masked>",
        "_device": "<masked>",
        "_device_type": "<masked>",
        "_has_hinge": "<masked>",
        "_locale": "<masked>",
        "_manufacturer": "<masked>",
        "_os": "<masked>",
        "_os_version": "<masked>",
        "_resolution": "<masked>",
        "_store": "<masked>"
      },
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  },
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "device_id": "parity-device-001",
      "dow": "<masked>",
      "events": [
        {
          "count": 2,
          "cvid": "<masked>",
          "dow": "<masked>",
          "dur": 5,
          "hour": "<masked>",
          "id": "<masked>",
          "key": "purchase",
          "peid": "<masked>",
          "segmentation": {
            "boolList": [
              true,
              false,
              true
            ],
            "doubleList": [
              1.1,
              2.2,
              3.3
            ],
            "hashirama": -2147483647,
            "intList": [
              1,
              2,
              3
            ],
            "itachi": 1.7976931348623157E308,
            "kakaski": 4.9E-324,
            "mapList": [],
            "mixedList": [
              "value1",
              2,
              3.3,
              true
            ],
            "nar": "uto",
            "sakura": false,
            "sasuke": 2147483647,
            "stringList": [
              "value1",
              "value2",
              "value3"
            ]
          },
          "sum": 9.99,
          "timestamp": "<masked>"
        }
      ],
      "hour": "<masked>",
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  },
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "device_id": "parity-device-001",
      "dow": "<masked>",
      "hour": "<masked>",
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>",
      "user_details": {
        "byear": 1980,
        "custom": {
          "age": 30,
          "tier": "gold"
        },
        "email": "john@example.com",
        "gender": "M",
        "name": "John Doe",
        "organization": "Countly",
        "phone": "1234567890",
        "picture": "https://example.com/picture.jpg",
        "username": "john_d"
      }
    }
  },
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "device_id": "parity-device-001",
      "dow": "<masked>",
      "hour": "<masked>",
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "session_duration": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  },
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "device_id": "parity-device-001",
      "dow": "<masked>",
      "end_session": "1",
      "hour": "<masked>",
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  }
]
"""

    /** The requests of the views scenario. */
    val views: String = """[
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "begin_session": "1",
      "device_id": "parity-device-001",
      "dow": "<masked>",
      "hour": "<masked>",
      "metrics": {
        "_app_version": "<masked>",
        "_carrier": "<masked>",
        "_density": "<masked>",
        "_device": "<masked>",
        "_device_type": "<masked>",
        "_has_hinge": "<masked>",
        "_locale": "<masked>",
        "_manufacturer": "<masked>",
        "_os": "<masked>",
        "_os_version": "<masked>",
        "_resolution": "<masked>",
        "_store": "<masked>"
      },
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  },
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "device_id": "parity-device-001",
      "dow": "<masked>",
      "events": [
        {
          "count": 1,
          "dow": "<masked>",
          "hour": "<masked>",
          "id": "<masked>",
          "key": "[CLY]_view",
          "pvid": "<masked>",
          "segmentation": {
            "name": "Home",
            "segment": "$PLATFORM_NAME",
            "source": "scenario",
            "start": "1",
            "visit": "1"
          },
          "sum": 0,
          "timestamp": "<masked>"
        },
        {
          "count": 1,
          "dow": "<masked>",
          "hour": "<masked>",
          "id": "<masked>",
          "key": "[CLY]_view",
          "pvid": "<masked>",
          "segmentation": {
            "name": "Home",
            "segment": "$PLATFORM_NAME"
          },
          "sum": 0,
          "timestamp": "<masked>"
        },
        {
          "count": 1,
          "dow": "<masked>",
          "hour": "<masked>",
          "id": "<masked>",
          "key": "[CLY]_view",
          "pvid": "<masked>",
          "segmentation": {
            "name": "Settings",
            "segment": "$PLATFORM_NAME",
            "visit": "1"
          },
          "sum": 0,
          "timestamp": "<masked>"
        }
      ],
      "hour": "<masked>",
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  },
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "device_id": "parity-device-001",
      "dow": "<masked>",
      "end_session": "1",
      "hour": "<masked>",
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  }
]
"""

    /** The requests of the crash scenario. */
    val crash: String = """[
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "crash": {
        "_app_version": "1.0",
        "_background": "<masked>",
        "_bat": "<masked>",
        "_cpu": "<masked>",
        "_custom": {
          "tier": "gold"
        },
        "_device": "<masked>",
        "_disk_current": "<masked>",
        "_disk_total": "<masked>",
        "_error": "<masked>",
        "_has_hinge": "Z",
        "_logs": "breadcrumb one\n",
        "_manufacturer": "<masked>",
        "_muted": "<masked>",
        "_nonfatal": "true",
        "_ob": 0,
        "_online": "<masked>",
        "_opengl": "<masked>",
        "_orientation": "<masked>",
        "_os": "<masked>",
        "_os_version": "<masked>",
        "_ram_current": "<masked>",
        "_ram_total": "<masked>",
        "_resolution": "<masked>",
        "_root": "<masked>",
        "_run": "<masked>"
      },
      "device_id": "parity-device-001",
      "dow": "<masked>",
      "hour": "<masked>",
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  }
]
"""

    /** The requests of the consent scenario. */
    val consent: String = """[
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "consent": {
        "apm": false,
        "attribution": false,
        "clicks": false,
        "content": false,
        "crashes": false,
        "events": false,
        "feedback": false,
        "location": false,
        "metrics": false,
        "push": false,
        "remote-config": false,
        "scrolls": false,
        "sessions": false,
        "star-rating": false,
        "users": false,
        "views": false
      },
      "device_id": "parity-device-001",
      "dow": "<masked>",
      "hour": "<masked>",
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  },
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "device_id": "parity-device-001",
      "dow": "<masked>",
      "hour": "<masked>",
      "location": "",
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  },
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "consent": {
        "apm": false,
        "attribution": false,
        "clicks": false,
        "content": false,
        "crashes": false,
        "events": true,
        "feedback": false,
        "location": false,
        "metrics": false,
        "push": false,
        "remote-config": false,
        "scrolls": false,
        "sessions": true,
        "star-rating": false,
        "users": false,
        "views": false
      },
      "device_id": "parity-device-001",
      "dow": "<masked>",
      "hour": "<masked>",
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  },
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "begin_session": "1",
      "device_id": "parity-device-001",
      "dow": "<masked>",
      "hour": "<masked>",
      "location": "",
      "metrics": {
        "_app_version": "<masked>",
        "_carrier": "<masked>",
        "_density": "<masked>",
        "_device": "<masked>",
        "_device_type": "<masked>",
        "_has_hinge": "<masked>",
        "_locale": "<masked>",
        "_manufacturer": "<masked>",
        "_os": "<masked>",
        "_os_version": "<masked>",
        "_resolution": "<masked>",
        "_store": "<masked>"
      },
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  },
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "device_id": "parity-device-001",
      "dow": "<masked>",
      "events": [
        {
          "count": 1,
          "cvid": "<masked>",
          "dow": "<masked>",
          "hour": "<masked>",
          "id": "<masked>",
          "key": "consented",
          "peid": "<masked>",
          "sum": 0,
          "timestamp": "<masked>"
        }
      ],
      "hour": "<masked>",
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  },
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "consent": {
        "apm": false,
        "attribution": false,
        "clicks": false,
        "content": false,
        "crashes": false,
        "events": false,
        "feedback": false,
        "location": false,
        "metrics": false,
        "push": false,
        "remote-config": false,
        "scrolls": false,
        "sessions": true,
        "star-rating": false,
        "users": false,
        "views": false
      },
      "device_id": "parity-device-001",
      "dow": "<masked>",
      "hour": "<masked>",
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  },
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "device_id": "parity-device-001",
      "dow": "<masked>",
      "end_session": "1",
      "hour": "<masked>",
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "session_duration": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  }
]
"""

    /** The requests of the device-id scenario. */
    val deviceId: String = """[
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "begin_session": "1",
      "device_id": "parity-device-001",
      "dow": "<masked>",
      "hour": "<masked>",
      "metrics": {
        "_app_version": "<masked>",
        "_carrier": "<masked>",
        "_density": "<masked>",
        "_device": "<masked>",
        "_device_type": "<masked>",
        "_has_hinge": "<masked>",
        "_locale": "<masked>",
        "_manufacturer": "<masked>",
        "_os": "<masked>",
        "_os_version": "<masked>",
        "_resolution": "<masked>",
        "_store": "<masked>"
      },
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  },
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "device_id": "parity-device-002",
      "dow": "<masked>",
      "hour": "<masked>",
      "old_device_id": "parity-device-001",
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  },
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "device_id": "parity-device-002",
      "dow": "<masked>",
      "events": [
        {
          "count": 1,
          "cvid": "<masked>",
          "dow": "<masked>",
          "hour": "<masked>",
          "id": "<masked>",
          "key": "after_merge",
          "peid": "<masked>",
          "sum": 0,
          "timestamp": "<masked>"
        }
      ],
      "hour": "<masked>",
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  },
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "device_id": "parity-device-003",
      "dow": "<masked>",
      "events": [
        {
          "count": 1,
          "cvid": "<masked>",
          "dow": "<masked>",
          "hour": "<masked>",
          "id": "<masked>",
          "key": "after_new_id",
          "peid": "<masked>",
          "sum": 0,
          "timestamp": "<masked>"
        }
      ],
      "hour": "<masked>",
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  },
  {
    "path": "/i",
    "params": {
      "app_key": "parity-app-key",
      "av": "<masked>",
      "device_id": "parity-device-003",
      "dow": "<masked>",
      "end_session": "1",
      "hour": "<masked>",
      "sdk_name": "$SDK_NAME",
      "sdk_version": "<masked>",
      "session_duration": "<masked>",
      "timestamp": "<masked>",
      "tz": "<masked>"
    }
  }
]
"""
}
