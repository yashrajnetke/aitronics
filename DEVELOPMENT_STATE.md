# AITRONICS development checkpoint

## Pending verification — background requests — 30 November 2026

Direct listening previously discarded speech outside the exact offline command list. The current change forwards clear, multiword utterances up to 200 characters through the existing AITRONICS assistant session and MainActivity command/chat router. Exact direct actions remain allowlisted. Lock-screen rejection and existing confirmations remain in force. The setup prompt explains that ambient speech is forwarded while direct listening is enabled. Instrumentation assertions cover useful utterances and noise/length filtering. CI build and test results are pending; Samsung microphone pickup and background launch still require physical-device verification.

## Current verified checkpoint

## Verified hands-free camera checkpoint — 30 November 2026

Build 59 passed at commit 0cc43d32f1c1b5ccb130a86890de322aba1b870b. API 35 completed 30 instrumentation tests and API 36 completed five targeted tests. The microphone recovery and direct-command path were included. In the emulator, the direct-command test selected AITRONICS as the Android assistant, started the visible microphone foreground service, returned Home, rejected conversational speech, then sent a bare “open camera” transcript and verified the camera activity appeared with the neon bubble hidden again afterward.

The APK is version 0.15, version code 15, 147,850,229 bytes. SHA-256 is 2c272d44031d4d8d356490e86c171c49742ccd0c0ab44ed4156a80f669a01299. The debug certificate SHA-256 is 4867af2e8e5594bc63922f92c7c2a8e7391aa1151fa584af113007ecec7c52b8.

To try without saying “Hey AITRONICS”, open the app and tap **Set up listening**. Grant microphone and notification access. Choose AITRONICS as the Android default assistant when prompted. Direct commands without a wake phrase are currently limited to open camera, flashlight, volume, and battery checks. The neon bubble appears only while handling an accepted command. The persistent microphone notification has a Stop action.

Physical testing remains needed on Yashraj’s Samsung SM-M346B for microphone pickup, lock-screen behavior, background launch, idle battery use and Samsung battery-management restrictions. Android can stop background work, and a user force-stop disables listening until the app is opened again. Continuous listening requires the visible foreground notification and consumes battery. Nearby speech can issue one of the supported direct commands.


