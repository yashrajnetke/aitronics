package com.aitronics.assistant

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

class PhotoActivity : ComponentActivity() {
    private lateinit var status: TextView
    private lateinit var frame: FrameLayout
    private lateinit var share: Button
    private lateinit var file: File
    private var provider: ProcessCameraProvider? = null
    private var failed = false
    private var started = false
    private var reviewed = false
    private var handedOff = false
    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable { if (!reviewed && !isFinishing) fail("Camera timed out. Cancel and try again.") }
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) camera() else fail("Camera permission is needed to take a photo.")
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val directory = File(cacheDir, "instagram-photos").apply { mkdirs() }
        directory.listFiles()?.filter { System.currentTimeMillis()-it.lastModified()>86400000 }?.forEach { it.delete() }
        val name = state?.getString("file") ?: UUID.randomUUID().toString()+".jpg"
        file = File(directory,name)
        handedOff = state?.getBoolean("handedOff") ?: false
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20,20,20,20) }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(body) { v, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            v.setPadding(20 + bars.left, 20 + bars.top, 20 + bars.right, 20 + bars.bottom)
            insets
        }
        status = TextView(this).apply { textSize=20f; text="Preparing camera…" }
        frame = FrameLayout(this)
        share = Button(this).apply {
            text="Continue to Instagram"; visibility=View.GONE
            setOnClickListener { sharePhoto() }
        }
        body.addView(status)
        body.addView(frame, LinearLayout.LayoutParams(-1,0,1f))
        body.addView(share)
        body.addView(Button(this).apply { text="Cancel"; setOnClickListener {
            failed = true
            handler.removeCallbacksAndMessages(null)
            provider?.unbindAll()
            file.delete()
            setResult(RESULT_CANCELED)
            finish()
        } })
        setContentView(body)
        when {
            handedOff -> finish()
            state?.getBoolean("reviewed")==true && file.length()>0 -> review()
            state?.getBoolean("started")==true -> fail("Capture was interrupted. Cancel and give the command again.")
            checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED -> camera()
            state==null -> permission.launch(Manifest.permission.CAMERA)
        }
    }

    private fun camera() {
        val view=PreviewView(this)
        frame.addView(view)
        status.text="Aim your camera. Taking a photo in two seconds…"
        val future=ProcessCameraProvider.getInstance(this)
        val main=ContextCompat.getMainExecutor(this)
        handler.postDelayed(timeout,20000)
        future.addListener({
            if (failed || isFinishing || isDestroyed) return@addListener
            runCatching {
                val cameraProvider=future.get()
                provider=cameraProvider
                val capture=ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                val preview=Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                val lens=if(cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                cameraProvider.bindToLifecycle(this,lens,preview,capture)
                view.previewStreamState.observe(this) { stream ->
                    if (stream==PreviewView.StreamState.STREAMING && !started && !failed) {
                        started=true
                        handler.postDelayed({
                            if (!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) || isFinishing) {
                                fail("Capture interrupted. Cancel and try again.")
                            } else capture.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(),main,
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                                        if (!failed && !isFinishing && !isDestroyed) review()
                                    }
                                    override fun onError(error: ImageCaptureException) { fail("Photo capture failed. Cancel and try again.") }
                                })
                        },2000)
                    }
                }
            }.onFailure { fail("Camera unavailable. Close other camera apps and try again.") }
        },main)
    }

    private fun fail(reason: String) {
        failed=true
        handler.removeCallbacksAndMessages(null)
        provider?.unbindAll()
        status.text=reason
    }
    private fun review() {
        handler.removeCallbacksAndMessages(null)
        provider?.unbindAll()
        val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
        BitmapFactory.decodeFile(file.path,bounds)
        if(bounds.outWidth<=0 || bounds.outHeight<=0) { fail("The camera returned an unreadable photo."); return }
        var sample=1
        while (maxOf(bounds.outWidth,bounds.outHeight)/sample>1280) sample*=2
        val bitmap = if (android.os.Build.VERSION.SDK_INT >= 28) {
            runCatching {
                android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(file)) { decoder, _, _ ->
                    decoder.setTargetSampleSize(sample)
                }
            }.getOrNull()
        } else BitmapFactory.decodeFile(file.path,BitmapFactory.Options().apply { inSampleSize=sample })
        if(bitmap==null) { fail("Could not preview the photo."); return }
        reviewed=true
        frame.removeAllViews()
        frame.addView(ImageView(this).apply { setImageBitmap(bitmap); contentDescription="Captured photo" })
        status.text="Review your photo before sharing."
        share.visibility=View.VISIBLE
    }
    private fun sharePhoto() {
        if (!reviewed || handedOff) return
        val uri=FileProvider.getUriForFile(this,"$packageName.photos",file)
        val intent=instagramIntent(uri)
        try {
            startActivity(intent)
            handedOff=true
            setResult(RESULT_OK)
            finish()
        } catch (_: android.content.ActivityNotFoundException) { status.text="Instagram is unavailable. Install it or cancel." }
        catch (_: SecurityException) { status.text="Android could not share this photo with Instagram." }
    }

    companion object {
        internal fun instagramIntent(uri: android.net.Uri): Intent =
            Intent(Intent.ACTION_SEND).setType("image/jpeg").setPackage("com.instagram.android")
                .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .apply { clipData=ClipData.newRawUri("Photo",uri) }
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString("file",file.name); out.putBoolean("reviewed",reviewed); out.putBoolean("started",started); out.putBoolean("handedOff",handedOff)
    }
    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (isFinishing && !handedOff) file.delete()
        super.onDestroy()
    }
}
