#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "$0")/.." && pwd)"
base="$root/app/build/phoneme"
rev=a9ec4b881de75771d8e6b8ded2823266589cbd5d
archive_hash=2b05598bcd327782c6e316a0ca09f64b2bb6511845902e9b03dadc22e033b8a0
dict_rev=74790861f652b15e4ac49015a90074ad62a27690
dict_license_hash=bd4ce8e44170a5f9f481310ca85c51de3c4f851a65e679b40e603b143bd3542a
mkdir -p "$base"
scratch="$(mktemp -d "$base/assemble-XXXXXX")"
trap 'rm -rf -- "$scratch"' EXIT
fetch() {
  curl --fail --silent --show-error --location --proto '=https' --proto-redir '=https' --retry 2 \
    --connect-timeout 15 --max-time 120 "$1" --output "$2"
  printf '%s  %s\n' "$3" "$2" | sha256sum --check --status
}
fetch "https://codeload.github.com/cmusphinx/pocketsphinx/tar.gz/$rev" "$scratch/source.tar.gz" "$archive_hash"
fetch "https://raw.githubusercontent.com/cmusphinx/cmudict/$dict_rev/LICENSE" "$scratch/CMUdict.LICENSE.txt" "$dict_license_hash"
tar --extract --gzip --file "$scratch/source.tar.gz" --directory "$scratch"
ps="$scratch/pocketsphinx-$rev"
# Upstream 5.0.4 uses the outermost CMake paths for its headers even when built as a subproject.
sed -i -e 's/[$]{CMAKE_SOURCE_DIR}/${PROJECT_SOURCE_DIR}/g' \
       -e 's/[$]{CMAKE_BINARY_DIR}/${PROJECT_BINARY_DIR}/g' "$ps/src/CMakeLists.txt"
# Standalone-only executables depend on upstream's top-level check target; skip them.
sed -i -E '/^[[:space:]]*add_subdirectory\((model|doxygen|programs|examples)\)$/d' "$ps/CMakeLists.txt"
assets="$base/assets/phoneme/en-us-5.0.4"
mkdir -p "$assets/acoustic" "$base/pocketsphinx"
for file in feat.params mdef means noisedict sendump transition_matrices variances; do
  cp "$ps/model/en-us/en-us/$file" "$assets/acoustic/"
done
cp "$ps/model/en-us/cmudict-en-us.dict" "$assets/dictionary.dict"
cp "$ps/LICENSE" "$assets/PocketSphinx.LICENSE.txt"
cp "$ps/model/en-us/en-us/README" "$assets/AcousticModel.LICENSE.txt"
cp "$scratch/CMUdict.LICENSE.txt" "$assets/"
# The phonetic/word LMs aren't needed for constrained alignment. Keep neither in the APK.
cp -R "$ps/." "$base/pocketsphinx/"
printf 'Prepared verified US-English acoustic package: %s\n' "$(du -sh "$assets" | cut -f1)"
