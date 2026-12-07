package com.andes.bpo.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.andes.bpo.data.local.entity.UsuarioEntity
import com.andes.bpo.data.remote.RetrofitClient
import com.andes.bpo.utils.SesionUsuario
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

data class RegistroUiState(
    val rolSeleccionado: String = "ASEGURADO_NATURAL",
    val rut: String = "",
    val nombre: String = "",
    val apellido: String = "",
    val correo: String = "",
    val aseguradora: String = "",
    val region: String = "",
    val direccion: String = "",
    val equipoLiquidador: String = "VEHICULOS",
    val errores: Map<String, String> = emptyMap(),
    val errorGeneral: String? = null,
    val guardando: Boolean = false,
    val registrado: Boolean = false
)

class RegistroViewModel(
    application: Application
) : AndroidViewModel(application) {

    companion object {
        val ROLES_DISPONIBLES = listOf(
            "ASEGURADO_NATURAL" to "Asegurado (Persona Natural)",
            "ASEGURADO_EMPRESA" to "Asegurado (Empresa)",
            "ANALISTA" to "Analista (Moderador)",
            "LIQUIDADOR_EXTERNO" to "Liquidador"
        )

        val EQUIPOS_LIQUIDADOR = listOf("VEHICULOS", "HOGAR", "SALUD")

        val ASEGURADORAS = listOf(
            "HDI Seguros",
            "BCI Seguros",
            "Mapfre",
            "Seguros SURA",
            "Liberty Seguros",
            "Chilena Consolidada",
            "Consorcio",
            "MetLife",
            "Bupa Chile",
            "Banmédica",
            "Colmena"
        )

        val REGIONES_CHILE = listOf(
            "Arica y Parinacota",
            "Tarapacá",
            "Antofagasta",
            "Atacama",
            "Coquimbo",
            "Valparaíso",
            "Metropolitana de Santiago",
            "Libertador General Bernardo O'Higgins",
            "Maule",
            "Ñuble",
            "Biobío",
            "La Araucanía",
            "Los Ríos",
            "Los Lagos",
            "Aysén del General Carlos Ibáñez del Campo",
            "Magallanes y de la Antártica Chilena"
        )

        private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
        private val SOLO_LETRAS_REGEX = Regex("^[a-zA-ZáéíóúÁÉÍÓÚñÑüÜ\\s]+$")
    }

    private val _uiState = MutableStateFlow(RegistroUiState())
    val uiState = _uiState.asStateFlow()

    fun cambiarRol(nuevoRol: String) {
        _uiState.update {
            it.copy(
                rolSeleccionado = nuevoRol,
                errores = emptyMap(),
                errorGeneral = null
            )
        }
    }

    fun cambiarEquipoLiquidador(equipo: String) {
        _uiState.update {
            it.copy(
                equipoLiquidador = equipo,
                errores = it.errores - "equipo",
                errorGeneral = null
            )
        }
    }

    fun cambiarCampo(campo: String, valor: String) {
        _uiState.update { actual ->
            val erroresActualizados = actual.errores - campo
            val esEmpresa = actual.rolSeleccionado == "ASEGURADO_EMPRESA"

            when (campo) {
                "rut" -> actual.copy(
                    rut = limpiarRutSinFormato(valor),
                    errores = erroresActualizados,
                    errorGeneral = null
                )
                "nombre" -> {
                    if (!esEmpresa && valor.isNotEmpty() && !SOLO_LETRAS_REGEX.matches(valor)) {
                        return@update actual
                    }
                    actual.copy(nombre = valor, errores = erroresActualizados, errorGeneral = null)
                }
                "apellido" -> {
                    if (!esEmpresa && valor.isNotEmpty() && !SOLO_LETRAS_REGEX.matches(valor)) {
                        return@update actual
                    }
                    actual.copy(apellido = valor, errores = erroresActualizados, errorGeneral = null)
                }
                "correo" -> actual.copy(correo = valor.trim(), errores = erroresActualizados, errorGeneral = null)
                "aseguradora" -> actual.copy(aseguradora = valor, errores = erroresActualizados, errorGeneral = null)
                "region" -> actual.copy(region = valor, errores = erroresActualizados, errorGeneral = null)
                "direccion" -> actual.copy(direccion = valor, errores = erroresActualizados, errorGeneral = null)
                else -> actual
            }
        }
    }

    fun registrar() {
        val s = _uiState.value
        if (s.guardando) return

        val adminActual = SesionUsuario.obtenerSesion()
        if (adminActual?.rol != "ADMINISTRADOR") {
            _uiState.update { it.copy(errorGeneral = "Solo un administrador puede crear cuentas.") }
            return
        }

        val esAsegurado = s.rolSeleccionado.startsWith("ASEGURADO")
        val esEmpresa = s.rolSeleccionado == "ASEGURADO_EMPRESA"
        val esLiquidador = s.rolSeleccionado.startsWith("LIQUIDADOR")
        val nuevosErrores = mutableMapOf<String, String>()
        val rutSinFormato = limpiarRutSinFormato(s.rut)

        if (rutSinFormato.isBlank()) {
            nuevosErrores["rut"] = "Ingresa el RUT"
        } else if (!esRutValido(rutSinFormato)) {
            nuevosErrores["rut"] = "RUT inválido (ej: 12.345.678-K)"
        }

        val nombreLimpio = s.nombre.trim()
        if (nombreLimpio.length < 2) {
            nuevosErrores["nombre"] = if (esEmpresa) "Ingresa la razón social" else "Ingresa el nombre (mín. 2 letras)"
        } else if (!esEmpresa && !SOLO_LETRAS_REGEX.matches(nombreLimpio)) {
            nuevosErrores["nombre"] = "El nombre solo puede contener letras"
        }

        val apellidoLimpio = s.apellido.trim()
        if (apellidoLimpio.length < 2) {
            nuevosErrores["apellido"] = if (esEmpresa) "Ingresa el tipo de sociedad" else "Ingresa el apellido (mín. 2 letras)"
        } else if (!esEmpresa && !SOLO_LETRAS_REGEX.matches(apellidoLimpio)) {
            nuevosErrores["apellido"] = "El apellido solo puede contener letras"
        }

        if (s.correo.isBlank()) {
            nuevosErrores["correo"] = "Ingresa el correo electrónico"
        } else if (!EMAIL_REGEX.matches(s.correo.trim())) {
            nuevosErrores["correo"] = "Formato de correo inválido"
        }

        if (esAsegurado) {
            if (s.aseguradora.isBlank()) {
                nuevosErrores["aseguradora"] = "Selecciona una aseguradora"
            }
            if (s.region.isBlank()) {
                nuevosErrores["region"] = "Selecciona una región"
            }
        }

        if (esLiquidador && s.equipoLiquidador.isBlank()) {
            nuevosErrores["equipo"] = "Selecciona una especialidad"
        }

        if (nuevosErrores.isNotEmpty()) {
            _uiState.update { it.copy(errores = nuevosErrores, errorGeneral = null) }
            return
        }

        _uiState.update { it.copy(guardando = true, errorGeneral = null) }

        viewModelScope.launch {
            try {
                val correoLimpio = s.correo.trim().lowercase()
                val direccionCompleta = listOf(s.direccion.trim(), s.region.trim())
                    .filter { it.isNotBlank() }
                    .joinToString(", ")

                val idAreaLiquidador = when (s.equipoLiquidador) {
                    "VEHICULOS" -> 1
                    "HOGAR" -> 2
                    "SALUD" -> 3
                    else -> null
                }

                val payload = UsuarioEntity(
                    rut = rutSinFormato,
                    nombre = nombreLimpio,
                    apellido = apellidoLimpio,
                    correo = correoLimpio,
                    passwordHash = "",
                    passwordSalt = "",
                    rol = s.rolSeleccionado,
                    direccion = if (esAsegurado) direccionCompleta.ifBlank { null } else null,
                    aseguradora = if (esAsegurado) s.aseguradora else "Andes BPO",
                    equipo = if (esLiquidador) s.equipoLiquidador else null,
                    tipoLiquidador = if (esLiquidador) s.equipoLiquidador else null,
                    idArea = if (esLiquidador) idAreaLiquidador else null,
                    requiereCambioClave = true,
                    codigoRecuperacionHash = null
                )

                withContext(Dispatchers.IO) {
                    val response = RetrofitClient.api.crearUsuarioPorAdmin(payload)
                    if (!response.isSuccessful) {
                        val msg = RetrofitClient.extraerMensajeError(
                            response.errorBody()?.string(),
                            "No se pudo crear la cuenta en el servidor (${response.code()})"
                        )
                        throw Exception(msg)
                    }
                }

                _uiState.update {
                    it.copy(
                        guardando = false,
                        registrado = true,
                        errores = emptyMap(),
                        errorGeneral = null
                    )
                }
            } catch (e: IOException) {
                _uiState.update {
                    it.copy(
                        guardando = false,
                        errorGeneral = "Sin conexión con el servidor (10.0.2.2:8080)"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        guardando = false,
                        errorGeneral = e.message ?: "No se pudo crear la cuenta"
                    )
                }
            }
        }
    }

    fun reiniciarFormulario() {
        _uiState.value = RegistroUiState()
    }

    private fun limpiarRutSinFormato(rutInput: String): String {
        return rutInput
            .replace(Regex("[^0-9kK]"), "")
            .uppercase()
            .take(9)
    }

    private fun esRutValido(rutLimpio: String): Boolean {
        if (rutLimpio.length !in 7..9) return false

        val cuerpo = rutLimpio.dropLast(1)
        val dvIngresado = rutLimpio.last()

        if (!cuerpo.all { it.isDigit() }) return false
        if (dvIngresado !in '0'..'9' && dvIngresado != 'K') return false

        var suma = 0
        var multiplicador = 2
        for (i in cuerpo.length - 1 downTo 0) {
            suma += cuerpo[i].digitToInt() * multiplicador
            multiplicador = if (multiplicador == 7) 2 else multiplicador + 1
        }

        val resto = 11 - (suma % 11)
        val dvEsperado = when (resto) {
            11 -> '0'
            10 -> 'K'
            else -> resto.digitToChar()
        }

        return dvIngresado == dvEsperado
    }
}