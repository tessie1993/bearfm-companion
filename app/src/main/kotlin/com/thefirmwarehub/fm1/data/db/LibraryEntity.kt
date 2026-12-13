package com.thefirmwarehub.fm1.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Where a stored firmware came from. */
enum class LibraryKind { MARKET, BUILD, IMPORT }

/**
 * One firmware in the local library: downloaded from the marketplace, produced
 * by the Workbench, or imported from a file the user picked.
 */
@Entity(tableName = "library")
data class LibraryEntryEntity(
    @PrimaryKey val id: String,
    /** Marketplace id, null for builds. */
    val firmwareId: String?,
    val name: String,
    val maker: String,
    val version: String,
    val license: String,
    val kind: String,
    val shellId: String?,
    val filePath: String,
    val sizeBytes: Long,
    /** The package identity ("FM-1_906") once the package is verified. */
    val packageProduct: String? = null,
    /** The recipe JSON for builds. */
    val recipeJson: String? = null,
    val installed: Boolean = false,
    val favorite: Boolean = false,
    val addedAt: Long,
)