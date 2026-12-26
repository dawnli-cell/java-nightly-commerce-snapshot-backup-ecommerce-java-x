#!/usr/bin/env sh
set -eu

build_dir="${TMPDIR:-/tmp}/commerce-nightly-snapshot-classes"
mkdir -p "$build_dir"
find src/main/java -name '*.java' -print | xargs javac -d "$build_dir"
if [ "$#" -eq 0 ]; then
  java -cp "$build_dir" example.snapshot.NightlySnapshotRunner
else
  java -cp "$build_dir" example.snapshot.NightlySnapshotRunner "$1"
fi
