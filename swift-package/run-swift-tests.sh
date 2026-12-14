#!/bin/sh
# Runs the Swift tests of the SDK's Swift API: exports the debug Swift package, then runs the tests of SwiftTests
# against it on an iOS simulator. The simulator is the one whose identifier is given, or else the one that
# test-simulator.sh prints: the first available iPhone of the newest iOS that the Mac has a simulator for.
# Usage: run-swift-tests.sh [simulator identifier]
set -eu

module="$(cd "$(dirname "$0")" && pwd)"
simulator="${1:-}"

if [ -z "$simulator" ]; then
    simulator="$("$module/test-simulator.sh")"
fi

"$module/../gradlew" --project-dir "$module/.." :swift-package:exportDebugSwiftPackage

cd "$module/SwiftTests"
# xcodebuild looks for the simulator for 30 seconds unless it is given another limit, and a Mac that is busy booting
# that simulator can take longer to name it. With this limit, a simulator that does not exist is reported after 5
# minutes.
xcodebuild test -scheme CountlySwiftTests -destination "platform=iOS Simulator,id=$simulator" -destination-timeout 300
