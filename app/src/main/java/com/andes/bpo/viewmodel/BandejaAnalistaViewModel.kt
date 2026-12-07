package com.andes.bpo.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.andes.bpo.data.local.AppDatabase
import com.andes.bpo.data.local.entity.AreaEntity
import com.andes.bpo.data.local.entity.AvisoEntity
import com.andes.bpo.data.local.entity.DocumentoEntity
import com.andes.bpo.data.local.entity.SiniestroEntity
import com.andes.bpo.data.local.entity.UsuarioEntity
import com.andes.bpo.data.remote.AsignarLiquidadorRequest
import com.andes.bpo.data.remote.RetrofitClient
import com.andes.bpo.data.remote.SiniestroRemoteDto
import com.andes.bpo.utils.SesionUsuario
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BandejaAnalistaUiState(
    val cargando: Boolean = true,
    val nombreUsuario: String = "",
    val todosLosCasos: List<SiniestroEntity> = emptyList(),
    val todosLosUsuarios: List<UsuarioEntity> = emptyList(),
    val areasCatalogo: List<AreaEntity> = emptyList(),
    val avisosAnalista: List<AvisoEntity> = emptyList(),
    val documentosCasoSeleccionado: List<DocumentoEntity> = emptyList(),
    val liquidadores: List<UsuarioEntity> = emptyList(),
    val idCasoSeleccionado: Int? = null,
    val equipoSeleccionado: String = "",
    val cargandoLiquidadores: Boolean = false,
    val asignando: Boolean = false,
    val mensaje: String? = null,
    val error: String? = null,
    val errorAsignacion: String? = null
)

class BandejaAnalistaViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application, viewModelScope)
    private val siniestroDao = db.siniestroDao()
    private val usuarioDao = db.usuarioDao()
    private val areaDao = db.areaDao()

    private val _uiState = MutableStateFlow(BandejaAnalistaUiState())
    val uiState = _uiState.asStateFlow()

    private var cargaJob: Job? = null
    private var liquidadoresJob: Job? = null

    private fun esOperadorAutorizado(rol: String?): Boolean {
        val normalizado = rol?.trim()?.uppercase(Locale.ROOT).orEmpty()
        return normalizado.startsWith("ANALISTA") || normalizado.startsWith("ADMIN")
    }

    private fun mapearEstadoRemoto(estado: String?): String {
        return when (estado?.uppercase(Locale.ROOT)) {
            "INGRESADO", "RECIBIDO" -> "Recibido"
            "ASIGNADO", "EN_EVALUACION" -> "En evaluación"
            "EN_LIQUIDACION", "EN_PROCESO" -> "En liquidación"
            "CERRADO", "LIQUIDADO" -> "Cerrado"
            else -> estado ?: "Recibido"
        }
    }

    private fun mapearSiniestroRemoto(
        dto: SiniestroRemoteDto,
        usuarios: List<UsuarioEntity>
    ): SiniestroEntity {
        val asegurado = usuarios.firstOrNull { it.rut == dto.rutAsegurado }
        val liquidador = usuarios.firstOrNull { it.rut == dto.rutLiquidadorAsignado }
        val areaNombre = when (dto.idArea) {
            1 -> "Vehículos"
            2 -> "Hogar e Incendio"
            3 -> "Salud y Vida"
            else -> "General"
        }
        val nombreLiquidador = liquidador?.let {
            val primerNombre = it.nombre.trim().substringBefore(" ")
            val inicial = it.apellido.trim().firstOrNull()?.let { c -> "$c." }.orEmpty()
            "$primerNombre $inicial".trim()
        }

        return SiniestroEntity(
            idSiniestro = dto.idSiniestro?.toInt() ?: 0,
            numero = dto.numeroSiniestro,
            idAsegurado = asegurado?.idUsuario ?: 0,
            companiaNombre = asegurado?.aseguradora ?: "Andes BPO",
            numeroPoliza = dto.polizaNumero,
            tipoSiniestroNombre = areaNombre,
            modeloVehiculo = "",
            fechaOcurrencia = dto.fechaOcurrencia ?: "",
            fechaReporte = dto.fechaDenuncio?.take(10) ?: "",
            comunaNombre = asegurado?.direccion ?: "Santiago",
            descripcion = dto.descripcion,
            etapaNombre = mapearEstadoRemoto(dto.estado),
            liquidadorNombre = nombreLiquidador,
            proximoPasoTexto = if (liquidador != null) {
                "En revisión por $nombreLiquidador"
            } else {
                "Pendiente de asignación a liquidador"
            },
            idLiquidador = liquidador?.idUsuario,
            idArea = dto.idArea
        )
    }

    private suspend fun sincronizarDesdeBackend(rutAnalista: String, idAnalistaLocal: Int) {
        withContext(Dispatchers.IO) {
            runCatching {
                val respUsuarios = RetrofitClient.api.listarUsuarios()
                val usuariosRemotos = if (respUsuarios.isSuccessful) {
                    respUsuarios.body()?.map { RetrofitClient.sanitizarUsuario(it) }.orEmpty()
                } else {
                    emptyList()
                }

                if (usuariosRemotos.isNotEmpty()) {
                    val rutsRemotos = usuariosRemotos.map { it.rut }.toSet()
                    usuarioDao.obtenerTodosLosUsuarios().first()
                        .filter { it.rut !in rutsRemotos }
                        .forEach { usuarioDao.eliminarUsuarioPorId(it.idUsuario) }

                    usuarioDao.guardarUsuariosRemotos(usuariosRemotos)
                    _uiState.update { it.copy(todosLosUsuarios = usuariosRemotos) }
                }

                val baseUsuarios = usuariosRemotos.ifEmpty {
                    usuarioDao.obtenerTodosLosUsuarios().first()
                }

                val respSiniestros = RetrofitClient.api.listarSiniestros()
                if (respSiniestros.isSuccessful) {
                    siniestroDao.limpiarSiniestrosSeed()
                    val listaRemota = respSiniestros.body().orEmpty()
                    val mapeados = listaRemota.map { mapearSiniestroRemoto(it, baseUsuarios) }
                    if (mapeados.isNotEmpty()) {
                        siniestroDao.insertSiniestrosIniciales(mapeados)
                    }
                }

                val respAvisos = RetrofitClient.api.listarNotificacionesUsuario(rutAnalista)
                if (respAvisos.isSuccessful) {
                    respAvisos.body().orEmpty().forEach { notif ->
                        siniestroDao.insertAviso(
                            AvisoEntity(
                                idAviso = notif.idNotificacion?.toInt() ?: 0,
                                fechaHora = notif.fechaCreacion?.replace("T", " ")?.take(16) ?: "",
                                mensaje = notif.mensaje,
                                leido = notif.leida,
                                idUsuario = idAnalistaLocal,
                                requiereAccion = !notif.leida,
                                estadoAviso = if (notif.leida) "LEIDO" else "PENDIENTE"
                            )
                        )
                    }
                }
            }
        }
    }

    fun cargarCasos() {
        cargaJob?.cancel()

        cargaJob = viewModelScope.launch {
            val usuario = SesionUsuario.obtenerSesion()
            if (!esOperadorAutorizado(usuario?.rol)) {
                _uiState.update {
                    it.copy(cargando = false, error = "No tienes permiso para acceder a esta vista")
                }
                return@launch
            }

            val sesion = usuario!!
            _uiState.update {
                it.copy(nombreUsuario = "${sesion.nombre} ${sesion.apellido}".trim())
            }

            launch {
                sincronizarDesdeBackend(sesion.rut, sesion.idUsuario)
            }

            launch {
                usuarioDao.obtenerTodosLosUsuarios().collectLatest { listaUsers ->
                    if (listaUsers.isNotEmpty()) {
                        _uiState.update { it.copy(todosLosUsuarios = listaUsers) }
                    }
                }
            }
            launch {
                areaDao.obtenerAreas().collectLatest { listaAreas ->
                    _uiState.update { it.copy(areasCatalogo = listaAreas) }
                }
            }
            launch {
                siniestroDao.getAvisosPorUsuario(sesion.idUsuario).collectLatest { avisos ->
                    _uiState.update { it.copy(avisosAnalista = avisos) }
                }
            }

            try {
                siniestroDao.getTodosLosSiniestros().collectLatest { lista ->
                    _uiState.update {
                        it.copy(
                            cargando = false,
                            todosLosCasos = lista,
                            error = null
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(cargando = false, error = "No se pudieron cargar los casos")
                }
            }
        }
    }

    fun prepararAsignacion(siniestro: SiniestroEntity) {
        val tipo = siniestro.tipoSiniestroNombre.trim()
        val equipo = when {
            siniestro.idArea == 1 ||
                    tipo.startsWith("Vehículo", true) ||
                    tipo.startsWith("Vehiculo", true) ||
                    tipo.equals("Colisión", true) ||
                    tipo.equals("Choque", true) -> "VEHICULOS"

            siniestro.idArea == 2 ||
                    tipo.startsWith("Hogar", true) ||
                    tipo.contains("Incendio", true) -> "HOGAR"

            siniestro.idArea == 3 ||
                    tipo.startsWith("Salud", true) ||
                    tipo.startsWith("Vida", true) -> "SALUD"

            else -> "VEHICULOS"
        }

        liquidadoresJob?.cancel()

        _uiState.update {
            it.copy(
                idCasoSeleccionado = siniestro.idSiniestro,
                equipoSeleccionado = equipo,
                liquidadores = emptyList(),
                documentosCasoSeleccionado = emptyList(),
                cargandoLiquidadores = true,
                errorAsignacion = null
            )
        }

        liquidadoresJob = viewModelScope.launch {
            try {
                val docs = withContext(Dispatchers.IO) {
                    val remotos = runCatching {
                        RetrofitClient.api.listarDocumentosSiniestro(siniestro.idSiniestro.toLong())
                    }.getOrNull()

                    if (remotos != null && remotos.isSuccessful) {
                        remotos.body().orEmpty().map { d ->
                            DocumentoEntity(
                                idDocumento = d.idDocumento?.toInt() ?: 0,
                                idSiniestro = siniestro.idSiniestro,
                                nombreTipoDocumento = d.tipoDocumento,
                                comentario = d.nombreArchivo,
                                fechaSolicitud = d.fechaSubida?.take(10) ?: "",
                                estado = "Entregado",
                                nombreArchivo = d.nombreArchivo,
                                rutaUri = RetrofitClient.urlCompleta(d.urlArchivo),
                                fechaRecepcion = d.fechaSubida?.take(10),
                                esImagen = d.tipoDocumento.startsWith("image/", true) ||
                                        d.nombreArchivo.endsWith(".jpg", true) ||
                                        d.nombreArchivo.endsWith(".png", true)
                            )
                        }
                    } else {
                        siniestroDao.getDocumentosPorSiniestro(siniestro.idSiniestro).first()
                    }
                }
                _uiState.update {
                    if (it.idCasoSeleccionado == siniestro.idSiniestro) {
                        it.copy(documentosCasoSeleccionado = docs)
                    } else it
                }

                usuarioDao.obtenerLiquidadoresPorEquipo(equipo).collectLatest { lista ->
                    val disponibles = lista.ifEmpty {
                        _uiState.value.todosLosUsuarios.filter { u ->
                            u.rol.uppercase(Locale.ROOT).startsWith("LIQUIDADOR") &&
                                    (u.equipo == null || u.equipo.equals(equipo, true))
                        }.ifEmpty {
                            usuarioDao.obtenerTodosLosUsuarios().first().filter { u ->
                                u.rol.uppercase(Locale.ROOT).startsWith("LIQUIDADOR")
                            }
                        }
                    }
                    _uiState.update {
                        if (it.idCasoSeleccionado == siniestro.idSiniestro) {
                            it.copy(
                                liquidadores = disponibles,
                                cargandoLiquidadores = false,
                                errorAsignacion = if (disponibles.isEmpty()) {
                                    "No hay liquidadores registrados"
                                } else null
                            )
                        } else it
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        cargandoLiquidadores = false,
                        errorAsignacion = e.message ?: "No se pudieron cargar los liquidadores"
                    )
                }
            }
        }
    }

    private suspend fun resolverIdOperador(rutSesion: String, idFallback: Int): Int {
        val enEstado = _uiState.value.todosLosUsuarios
            .firstOrNull { it.rut == rutSesion }
            ?.idUsuario
        if (enEstado != null) return enEstado

        val enDao = withContext(Dispatchers.IO) {
            usuarioDao.buscarPorRut(rutSesion)?.idUsuario
        }
        return enDao ?: idFallback
    }

    fun asignarLiquidador(idLiquidador: Int) {
        val usuario = SesionUsuario.obtenerSesion()
        val idCaso = _uiState.value.idCasoSeleccionado

        if (!esOperadorAutorizado(usuario?.rol) ||
            idCaso == null ||
            _uiState.value.asignando
        ) return

        val sesion = usuario!!
        _uiState.update { it.copy(asignando = true, errorAsignacion = null) }

        viewModelScope.launch {
            try {
                val fecha = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
                val idOperador = resolverIdOperador(sesion.rut, sesion.idUsuario)
                val liquidadorObj = _uiState.value.liquidadores.firstOrNull { it.idUsuario == idLiquidador }
                    ?: withContext(Dispatchers.IO) { siniestroDao.obtenerUsuarioParaAsignacion(idLiquidador) }

                withContext(Dispatchers.IO) {
                    if (usuarioDao.buscarPorId(idOperador) == null) {
                        usuarioDao.guardarUsuariosRemotos(
                            listOf(
                                UsuarioEntity(
                                    idUsuario = idOperador,
                                    rut = sesion.rut,
                                    nombre = sesion.nombre,
                                    apellido = sesion.apellido,
                                    correo = RetrofitClient.usuarioLogueado?.correo ?: "",
                                    passwordHash = "",
                                    passwordSalt = "",
                                    rol = sesion.rol
                                )
                            )
                        )
                    }

                    if (liquidadorObj != null) {
                        val resp = RetrofitClient.api.asignarLiquidador(
                            AsignarLiquidadorRequest(
                                siniestroId = idCaso.toLong(),
                                rutLiquidador = liquidadorObj.rut
                            )
                        )
                        if (!resp.isSuccessful) {
                            val msg = RetrofitClient.extraerMensajeError(
                                resp.errorBody()?.string(),
                                "Error al asignar en el servidor (${resp.code()})"
                            )
                            throw IllegalStateException(msg)
                        }
                    }

                    siniestroDao.asignarLiquidadorConHistorial(
                        idSiniestro = idCaso,
                        idLiquidador = idLiquidador,
                        idAnalista = idOperador,
                        fechaHora = fecha
                    )
                }

                _uiState.update {
                    it.copy(
                        asignando = false,
                        idCasoSeleccionado = null,
                        liquidadores = emptyList(),
                        errorAsignacion = null,
                        mensaje = "Liquidador asignado y notificado correctamente"
                    )
                }
            } catch (e: Exception) {
                val msgError = e.message ?: "No se pudo asignar el siniestro"
                _uiState.update {
                    it.copy(
                        asignando = false,
                        errorAsignacion = msgError,
                        mensaje = msgError
                    )
                }
            }
        }
    }

    fun aplicarProrroga(idSiniestro: Int, diasProrroga: Int, motivo: String) {
        val usuario = SesionUsuario.obtenerSesion()
        if (!esOperadorAutorizado(usuario?.rol)) return

        val sesion = usuario!!
        val diasNormalizados = if (diasProrroga in listOf(90, 180)) diasProrroga else 90
        val motivoLimpio = motivo.trim()

        if (motivoLimpio.length < 5) {
            _uiState.update {
                it.copy(errorAsignacion = "Escribe al menos 5 caracteres para fundamentar la prórroga")
            }
            return
        }

        viewModelScope.launch {
            try {
                val fecha = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
                val idOperador = resolverIdOperador(sesion.rut, sesion.idUsuario)

                withContext(Dispatchers.IO) {
                    siniestroDao.aplicarProrrogaAnalista(
                        idSiniestro = idSiniestro,
                        idAnalista = idOperador,
                        diasProrroga = diasNormalizados,
                        motivo = motivoLimpio,
                        fechaHora = fecha
                    )
                }

                _uiState.update {
                    it.copy(
                        idCasoSeleccionado = null,
                        errorAsignacion = null,
                        mensaje = "Prórroga de $diasNormalizados días aplicada correctamente"
                    )
                }
            } catch (e: Exception) {
                val msgError = e.message ?: "No se pudo aplicar la prórroga"
                _uiState.update {
                    it.copy(
                        errorAsignacion = msgError,
                        mensaje = msgError
                    )
                }
            }
        }
    }

    fun marcarAvisoLeido(idAviso: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { RetrofitClient.api.marcarNotificacionLeida(idAviso.toLong()) }
            siniestroDao.actualizarEstadoAviso(idAviso, "LEIDO")
        }
    }

    fun cambiarRolUsuarioAdmin(idUsuario: Int, nuevoRol: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val equipo = when (nuevoRol) {
                "LIQUIDADOR_VEHICULOS" -> "VEHICULOS"
                "LIQUIDADOR_HOGAR" -> "HOGAR"
                "LIQUIDADOR_SALUD" -> "SALUD"
                else -> null
            }
            val rolReal = if (nuevoRol.startsWith("LIQUIDADOR")) "LIQUIDADOR_EXTERNO" else nuevoRol
            val usuarioActual: UsuarioEntity? = siniestroDao.obtenerUsuarioParaAsignacion(idUsuario)
                ?: _uiState.value.todosLosUsuarios.firstOrNull { it.idUsuario == idUsuario }

            if (usuarioActual != null) {
                val actualizado = usuarioActual.copy(
                    rol = rolReal,
                    equipo = equipo,
                    tipoLiquidador = if (equipo != null) "EXTERNO" else null
                )
                runCatching { RetrofitClient.api.actualizarUsuario(idUsuario, actualizado) }
            }
            usuarioDao.actualizarRolYEquipoAdmin(idUsuario, rolReal, equipo, equipo)
            _uiState.update { it.copy(mensaje = "Rol y especialidad actualizados") }
        }
    }

    fun eliminarUsuarioAdmin(idUsuario: Int) {
        val adminActual = SesionUsuario.obtenerSesion()
        if (adminActual?.rol?.startsWith("ADMIN") != true) {
            _uiState.update { it.copy(mensaje = "Solo un administrador puede eliminar usuarios") }
            return
        }
        if (adminActual.idUsuario == idUsuario) {
            _uiState.update { it.copy(mensaje = "No puedes eliminar tu propia cuenta activa") }
            return
        }

        val tieneCasosActivos = _uiState.value.todosLosCasos.any {
            (it.idLiquidador == idUsuario || it.idAsegurado == idUsuario) && it.etapaNombre != "Cerrado"
        }
        if (tieneCasosActivos) {
            _uiState.update {
                it.copy(mensaje = "No se puede eliminar: el usuario tiene siniestros activos en curso")
            }
            return
        }

        viewModelScope.launch {
            try {
                val filas = withContext(Dispatchers.IO) {
                    val resp = runCatching { RetrofitClient.api.eliminarUsuario(idUsuario) }.getOrNull()
                    if (resp != null && !resp.isSuccessful && resp.code() != 404) {
                        val msg = RetrofitClient.extraerMensajeError(
                            resp.errorBody()?.string(),
                            "Error al eliminar usuario (${resp.code()})"
                        )
                        throw IllegalStateException(msg)
                    }
                    usuarioDao.eliminarUsuarioPorId(idUsuario)
                }
                _uiState.update {
                    it.copy(
                        mensaje = if (filas > 0) "Usuario eliminado correctamente" else "Usuario eliminado"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(mensaje = e.message ?: "Error al eliminar el usuario")
                }
            }
        }
    }

    fun cerrarSeleccion() {
        if (_uiState.value.asignando) return
        liquidadoresJob?.cancel()
        _uiState.update {
            it.copy(
                idCasoSeleccionado = null,
                liquidadores = emptyList(),
                documentosCasoSeleccionado = emptyList(),
                errorAsignacion = null
            )
        }
    }

    fun limpiarMensaje() {
        _uiState.update { it.copy(mensaje = null) }
    }
}