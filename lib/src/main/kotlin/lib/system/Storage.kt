package lib.system

import android.app.Activity
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.UriPermission
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * Sistem pengelolaan penyimpanan terpadu berbasis Android API 24+ & SAF.
 *
 * Contoh singkat:
 * ```kotlin
 * val storage = Storage(activity)
 * storage.requestOpenFolder(Storage.REQ_OPEN_TREE)
 *
 * // Di Activity.onActivityResult:
 * val treeUri = storage.handleActivityResult(requestCode, resultCode, data)
 * val docDir = treeUri?.let { storage.documentFileFromTree(it) }
 * ```
 */
class Storage(private val kelas: Activity) {

    companion object {
        const val REQ_OPEN_DOCUMENT = 9101
        const val REQ_OPEN_TREE = 9102
        const val REQ_CREATE_DOCUMENT = 9103
    }

    enum class StorageKind {
        INTERNAL_APP,
        INTERNAL_SHARED,
        EXTERNAL_APP_SPECIFIC,
        REMOVABLE_SD_CARD,
        USB_OTG,
        PUBLIC_DIRECTORY
    }

    enum class AccessStatus {
        GRANTED_READ_WRITE,
        GRANTED_READ_ONLY,
        PATH_ONLY_NO_DIRECT_ACCESS,
        UNAVAILABLE
    }

    data class StorageVolumeInfo(
        val id: String,
        val label: String,
        val kind: StorageKind,
        val isPrimary: Boolean,
        val isRemovable: Boolean,
        val isEmulated: Boolean,
        val state: String,
        val pathHint: String?,
        val treeUri: Uri?,
        val accessStatus: AccessStatus
    )

    sealed class StorageResult<out T> {
        data class Success<T>(val data: T) : StorageResult<T>()
        data class Failure(val message: String, val cause: Throwable? = null) : StorageResult<Nothing>()

        fun getOrNull(): T? = (this as? Success)?.data
    }

    private val resolver: ContentResolver
        get() = kelas.contentResolver

    private val storageManager: StorageManager?
        get() = kelas.getSystemService(Context.STORAGE_SERVICE) as? StorageManager

    // -------------------------------------------------------------------------
    // 1. Kompatibilitas API lama (dipertahankan, tanpa crash)
    // -------------------------------------------------------------------------

    fun App(): String = kelas.filesDir.absolutePath

    fun InternalApp(): String =
        kelas.getExternalFilesDir(null)?.parentFile?.absolutePath ?: ""

    fun ExternalApp(): List<String> =
        kelas.getExternalFilesDirs(null)
            .filterNotNull()
            .mapNotNull { it.parentFile?.absolutePath }
            .distinct()

    fun External(): String? {
        @Suppress("DEPRECATION")
        return kelas.getExternalFilesDirs(null)
            .filterNotNull()
            .firstOrNull { Environment.isExternalStorageRemovable(it) }
            ?.parentFile?.absolutePath
    }

    @Suppress("DEPRECATION")
    fun Internal(): String = Environment.getExternalStorageDirectory().absolutePath

    fun NativeLibrary(): String = kelas.applicationInfo.nativeLibraryDir

    /**
     * Mengembalikan petunjuk path USB bila tersedia di volume storage;
     * untuk akses aktual selalu gunakan [hasUsbStorageDevice] dan SAF ([requestOpenFolder]).
     */
    fun Usb(): String? =
        getStorageVolumes()
            .firstOrNull { it.kind == StorageKind.USB_OTG }
            ?.pathHint

