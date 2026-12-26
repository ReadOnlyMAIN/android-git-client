package fr.readonlymain.gitclient.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import fr.readonlymain.gitclient.transfer.AndroidTransferHost
import fr.readonlymain.gitclient.transfer.TransferManager
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object TransferModule {
    @Provides
    @Singleton
    fun provideTransferManager(host: AndroidTransferHost) = TransferManager(host)
}
