package com.rutamercaderistas.util

import android.content.Context
import androidx.annotation.StringRes
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Resuelve textos de `strings.xml` sin que los ViewModels toquen un `Context`. */
interface StringProvider {
    fun get(@StringRes id: Int, vararg args: Any?): String
}

@Singleton
class AndroidStringProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) : StringProvider {
    override fun get(id: Int, vararg args: Any?): String =
        if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
}
