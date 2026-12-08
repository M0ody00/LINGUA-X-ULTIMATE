# Offline English phone alignment (experimental)

The feature is a **forced acoustic alignment** for short US-English phrases, based on PocketSphinx 5.0.4 (`a9ec4b881de75771d8e6b8ded2823266589cbd5d`). It takes 16 kHz PCM and the text shown to the learner, and runs a word pass followed by a phone pass against the recording. Output is timed ARPAbet phones with start/duration in milliseconds. A real speech fixture proves timing responds to changes in sound, including inserted silence. The feature does not measure correctness, independently identify what the user said, or support other languages/dialects.

Preparation requires internet on the build machine only. The pinned archives are checked by SHA-256; the APK includes the acoustic model, dictionary and source notices (Carnegie Mellon University and Alpha Cephei permits redistribution with notices). It omits the unused language models. APK execution does not fetch a model, store recordings, or call a speech server for the alignment.

```sh
sdkmanager 'ndk;28.2.13676358' 'cmake;3.22.1'
bash tools/prepare-phoneme-model.sh
gradle :app:assembleDebug :app:lintDebug -PwithPhonemeModel=true
```

An ordinary preview build keeps the button hidden when JNI is not present. For host acoustic QA, see `tests/native/phoneme_alignment_test.c`. To release the feature, verify from the actual APK that `liblinguax_phonemes.so` and all model assets are present, then use a physical Android 11 ARM device for permission prompts, silence, short capture, leaving the app, timing, latency, and offline/missing-model flows. Validate accessibility and quality on learner voices before adding calibrated mispronunciation scores. A Linux-host fixture is not a mobile-device pass.
