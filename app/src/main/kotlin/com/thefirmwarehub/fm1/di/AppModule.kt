package com.thefirmwarehub.fm1.di

import android.content.Context
import com.thefirmwarehub.fm1.data.db.FirmwareHubDatabase
import com.thefirmwarehub.fm1.data.db.LibraryDao
import com.thefirmwarehub.fm1.data.download.FirmwareDownloadManager
import com.thefirmwarehub.fm1.data.firmware.FirmwareFileStore
import com.thefirmwarehub.fm1.data.firmware.FirmwareRepository
import com.thefirmwarehub.fm1.data.firmware.firmwareDir
import com.thefirmwarehub.fm1.data.market.CatalogAssetSource
import com.thefirmwarehub.fm1.data.market.CatalogRepository
import com.thefirmwarehub.fm1.data.market.MarketplaceClient
import com.thefirmwarehub.fm1.data.store.SettingsStore
import com.thefirmwarehub.fm1.domain.ShellComposer
import com.thefirmwarehub.fm1.hardware.FeluccaUpdater
import com.thefirmwarehub.fm1.hardware.FlashController
import com.thefirmwarehub.fm1.hardware.LiveSession
import com.thefirmwarehub.fm1.hardware.MidiTransport
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun json(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    @Provides
    fun ioDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): FirmwareHubDatabase =
        androidx.room.Room.databaseBuilder(context, FirmwareHubDatabase::class.java, "firmware-hub.db")
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun libraryDao(db: FirmwareHubDatabase): LibraryDao = db.libraryDao()

    @Provides
    @Singleton
    fun firmwareDirectory(@ApplicationContext context: Context): File = firmwareDir(context)

    @Provides
    @Singleton
    fun fileStore(dir: File): FirmwareFileStore = FirmwareFileStore(dir)

    @Provides
    @Singleton
    fun settingsStore(@ApplicationContext context: Context): SettingsStore = SettingsStore(context)

    @Provides
    @Singleton
    fun marketplaceClient(json: Json): MarketplaceClient = MarketplaceClient(json)

    @Provides
    @Singleton
    fun catalogAssets(@ApplicationContext context: Context, json: Json): CatalogAssetSource =
        CatalogAssetSource(context, json)

    @Provides
    @Singleton
    fun catalogRepository(
        assets: CatalogAssetSource,
        client: MarketplaceClient,
        settings: SettingsStore,
    ): CatalogRepository = CatalogRepository(assets, client, settings)

    @Provides
    @Singleton
    fun composer(assets: CatalogAssetSource): ShellComposer =
        ShellComposer(assets.engines().associateBy { it.id })

    @Provides
    @Singleton
    fun midiTransport(@ApplicationContext context: Context): MidiTransport = MidiTransport(context)

    @Provides
    @Singleton
    fun updater(transport: MidiTransport): FeluccaUpdater = FeluccaUpdater(transport)

    @Provides
    @Singleton
    fun flashController(
        updater: FeluccaUpdater,
        repository: FirmwareRepository,
        live: LiveSession,
    ): FlashController = FlashController(updater, repository, live)

    @Provides
    @Singleton
    fun downloadManager(@ApplicationContext context: Context): FirmwareDownloadManager =
        FirmwareDownloadManager(context)
}