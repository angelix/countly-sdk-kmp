#!/bin/sh
# Runs the Swift tests of the SDK's Swift API: exports the debug Swift package, then runs the tests of SwiftTests
# against it on an iOS simulator. The simulator is the one whose identifier is given, or else the first available
# iPhone of the newest iOS that the Mac has a simulator for.
# Usage: run-swift-tests.sh [simulator identifier]
set -eu

module="$(cd "$(dirname "$0")" && pwd)"
simulator="${1:-}"

if [ -z "$simulator" ]; then
    simulator="$(xcrun simctl list devices available --json | python3 -c '
import json, re, sys

def version(runtime):
    return [int(part) for part in re.findall(r"\d+", runtime.rsplit(".", 1)[-1])]

devices = json.load(sys.stdin)["devices"]
for runtime in sorted((name for name in devices if "SimRuntime.iOS-" in name), key=version, reverse=True):
    iphones = [device["udid"] for device in devices[runtime] if device["name"].startswith("iPhone")]
    if iphones:
        print(iphones[0])
        break
')"
fi

if [ -z "$simulator" ]; then
    echo "No available iPhone simulator was found" >&2
    exit 1
fi

"$module/../gradlew" --project-dir "$module/.." :swift-package:exportDebugSwiftPackage

cd "$module/SwiftTests"
xcodebuild test -scheme CountlySwiftTests -destination "platform=iOS Simulator,id=$simulator"