[AITRONICS 0.14, build 53](https://github.com/yashrajnetke3/aitronics/actions/runs/46229825057) passed at fbd3eb149630e1709bafbc575516950286e85cad. Android 15 completed 27 tests and Android 16 completed four targeted tests. Both exercised real emulator-camera capture, JPEG preview, unavailable Instagram, cancellation, and replay of a synthesized compound command through the bundled speech model. The targeted share intent and read-only content grant were verified on Android 15. A signed-in Instagram composer, actual posting and live Samsung microphone pickup still need physical-device testing. Posting completes in Instagram under the user's control.

APK SHA-256: f48b087f8d011021b61fe8e9dc5b369eb24cc18fb17981fd33484d973c2e0ab5. Size 147833849 bytes. Debug signer SHA-256: dd3dc7c37dc87db86f139c28af8616865f811980527883ffede85c8d0f1a7a66. The certificate differs from build 48.

## Previous verified checkpoint

[AITRONICS 0.13, build 48](https://github.com/yashrajnetke3/aitronics/actions/runs/46175782180) passed at c61faa94da10232bc630fcd633725e0fc9909acc. Android 15 completed 24 tests and Android 16 completed three targeted tests. Build 47 lost its emulator during the wake test. Build 48 completed the full Android 15 run including that test.

APK SHA-256: d9b1ac51fde0d05ff9a3bf81301b656b3abcddf4622e90478d83198ef45f8877. Size 145755361 bytes. Debug signer SHA-256: 76441030229b057cd4eaf3bd6bdb4fdb0705e5a3d3213b3beb3c8eebce824932. Its certificate differs from the 0.12 test build.

- [x] Offline chat streams native model output and supports Stop reply. The real-model test downloads the model, checks its answer, stops another request, then verifies the composer accepts a new command.
- [x] Only completed local turns enter a four-turn volatile context. Fit recent whole turns into a 320-token prompt budget using the loaded model tokenizer. Clearing the conversation clears local context.
- [x] Settings → Analyze BOM CSV opens Android's document picker. Local parsing covers quoted UTF-8 CSV, exact decimal aggregation, distinct part/unit groups, malformed input and size limits. Real supplier file and handset picker testing remain open.
- [ ] Next independent manufacturing checkpoint: compare two user-selected BOM revisions and report added, removed and quantity-changed part/unit groups.
- [ ] Samsung acoustic wake, real messaging interfaces, authorized live cloud inference and signed in-place upgrade remain external checks. Vision, connected-device and BCI development are outstanding.

## Verified 0.12 checkpoint

[AITRONICS 0.12, build 46](https://github.com/yashrajnetke3/aitronics/actions/runs/46173958311) passed at 45ac2d8cbb4ee6b5878795590fa9f1ef5a8ac804. Android 15 ran 21 instrumentation tests, including real model download/inference, document-picker cancellation, privacy filters, failed writes and interrupted model transfers. Android 16 ran three targeted speech-routing, camera-command and permission-feedback tests. Lint, assemble and APK signature verification passed.

APK SHA-256: e6ef3b30ff50c7aef7e029d763a5b7860a5d554d1923c9b6188303f8018b9e81. Version code 12. Debug certificate SHA-256: 8ce15df64e629a8028845f21349140ca59b2edef1aecb6e69333c0eb768dab79.

Resume independent work with bounded local conversation context and cancellation for inference. Keep the current action routing and completed tests. Remaining external checks include Samsung microphone pickup, actual third-party messaging interfaces, an authorized cloud key, and an in-place upgrade using the original signing key. The multi-agent, vision, manufacturing and hardware roadmap remains open.


## Verified checkpoint on 28 November 2026

[Build 40](https://github.com/yashrajnetke3/aitronics/actions/runs/46147519833) passed at ee350f7f34a49f582770a5289c5399c6091405b7. Android 15 / API 35 instrumentation completed 13 tests with the real model smoke test enabled. Debug assembly, lint, APK reinstall and activity launch passed. The signed APK identifies itself as com.aitronics.assistant 0.10 (version code 10, minimum API 26). APK SHA-256 is 600f5b4184ce46dc43b352b1c866a54de250445f4a700a013ab7154847bf8c22.

The APK v2 signature verified. Its debug signer SHA-256 is 3e38d76431d215d8a50d28139a8da43ea5cebc0f6f876ab98629c40ccc255e94. The previously distributed 0.9 signer was 6b7bb758a5aa1a253fbb6eeff2c41ea68183c10b68b9835b6c395b9b271ede8a. The certificate mismatch prevents that in-place upgrade. Keep the original installation and use a separate test phone for this APK. The migration regression exercises a genuine version-1 SQLite database, while the CI reinstall exercises the same APK. Production signing was skipped because signing secrets were absent.

**Verified on emulator:** compound offline readings and rejection of unsupported, duplicate and oversized plans; private chat-history redaction; foreground microphone service start and Stop; wake panel shown from Home after injected transcripts; real model download and inference; Room rollback/retry, preserved IDs, distinct ciphertext, corrupt-record rejection, stale edit/delete rejection, and chat-level note save/recall after activity recreation. End-to-end human speech, real WhatsApp/Telegram UI versions, screen-off behavior and battery measurements still require hardware. The edit/delete dialog UI and the signed release workflow require additional testing.

## Audit baseline

The last green baseline before this cycle was [run 35](https://github.com/yashrajnetke3/aitronics/actions/runs/46132508393), commit 8bad7ed448145f1a4f9f81b500d687b9864d23f7. Its API 35 suite exercised ten cases, including a real model download and inference. [Run 36](https://github.com/yashrajnetke3/aitronics/actions/runs/46141976436) compiled and linted 0.9 but lost its emulator during the wake test. A passing build does not establish microphone recognition on a physical phone.

| Phase | Classification | Evidence and open work |
|---|---|---|
| 0, 19, 20, 21 | Partial | Single Compose app, Gradle Kotlin DSL, GitHub debug build, lint, API 35 instrumentation. No repeatable release signing, physical upgrade test or performance baseline evidenced. |
| 1, 3, 4 | Partial | WakeCommands, ScreenCommands, MainActivity and InstalledApps route local actions. This checkpoint adds an allowlist of five read-only operations shared by chat and wake. General goal planning, cancellation and result observation across apps are pending. |
| 2 | Partial | LocalModel provides model import, Qwen download and local inference. Real inference verified in run 35. Configurable cloud chat exists. Streaming, resumable downloads and model resource selection need work. |
| 4, 5 | Requires physical-device testing | Accessibility navigation, draft preparation and confirmed send are implemented. Verify supported apps, changed screens and denied permissions. Audit sensitive screen and notification text before extending collection. OCR and visual grounding are absent. |
| 6, 7 | Partial | Vosk foreground service, system assistant, neon overlay and persistent toggles implemented. The failed run 36 verification passed in run 40. Check panel after Home, short wake and manual Stop on a phone. Bluetooth, multilingual models and energy measurement remain open. |
| 8 | Partial | Room notes persist across activity recreation in the baseline. Version 2 encrypts each note using randomized AES-GCM with an Android Keystore key. Selective changes are implemented. Encrypted export remains pending. |
| 9, 15 | Partial | WorkManager reminders and notification summaries exist. Multi-trigger workflows and opt-in learning remain open. |
| 10–14 | Not implemented | No verified vision, specialized agent framework, manufacturing analysis, paired-device adapters or EEG classifier. Actual sensors and labeled inspection data required for hardware claims. |
| 16, 17 | Partial | Keystore cloud credential, Android permission checks and draft-send confirmation exist. Need privacy regression tests, global stop and structured recovery. |
| 18 | Implemented but untested | Meter samples every fourth PCM sample. No before/after battery, memory or latency measurements on hardware. |

## Active checkpoint

- [x] Fix wake dispatch relying on asynchronous view attachment. Use the panel accepted by WindowManager in the current callback.
- [x] Route real battery, storage, media volume, time and date reads through a local allowlist. Validate all steps before execution. Reject duplicated, unsupported and oversized plans.
- [x] Cover chat integration, limits, unknown actions, duplicate actions and unrelated input in instrumentation.
- [x] Gate passed in run 40. Resume from the code SHA above and the latest documentation commit.
- [ ] Verify acoustic wake on a physical phone with overlay enabled and disabled, screen locked and after Stop.
- [x] Deliver screen action replies transiently. Redact messaging and screen commands from chat history and screen replies from foreground-service notification text. Add a saved-history regression test. Historical records are unchanged.
- [x] Migrate Room v1 notes in a single transaction, encrypt subsequent writes, keep note commands and recalled note text out of chat history. Regression covers interrupted migration, retry, record IDs, randomized ciphertext and corrupt records. Legacy chat history and filesystem remnants are outside this migration.
- [x] Recall displays stable note numbers. Edit memory NUMBER and forget memory NUMBER open a local review dialog. Atomic version checks reject stale edits and deletions.
- [x] Add an optional main-branch release build gated on successful device checks and four complete signing secrets (AITRONICS_KEYSTORE_BASE64, AITRONICS_STORE_PASSWORD, AITRONICS_KEY_ALIAS, AITRONICS_KEY_PASSWORD). Key material exists in a temporary runner file only during signing. No credentials are in the repository.
- [ ] Next checkpoint: compare the authorized release certificate with the installed app, then test in-place upgrade with notes on a physical phone. Without a supplied signer, only the debug artifact is produced. Physical acoustic and device-control testing can proceed independently.
- [ ] Obtain authorized stable release signer and verify an in-place upgrade with existing notes before production distribution. The CI artifact is debug-signed.

## Resume independently of physical testing

- [x] Export a selected note with “export memory NUMBER”. Confirm the plaintext preview and use the Android document picker. Recheck ciphertext before opening the destination. Unit-level instrumentation covers stale/deleted selections, output failure and Unicode export.
- [x] Exclude visible password and Android sensitivity-marked nodes, common authentication labels, and notification previews containing standalone 4–8 digit codes. Screen reading stops on a protected node. Heuristics are conservative; custom controls and multilingual labels require physical testing.
- [ ] For hands-free testing, open Set up wake, allow microphone and notifications, and enable Settings → Allow bubble over other apps. Keep bubble visible controls the idle orb. The Stop notification action disables wake listening.

## Voice regression cycle for 0.11

Local decoding of 16 kHz mono Flite speech using the English model extracted from the distributed 0.10 APK reproduced missed wake and camera/battery commands. Handle the observed long wake and action transcriptions. Test fixtures contain synthetic speech exclusively, packaged only in the instrumentation APK. Exercise real Vosk decoding for long/short wake, camera, battery and a negative control; also exercise missing-app and disabled-accessibility feedback. Build 43 passed the full API 35 suite and targeted API 36 cases. Single-word wake remains speaker dependent: one synthesized “hey” decoded as “they”; that ambiguous word deliberately remains ineligible for activation.

## Hybrid chat recovery

Auto mode checks for an active internet-capable network before selecting the cloud. A connection error, timeout or transient server error can fall back to an installed local model. Authentication failures remain visible. Offline and keyless paths avoid a network check. Live paid cloud inference requires an authorized API key.

## Offline model transfer

The pinned model download keeps a private partial file across network loss or pause. A compatible server resumes at the saved offset. A full HTTP 200 response restarts safely. Length and SHA-256 of the entire file are checked before activation. Cancel removes the partial. Tests cover short reads, invalid ranges, resume, server restart and corrupt data. Import and existing installed model selection stay independent.

## Camera and Instagram voice workflow

“Open camera, click a photo, upload it on Insta” starts a visible camera countdown. AITRONICS captures into its private cache, previews the image, and hands it to the Instagram composer after Continue to Instagram. Only Instagram receives a read-only URI grant. Instagram handles the final post. Interrupted captures require a fresh command. A single close match to an installed app name invites confirmation. Tests use an emulator camera and an environment without Instagram; live posting needs a signed-in phone.

## Direct hands-free commands

Hands-free setup enables listening for complete supported commands such as “open camera” without a wake word. Settings can switch back to wake-phrase mode. Direct mode hides the idle orb and displays a transient overlay for an action. The existing offline microphone foreground service retains its Stop notification. General conversation, messaging and photo sharing do not enter the ambient command route. Device lock prevents execution. The default-assistant session handles background launch, with a notification fallback. Nearby speakers can issue commands. Acoustic pickup, overnight battery draw and uninterrupted Samsung service lifetime require physical-device measurements.
