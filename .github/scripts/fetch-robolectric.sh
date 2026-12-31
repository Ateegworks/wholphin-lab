#!/usr/bin/env bash
# Robolectric downloads its Android jars while a test starts and never retries, so a
# rate limit on Maven Central (HTTP 429, common on shared runners) fails the build. Put them in
# the local Maven repository first, from Google's public mirror of Maven Central if needed.
# Versions: DefaultSdkProvider in Robolectric 4.17, for the SDKs in the tests' @Config.
# A version missing here is still downloaded by Robolectric itself.
set -euo pipefail
bases="https://maven-central.storage-download.googleapis.com/maven2 https://repo1.maven.org/maven2"
for version in 9-robolectric-4913185-2-i7 11-robolectric-6757853-i7 14-robolectric-10818077-i7; do
  path="org/robolectric/android-all-instrumented/$version"
  jar="android-all-instrumented-$version.jar"
  dir="$HOME/.m2/repository/$path"
  [ -f "$dir/$jar" ] && continue
  mkdir -p "$dir"
  get() {
    for base in $bases; do
      curl -fsSL --retry 4 --retry-max-time 120 -o "$2" "$base/$path/$1" && return
    done
    return 1
  }
  get "$jar.sha512" "$dir/$jar.sha512"
  get "$jar" "$dir/$jar.part"
  echo "$(cat "$dir/$jar.sha512")  $dir/$jar.part" | sha512sum -c -
  mv "$dir/$jar.part" "$dir/$jar"
done
