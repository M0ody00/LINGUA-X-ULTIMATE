# LINGUA X Ultimate acceptance
CI APKs are internal candidates; a successful Gradle build never certifies a final release.
Do not overwrite the last public preview, label an internal candidate "Ultimate", or disable a check to get a passing build.

| Requirement | Acceptance evidence |
| --- | --- |
| 100+ supported learning languages and complete A1–C2 | Verify 100+ learning languages, with 12 real units per level per language in the current 72-unit plan. Each unit needs an objective, target-language examples, Arabic explanation, an exercise and correct answers. Count unique reviewed units by language/level. Catalog entries, outlines, auto-translated phrases, or arbitrary generated lesson requests are not reviewed units. |
| Native generative tutor | Prove free-to-use model availability with license/redistribution rights, transparent on-device resource requirements, end-to-end generation in airplane mode on a supported target, and an honest fallback on unsupported devices. No API token, subscription, or cloud dependency in the local path. |
| Pronunciation | Demonstrate on-device acoustically derived phone alignment/scoring on explicitly supported languages with reference recordings and held-out examples. Transcription similarity and audio signal diagnostics are separate features, never phoneme accuracy. |
| Camera and audio | On installed Android builds, pass live camera capture, gallery, cancel/denied permission, local labeling, translation handoff, microphone capture, signal analysis, background/return and denied microphone permission. |
| Compatibility and privacy | Build from the exact release commit. Verify APK signature, Android 10/11 + current Android, install/launch/offline flows, no data loss upgrading an existing install, correct UI insets, and no unaudited lint warnings. Keep the earlier install available until signing/key continuity has been proved. |
| Backup and restore | Complete a lesson, set a preference and save a custom lesson; export through the Android file picker and restore on a disposable clean install. Verify academy, phrases, skills, settings and custom content. Test legacy and invalid files. Process relaunch alone does not prove restoration. |
| Experience | Benchmark completion time and correctness for onboarding, first Arabic-guided lesson, and review against named alternatives on comparable hardware; no blanket "best" claim unsupported by data. |

To check evidence: `node scripts/ultimate-gate.cjs verified-release-evidence.json <full-commit-sha>`.
Do not create a passing evidence file until the cited artifacts exist. Store only public-safe references in the repository, never learner audio or private handset data.
