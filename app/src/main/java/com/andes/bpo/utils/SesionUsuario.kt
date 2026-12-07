package com.andes.bpo.utils

import android.content.Context
import android.content.SharedPreferences
import com.andes.bpo.data.local.entity.UsuarioEntity
import com.andes.bpo.data.remote.RetrofitClient
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class SesionActiva(
    val idUsuario: Int,
    val rut: String,
    val nombre: String,
    val apellido: String,
    val rol: String,
    val equipo: String? = null,
    val tipoLiquidador: String? = null,
    val requiereCambioClave: Boolean = false
)

object SesionUsuario {

    private const val PREFS_NAME = "andes_bpo_sesion"
    private const val KEY_SESION = "sesion_activa"
    private const val KEY_TOKEN = "jwt_token"
    private const val KEY_USUARIO = "usuario_entidad"

    private var prefs: SharedPreferences? = null
    private val gson = Gson()

    private val _usuarioActual = MutableStateFlow<SesionActiva?>(null)
    val usuarioActual = _usuarioActual.asStateFlow()

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            restaurarSesion()
        }
    }

    private fun restaurarSesion() {
        val p = prefs ?: return
        p.getString(KEY_SESION, null)?.let { json ->
            runCatching {
                _usuarioActual.value = gson.fromJson(json, SesionActiva::class.java)
            }
        }
        p.getString(KEY_TOKEN, null)?.let { RetrofitClient.jwtToken = it }
        p.getString(KEY_USUARIO, null)?.let { json ->
            runCatching {
                RetrofitClient.usuarioLogueado = gson.fromJson(json, UsuarioEntity::class.java)
            }
        }
    }

    fun iniciarSesion(usuario: UsuarioEntity) {
        val sesion = SesionActiva(
            idUsuario = usuario.idUsuario,
            rut = usuario.rut,
            nombre = usuario.nombre,
            apellido = usuario.apellido,
            rol = usuario.rol.trim().uppercase(Locale.ROOT),
            equipo = usuario.equipo,
            tipoLiquidador = usuario.tipoLiquidador,
            requiereCambioClave = usuario.requiereCambioClave
        )
        _usuarioActual.value = sesion
        RetrofitClient.usuarioLogueado = usuario

        prefs?.edit()
            ?.putString(KEY_SESION, gson.toJson(sesion))
            ?.putString(KEY_USUARIO, gson.toJson(usuario))
            ?.putString(KEY_TOKEN, RetrofitClient.jwtToken)
            ?.apply()
    }

    fun marcarClaveCambiada() {
        val actualizada = _usuarioActual.value?.copy(requiereCambioClave = false) ?: return
        _usuarioActual.value = actualizada
        prefs?.edit()?.putString(KEY_SESION, gson.toJson(actualizada))?.apply()
    }

    fun obtenerSesion(): SesionActiva? {
        if (_usuarioActual.value == null) restaurarSesion()
        return _usuarioActual.value
    }

    fun cerrarSesion() {
        _usuarioActual.value = null
        RetrofitClient.jwtToken = null
        RetrofitClient.usuarioLogueado = null
        prefs?.edit()?.clear()?.apply()
    }
}