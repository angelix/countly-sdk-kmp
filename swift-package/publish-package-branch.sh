#!/bin/sh
# Publishes the release Swift package as the only commit of a branch of a git repository. Swift Package Manager reads
# a package from the root of a repository, so an app that names the branch gets the package by the repository's URL.
# Each publication replaces the commit before it: the branch holds one package, and the repository does not grow
# with every publication.
# The package is the one that ./gradlew :swift-package:exportReleaseSwiftPackage wrote to SwiftPackage/Release.
# Usage: publish-package-branch.sh <repository to push to> <branch> <commit the package was built from>
set -eu

repository="$1"
branch="$2"
commit="$3"
package="$(cd "$(dirname "$0")" && pwd)/SwiftPackage/Release"

if [ ! -f "$package/Package.swift" ]; then
    echo "No package in $package: run ./gradlew :swift-package:exportReleaseSwiftPackage first" >&2
    exit 1
fi

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

# The package without the directories that Xcode and Swift Package Manager write into it, whose names start with a dot.
cp -R "$package"/* "$work/"

cat > "$work/README.md" <<EOF
# Countly SDK for Kotlin Multiplatform: the Swift package

This branch holds the SDK as a Swift package. Kotlin's Swift export built it from this commit of the branch \`main\`:
$commit

The package is generated, and each publication replaces the one before it: changes belong on \`main\`.

An app adds this repository as a package dependency, with the branch \`$branch\` and the product
\`CountlySDKLibrary\`. The guide is \`docs/swift-api.md\` on \`main\`.
EOF

cd "$work"
git init --quiet --initial-branch="$branch"
git add .
git commit --quiet --message="The Swift package of $commit"
git push --quiet --force "$repository" "HEAD:refs/heads/$branch"
echo "Published the Swift package of $commit to the branch $branch"
