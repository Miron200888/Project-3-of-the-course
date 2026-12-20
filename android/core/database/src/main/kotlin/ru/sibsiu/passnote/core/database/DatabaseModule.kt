package ru.sibsiu.passnote.core.database

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import ru.sibsiu.passnote.core.crypto.Argon2Params
import ru.sibsiu.passnote.core.database.item.ItemRepository
import ru.sibsiu.passnote.core.database.item.RoomItemRepository
import ru.sibsiu.passnote.core.database.vault.DataStoreVaultKeyStorage
import ru.sibsiu.passnote.core.database.vault.OpenDatabaseProvider
import ru.sibsiu.passnote.core.database.vault.RoomVaultDatabase
import ru.sibsiu.passnote.core.database.vault.VaultClock
import ru.sibsiu.passnote.core.database.vault.VaultDatabase
import ru.sibsiu.passnote.core.database.vault.VaultKeyStorage

@Module
@InstallIn(SingletonComponent::class)
abstract class DatabaseModule {
    @Binds
    abstract fun bindVaultKeyStorage(storage: DataStoreVaultKeyStorage): VaultKeyStorage

    @Binds
    abstract fun bindVaultDatabase(database: RoomVaultDatabase): VaultDatabase

    @Binds
    abstract fun bindOpenDatabaseProvider(database: RoomVaultDatabase): OpenDatabaseProvider

    @Binds
    abstract fun bindItemRepository(repository: RoomItemRepository): ItemRepository

    companion object {
        @Provides
        fun provideVaultClock(): VaultClock = VaultClock { System.currentTimeMillis() }

        @Provides
        fun provideArgon2Params(): Argon2Params = Argon2Params.DEFAULT
    }
}
