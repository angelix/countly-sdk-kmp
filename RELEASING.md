# Releasing

How the SDK is published, what the repository needs for it, and the steps of a release. This page is for the
maintainers of the SDK; apps find the dependency in the [README](README.md#installation).

## What is published

| What | Where | When |
|---|---|---|
| A snapshot, `io.github.angelix:countly-sdk-kmp:<next patch version>-SNAPSHOT` | Maven Central's snapshot repository, `https://central.sonatype.com/repository/maven-snapshots/` | Every commit to `main`, by the workflow `Publish snapshot` |
| A release, `io.github.angelix:countly-sdk-kmp:<version>` | Maven Central | A pushed tag `v<version>`, by the workflow `Publish release` |
| The Swift package | The branch `swift-package` of this repository | Every commit to `main`, by the workflow `Publish Swift package` |

Each publication has a module per target beside the common one: `countly-sdk-kmp-jvm`, `countly-sdk-kmp-android`,
`countly-sdk-kmp-iosarm64` and `countly-sdk-kmp-iossimulatorarm64`. Every module carries its sources and the API
reference.

The version is `sdkVersion` in `sdk/build.gradle.kts`: the release workflow publishes it as it is. Every other build
publishes a snapshot of the patch version that follows it, `0.3.1-SNAPSHOT` for `0.3.0`, which the build works out: the
version of the release that follows is not known before its tag, and it is that patch version or a later one.
The SDK reports to the server the version it is published as, `0.3.0` in the release and `0.3.1-SNAPSHOT` in a
snapshot: the build writes it as `SDK_VERSION` into a generated `SdkVersion.kt`, and a test fails when the two differ.

## What the repository needs

The workflows read four secrets of the repository, under Settings, Secrets and variables, Actions.

| Secret | Holds | Used by |
|---|---|---|
| `MAVEN_CENTRAL_USERNAME` and `MAVEN_CENTRAL_PASSWORD` | The two halves of a user token of the Central Portal | Snapshots and releases |
| `SIGNING_KEY` | The private PGP key the release is signed with, armored | Releases |
| `SIGNING_KEY_PASSWORD` | The password of that key | Releases |

The Central Portal, at `https://central.sonatype.com`:

- The namespace `io.github.angelix` takes snapshots once they are enabled for it: on the Namespaces page, the
  namespace's menu has Enable SNAPSHOTs. A snapshot is kept for 90 days.
- A user token comes from the page `https://central.sonatype.com/usertoken`, Generate User Token. The portal shows
  its username and password once, and a token has the expiration it was given: a token that ran out is replaced by
  another, in the two secrets.

The PGP key:

- `gpg --full-generate-key` makes one. Maven Central checks a signature against a primary key only, so the key signs
  itself, without a signing subkey.
- Maven Central finds the public key on a key server: `gpg --keyserver keyserver.ubuntu.com --send-keys <key id>`
  sends it. `gpg --list-secret-keys --keyid-format long` shows the key id.
- `gpg --export-secret-keys --armor <key id>` prints the private key as `SIGNING_KEY` takes it, from the line
  `-----BEGIN PGP PRIVATE KEY BLOCK-----` to the line `-----END PGP PRIVATE KEY BLOCK-----`.

The GitHub command line sets a secret without showing it: `gh secret set MAVEN_CENTRAL_USERNAME` asks for the value,
and `gpg --export-secret-keys --armor <key id> | gh secret set SIGNING_KEY` hands the key over without writing it to
a file.

## Releasing a version

1. Set the version: `sdkVersion` in `sdk/build.gradle.kts` with the tests that name its snapshot, the version in the
   [README](README.md) and the guides, its snapshot as `countly-sdk` in `sample/gradle/libs.versions.toml`, and the
   version's section in the [changelog](CHANGELOG.md).
2. Bring the commit to `main` and wait for its workflows to pass.
3. Tag that commit `v<version>`, such as `v0.1.0`, and push the tag.

The workflow refuses a tag whose commit is not on `main`, and the build refuses a tag that names another version than
`sdkVersion`. When it passes, the release is on Maven Central and stays there: a release can not be changed or
removed, so a mistake is corrected by the next version. The workflow waits until Maven Central has validated the
upload, not until it lists the release, which follows some time later.

After a release, `main` keeps its version until the next release sets its own: the snapshots of `main` are of the
patch version that follows the release.

## Trying a publication out

`./gradlew :sdk:publishToMavenLocal` publishes the snapshot to the Maven repository of the machine, `~/.m2/repository`,
unsigned; `-Dmaven.repo.local=<directory>` names another directory.

With `-PreleaseVersion=<version>` the same task publishes the release as the workflow builds it, and signs it. It reads
the key from the Gradle properties the workflow sets, which a shell hands over as environment variables for the one
command: `ORG_GRADLE_PROJECT_signingInMemoryKey` holds the armored private key and
`ORG_GRADLE_PROJECT_signingInMemoryKeyPassword` its password.
