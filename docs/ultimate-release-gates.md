# LINGUA X Ultimate acceptance
CI APKs are internal candidates; a successful Gradle build never certifies a final release.
Do not overwrite the last public preview, label an internal candidate "Ultimate", or disable a check to get a passing build.

| Requirement | Acceptance evidence |
| --- | --- |
| 100+ supported learning languages and complete A1–C2 | Verify 100+ learning languages, with 12 real units per level per language in the current 72-unit plan. Each unit needs an objective, target-language examples, Arabic explanation, an exercise and correct answers. Count unique reviewed units by language/level. Catalog entries, outlines, auto-translated phrases, or arbitrary generated lesson requests are not reviewed units. |
| Pronunciation | Demonstrate on-device acoustically derived phone alignment/scoring on explicitly supported languages with reference recordings and held-out examples. Transcription similarity and audio signal diagnostics are separate features, never phoneme accuracy. |
| Camera and audio | On installed Android builds, pass live camera capture, gallery, cancel/denied permission, local labeling, translation handoff, microphone capture, signal analysis, background/return and denied microphone permission. |
| Compatibility and privacy | Build from the exact release commit. Verify APK signature, Android 10/11 + current Android, install/launch/offline flows, no data loss upgrading an existing install, correct UI insets, and no unaudited lint warnings. Keep the earlier install available until signing/key continuity has been proved. |
| Backup and restore | Complete a lesson, set a preference and save a custom lesson; export through the Android file picker and restore on a disposable clean install. Verify academy, phrases, skills, settings and custom content. Test legacy and invalid files. Process relaunch alone does not prove restoration. |
| Experience | Benchmark completion time and correctness for onboarding, first Arabic-guided lesson, and review against named alternatives on comparable hardware; no blanket "best" claim unsupported by data. |

To check evidence: `node scripts/ultimate-gate.cjs verified-release-evidence.json <full-commit-sha>`.
Do not create a passing evidence file until the cited artifacts exist. Store only public-safe references in the repository, never learner audio or private handset data.

### Optional APK size optimization
Use `./gradlew :app:assembleRelease -PoptimizeSize=true` (or the installed `gradle` if the wrapper is not present) only as an internal candidate until its exact release commit passes the full gates above. The default build and existing publications are unchanged. Use `scripts/apk-size-report.py BASELINE.apk OPTIMIZED.apk` to check the same feature profile: all non-generated bundled assets and native binaries must have identical SHA-256 digests. The two compiler-generated ART profiles may change with the rebuilt bytecode, but both must remain present if originally present.

[Size and offline runtime job](https://github.com/M0ody00/LINGUA-X-ULTIMATE/actions/runs/48177473746): unsigned regular release was 116,867,291 → 109,497,133 bytes; optional native-phoneme release was 123,848,005 → 116,477,847 bytes. Both saved 7,370,158 bytes. Internally signed candidates completed an offline lesson and retained progress after relaunch on Android 10/11/16 emulators; this is not proof of physical camera, microphone, pronunciation scoring, Android document-picker backup restore, signing continuity, or on-device installed size.

### Verified Android picker checkpoint (test build only)
[Android 16 backup smoke job](https://github.com/M0ody00/LINGUA-X-ULTIMATE/actions/runs/48418631181/job/148715225808), commit `23e09d0110c9d6124e27e2ed03483f482b6d9a25`: the exact internally signed phoneme APK passed SHA-256 verification and ran without a default network. The system picker exported actual JSON to Downloads. After clearing this disposable emulator's app data, the test verified zero completed lessons, imported that same file through the system picker, then verified the completed A1 lesson and the light theme were both restored. The Android 10/11/16 offline launch matrix also passed. The standard debug APK in this run was 118,664,936 bytes.

This does not yet prove round-trip coverage for phrases, skills, or custom lessons through the Android picker, nor restore on a physical phone, signed upgrade compatibility, or recorded pronunciation accuracy. Keep the full release gate in place.

### Signing continuity audit: do not overwrite the installed preview
The public [v1.3-preview APK](https://github.com/M0ody00/LINGUA-X-ULTIMATE/releases/tag/v1.3-preview) and the exact [f1dd6df phoneme candidate](https://github.com/M0ody00/LINGUA-X-ULTIMATE/actions/runs/48523619350) both matched their downloaded SHA-256 manifests and passed Android apksig 8.13.2 verification (v2 only). They have **different** Android Debug certificate SHA-256 fingerprints:

- Public preview: `5ce61e498668c153eb5b764cf411a4f35a2930073b5e7515c22b720bae86503c`
- Internal acoustic candidate: `9caba215dc2aef10b8ac9aebf87f13fc4c811f5fdbcdef8602bd3998d4f0984a`

Both source versions set `applicationId=com.linguax.app` and `versionCode=4`. This candidate cannot replace the public preview as a normal Android update; no signing lineage was present. Do not ask users to uninstall their current copy. For a normal upgrade, require the original authorized signing key and a higher version code; then verify update and progress preservation on a disposable install. If the earlier signing key is unavailable, keep the existing install intact and prove a separately agreed backup-and-migration path before offering an alternative package. No private signing material is stored here.

### Public preview backup compatibility
Verified the v1.3-preview APK against its published SHA-256 manifest (`8553383fed5245dee0ecd565cf632f85456a986f427bad488e99a1a529ff2766`). Running the bundled WebView exporter against synthetic test progress (Node mock, no real learner data) produced `tests/fixtures/public-v1.3-preview-backup.json`. It exports language and preferences, phrase-review records, XP and activity days, but does not export academy progress, skills, personal lessons, or custom phrase packs. The integration importer restores the exported built-in-language data, preserves already-existing new-format stores when importing a legacy file, and explicitly tells learners what the old format doesn't contain. Missing old data cannot be recovered from that JSON alone; importing it is not a complete migration. This test does not use the Android picker for the old APK and does not replace the signed-upgrade gate.

### Android 16 permission denial and picker compatibility (test build only)
The [Android 16 phoneme smoke job](https://github.com/M0ody00/LINGUA-X-ULTIMATE/actions/runs/48880890516/job/150323226525) for commit `ff94624e5c482dae8505049690b52626b37c5b81` used the exact CI phoneme APK. On a disposable offline emulator, tapping the system microphone denial button left `RECORD_AUDIO` ungranted, showed the Arabic denial message, and preserved access to the completed A1 lesson. In the same job, the Android picker restored current-format lesson progress and theme after clearing app data, then imported the synthetic v1.3 backup with the expected limitation warning and no loss of the existing academy progress. All five Android smoke jobs passed.

This verifies denial handling, not granted microphone capture, signal analysis, acoustic accuracy, physical-device restore, or signed upgrade compatibility. The camera and remaining backup coverage still require their own evidence.
