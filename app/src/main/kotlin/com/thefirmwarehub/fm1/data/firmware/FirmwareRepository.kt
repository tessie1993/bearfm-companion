package com.thefirmwarehub.fm1.data.firmware

import android.content.Context
import com.thefirmwarehub.fm1.data.db.LibraryDao
import com.thefirmwarehub.fm1.data.db.LibraryEntryEntity
import com.thefirmwarehub.fm1.data.db.LibraryKind
import com.thefirmwarehub.fm1.domain.model.BuildPackage
import com.thefirmwarehub.fm1.domain.model.Firmware
import com.thefirmwarehub.fm1.protocol.FwscPackage
import com.thefirmwarehub.fm1.protocol.FwscParser
import com.thefirmwarehub.fm1.protocol.PackageParseResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** A library entry, as the UI sees it. */
data class LibraryItem(
    val id: String,
    val firmwareId: String?,
    val name: String,
    val maker: String,
    val version: String,
    val license: String,
    val kind: LibraryKind,
    val shellId: String?,
    val file: File,
    val sizeBytes: Long,
    val packageProduct: String?,
    val recipeJson: String?,
    val installed: Boolean,
    val favorite: Boolean,
    val addedAt: Long,
)

/**
 * The local library: what is stored, where the packages live, and the verified
 * package identity once a package was parsed.
 */
@Singleton
class FirmwareRepository @Inject constructor(
    private val dao: LibraryDao,
    private val files: FirmwareFileStore,
) {

    val library: Flow<List<LibraryItem>> =
        dao.observeAll().map { list -> list.map { it.toItem() } }

    fun observeItem(id: String): Flow<LibraryItem?> =
        dao.observeById(id).map { it?.toItem() }

    suspend fun item(id: String): LibraryItem? = dao.byId(id)?.toItem()

    private fun LibraryEntryEntity.toItem() = LibraryItem(
        id = id,
        firmwareId = firmwareId,
        name = name,
        maker = maker,
        version = version,
        license = license,
        kind = runCatching { LibraryKind.valueOf(kind) }.getOrDefault(LibraryKind.IMPORT),
        shellId = shellId,
        file = File(filePath),
        sizeBytes = sizeBytes,
        packageProduct = packageProduct,
        recipeJson = recipeJson,
        installed = installed,
        favorite = favorite,
        addedAt = addedAt,
    )

    /** Stores a marketplace firmware after its download and adds it to the library. */
    suspend fun addDownloaded(fw: Firmware, downloaded: File): LibraryItem {
        val target = files.store(downloaded, safeName(fw.id, fw.version, "fwsc"))
        val entry = LibraryEntryEntity(
            id = "fw-${fw.id}",
            firmwareId = fw.id,
            name = fw.name,
            maker = fw.maker,
            version = fw.version,
            license = fw.license,
            kind = LibraryKind.MARKET.name,
            shellId = fw.shell,
            filePath = target.absolutePath,
            sizeBytes = target.length(),
            installed = false,
            favorite = false,
            addedAt = System.currentTimeMillis(),
        )
        dao.upsert(entry)
        verifyPackage(entry.id, target)
        return entry.toItem()
    }

    /** Adds a Workbench build: its recipe and the package the build produced. */
    suspend fun addBuild(pkg: BuildPackage, file: File): LibraryItem {
        val target = files.store(file, "${safeName("build", pkg.recipe.id, "")}${targetExt(file)}")
        val entry = LibraryEntryEntity(
            id = "build-${pkg.recipe.id}",
            firmwareId = null,
            name = pkg.recipe.name,
            maker = "Your builds",
            version = pkg.recipe.id.takeLast(8),
            license = "see shell",
            kind = LibraryKind.BUILD.name,
            shellId = pkg.recipe.shellId,
            filePath = target.absolutePath,
            sizeBytes = target.length(),
            recipeJson = pkg.recipeJson,
            installed = false,
            favorite = false,
            addedAt = System.currentTimeMillis(),
        )
        dao.upsert(entry)
        return entry.toItem()
    }

    /** Imports a package the user picked: parsed and verified, never flashed blindly. */
    suspend fun importFile(source: File): LibraryItem? {
        val pkg = FwscParser.parse(source.readBytes()) as? PackageParseResult.Success ?: return null
        val target = files.store(source, "${safeName("import", UUID.randomUUID().toString().take(8), "")}${targetExt(source)}")
        val entry = LibraryEntryEntity(
            id = "import-${UUID.randomUUID()}",
            firmwareId = null,
            name = pkg.pkg.product.substringBefore('_'),
            maker = "Imported",
            version = pkg.pkg.product.substringAfter('_', "?"),
            license = "see package",
            kind = LibraryKind.IMPORT.name,
            shellId = null,
            filePath = target.absolutePath,
            sizeBytes = target.length(),
            packageProduct = pkg.pkg.product,
            installed = false,
            favorite = false,
            addedAt = System.currentTimeMillis(),
        )
        dao.upsert(entry)
        return entry.toItem()
    }

    /** Parses a stored package and records its identity; null when it is not a package. */
    suspend fun verifyPackage(id: String, file: File): String? {
        val parsed = FwscParser.parse(file.readBytes())
        val product = (parsed as? PackageParseResult.Success)?.pkg?.product
        if (product != null) dao.setPackageProduct(id, product)
        return product
    }

    fun packageOf(item: LibraryItem): FwscPackage? =
        (FwscParser.parse(item.file.readBytes()) as? PackageParseResult.Success)?.pkg

    suspend fun remove(id: String) {
        dao.byId(id)?.let { File(it.filePath).delete() }
        dao.deleteById(id)
    }

    suspend fun setFavorite(id: String, favorite: Boolean) = dao.setFavorite(id, favorite)

    suspend fun markInstalled(id: String, installed: Boolean) = dao.setInstalled(id, installed)
}

/** Where stored packages live, under a name that is stable and safe. */
@Singleton
class FirmwareFileStore @Inject constructor(private val dir: File) {
    fun store(source: File, name: String): File {
        if (!dir.exists()) dir.mkdirs()
        val target = File(dir, name)
        if (source.absolutePath != target.absolutePath) source.copyTo(target, overwrite = true)
        return target
    }

    fun tempFile(name: String): File {
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "$name.download")
    }
}

fun safeName(id: String, version: String, ext: String): String {
    val base = (id + "-" + version).replace(Regex("[^A-Za-z0-9_.-]"), "_")
    val full = if (ext.isBlank()) base else "$base.$ext"
    return if (full.length <= 72) full else full.takeLast(72)
}

fun targetExt(file: File): String = file.extension.ifEmpty { "fwsc" }

/** Path of the firmware storage inside the app's private files. */
fun firmwareDir(context: Context): File = File(context.filesDir, "firmware")