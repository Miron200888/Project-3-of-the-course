package ru.sibsiu.passnote.core.crypto

import com.goterl.lazysodium.LazySodium
import com.goterl.lazysodium.LazySodiumAndroid
import com.goterl.lazysodium.SodiumAndroid
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object CryptoModule {
    @Provides
    @Singleton
    fun provideLazySodium(): LazySodium = LazySodiumAndroid(SodiumAndroid())

    @Provides
    @Singleton
    fun provideBip39(): Bip39 = Bip39.english()
}
