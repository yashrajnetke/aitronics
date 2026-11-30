package com.aitronics.assistant

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class AssistantTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun send(command: String) {
        ui.onNode(hasSetTextAction()).performTextInput(command)
        ui.onNodeWithText("Send").performClick()
    }

    private fun waitForReply(text: String) {
        try {
            ui.waitUntil(15000) {
                ui.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (error: Throwable) {
            throw AssertionError("Expected reply containing '$text'. UI: " + ui.onRoot().printToString(), error)
        }
    }

    private fun assertMemoryVisible(note: String) {
        val automation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
        ui.waitUntil(10000) {
            automation.rootInActiveWindow?.findAccessibilityNodeInfosByText(note)?.isNotEmpty() == true
        }
    }

    @Test fun cancellingDocumentPickerLeavesNoteIntact() {
        val inst = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val dao = MemoryDatabase.get(inst.targetContext).notes()
        val body = "export cancellation " + java.util.UUID.randomUUID()
        dao.add(Memory(note = body))
        val note = dao.records().first { NoteCipher.decrypt(it.note) == body }
        try {
            send("export memory " + note.id)
            ui.waitUntil(10000) {
                inst.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText("Choose destination")
                    ?.firstOrNull()?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) == true
            }
            ui.waitUntil(10000) {
                val pkg = inst.uiAutomation.rootInActiveWindow?.packageName?.toString()
                pkg != null && pkg != inst.targetContext.packageName
            }
            inst.uiAutomation.executeShellCommand("input keyevent KEYCODE_BACK").use {
                android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()
            }
            waitForReply("Export cancelled.")
            org.junit.Assert.assertEquals(note, dao.snapshot(note.id))
        } finally { dao.deleteIfCurrent(note.id, note.note) }
    }

    @Test fun memoryRoundTripFromChat() {
        send("remember shift at nine")
        waitForReply("Saved to local memory.")
        send("recall memory")
        assertMemoryVisible("shift at nine")
    }
    @Test fun notesSurviveActivityRecreation() {
        send("remember pilot run at noon")
        waitForReply("Saved to local memory.")
        ui.activityRule.scenario.recreate()
        send("recall memory")
        assertMemoryVisible("pilot run at noon")
    }
    @Test fun spokenAliases() {
        org.junit.Assert.assertEquals("turn on flashlight",WakeCommands.normalize("hay open light","hey aitronics"))
        org.junit.Assert.assertEquals("open camera",WakeCommands.normalize("electronics open camera","hey aitronics"))
        org.junit.Assert.assertEquals("open camera",WakeCommands.afterWake("hey electronics open camera","hey aitronics"))
        org.junit.Assert.assertNull(WakeCommands.afterWake("open camera","hey aitronics"))
    }

    @Test fun directCommandsRequireAnEntireSupportedInstruction() {
        org.junit.Assert.assertEquals("open camera", WakeCommands.directCommand("Please open camera."))
        for (speech in listOf("do not open camera", "she said open camera", "send message", "open camera and post to Instagram", "read screen", "confirm send")) {
            org.junit.Assert.assertNull(speech, WakeCommands.directCommand(speech))
        }
    }

    @Test fun directListeningForwardsClearRequestsButFiltersNoise() {
        org.junit.Assert.assertEquals("what is the weather today", WakeCommands.ambientRequest("what is the weather today?"))
        org.junit.Assert.assertEquals("open camera and take a photo", WakeCommands.ambientRequest("open camera and take a photo"))
        for (speech in listOf("", "hey", "um", "123", "open camera" + " x".repeat(120))) {
            org.junit.Assert.assertNull(speech, WakeCommands.ambientRequest(speech))
        }
    }

    @Test fun directCameraFromHomeWithActionOnlyBubble() {
        val inst = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val app = inst.targetContext
        fun shell(line: String): String = android.os.ParcelFileDescriptor.AutoCloseInputStream(
            inst.uiAutomation.executeShellCommand(line)).bufferedReader().use { it.readText() }
        val manager = app.getSystemService(android.app.role.RoleManager::class.java)
        val role = android.app.role.RoleManager.ROLE_ASSISTANT
        val original = shell("settings get secure voice_interaction_service").trim().substringBefore('/')
        val directBefore = BackgroundWake.prefs(app).getBoolean("directCommands", false)
        try {
            shell("cmd role add-role-holder android.app.role.ASSISTANT " + app.packageName)
            ui.waitUntil(15000) { manager.isRoleHeld(role) && SystemAssistant.active != null }
            inst.uiAutomation.grantRuntimePermission(app.packageName, android.Manifest.permission.RECORD_AUDIO)
            inst.uiAutomation.grantRuntimePermission(app.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
            shell("appops set " + app.packageName + " SYSTEM_ALERT_WINDOW allow")
            ui.runOnIdle {
                NeonBubble.setDirect(app,true)
                BackgroundWake.enable(app,true)
                BackgroundWake.resumeIfEnabled(ui.activity)
            }
            ui.waitUntil(90000) { BackgroundWake.status == "Listening for direct commands" }
            shell("input keyevent KEYCODE_HOME")
            ui.waitUntil(10000) { BackgroundWake.foregroundCommand == null }
            org.junit.Assert.assertFalse(NeonBubble.overOtherApps)
            inst.runOnMainSync { BackgroundWake.finalTranscript("we should open camera tomorrow") }
            org.junit.Assert.assertFalse(NeonBubble.awake)
            val packages = app.packageManager.queryIntentActivities(android.content.Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),0)
                .map { it.activityInfo.packageName }.toSet()
            org.junit.Assert.assertTrue("Test image needs a camera handler",packages.isNotEmpty())
            inst.runOnMainSync { BackgroundWake.finalTranscript("open camera") }
            org.junit.Assert.assertTrue(NeonBubble.awake)
            try {
                ui.waitUntil(15000) {
                    val visible = inst.uiAutomation.rootInActiveWindow?.packageName?.toString()
                    visible in packages || shell("dumpsys activity activities").lineSequence()
                        .filter { it.contains("topResumedActivity=") || it.contains("mResumedActivity:") }
                        .any { line -> packages.any { pkg -> line.contains(" $pkg/") } }
                }
            } catch (e: Throwable) {
                val state = shell("dumpsys activity activities").lineSequence().filter { it.contains("ResumedActivity") }.take(4).toList()
                val launches = shell("logcat -d -t 1800 -s ActivityTaskManager").lineSequence()
                    .filter { it.contains("START") || it.contains("Background activity") }.toList().takeLast(8)
                throw AssertionError("Camera not reached. Candidates=$packages, resumed=$state, status=${BackgroundWake.status}, launches=$launches", e)
            }
            ui.waitUntil(8000) { !NeonBubble.awake && !NeonBubble.overOtherApps }
        } finally {
            inst.runOnMainSync { NeonBubble.setDirect(app,directBefore); BackgroundWake.enable(app,false); app.stopService(android.content.Intent(app, BackgroundWake::class.java)) }
            shell("input keyevent KEYCODE_BACK")
            if (original != app.packageName) {
                shell("cmd role remove-role-holder android.app.role.ASSISTANT " + app.packageName)
                if (original.matches(Regex("[a-zA-Z0-9_]+(?:[.][a-zA-Z0-9_]+)+")))
                    shell("cmd role add-role-holder android.app.role.ASSISTANT $original")
            }
        }
    }

    @Test fun wakeContinuesAfterHomeAndStopsOnRequest() {
        val inst = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val app = inst.targetContext
        val permissions = mutableListOf(android.Manifest.permission.RECORD_AUDIO)
        if (android.os.Build.VERSION.SDK_INT >= 33) permissions += android.Manifest.permission.POST_NOTIFICATIONS
        for (permission in permissions) inst.uiAutomation.grantRuntimePermission(app.packageName, permission)
        inst.uiAutomation.executeShellCommand("appops set " + app.packageName + " SYSTEM_ALERT_WINDOW allow").use {
            android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()
        }
        val service = android.content.Intent(app,BackgroundWake::class.java)
        try {
            BackgroundWake.enable(app,true)
            ui.activityRule.scenario.recreate()

            ui.waitUntil(90000) { BackgroundWake.running && BackgroundWake.status.startsWith("Listening for") }
            inst.uiAutomation.executeShellCommand("input keyevent KEYCODE_HOME").close()
            ui.waitUntil(10000) { BackgroundWake.foregroundCommand == null }
            ui.waitUntil(10000) { NeonBubble.overOtherApps }
            inst.runOnMainSync { NeonBubble.configure(app,true,false) }
            ui.waitUntil(5000) { !NeonBubble.overOtherApps }
            inst.runOnMainSync { BackgroundWake.finalTranscript("hey aitronics") }
            ui.waitUntil(5000) { NeonBubble.overOtherApps && NeonBubble.awake && NeonBubble.listening }
            inst.uiAutomation.executeShellCommand("screencap -p /data/local/tmp/aitronics-wake.png").use {
                android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()
            }
            inst.runOnMainSync { BackgroundWake.finalTranscript("battery level") }
            ui.waitUntil(5000) { NeonBubble.awake && !NeonBubble.listening && BackgroundWake.status.startsWith("Battery level:") }
            ui.waitUntil(8000) { !NeonBubble.overOtherApps }
            inst.runOnMainSync { NeonBubble.configure(app,true,true) }
            org.junit.Assert.assertTrue(BackgroundWake.running)
            val manager = app.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            org.junit.Assert.assertTrue(manager.activeNotifications.any { n -> n.notification.actions?.any { it.title == "Stop" } == true })
            manager.activeNotifications.first { it.notification.actions?.any { action -> action.title == "Stop" } == true }
                .notification.actions.first { it.title == "Stop" }.actionIntent.send()
            ui.waitUntil(10000) { !BackgroundWake.running && !BackgroundWake.enabled(app) }
            val reopen = requireNotNull(app.packageManager.getLaunchIntentForPackage(app.packageName))
            reopen.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            inst.uiAutomation.executeShellCommand("am start -W -n " + requireNotNull(reopen.component).flattenToShortString())
                .use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes() }
            ui.waitUntil(15000) { BackgroundWake.foregroundCommand != null }
            ui.runOnIdle { org.junit.Assert.assertFalse(BackgroundWake.running) }
        } finally { BackgroundWake.enable(app,false); app.stopService(service) }
        ui.waitUntil(10000) { !BackgroundWake.running }
    }

    @Test fun bundledSpeechModelRoutesAudio() {
        val inst = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val directory = java.nio.file.Files.createTempDirectory(inst.targetContext.cacheDir.toPath(), "voice-test").toFile()
        try {
            java.util.zip.ZipInputStream(inst.targetContext.assets.open("wake-en-015.zip")).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (!entry.isDirectory) {
                        val file = java.io.File(directory, entry.name).canonicalFile
                        require(file.path.startsWith(directory.canonicalPath + java.io.File.separator))
                        file.parentFile?.mkdirs()
                        file.outputStream().use { zip.copyTo(it) }
                    }
                }
            }
            val phrase = "hey aitronics"
            org.vosk.Model(java.io.File(directory, "vosk-model-small-en-us-0.15").path).use { model ->
                fun recognize(name: String): String {
                    val words = mutableListOf<String>()
                    org.vosk.Recognizer(model, 16000f).use { recognizer ->
                        java.util.zip.GZIPInputStream(inst.context.assets.open("voice/$name.clip")).use { input ->
                            val buffer = ByteArray(3200)
                            while (true) {
                                var count = 0
                                while (count < buffer.size) {
                                    val read = input.read(buffer, count, buffer.size - count)
                                    if (read < 0) break
                                    count += read
                                }
                                if (count == 0) break
                                if (recognizer.acceptWaveForm(buffer, count)) {
                                    words += org.json.JSONObject(recognizer.result).optString("text")
                                }
                            }
                        }
                        words += org.json.JSONObject(recognizer.finalResult).optString("text")
                    }
                    return words.filter(String::isNotBlank).joinToString(" ")
                }
                for (name in listOf("long-wake", "short-wake")) {
                    val heard = recognize(name)
                    org.junit.Assert.assertEquals("$name decoded as $heard", "", WakeCommands.afterWake(heard, phrase))
                }
                for ((name, expected) in mapOf("camera" to "open camera", "close" to "close camera", "battery" to "battery level")) {
                    val heard = recognize(name)
                    org.junit.Assert.assertEquals("$name decoded as $heard", expected, WakeCommands.normalizeSpeech(heard, phrase))
                }
                val directSpeech = recognize("direct-camera")
                org.junit.Assert.assertEquals("Bare camera instruction decoded as $directSpeech", "open camera", WakeCommands.directCommand(directSpeech))
                val photoSpeech = recognize("photo-plan")
                val photoWords = WakeCommands.normalizeSpeech(photoSpeech, phrase)
                org.junit.Assert.assertTrue("Photo workflow decoded as $photoSpeech", PhotoCommand.matches(photoWords))
                org.junit.Assert.assertNull(WakeCommands.afterWake(recognize("negative"), phrase))
            }
        } finally { directory.deleteRecursively() }
    }

    @Test fun openCameraReachesAnInstalledCameraOrExplainsItsAbsence() {
        val inst = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val camera = android.content.Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        val candidates = inst.targetContext.packageManager.queryIntentActivities(camera, 0)
            .map { it.activityInfo.packageName }.toSet()
        send("Hey AITRONICS open camera")
        if (candidates.isEmpty()) {
            waitForReply("No compatible application found")
            return
        }
        try {
            ui.waitUntil(15000) {
                inst.uiAutomation.rootInActiveWindow?.packageName?.toString() in candidates
            }
        } finally {
            inst.uiAutomation.executeShellCommand("input keyevent KEYCODE_BACK").use {
                android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()
            }
        }
    }

    @Test fun unavailableAppsAndDeniedAccessibilityHaveVisibleReplies() {
        send("open nonexistent aitronics test application")
        waitForReply("No installed app matched")
        send("close camera")
        waitForReply("Enable AITRONICS accessibility")
    }

    @Test fun shortWakeAndChatCommands() {
        org.junit.Assert.assertEquals("", WakeCommands.afterWake("hey", "hey aitronics"))
        org.junit.Assert.assertEquals("close camera", WakeCommands.afterWake("hey close camera", "hey aitronics"))
        org.junit.Assert.assertNull(WakeCommands.afterWake("they open camera", "hey aitronics"))
        org.junit.Assert.assertNull(WakeCommands.afterWake("hey", "hello computer"))
        org.junit.Assert.assertEquals("open Telegram", WakeCommands.normalize("open teligaram","hey aitronics"))
        org.junit.Assert.assertEquals("open WhatsApp", WakeCommands.normalize("open whatapp","hey aitronics"))
        for (q in listOf("close camera","scroll down","open chat with Sam","write message Good morning","read draft","send message","confirm send"))
            org.junit.Assert.assertTrue(ScreenCommands.handles(q))
        org.junit.Assert.assertFalse(ScreenCommands.handles("message 12345 saying Hi"))
        org.junit.Assert.assertEquals("scroll down in WhatsApp",WakeCommands.normalize("whatapp scroll dow","hey aitronics"))
        org.junit.Assert.assertTrue(ScreenCommands.followUp("close camera"))
        org.junit.Assert.assertFalse(ScreenCommands.followUp("confirm send"))
    }

    @Test fun bubbleDefaultsAndPersistentSwitch() {
        val app = ui.activity.applicationContext
        ui.runOnIdle {
            BackgroundWake.prefs(app).edit().remove("neonBubble").remove("pinNeonBubble").commit()
            NeonBubble.load(app)
        }
        ui.onNodeWithText("Settings").performClick()
        ui.onNodeWithContentDescription("Neon wake bubble").assertIsOn().performClick()
        ui.onNodeWithContentDescription("Keep bubble visible").assertDoesNotExist()
        ui.activityRule.scenario.recreate()
        ui.onNodeWithText("Settings").performClick()
        ui.onNodeWithContentDescription("Neon wake bubble").assertIsOff()
        ui.runOnIdle { NeonBubble.wake(); org.junit.Assert.assertFalse(NeonBubble.awake) }
        ui.onNodeWithContentDescription("Neon wake bubble").performClick()
        ui.onNodeWithContentDescription("Keep bubble visible").assertIsOn()
        ui.runOnIdle { NeonBubble.wake(); org.junit.Assert.assertTrue(NeonBubble.awake); NeonBubble.configure(app,false,true); NeonBubble.configure(app,true,true) }
    }

    @Test fun composerReservesSpaceForSend() {
        ui.onNodeWithText("Send").assertIsDisplayed().assertIsNotEnabled()
        ui.onNode(hasSetTextAction()).performTextInput("battery level")
        ui.onNodeWithText("Send").assertIsEnabled()
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        ui.onNodeWithText("Send",useUnmergedTree=true).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(layouts) }
        org.junit.Assert.assertEquals(1,layouts.single().lineCount)
    }

    @Test fun photoPlanAcceptsClosePronunciationsOnlyInOrder() {
        val text = WakeCommands.normalizeSpeech("hey aitronixs open camra clik photo uplode on insta", "hey aitronics")
        org.junit.Assert.assertTrue(PhotoCommand.matches(text))
        org.junit.Assert.assertTrue(PhotoCommand.matches("Open camera, click a photo and upload it on Insta"))
        org.junit.Assert.assertTrue(PhotoCommand.matches("take a picture then share it to Instagram"))
        for (unsafe in listOf("don't click a photo and post to insta", "open camera click photo don't upload on insta", "close camera click photo upload on insta", "upload photo then open camera", "click photo and post on Instagram without review", "open camera")) {
            org.junit.Assert.assertFalse(unsafe, PhotoCommand.matches(unsafe))
        }
        org.junit.Assert.assertFalse(SpokenMatch.near("mail", setOf("dial")))
    }

    @Test fun instagramHandoffGrantsOnlyReadAccessToTheReviewedPhoto() {
        val app = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val dir = java.io.File(app.cacheDir, "instagram-photos").apply { mkdirs() }
        val file = java.io.File.createTempFile("review", ".jpg", dir)
        try {
            val uri = androidx.core.content.FileProvider.getUriForFile(app, app.packageName + ".photos", file)
            val intent = PhotoActivity.instagramIntent(uri)
            org.junit.Assert.assertEquals("content", uri.scheme)
            org.junit.Assert.assertEquals("com.instagram.android", intent.`package`)
            org.junit.Assert.assertEquals(android.content.Intent.ACTION_SEND, intent.action)
            org.junit.Assert.assertEquals("image/jpeg", intent.type)
            org.junit.Assert.assertEquals(uri, intent.clipData?.getItemAt(0)?.uri)
            org.junit.Assert.assertEquals(uri, intent.getParcelableExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM))
            org.junit.Assert.assertEquals(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION, intent.flags)
        } finally { file.delete() }
    }

    @Test fun photoPlanCapturesPreviewsAndCancels() {
        val inst = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val target = inst.targetContext
        inst.uiAutomation.grantRuntimePermission(target.packageName, android.Manifest.permission.CAMERA)
        val dir = java.io.File(target.cacheDir, "instagram-photos")
        val before = dir.listFiles().orEmpty().map { it.name }.toSet()
        send("open camera click photo upload on insta")
        fun button(label: String) = inst.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(label)?.firstOrNull()
        ui.waitUntil(30000) { button("Continue to Instagram") != null }
        val captured = dir.listFiles().orEmpty().single { it.name !in before }
        org.junit.Assert.assertTrue(captured.length() > 0)
        val image = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(captured.path, image)
        org.junit.Assert.assertTrue(image.outWidth > 0 && image.outHeight > 0)
        button("Continue to Instagram")!!.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
        ui.waitUntil(5000) { button("Instagram is unavailable") != null }
        val cancel = inst.uiAutomation.rootInActiveWindow.findAccessibilityNodeInfosByText("Cancel")
            .single { it.isClickable && it.text?.toString().equals("Cancel", ignoreCase = true) }
        org.junit.Assert.assertTrue(cancel.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))
        ui.waitUntil(15000) { !captured.exists() }
        ui.waitUntil(15000) { ui.activityRule.scenario.state == androidx.lifecycle.Lifecycle.State.RESUMED }
        waitForReply("Photo workflow closed.")
    }

    @Test fun localContextEvictsOldTurnsAndPreservesTheCurrentQuestion() {
        val history = LocalConversation()
        for (i in 1..6) history.remember("question$i", "answer$i")
        val turns = history.snapshot()
        org.junit.Assert.assertEquals(4, turns.size)
        org.junit.Assert.assertEquals("question3", turns.first().first)
        val prompt = LocalConversation.prompt("next", turns) { it.length * 4 }!!
        org.junit.Assert.assertTrue(prompt.contains("answer6"))
        org.junit.Assert.assertFalse(prompt.contains("answer3"))
        org.junit.Assert.assertTrue(prompt.endsWith("User: next\nAssistant:"))
        org.junit.Assert.assertNull(LocalConversation.prompt("oversized", turns) { 321 })
        history.clear()
        org.junit.Assert.assertEquals("next", LocalConversation.prompt("next", history.snapshot()) { 2 })
    }

    @Test fun downloadedModelAnswersOriginalQuestion() {
        val inst = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        org.junit.Assume.assumeTrue(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("modelSmoke") == "true")
        val app=inst.targetContext
        try {
            send("What is the capital of France? Answer with the city name.")
            ui.onNodeWithText("Download & answer · 547 MB").performClick()
            ui.waitUntil(480000) { !LocalModel.downloading }
            org.junit.Assert.assertTrue(LocalModel.downloadMessage,LocalModel.installed(app))
            ui.waitUntil(180000) { ui.onAllNodesWithText("Paris",substring=true,ignoreCase=true).fetchSemanticsNodes().isNotEmpty() }
            ui.waitUntil(180000) { ui.onAllNodesWithText("Stop reply").fetchSemanticsNodes().isEmpty() }
            send("Explain how cities grow in detail.")
            ui.onNodeWithText("Stop reply").performClick()
            waitForReply("Reply stopped.")
            send("What is 12 times 9?")
            waitForReply("108")
        } finally {
            val done=java.util.concurrent.CountDownLatch(1)
            LocalModel.delete(app) { done.countDown() }
            done.await(30,java.util.concurrent.TimeUnit.SECONDS)
        }
    }

    @Test fun questionsReplyOrOfferModelOnFreshInstall() {
        send("What is 12 times 9?")
        waitForReply("108")
        send("Explain how a camera sensor works")
        waitForReply("one-time AI download")
        ui.onNodeWithText("Download & answer · 547 MB").assertIsDisplayed()
        send("who are you?")
        waitForReply("I’m AITRONICS")
        ui.onNodeWithText("Download & answer · 547 MB").assertDoesNotExist()
    }

    @Test fun privateCommandsStayOutOfSavedChat() {
        val prefs = ui.activity.getPreferences(android.content.Context.MODE_PRIVATE)
        val previous = prefs.all["saveHistory"] as? Boolean
        val originalHistory = prefs.getString("history", null)
        try {
            prefs.edit().putBoolean("saveHistory", true).commit()
            ui.activityRule.scenario.recreate()
            send("write message private draft specimen")
            waitForReply("Device command")
            val stored = prefs.getString("history", "").orEmpty()
            org.junit.Assert.assertTrue(stored.contains("Device command"))
            org.junit.Assert.assertFalse(stored.contains("private draft specimen"))
        } finally {
            val edit = prefs.edit().putString("history", originalHistory)
            if (previous == null) edit.remove("saveHistory") else edit.putBoolean("saveHistory", previous)
            edit.commit()
        }
    }

    @Test fun automaticRoutingHonorsOfflineAndMissingNetwork() {
        org.junit.Assert.assertTrue(ChatRouting.useLocal("Offline", true) { error("offline checked network") })
        org.junit.Assert.assertTrue(ChatRouting.useLocal("Auto", false) { error("keyless checked network") })
        org.junit.Assert.assertTrue(ChatRouting.useLocal("Auto", true) { false })
        org.junit.Assert.assertFalse(ChatRouting.useLocal("Auto", true) { true })
        org.junit.Assert.assertFalse(ChatRouting.useLocal("Online", true) { false })
    }

    @Test fun sensitivePreviewsAndAuthenticationLabelsAreExcluded() {
        for (value in listOf("Your OTP", "Code 482913", "Enter your passcode", "one-time password", "PIN")) {
            org.junit.Assert.assertTrue(value, PrivateContent.omitPreview(value))
        }
        org.junit.Assert.assertFalse(PrivateContent.omitPreview("Production shift starts at nine"))
    }

    @Test fun deviceChecksValidateTheWholePlan() {
        send("check my battery and then free storage")
        waitForReply("Free storage:")
        val app = ui.activity.applicationContext
        org.junit.Assert.assertTrue(DeviceReadings.answer(app, "battery then send message")!!.contains("No steps ran"))
        org.junit.Assert.assertTrue(DeviceReadings.answer(app, "battery then battery level")!!.contains("repeats"))
        org.junit.Assert.assertTrue(DeviceReadings.answer(app, "date then time then battery then storage then media volume then date")!!.contains("five"))
        org.junit.Assert.assertNull(DeviceReadings.answer(app, "write message bread and milk"))
    }

    @Test fun deviceCommandsWithoutCloudKey() {
        send("battery level")
        waitForReply("Battery level:")
        send("remind me tomorrow")
        waitForReply("water the plants")
    }
}
