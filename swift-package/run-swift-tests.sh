#!/bin/sh
# Runs the Swift tests of the SDK's Swift API: exports the Swift package, then runs the tests of SwiftTests against it on
# an iOS simulator. The package is the debug one, or the release one that apps get when SWIFT_PACKAGE_BUILD is Release.
# The simulator is the one whose identifier is given, or else the one that test-simulator.sh prints: the first available
# iPhone of the newest iOS that the Mac has a simulator for.
# Usage: [SWIFT_PACKAGE_BUILD=Release] run-swift-tests.sh [simulator identifier]
set -eu

module="$(cd "$(dirname "$0")" && pwd)"
simulator="${1:-}"
# SwiftTests/Package.swift reads it too
export SWIFT_PACKAGE_BUILD="${SWIFT_PACKAGE_BUILD:-Debug}"

if [ -z "$simulator" ]; then
    simulator="$("$module/test-simulator.sh")"
fi

"$module/../gradlew" --project-dir "$module/.." ":swift-package:export${SWIFT_PACKAGE_BUILD}SwiftPackage"

cd "$module/SwiftTests"
# xcodebuild looks for the simulator for 30 seconds unless it is given another limit, and a Mac that is busy booting
# that simulator can take longer to name it. With this limit, a simulator that does not exist is reported after 5
# minutes.
# Each package is built in a directory of its own: Xcode keeps the name of the package a directory was built with, and
# does not find the products of the other one in it.
xcodebuild test -scheme CountlySwiftTests -destination "platform=iOS Simulator,id=$simulator" -destination-timeout 300 \
    -derivedDataPath "DerivedData/$SWIFT_PACKAGE_BUILD"
