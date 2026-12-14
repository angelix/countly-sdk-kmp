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
xcodebuild test -scheme CountlySwiftTests -destination "platform=iOS Simulator,id=$simulator"
