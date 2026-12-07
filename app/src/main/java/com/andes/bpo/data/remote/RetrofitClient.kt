package com.andes.bpo.data.remote

import com.andes.bpo.data.local.entity.UsuarioEntity
import com.google.gson.Gson
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {
    const val GATEWAY_URL = "https://ql7f1mqf-8080.brs.devtunnels.ms/"
    var jwtToken: String? = null
    var usuarioLogueado: UsuarioEntity? = null
    private val gson = Gson()

    private val client = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val builder = chain.request().newBuilder()
            jwtToken?.let { builder.addHeader("Authorization", "Bearer $it") }
            chain.proceed(builder.build())
        }
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.HEADERS
        })
        .build()

    val api: AndesApiService by lazy {
        Retrofit.Builder()
            .baseUrl(GATEWAY_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(AndesApiService::class.java)
    }

    fun urlCompleta(rutaRelativa: String?): String? {
        if (rutaRelativa.isNullOrBlank()) return null
        if (rutaRelativa.startsWith("http")) return rutaRelativa
        return GATEWAY_URL.trimEnd('/') + "/" + rutaRelativa.trimStart('/')
    }

    fun sanitizarUsuario(raw: UsuarioEntity): UsuarioEntity {
        return UsuarioEntity(
            idUsuario = raw.idUsuario,
            rut = raw.rut.orEmpty(),
            nombre = raw.nombre.orEmpty(),
            apellido = raw.apellido.orEmpty(),
            correo = raw.correo.orEmpty(),
            passwordHash = raw.passwordHash.orEmpty(),
            passwordSalt = raw.passwordSalt.orEmpty(),
            rol = raw.rol.orEmpty().ifBlank { "ASEGURADO_NATURAL" },
            direccion = raw.direccion,
            aseguradora = raw.aseguradora,
            equipo = raw.equipo,
            tipoLiquidador = raw.tipoLiquidador,
            idArea = raw.idArea,
            requiereCambioClave = raw.requiereCambioClave,
            codigoRecuperacionHash = raw.codigoRecuperacionHash
        )
    }

    fun extraerMensajeError(errorBody: String?, fallback: String): String {
        if (errorBody.isNullOrBlank()) return fallback
        return runCatching {
            gson.fromJson(errorBody, MensajeResponse::class.java)?.mensaje
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallback
    }
}