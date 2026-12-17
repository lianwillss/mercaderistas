package com.rutamercaderistas.di

import android.content.Context
import com.rutamercaderistas.data.jumbo.JumboAjustes
import com.rutamercaderistas.data.jumbo.JumboAvisos
import com.rutamercaderistas.data.jumbo.JumboOfertasStore
import com.rutamercaderistas.data.jumbo.NotificacionesJumbo
import com.rutamercaderistas.data.jumbo.PrefsJumboAjustes
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class JumboBindsModule {
    @Binds
    @Singleton
    abstract fun bindJumboAjustes(impl: PrefsJumboAjustes): JumboAjustes

    @Binds
    @Singleton
    abstract fun bindJumboAvisos(impl: NotificacionesJumbo): JumboAvisos
}

@Module
@InstallIn(SingletonComponent::class)
object JumboModule {
    @Provides
    @Singleton
    fun provideJumboOfertasStore(@ApplicationContext context: Context): JumboOfertasStore =
        JumboOfertasStore(archivo = File(context.filesDir, "jumbo-ofertas.json"))
}
