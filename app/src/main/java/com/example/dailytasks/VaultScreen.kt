package com.example.dailytasks

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.view.WindowManager
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class VaultCredential(
    val id: String,
    val service: String,
    val login: String,
    val password: String,
    val note: String
)

data class VaultPhotoMeta(
    val id: String,
    val fileName: String,
    val createdAt: Long,
    val folder: String = "Общие"
)

object VaultCryptoManager {
    private const val KEY_ALIAS = "DailyTasksPersonalVaultAesKey_v1"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingKey = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existingKey != null) return existingKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun encryptBytes(plainBytes: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plainBytes)
        return ByteArray(1 + iv.size + cipherText.size).apply {
            this[0] = iv.size.toByte()
            System.arraycopy(iv, 0, this, 1, iv.size)
            System.arraycopy(cipherText, 0, this, 1 + iv.size, cipherText.size)
        }
    }

    fun decryptBytes(encryptedBytes: ByteArray): ByteArray {
        if (encryptedBytes.size < 14) return ByteArray(0)
        val ivLength = encryptedBytes[0].toInt() and 0xFF
        val iv = encryptedBytes.copyOfRange(1, 1 + ivLength)
        val cipherText = encryptedBytes.copyOfRange(1 + ivLength, encryptedBytes.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(cipherText)
    }

    private fun getVaultDir(context: Context): File {
        return File(context.filesDir, "personal_vault_secure").apply { mkdirs() }
    }

    fun loadCredentials(context: Context): List<VaultCredential> {
        return try {
            val file = File(getVaultDir(context), "creds.enc")
            if (!file.exists()) return emptyList()
            val decrypted = decryptBytes(file.readBytes())
            val arr = JSONArray(String(decrypted, Charsets.UTF_8))
            val list = mutableListOf<VaultCredential>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(
                    VaultCredential(
                        id = obj.optString("id"),
                        service = obj.optString("service"),
                        login = obj.optString("login"),
                        password = obj.optString("password"),
                        note = obj.optString("note", "")
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCredentials(context: Context, items: List<VaultCredential>) {
        try {
            val arr = JSONArray()
            for (item in items) {
                arr.put(JSONObject().apply {
                    put("id", item.id)
                    put("service", item.service)
                    put("login", item.login)
                    put("password", item.password)
                    put("note", item.note)
                })
            }
            val encrypted = encryptBytes(arr.toString().toByteArray(Charsets.UTF_8))
            File(getVaultDir(context), "creds.enc").writeBytes(encrypted)
        } catch (_: Exception) {
        }
    }

    fun loadFolders(context: Context): List<String> {
        return try {
            val file = File(getVaultDir(context), "folders.enc")
            if (!file.exists()) return listOf("Общие")
            val decrypted = decryptBytes(file.readBytes())
            val arr = JSONArray(String(decrypted, Charsets.UTF_8))
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val name = arr.optString(i).trim()
                if (name.isNotEmpty() && name !in list) list.add(name)
            }
            if ("Общие" !in list) list.add(0, "Общие")
            list
        } catch (_: Exception) {
            listOf("Общие")
        }
    }

    fun saveFolders(context: Context, folders: List<String>) {
        try {
            val normalized = buildList {
                add("Общие")
                for (f in folders) {
                    val clean = f.trim()
                    if (clean.isNotEmpty() && clean != "Общие" && clean != "Все" && clean !in this) {
                        add(clean)
                    }
                }
            }
            val arr = JSONArray()
            normalized.forEach { arr.put(it) }
            val encrypted = encryptBytes(arr.toString().toByteArray(Charsets.UTF_8))
            File(getVaultDir(context), "folders.enc").writeBytes(encrypted)
        } catch (_: Exception) {
        }
    }

    fun loadPhotoList(context: Context): List<VaultPhotoMeta> {
        return try {
            val file = File(getVaultDir(context), "photos_index.enc")
            if (!file.exists()) return emptyList()
            val decrypted = decryptBytes(file.readBytes())
            val arr = JSONArray(String(decrypted, Charsets.UTF_8))
            val list = mutableListOf<VaultPhotoMeta>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val fName = obj.optString("fileName")
                if (File(getVaultDir(context), fName).exists()) {
                    list.add(
                        VaultPhotoMeta(
                            id = obj.optString("id"),
                            fileName = fName,
                            createdAt = obj.optLong("createdAt", 0L),
                            folder = obj.optString("folder", "Общие").ifBlank { "Общие" }
                        )
                    )
                }
            }
            list.sortedByDescending { it.createdAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun savePhotoIndex(context: Context, list: List<VaultPhotoMeta>) {
        try {
            val arr = JSONArray()
            for (p in list) {
                arr.put(JSONObject().apply {
                    put("id", p.id)
                    put("fileName", p.fileName)
                    put("createdAt", p.createdAt)
                    put("folder", p.folder)
                })
            }
            val encrypted = encryptBytes(arr.toString().toByteArray(Charsets.UTF_8))
            File(getVaultDir(context), "photos_index.enc").writeBytes(encrypted)
        } catch (_: Exception) {
        }
    }

    fun movePhotoToFolder(context: Context, photoId: String, targetFolder: String) {
        val cleanFolder = targetFolder.trim().ifBlank { "Общие" }
        val updated = loadPhotoList(context).map {
            if (it.id == photoId) it.copy(folder = cleanFolder) else it
        }
        savePhotoIndex(context, updated)
    }

    fun deleteFolderAndMovePhotos(context: Context, folderToDelete: String) {
        if (folderToDelete == "Общие" || folderToDelete == "Все") return
        val updatedPhotos = loadPhotoList(context).map {
            if (it.folder == folderToDelete) it.copy(folder = "Общие") else it
        }
        savePhotoIndex(context, updatedPhotos)
        val updatedFolders = loadFolders(context).filter { it != folderToDelete }
        saveFolders(context, updatedFolders)
    }

    fun addEncryptedPhotoFromBytes(
        context: Context,
        rawImageBytes: ByteArray,
        folder: String = "Общие"
    ): VaultPhotoMeta? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawImageBytes, 0, rawImageBytes.size, opts)
            var sample = 1
            while (opts.outWidth / sample > 1600 || opts.outHeight / sample > 1600) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeByteArray(rawImageBytes, 0, rawImageBytes.size, decodeOpts)
            val finalBytes = if (bmp != null) {
                val out = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
                bmp.recycle()
                out.toByteArray()
            } else {
                rawImageBytes
            }

            val id = UUID.randomUUID().toString()
            val fileName = "vimg_${System.currentTimeMillis()}_${id.take(6)}.enc"
            val encrypted = encryptBytes(finalBytes)
            File(getVaultDir(context), fileName).writeBytes(encrypted)
            val cleanFolder = if (folder.isBlank() || folder == "Все") "Общие" else folder
            val meta = VaultPhotoMeta(
                id = id,
                fileName = fileName,
                createdAt = System.currentTimeMillis(),
                folder = cleanFolder
            )
            val updated = listOf(meta) + loadPhotoList(context)
            savePhotoIndex(context, updated)
            meta
        } catch (_: Exception) {
            null
        }
    }

    fun addEncryptedPhotoFromUri(
        context: Context,
        uri: Uri,
        folder: String = "Общие"
    ): VaultPhotoMeta? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
            var sample = 1
            while (opts.outWidth / sample > 1600 || opts.outHeight / sample > 1600) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            }
            val finalBytes = if (bmp != null) {
                val out = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
                bmp.recycle()
                out.toByteArray()
            } else {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            }

            val id = UUID.randomUUID().toString()
            val fileName = "vimg_${System.currentTimeMillis()}_${id.take(6)}.enc"
            val encrypted = encryptBytes(finalBytes)
            File(getVaultDir(context), fileName).writeBytes(encrypted)
            val cleanFolder = if (folder.isBlank() || folder == "Все") "Общие" else folder
            val meta = VaultPhotoMeta(
                id = id,
                fileName = fileName,
                createdAt = System.currentTimeMillis(),
                folder = cleanFolder
            )
            val updated = listOf(meta) + loadPhotoList(context)
            savePhotoIndex(context, updated)
            meta
        } catch (_: Exception) {
            null
        }
    }

    fun decryptPhotoBitmap(context: Context, fileName: String): Bitmap? {
        return try {
            val file = File(getVaultDir(context), fileName)
            if (!file.exists()) return null
            val plainBytes = decryptBytes(file.readBytes())
            BitmapFactory.decodeByteArray(plainBytes, 0, plainBytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun rotateEncryptedPhoto90(context: Context, fileName: String): Boolean {
        return try {
            val file = File(getVaultDir(context), fileName)
            if (!file.exists()) return false
            val plainBytes = decryptBytes(file.readBytes())
            val bmp = BitmapFactory.decodeByteArray(plainBytes, 0, plainBytes.size) ?: return false
            val matrix = Matrix().apply { postRotate(90f) }
            val rotated = Bitmap.createBitmap(
                bmp, 0, 0, bmp.width, bmp.height, matrix, true
            )
            if (rotated !== bmp) {
                bmp.recycle()
            }
            val out = ByteArrayOutputStream()
            rotated.compress(Bitmap.CompressFormat.JPEG, 90, out)
            rotated.recycle()
            file.writeBytes(encryptBytes(out.toByteArray()))
            true
        } catch (_: Exception) {
            false
        }
    }

    fun exportPhotoToPublicGallery(
        context: Context,
        fileName: String,
        rotationDegrees: Float = 0f
    ): Boolean {
        return try {
            var bmp = decryptPhotoBitmap(context, fileName) ?: return false
            val normRot = ((rotationDegrees % 360f) + 360f) % 360f
            if (normRot != 0f) {
                val matrix = Matrix().apply { postRotate(normRot) }
                val rotated = Bitmap.createBitmap(
                    bmp, 0, 0, bmp.width, bmp.height, matrix, true
                )
                if (rotated !== bmp) {
                    bmp.recycle()
                    bmp = rotated
                }
            }
            val displayName = "Vault_${System.currentTimeMillis()}.jpg"
            val values = android.content.ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/DailyTasksVault")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                values
            ) ?: return false

            resolver.openOutputStream(uri)?.use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            bmp.recycle()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun deletePhoto(context: Context, photo: VaultPhotoMeta) {
        try {
            File(getVaultDir(context), photo.fileName).delete()
            val updated = loadPhotoList(context).filter { it.id != photo.id }
            savePhotoIndex(context, updated)
        } catch (_: Exception) {
        }
    }
}

fun authenticateForVault(
    activity: FragmentActivity?,
    onSuccess: () -> Unit,
    onError: (String) -> Unit
) {
    if (activity == null) {
        onError("Ошибка инициализации окна")
        return
    }
    val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.BIOMETRIC_WEAK or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL

    val biometricManager = BiometricManager.from(activity)
    if (biometricManager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
        onError("Включите отпечаток пальца или PIN-код блокировки экрана в настройках телефона")
        return
    }

    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                    errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                ) {
                    onError(errString.toString())
                }
            }
        }
    )

    val promptInfo = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Личный сейф")
        .setSubtitle("Подтвердите личность отпечатком пальца или PIN-кодом")
        .setAllowedAuthenticators(authenticators)
        .build()

    prompt.authenticate(promptInfo)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PersonalVaultScreen(
    isPickingMedia: Boolean,
    photosRefreshTrigger: Int,
    onTakePhotoClick: () -> Unit,
    onPickGalleryClick: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, isPickingMedia) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        val observer = LifecycleEventObserver { _, event ->
            val isRotating = (context as? Activity)?.isChangingConfigurations == true
            if (event == Lifecycle.Event.ON_STOP && !isPickingMedia && !isRotating) {
                onClose()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var vaultTab by remember { mutableIntStateOf(0) }
    var credentials by remember { mutableStateOf(VaultCryptoManager.loadCredentials(context)) }
    var folders by remember { mutableStateOf(VaultCryptoManager.loadFolders(context)) }
    var selectedFolder by remember { mutableStateOf("Все") }
    var isFolderDropdownExpanded by remember { mutableStateOf(false) }
    var photos by remember(photosRefreshTrigger) { mutableStateOf(VaultCryptoManager.loadPhotoList(context)) }

    var searchQuery by remember { mutableStateOf("") }
    var visiblePasswordIds by remember { mutableStateOf(emptySet<String>()) }
    var expandedCredIds by remember { mutableStateOf(emptySet<String>()) }
    var showAddCredDialog by remember { mutableStateOf(false) }
    var editingCred by remember { mutableStateOf<VaultCredential?>(null) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var folderToDelete by remember { mutableStateOf<String?>(null) }

    var fullscreenPhoto by remember { mutableStateOf<VaultPhotoMeta?>(null) }
    var showPhotoControls by remember(fullscreenPhoto != null) { mutableStateOf(true) }
    var photoRotation by remember(fullscreenPhoto?.id) { mutableStateOf(0f) }
    var photoScale by remember(fullscreenPhoto?.id) { mutableStateOf(1f) }
    var photoOffsetX by remember(fullscreenPhoto?.id) { mutableStateOf(0f) }
    var photoOffsetY by remember(fullscreenPhoto?.id) { mutableStateOf(0f) }
    var showMoveFolderDialog by remember { mutableStateOf(false) }
    var photoBitmapVersion by remember { mutableIntStateOf(0) }

    val isFullscreenActive = fullscreenPhoto != null
    DisposableEffect(isFullscreenActive, showPhotoControls) {
        val window = (context as? Activity)?.window
        val insetsController = window?.let {
            WindowCompat.getInsetsController(it, it.decorView)
        }
        if (isFullscreenActive && !showPhotoControls) {
            insetsController?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insetsController?.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val displayedPhotos = remember(photos, selectedFolder) {
        if (selectedFolder == "Все") photos
        else photos.filter { it.folder == selectedFolder }
    }

    fun copyWithAutoClear(label: String, secretText: String, isPassword: Boolean) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, secretText))
        Toast.makeText(
            context,
            if (isPassword) "Пароль скопирован (очистится через 30 сек.)" else "$label скопирован",
            Toast.LENGTH_SHORT
        ).show()
        if (isPassword) {
            MainScope().launch {
                delay(30_000L)
                val current = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
                if (current == secretText) {
                    clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                }
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Scaffold(
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Личный сейф", fontWeight = FontWeight.Bold)
                            }
                        },
                        actions = {
                            TextButton(onClick = onClose) {
                                Text("Закрыть", fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val tabs = listOf("Пароли (${credentials.size})", "Фотоальбом (${photos.size})")
                        tabs.forEachIndexed { idx, title ->
                            val selected = vaultTab == idx
                            Button(
                                onClick = { vaultTab = idx },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(title, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            if (vaultTab == 0) {
                val filtered = remember(credentials, searchQuery) {
                    if (searchQuery.isBlank()) credentials
                    else credentials.filter {
                        it.service.contains(searchQuery, ignoreCase = true) ||
                            it.login.contains(searchQuery, ignoreCase = true) ||
                            it.note.contains(searchQuery, ignoreCase = true)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = null)
                            },
                            placeholder = { Text("Поиск по названию...") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                editingCred = null
                                showAddCredDialog = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Добавить")
                        }
                    }

                    if (filtered.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Записей пока нет. Нажмите + чтобы добавить логин и пароль.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filtered, key = { it.id }) { item ->
                                val isExpanded = item.id in expandedCredIds
                                val isPassVisible = item.id in visiblePasswordIds

                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            if (isExpanded) {
                                                expandedCredIds = expandedCredIds - item.id
                                                visiblePasswordIds = visiblePasswordIds - item.id
                                            } else {
                                                expandedCredIds = expandedCredIds + item.id
                                            }
                                        },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (isExpanded) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        }
                                    ),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateContentSize()
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = item.service,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Icon(
                                                imageVector = if (isExpanded) {
                                                    Icons.Rounded.KeyboardArrowUp
                                                } else {
                                                    Icons.Rounded.KeyboardArrowDown
                                                },
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        if (isExpanded) {
                                            HorizontalDivider(
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                            )

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Логин: ${item.login}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedButton(
                                                    onClick = { copyWithAutoClear("Логин", item.login, false) },
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ContentCopy,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Копир.")
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Пароль: ${if (isPassVisible) item.password else "••••••••"}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    IconButton(onClick = {
                                                        visiblePasswordIds = if (isPassVisible) {
                                                            visiblePasswordIds - item.id
                                                        } else {
                                                            visiblePasswordIds + item.id
                                                        }
                                                    }) {
                                                        Icon(
                                                            imageVector = if (isPassVisible) {
                                                                Icons.Rounded.VisibilityOff
                                                            } else {
                                                                Icons.Rounded.Visibility
                                                            },
                                                            contentDescription = if (isPassVisible) "Скрыть" else "Показать"
                                                        )
                                                    }
                                                    Button(
                                                        onClick = { copyWithAutoClear("Пароль", item.password, true) },
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.ContentCopy,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text("Копир.")
                                                    }
                                                }
                                            }

                                            if (item.note.isNotBlank()) {
                                                Text(
                                                    text = "Заметка: ${item.note}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                TextButton(onClick = {
                                                    editingCred = item
                                                    showAddCredDialog = true
                                                }) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Edit,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Изм.")
                                                }
                                                TextButton(onClick = {
                                                    val updated = credentials.filter { it.id != item.id }
                                                    credentials = updated
                                                    expandedCredIds = expandedCredIds - item.id
                                                    visiblePasswordIds = visiblePasswordIds - item.id
                                                    VaultCryptoManager.saveCredentials(context, updated)
                                                }) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Delete,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Удал.", color = MaterialTheme.colorScheme.error)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            val selectedCount = if (selectedFolder == "Все") {
                                photos.size
                            } else {
                                photos.count { it.folder == selectedFolder }
                            }
                            OutlinedButton(
                                onClick = { isFolderDropdownExpanded = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.Folder,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "$selectedFolder ($selectedCount)",
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                    Icon(
                                        imageVector = if (isFolderDropdownExpanded) {
                                            Icons.Rounded.KeyboardArrowUp
                                        } else {
                                            Icons.Rounded.KeyboardArrowDown
                                        },
                                        contentDescription = null
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = isFolderDropdownExpanded,
                                onDismissRequest = { isFolderDropdownExpanded = false }
                            ) {
                                val allTabs = listOf("Все") + folders
                                allTabs.forEach { folderName ->
                                    val countInFolder = if (folderName == "Все") {
                                        photos.size
                                    } else {
                                        photos.count { it.folder == folderName }
                                    }
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "$folderName ($countInFolder)",
                                                fontWeight = if (selectedFolder == folderName) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        onClick = {
                                            selectedFolder = folderName
                                            isFolderDropdownExpanded = false
                                        }
                                    )
                                }
                                HorizontalDivider()
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.CreateNewFolder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    text = {
                                        Text(
                                            text = "Создать папку",
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    onClick = {
                                        isFolderDropdownExpanded = false
                                        showCreateFolderDialog = true
                                    }
                                )
                            }
                        }

                        if (selectedFolder != "Все" && selectedFolder != "Общие") {
                            OutlinedButton(
                                onClick = { folderToDelete = selectedFolder },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                )
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Удалить папку")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                MainActivity.pendingVaultTargetFolder = if (selectedFolder == "Все") "Общие" else selectedFolder
                                onTakePhotoClick()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoCamera,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Снять фото")
                        }
                        OutlinedButton(
                            onClick = {
                                MainActivity.pendingVaultTargetFolder = if (selectedFolder == "Все") "Общие" else selectedFolder
                                onPickGalleryClick()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Из галереи")
                        }
                    }

                    if (displayedPhotos.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "В этом разделе пока пусто.\nВсе фото шифруются AES-256 и не видны в общей галерее.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(displayedPhotos, key = { it.id }) { photo ->
                                var bmp by remember(photo.id, photoBitmapVersion) { mutableStateOf<Bitmap?>(null) }
                                LaunchedEffect(photo.id, photoBitmapVersion) {
                                    bmp = withContext(Dispatchers.IO) {
                                        VaultCryptoManager.decryptPhotoBitmap(context, photo.fileName)
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .height(110.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.DarkGray)
                                        .clickable {
                                            showPhotoControls = true
                                            fullscreenPhoto = photo
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp!!.asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fullscreenPhoto?.let { photo ->
        val currentPhotoIndex = displayedPhotos.indexOfFirst { it.id == photo.id }
        var fullBmp by remember(photo.id, photoBitmapVersion) { mutableStateOf<Bitmap?>(null) }
        LaunchedEffect(photo.id, photoBitmapVersion) {
            fullBmp = withContext(Dispatchers.IO) {
                VaultCryptoManager.decryptPhotoBitmap(context, photo.fileName)
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(photo.id) {
                        detectTapGestures(
                            onTap = {
                                if (showPhotoControls) {
                                    showPhotoControls = false
                                }
                            },
                            onDoubleTap = {
                                showPhotoControls = true
                            }
                        )
                    }
                    .pointerInput(photo.id, displayedPhotos.size) {
                        var totalHorizontalDrag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalHorizontalDrag = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                if (photoScale <= 1.05f) {
                                    totalHorizontalDrag += dragAmount
                                }
                            },
                            onDragEnd = {
                                if (photoScale <= 1.05f && displayedPhotos.size > 1) {
                                    val idx = displayedPhotos.indexOfFirst { it.id == photo.id }
                                    if (idx >= 0) {
                                        if (totalHorizontalDrag < -80f && idx < displayedPhotos.lastIndex) {
                                            fullscreenPhoto = displayedPhotos[idx + 1]
                                        } else if (totalHorizontalDrag > 80f && idx > 0) {
                                            fullscreenPhoto = displayedPhotos[idx - 1]
                                        }
                                    }
                                }
                            }
                        )
                    }
            ) {
                if (fullBmp != null) {
                    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                        photoScale = (photoScale * zoomChange).coerceIn(1f, 5f)
                        if (photoScale > 1.05f) {
                            photoOffsetX += panChange.x
                            photoOffsetY += panChange.y
                        } else {
                            photoOffsetX = 0f
                            photoOffsetY = 0f
                        }
                    }
                    Image(
                        bitmap = fullBmp!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = photoScale,
                                scaleY = photoScale,
                                translationX = photoOffsetX,
                                translationY = photoOffsetY,
                                rotationZ = photoRotation
                            )
                            .transformable(
                                state = transformState,
                                canPan = { photoScale > 1.05f }
                            )
                    )
                } else {
                    Text(
                        text = "Расшифровка...",
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                AnimatedVisibility(
                    visible = showPhotoControls,
                    enter = fadeIn() + slideInVertically { -it },
                    exit = fadeOut() + slideOutVertically { -it },
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val counterSuffix = if (currentPhotoIndex >= 0 && displayedPhotos.isNotEmpty()) {
                            " • ${currentPhotoIndex + 1} / ${displayedPhotos.size}"
                        } else {
                            ""
                        }
                        Text(
                            text = "Папка: ${photo.folder}$counterSuffix",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = { fullscreenPhoto = null }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Закрыть", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showPhotoControls,
                    enter = fadeIn() + slideInVertically { it },
                    exit = fadeOut() + slideOutVertically { it },
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.75f))
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    MainScope().launch {
                                        val rotatedOk = withContext(Dispatchers.IO) {
                                            VaultCryptoManager.rotateEncryptedPhoto90(context, photo.fileName)
                                        }
                                        if (rotatedOk) {
                                            photoRotation = 0f
                                            photoScale = 1f
                                            photoOffsetX = 0f
                                            photoOffsetY = 0f
                                            photoBitmapVersion++
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RotateRight,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Повернуть", maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    MainScope().launch {
                                        val saved = withContext(Dispatchers.IO) {
                                            VaultCryptoManager.exportPhotoToPublicGallery(
                                                context,
                                                photo.fileName,
                                                photoRotation
                                            )
                                        }
                                        Toast.makeText(
                                            context,
                                            if (saved) "Сохранено в общую галерею!" else "Ошибка сохранения в галерею",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SaveAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("В галерею", maxLines = 1)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showMoveFolderDialog = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("В папку...", maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    val nextPhotoAfterDelete = if (currentPhotoIndex >= 0 && displayedPhotos.size > 1) {
                                        if (currentPhotoIndex < displayedPhotos.lastIndex) {
                                            displayedPhotos[currentPhotoIndex + 1]
                                        } else {
                                            displayedPhotos[currentPhotoIndex - 1]
                                        }
                                    } else {
                                        null
                                    }
                                    VaultCryptoManager.deletePhoto(context, photo)
                                    photos = VaultCryptoManager.loadPhotoList(context)
                                    fullscreenPhoto = nextPhotoAfterDelete
                                    Toast.makeText(context, "Фото удалено из сейфа", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Удалить", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        if (showMoveFolderDialog) {
            AlertDialog(
                onDismissRequest = { showMoveFolderDialog = false },
                title = { Text("Переместить в раздел") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        folders.forEach { target ->
                            Button(
                                onClick = {
                                    VaultCryptoManager.movePhotoToFolder(context, photo.id, target)
                                    photos = VaultCryptoManager.loadPhotoList(context)
                                    fullscreenPhoto = photo.copy(folder = target)
                                    showMoveFolderDialog = false
                                    Toast.makeText(context, "Перемещено в «$target»", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(target)
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { showMoveFolderDialog = false }) {
                        Text("Отмена")
                    }
                }
            )
        }
    }

    if (showCreateFolderDialog) {
        var newFolderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text("Новый раздел (папка)") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Название раздела") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = newFolderName.trim()
                        if (clean.isEmpty() || clean == "Все") {
                            Toast.makeText(context, "Введите корректное название", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val updatedFolders = folders + clean
                        VaultCryptoManager.saveFolders(context, updatedFolders)
                        folders = VaultCryptoManager.loadFolders(context)
                        selectedFolder = clean
                        showCreateFolderDialog = false
                    }
                ) {
                    Text("Создать")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }

    folderToDelete?.let { delName ->
        AlertDialog(
            onDismissRequest = { folderToDelete = null },
            title = { Text("Удалить раздел «$delName»?") },
            text = { Text("Фотографии из этого раздела не удалятся, а перенесутся в папку «Общие».") },
            confirmButton = {
                Button(
                    onClick = {
                        VaultCryptoManager.deleteFolderAndMovePhotos(context, delName)
                        folders = VaultCryptoManager.loadFolders(context)
                        photos = VaultCryptoManager.loadPhotoList(context)
                        selectedFolder = "Общие"
                        folderToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Удалить")
                }
            },
            dismissButton = {
                TextButton(onClick = { folderToDelete = null }) {
                    Text("Отмена")
                }
            }
        )
    }

    val urisToDelete by MainActivity.pendingDeleteOriginalUrisState
    if (urisToDelete.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { MainActivity.pendingDeleteOriginalUrisState.value = emptyList() },
            title = { Text("Удалить оригиналы?") },
            text = {
                Text("Фото успешно зашифрованы в сейф (${urisToDelete.size} шт.). Удалить их оригиналы из общей галереи телефона?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targets = urisToDelete
                        MainActivity.pendingDeleteOriginalUrisState.value = emptyList()
                        val act = context as? MainActivity
                        if (act != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            try {
                                MainActivity.vaultIsPickingMediaState.value = true
                                val pi = MediaStore.createDeleteRequest(act.contentResolver, targets)
                                @Suppress("DEPRECATION")
                                act.startIntentSenderForResult(
                                    pi.intentSender,
                                    MainActivity.REQ_VAULT_DELETE_ORIGINALS,
                                    null, 0, 0, 0
                                )
                            } catch (_: Exception) {
                                MainActivity.vaultIsPickingMediaState.value = false
                                Toast.makeText(context, "Не удалось запросить удаление оригиналов", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            MainScope().launch(Dispatchers.IO) {
                                var deleted = 0
                                for (u in targets) {
                                    try {
                                        if (context.contentResolver.delete(u, null, null) > 0) deleted++
                                    } catch (_: Exception) {
                                    }
                                }
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(
                                        context,
                                        if (deleted > 0) "Оригиналы удалены: $deleted" else "Удалите оригиналы вручную в галерее",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Удалить оригиналы")
                }
            },
            dismissButton = {
                TextButton(onClick = { MainActivity.pendingDeleteOriginalUrisState.value = emptyList() }) {
                    Text("Оставить")
                }
            }
        )
    }

    if (showAddCredDialog) {
        var service by remember { mutableStateOf(editingCred?.service ?: "") }
        var login by remember { mutableStateOf(editingCred?.login ?: "") }
        var password by remember { mutableStateOf(editingCred?.password ?: "") }
        var note by remember { mutableStateOf(editingCred?.note ?: "") }

        AlertDialog(
            onDismissRequest = { showAddCredDialog = false },
            title = { Text(if (editingCred == null) "Новая запись в сейф" else "Редактировать запись") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = service,
                        onValueChange = { service = it },
                        label = { Text("Сервис / Сайт") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = login,
                        onValueChange = { login = it },
                        label = { Text("Логин / Телефон / Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Пароль") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Заметка (необязательно)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (service.isBlank() || login.isBlank() || password.isBlank()) {
                            Toast.makeText(context, "Заполните сервис, логин и пароль", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val updatedList = if (editingCred == null) {
                            listOf(
                                VaultCredential(
                                    id = UUID.randomUUID().toString(),
                                    service = service.trim(),
                                    login = login.trim(),
                                    password = password.trim(),
                                    note = note.trim()
                                )
                            ) + credentials
                        } else {
                            credentials.map {
                                if (it.id == editingCred!!.id) {
                                    it.copy(
                                        service = service.trim(),
                                        login = login.trim(),
                                        password = password.trim(),
                                        note = note.trim()
                                    )
                                } else it
                            }
                        }
                        credentials = updatedList
                        VaultCryptoManager.saveCredentials(context, updatedList)
                        showAddCredDialog = false
                    }
                ) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddCredDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}
