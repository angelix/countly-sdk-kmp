#!/bin/sh
# Publishes the release Swift package as a version that apps name in Swift Package Manager. The manifest and the sources
# go to a git repository of their own, as the next commit of its branch main, with the version as its tag. The library
# goes to the GitHub release v<version> of the SDK's repository, as a zip file whose checksum the manifest holds.
# A version that the package's repository has a tag for is left as it is: apps hold the checksum of its library.
# The package is the one that ./gradlew :swift-package:exportReleaseSwiftPackage wrote to SwiftPackage/Release.
# GitHub's CLI needs a token that can write the SDK's releases, and git the right to push to the package's repository.
# Usage: publish-package-version.sh <version> <commit the package was built from> <the SDK's GitHub repository, as
# owner/name> <git repository of the package>
set -eu

version="$1"
commit="$2"
sdk_repository="$3"
package_repository="$4"
module="$(cd "$(dirname "$0")" && pwd)"
package="$module/SwiftPackage/Release"
library="CountlySDKKotlin.xcframework"
release="v$version"

if [ ! -f "$package/Package.swift" ]; then
    echo "No package in $package: run ./gradlew :swift-package:exportReleaseSwiftPackage first" >&2
    exit 1
fi

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

git clone --quiet "$package_repository" "$work/repository"
if git -C "$work/repository" rev-parse --quiet --verify "refs/tags/$version" > /dev/null; then
    echo "The Swift package has a version $version already" >&2
    exit 1
fi

ditto -c -k --norsrc --keepParent "$package/$library" "$work/$library.zip"
checksum="$(swift package compute-checksum "$work/$library.zip")"
url="https://github.com/$sdk_repository/releases/download/$release/$library.zip"

cd "$work/repository"
git rm -r --quiet --ignore-unmatch .
cp -R "$package/Sources" Sources
cp "$module/../LICENSE" LICENSE
sed "s|path: \"$library\"|url: \"$url\", checksum: \"$checksum\"|" "$package/Package.swift" > Package.swift
if ! grep -q "checksum: \"$checksum\"" Package.swift; then
    echo "Package.swift does not name $library as a path, so it was not given its address" >&2
    exit 1
fi

cat > README.md <<README
# Countly SDK for Kotlin Multiplatform: the Swift package

The [Countly SDK for Kotlin Multiplatform](https://github.com/$sdk_repository) for apps written in Swift, on iOS 18.0
and later. In Xcode choose File > Add Package Dependencies and enter this repository's address, or add it to a package
manifest:

\`\`\`swift
.package(url: "https://github.com/$sdk_repository-swift", from: "$version")
\`\`\`

The product \`CountlySDKLibrary\` is the SDK, which the app's code imports as \`Countly\`. The product
\`CountlyNotificationService\` is for an app's notification service extension. The guide is
[The Swift API](https://github.com/$sdk_repository/blob/$release/docs/swift-api.md).

The SDK is unofficial: Countly does not make or support it.

Kotlin's Swift export generated the package from the commit
[\`$commit\`](https://github.com/$sdk_repository/commit/$commit) of the SDK's repository, and each release replaces the
files here: changes and issues belong [there](https://github.com/$sdk_repository).
README

git add --all
git commit --quiet --message="Version $version of the Swift package"
git tag --annotate --message="Version $version" "$version"

# The library first: an app that finds the version's tag downloads it at once.
if ! gh release view "$release" --repo "$sdk_repository" > /dev/null 2>&1; then
    gh release create "$release" --repo "$sdk_repository" --verify-tag --title "$version" \
        --notes "The changes are in the [changelog](https://github.com/$sdk_repository/blob/$release/CHANGELOG.md)."
fi
gh release upload "$release" "$work/$library.zip" --repo "$sdk_repository" --clobber

git push --quiet --atomic origin "HEAD:refs/heads/main" "refs/tags/$version"
echo "Published version $version of the Swift package, built from $commit"
