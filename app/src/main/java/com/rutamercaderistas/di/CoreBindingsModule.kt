package com.rutamercaderistas.di

import com.rutamercaderistas.data.network.AndroidConnectivityObserver
import com.rutamercaderistas.data.network.ConnectivityObserver
import com.rutamercaderistas.data.rutero.AndroidRutaHoyNotifier
import com.rutamercaderistas.data.rutero.RutaHoyNotifier
import com.rutamercaderistas.util.AndroidStringProvider
import com.rutamercaderistas.util.StringProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CoreBindingsModule {

    @Binds
    @Singleton
    abstract fun bindStringProvider(impl: AndroidStringProvider): StringProvider

    @Binds
    @Singleton
    abstract fun bindConnectivityObserver(impl: AndroidConnectivityObserver): ConnectivityObserver

    @Binds
    @Singleton
    abstract fun bindRutaHoyNotifier(impl: AndroidRutaHoyNotifier): RutaHoyNotifier
}