    @Suppress("DEPRECATION")
    fun Document(): String =
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS).absolutePath

    @Suppress("DEPRECATION")
    fun Download(): String =
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).absolutePath

    @Suppress("DEPRECATION")
    fun Music(): String =
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC).absolutePath

    @Suppress("DEPRECATION")
    fun Photos(): String =
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES).absolutePath

    @Suppress("DEPRECATION")
    fun Video(): String =
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES).absolutePath

    // -------------------------------------------------------------------------
    // 2. Deteksi Volume & USB OTG
    // -------------------------------------------------------------------------

    fun getStorageVolumes(): List<StorageVolumeInfo> {
        val result = mutableListOf<StorageVolumeInfo>()
        val persisted = persistedUriPermissions()

        // Internal app-private
        result += StorageVolumeInfo(
            id = "internal_app",
            label = "Internal App Storage",
            kind = StorageKind.INTERNAL_APP,
            isPrimary = true,
            isRemovable = false,
            isEmulated = false,
            state = Environment.MEDIA_MOUNTED,
            pathHint = kelas.filesDir.absolutePath,
            treeUri = null,
            accessStatus = AccessStatus.GRANTED_READ_WRITE
        )

        val sm = storageManager
        if (sm != null) {
            val volumes = runCatching { sm.storageVolumes }.getOrDefault(emptyList())
            volumes.forEachIndexed { idx, vol ->
                val desc = vol.getDescription(kelas) ?: "Storage ${idx + 1}"
                val state = vol.state
                val isPrimary = vol.isPrimary
                val isRemovable = vol.isRemovable
                val isEmulated = vol.isEmulated

                val matchedUri = findMatchingPersistedUri(persisted, desc, isPrimary)
                val kind = when {
                    isPrimary -> StorageKind.INTERNAL_SHARED
                    desc.contains("usb", ignoreCase = true) || desc.contains("otg", ignoreCase = true) ->
                        StorageKind.USB_OTG
                    isRemovable -> StorageKind.REMOVABLE_SD_CARD
                    else -> StorageKind.EXTERNAL_APP_SPECIFIC
                }

                val access = when {
                    state != Environment.MEDIA_MOUNTED -> AccessStatus.UNAVAILABLE
                    matchedUri != null -> resolveUriAccessStatus(matchedUri)
                    isPrimary && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> AccessStatus.GRANTED_READ_WRITE
                    else -> AccessStatus.PATH_ONLY_NO_DIRECT_ACCESS
                }

                val dirPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    vol.directory?.absolutePath
                } else {
                    kelas.getExternalFilesDirs(null).getOrNull(idx)?.parentFile?.absolutePath
                }

                result += StorageVolumeInfo(
                    id = "vol_${idx}_${desc.hashCode()}",
                    label = desc,
                    kind = kind,
                    isPrimary = isPrimary,
                    isRemovable = isRemovable,
                    isEmulated = isEmulated,
                    state = state,
                    pathHint = dirPath,
                    treeUri = matchedUri,
                    accessStatus = access
                )
            }
        }

        // External app-specific dirs tambahan
        kelas.getExternalFilesDirs(null).filterNotNull().forEachIndexed { idx, file ->
            val parent = file.parentFile?.absolutePath ?: return@forEachIndexed
            val alreadyListed = result.any { it.pathHint == parent }
            if (!alreadyListed) {
                @Suppress("DEPRECATION")
                val removable = Environment.isExternalStorageRemovable(file)
                val state = Environment.getExternalStorageState(file)
                result += StorageVolumeInfo(
                    id = "ext_app_$idx",
                    label = if (removable) "SD Card (${idx + 1})" else "External App (${idx + 1})",
                    kind = if (removable) StorageKind.REMOVABLE_SD_CARD else StorageKind.EXTERNAL_APP_SPECIFIC,
                    isPrimary = false,
                    isRemovable = removable,
                    isEmulated = false,
                    state = state,
                    pathHint = parent,
                    treeUri = null,
                    accessStatus = if (state == Environment.MEDIA_MOUNTED) {
                        AccessStatus.PATH_ONLY_NO_DIRECT_ACCESS
                    } else {
                        AccessStatus.UNAVAILABLE
                    }
                )
            }
        }

        return result
    }

    fun hasUsbStorageDevice(): Boolean {
        val usbManager = kelas.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return false
        val devices = runCatching { usbManager.deviceList.values }.getOrDefault(emptyList())
        return devices.any { device ->
            if (device.deviceClass == UsbConstants.USB_CLASS_MASS_STORAGE) return@any true
            for (i in 0 until device.interfaceCount) {
                val iface = device.getInterface(i)
                if (iface.interfaceClass == UsbConstants.USB_CLASS_MASS_STORAGE) return@any true
            }
            false
        }
    }

    fun getVolumeInfo(kind: StorageKind): StorageVolumeInfo? =
        getStorageVolumes().firstOrNull { it.kind == kind }

    fun getAccessStatus(uri: Uri?): AccessStatus {
        if (uri == null) return AccessStatus.UNAVAILABLE
        return resolveUriAccessStatus(uri)
    }

    // -------------------------------------------------------------------------
    // 3. Direktori Publik (MediaStore & SAF)
    // -------------------------------------------------------------------------

    fun publicCollectionUri(directory: String): Uri? = when (directory) {
        Environment.DIRECTORY_DOCUMENTS ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Files.getContentUri("external")
            }
        Environment.DIRECTORY_DOWNLOADS ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Files.getContentUri("external")
            }
        Environment.DIRECTORY_MUSIC ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }
        Environment.DIRECTORY_PICTURES ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
        Environment.DIRECTORY_MOVIES ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }
        else -> null
    }

    fun insertMediaEntry(
        directory: String,
        displayName: String,
        mimeType: String
    ): StorageResult<Uri> {
        val collection = publicCollectionUri(directory)
            ?: return StorageResult.Failure("Koleksi media tidak didukung: $directory")

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, directory)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }

        return try {
            val uri = resolver.insert(collection, values)
                ?: return StorageResult.Failure("Gagal membuat entri MediaStore")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val clearPending = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(uri, clearPending, null, null)
            }
            StorageResult.Success(uri)
        } catch (e: SecurityException) {
            StorageResult.Failure("Izin MediaStore ditolak", e)
        } catch (e: IOException) {
            StorageResult.Failure("Kesalahan I/O MediaStore", e)
        }
    }

    // -------------------------------------------------------------------------
    // 4. SAF Picker & Persistable URI Permission
    // -------------------------------------------------------------------------

    fun requestOpenFile(
        requestCode: Int = REQ_OPEN_DOCUMENT,
        mimeTypes: Array<String> = arrayOf("*/*"),
        allowMultiple: Boolean = false
    ) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mimeTypes.firstOrNull() ?: "*/*"
            if (mimeTypes.size > 1) {
                putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes)
            }
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, allowMultiple)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        kelas.startActivityForResult(intent, requestCode)
    }

    fun requestOpenFolder(
        requestCode: Int = REQ_OPEN_TREE,
        initialUri: Uri? = null,
        writeAccess: Boolean = true
    ) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            var flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            if (writeAccess) {
                flags = flags or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            }
            addFlags(flags)
            if (initialUri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri)
            }
        }
        kelas.startActivityForResult(intent, requestCode)
    }

    fun requestCreateDocument(
        requestCode: Int = REQ_CREATE_DOCUMENT,
        displayName: String,
        mimeType: String = "text/plain"
    ) {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mimeType
            putExtra(Intent.EXTRA_TITLE, displayName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        kelas.startActivityForResult(intent, requestCode)
    }

    fun handleActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
        takePersistable: Boolean = true
    ): Uri? {
        if (resultCode != Activity.RESULT_OK || data == null) return null
        val uri = data.data ?: return null

        if (takePersistable && (requestCode == REQ_OPEN_DOCUMENT || requestCode == REQ_OPEN_TREE || requestCode == REQ_CREATE_DOCUMENT)) {
            takePersistablePermission(uri, data.flags)
        }
        return uri
    }

    fun persistedUriPermissions(): List<UriPermission> =
        runCatching { resolver.persistedUriPermissions }.getOrDefault(emptyList())

    fun takePersistablePermission(uri: Uri, intentFlags: Int = 0): StorageResult<Unit> {
        val writeRequested = (intentFlags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION) != 0
        val mode = if (writeRequested) {
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        } else {
            Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
        return try {
            resolver.takePersistableUriPermission(uri, mode)
            StorageResult.Success(Unit)
        } catch (e: SecurityException) {
            // Fallback ke read-only bila write tidak diberikan
            return try {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                StorageResult.Success(Unit)
            } catch (ex: SecurityException) {
                StorageResult.Failure("Gagal mengambil persistable URI permission", ex)
            }
        }
    }

    fun releasePersistablePermission(uri: Uri): StorageResult<Unit> {
        val perm = persistedUriPermissions().firstOrNull { it.uri == uri } ?: return StorageResult.Success(Unit)
        var flags = 0
        if (perm.isReadPermission) flags = flags or Intent.FLAG_GRANT_READ_URI_PERMISSION
        if (perm.isWritePermission) flags = flags or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        if (flags == 0) return StorageResult.Success(Unit)

        return try {
            resolver.releasePersistableUriPermission(uri, flags)
            StorageResult.Success(Unit)
        } catch (e: SecurityException) {
            StorageResult.Failure("Gagal melepas persistable URI permission", e)
        }
    }

    fun hasReadPermission(uri: Uri): Boolean =
        persistedUriPermissions().any { it.uri == uri && it.isReadPermission }

    fun hasWritePermission(uri: Uri): Boolean =
        persistedUriPermissions().any { it.uri == uri && it.isWritePermission }

    // -------------------------------------------------------------------------
    // 5. Operasi DocumentFile & ContentResolver
    // -------------------------------------------------------------------------

    fun documentFileFromTree(treeUri: Uri): DocumentFile? =
        runCatching { DocumentFile.fromTreeUri(kelas, treeUri) }.getOrNull()

    fun documentFileFromSingle(singleUri: Uri): DocumentFile? =
        runCatching { DocumentFile.fromSingleUri(kelas, singleUri) }.getOrNull()

    fun openInputStream(uri: Uri): StorageResult<InputStream> = try {
        val stream = resolver.openInputStream(uri)
            ?: return StorageResult.Failure("Tidak dapat membuka input stream")
        StorageResult.Success(stream)
    } catch (e: SecurityException) {
        StorageResult.Failure("Akses baca ditolak", e)
    } catch (e: IOException) {
        StorageResult.Failure("Gagal membuka file untuk dibaca", e)
    }

    fun openOutputStream(uri: Uri, mode: String = "w"): StorageResult<OutputStream> = try {
        val stream = resolver.openOutputStream(uri, mode)
            ?: return StorageResult.Failure("Tidak dapat membuka output stream")
        StorageResult.Success(stream)
    } catch (e: SecurityException) {
        StorageResult.Failure("Akses tulis ditolak", e)
    } catch (e: IOException) {
        StorageResult.Failure("Gagal membuka file untuk ditulis", e)
    }

    fun readText(uri: Uri): StorageResult<String> = try {
        resolver.openInputStream(uri)?.use { input ->
            StorageResult.Success(input.bufferedReader().readText())
        } ?: StorageResult.Failure("Input stream kosong")
    } catch (e: SecurityException) {
        StorageResult.Failure("Izin baca ditolak", e)
    } catch (e: IOException) {
        StorageResult.Failure("Gagal membaca teks", e)
    }

    fun writeText(uri: Uri, content: String): StorageResult<Unit> = try {
        resolver.openOutputStream(uri, "wt")?.use { out ->
            out.bufferedWriter().use { it.write(content) }
            StorageResult.Success(Unit)
        } ?: StorageResult.Failure("Output stream kosong")
    } catch (e: SecurityException) {
        StorageResult.Failure("Izin tulis ditolak", e)
    } catch (e: IOException) {
        StorageResult.Failure("Gagal menulis teks", e)
    }

    fun createFile(parentTreeUri: Uri, mimeType: String, displayName: String): StorageResult<DocumentFile> {
        val parent = documentFileFromTree(parentTreeUri)
            ?: return StorageResult.Failure("Folder induk tidak valid")
        if (!parent.canWrite()) return StorageResult.Failure("Folder tidak memiliki izin tulis")
        val created = runCatching { parent.createFile(mimeType, displayName) }.getOrNull()
            ?: return StorageResult.Failure("Gagal membuat file")
        return StorageResult.Success(created)
    }

    fun createDirectory(parentTreeUri: Uri, displayName: String): StorageResult<DocumentFile> {
        val parent = documentFileFromTree(parentTreeUri)
            ?: return StorageResult.Failure("Folder induk tidak valid")
        if (!parent.canWrite()) return StorageResult.Failure("Folder tidak memiliki izin tulis")
        val created = runCatching { parent.createDirectory(displayName) }.getOrNull()
            ?: return StorageResult.Failure("Gagal membuat folder")
        return StorageResult.Success(created)
    }

    fun renameDocument(uri: Uri, newName: String): StorageResult<Uri> {
        val doc = documentFileFromSingle(uri) ?: documentFileFromTree(uri)
            ?: return StorageResult.Failure("Dokumen tidak ditemukan")
        val ok = runCatching { doc.renameTo(newName) }.getOrDefault(false)
        return if (ok) StorageResult.Success(doc.uri)
        else StorageResult.Failure("Provider tidak mengizinkan rename")
    }

    fun deleteDocument(uri: Uri): StorageResult<Boolean> {
        val doc = documentFileFromSingle(uri) ?: documentFileFromTree(uri)
            ?: return StorageResult.Failure("Dokumen tidak ditemukan")
        return try {
            val deleted = doc.delete()
            if (deleted) StorageResult.Success(true)
            else StorageResult.Failure("Gagal menghapus dokumen")
        } catch (e: SecurityException) {
            StorageResult.Failure("Izin hapus ditolak", e)
        }
    }

    fun moveDocument(
        sourceUri: Uri,
        sourceParentTreeUri: Uri,
        targetParentTreeUri: Uri
    ): StorageResult<Uri> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val moved = runCatching {
                DocumentsContract.moveDocument(resolver, sourceUri, sourceParentTreeUri, targetParentTreeUri)
            }.getOrNull()
            if (moved != null) return StorageResult.Success(moved)
        }

        // Fallback aman: salin via stream lalu hapus sumber jika berhasil
        val srcDoc = documentFileFromSingle(sourceUri)
            ?: return StorageResult.Failure("Dokumen sumber tidak valid")
        val dstParent = documentFileFromTree(targetParentTreeUri)
            ?: return StorageResult.Failure("Folder tujuan tidak valid")
        val name = srcDoc.name ?: "copied_file"
        val mime = srcDoc.type ?: "application/octet-stream"
        val dstDoc = dstParent.createFile(mime, name)
            ?: return StorageResult.Failure("Gagal membuat file tujuan")

        return try {
            resolver.openInputStream(sourceUri)?.use { input ->
                resolver.openOutputStream(dstDoc.uri, "wt")?.use { output ->
                    input.copyTo(output)
                } ?: return StorageResult.Failure("Gagal membuka output tujuan")
            } ?: return StorageResult.Failure("Gagal membuka input sumber")

            runCatching { srcDoc.delete() }
            StorageResult.Success(dstDoc.uri)
        } catch (e: SecurityException) {
            StorageResult.Failure("Izin memindahkan dokumen ditolak", e)
        } catch (e: IOException) {
            StorageResult.Failure("Kesalahan I/O saat memindahkan dokumen", e)
        }
    }

    // -------------------------------------------------------------------------
    // 6. Helper Internal
    // -------------------------------------------------------------------------

    private fun resolveUriAccessStatus(uri: Uri): AccessStatus {
        val perm = persistedUriPermissions().firstOrNull { it.uri == uri }
        return when {
            perm == null -> AccessStatus.UNAVAILABLE
            perm.isReadPermission && perm.isWritePermission -> AccessStatus.GRANTED_READ_WRITE
            perm.isReadPermission -> AccessStatus.GRANTED_READ_ONLY
            else -> AccessStatus.UNAVAILABLE
        }
    }

    private fun findMatchingPersistedUri(
        permissions: List<UriPermission>,
        label: String,
        isPrimary: Boolean
    ): Uri? {
        if (permissions.isEmpty()) return null
        val authority = permissions.firstOrNull { perm ->
            val decoded = Uri.decode(perm.uri.toString())
            if (isPrimary) decoded.contains("primary") else decoded.contains(label, ignoreCase = true)
        }
        return authority?.uri ?: permissions.firstOrNull()?.uri
    }

    fun fileFromPath(path: String): File = File(path)
}
