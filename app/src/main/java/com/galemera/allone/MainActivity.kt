package com.galemera.allone

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var recentPhotos: LinearLayout
    private var imageCapture: ImageCapture? = null
    private lateinit var cameraExecutor: ExecutorService
    private var photos: List<Photo> = emptyList()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (hasCameraPermission()) startCamera()
        if (hasGalleryPermission()) loadPhotos()
        if (results[Manifest.permission.CAMERA] == false) {
            Toast.makeText(this, "L'autorisation caméra est nécessaire pour prendre une photo.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        previewView = findViewById(R.id.preview_view)
        recentPhotos = findViewById(R.id.recent_photos)
        cameraExecutor = Executors.newSingleThreadExecutor()

        findViewById<Button>(R.id.capture_button).setOnClickListener { takePhoto() }
        findViewById<Button>(R.id.gallery_button).setOnClickListener { showGallery() }

        val needed = requestedPermissions().filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isEmpty()) {
            startCamera()
            loadPhotos()
        } else {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    private fun requestedPermissions(): List<String> = buildList {
        add(Manifest.permission.CAMERA)
        when {
            Build.VERSION.SDK_INT >= 34 -> {
                add(Manifest.permission.READ_MEDIA_IMAGES)
                add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            }
            Build.VERSION.SDK_INT >= 33 -> add(Manifest.permission.READ_MEDIA_IMAGES)
            else -> add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    private fun hasCameraPermission() = ContextCompat.checkSelfPermission(
        this, Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED

    private fun hasGalleryPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= 33) {
            return ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_MEDIA_IMAGES
            ) == PackageManager.PERMISSION_GRANTED || (Build.VERSION.SDK_INT >= 34 &&
                ContextCompat.checkSelfPermission(
                    this, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                ) == PackageManager.PERMISSION_GRANTED)
        }
        return ContextCompat.checkSelfPermission(
            this, Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            try {
                val cameraProvider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageCapture
                )
            } catch (exception: Exception) {
                Toast.makeText(this, "Impossible de démarrer la caméra.", Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun takePhoto() {
        val capture = imageCapture
        if (capture == null) {
            Toast.makeText(this, "La caméra n'est pas encore prête.", Toast.LENGTH_SHORT).show()
            return
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.FRANCE).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "GALEMERA_$timestamp.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Galemera")
            }
        }
        val outputOptions = ImageCapture.OutputFileOptions.Builder(
            contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values
        ).build()

        capture.takePicture(outputOptions, ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    Toast.makeText(this@MainActivity, "Photo enregistrée dans la galerie.", Toast.LENGTH_SHORT).show()
                    loadPhotos()
                }

                override fun onError(exception: ImageCaptureException) {
                    Toast.makeText(this@MainActivity, "Échec de la prise de photo.", Toast.LENGTH_LONG).show()
                }
            })
    }

    private fun loadPhotos() {
        if (!hasGalleryPermission()) return
        val loaded = mutableListOf<Photo>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED
        )
        try {
            contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                while (cursor.moveToNext() && loaded.size < 100) {
                    val id = cursor.getLong(idColumn)
                    val name = cursor.getString(nameColumn) ?: "Photo"
                    loaded += Photo(
                        ContentUrisCompat.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id),
                        name
                    )
                }
            }
        } catch (_: SecurityException) {
            // Android may grant access only to a user-selected subset of images.
        }
        photos = loaded
        renderRecentPhotos()
    }

    private fun renderRecentPhotos() {
        recentPhotos.removeAllViews()
        photos.take(12).forEach { photo ->
            val thumbnail = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(64), dp(64)).apply {
                    marginEnd = dp(8)
                }
                scaleType = ImageView.ScaleType.CENTER_CROP
                contentDescription = photo.name
                setImageBitmap(decodeThumbnail(photo.uri, 160, 160))
                setOnClickListener { showPhoto(photo) }
            }
            recentPhotos.addView(thumbnail)
        }
    }

    private fun showGallery() {
        if (!hasGalleryPermission()) {
            Toast.makeText(this, "Autorisez l'accès aux photos pour afficher la galerie.", Toast.LENGTH_LONG).show()
            return
        }
        loadPhotos()
        if (photos.isEmpty()) {
            Toast.makeText(this, "Aucune photo pour le moment.", Toast.LENGTH_SHORT).show()
            return
        }

        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var row: LinearLayout? = null
        photos.forEachIndexed { index, photo ->
            if (index % 3 == 0) {
                row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                }
                content.addView(row)
            }
            val image = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, dp(112), 1f).apply {
                    setMargins(dp(4), dp(4), dp(4), dp(4))
                }
                scaleType = ImageView.ScaleType.CENTER_CROP
                contentDescription = photo.name
                setImageBitmap(decodeThumbnail(photo.uri, 240, 240))
                setOnClickListener { showPhoto(photo) }
            }
            row?.addView(image)
        }
        val scrollView = ScrollView(this).apply { addView(content) }
        AlertDialog.Builder(this)
            .setTitle("Galerie (${photos.size})")
            .setView(scrollView)
            .setPositiveButton("Fermer", null)
            .show()
    }

    private fun showPhoto(photo: Photo) {
        val image = ImageView(this).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(360))
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageURI(photo.uri)
        }
        AlertDialog.Builder(this)
            .setTitle(photo.name)
            .setView(image)
            .setPositiveButton("Fermer", null)
            .show()
    }

    private fun decodeThumbnail(uri: Uri, requestedWidth: Int, requestedHeight: Int): Bitmap? {
        return try {
            contentResolver.openInputStream(uri)?.use { input ->
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeStream(input, null, bounds)
                val sampleSize = generateSequence(1) { it * 2 }
                    .takeWhile { bounds.outWidth / it > requestedWidth && bounds.outHeight / it > requestedHeight }
                    .lastOrNull() ?: 1
                contentResolver.openInputStream(uri)?.use { secondInput ->
                    BitmapFactory.decodeStream(secondInput, null, BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                    })
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }

    private data class Photo(val uri: Uri, val name: String)
}

private object ContentUrisCompat {
    fun withAppendedId(baseUri: Uri, id: Long): Uri =
        android.content.ContentUris.withAppendedId(baseUri, id)
}
