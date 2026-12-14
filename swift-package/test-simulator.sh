#!/bin/sh
# Prints the identifier of the simulator the Swift tests run on when none is named: the first available iPhone of the
# newest iOS that the Mac has a simulator for. run-swift-tests.sh runs the tests on it, and the workflow that publishes
# the Swift package boots it before it builds.
# Usage: test-simulator.sh
set -eu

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

if [ -z "$simulator" ]; then
    echo "No available iPhone simulator was found" >&2
    exit 1
fi

echo "$simulator"
