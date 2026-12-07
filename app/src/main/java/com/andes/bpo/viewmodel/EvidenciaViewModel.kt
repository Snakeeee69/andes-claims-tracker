package com.andes.bpo.viewmodel

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.andes.bpo.data.local.AppDatabase
import com.andes.bpo.data.local.entity.DocumentoEntity
import com.andes.bpo.data.local.entity.SiniestroEntity
import com.andes.bpo.data.remote.DocumentoRemoteDto
import com.andes.bpo.data.remote.RetrofitClient
import com.andes.bpo.data.remote.uriToMultipart
import com.andes.bpo.data.repository.SiniestroRepository
import com.andes.bpo.utils.SesionUsuario
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class EvidenciaRoomUiState(
    val cargando: Boolean = true,
    val numeroSiniestro: String = "",
    val cerrado: Boolean = false,
    val evidencias: List<DocumentoEntity> = emptyList(),
    val solicitudes: List<DocumentoEntity> = emptyList(),
    val guardando: Boolean = false,
    val procesandoDocumentoId: Int? = null,
    val error: String? = null,
    val mensaje: String? = null
)

class EvidenciaViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = AppDatabase.getDatabase(application, viewModelScope).siniestroDao()
    private val repository = SiniestroRepository(dao)
    private val _uiState = MutableStateFlow(EvidenciaRoomUiState())
    val uiState = _uiState.asStateFlow()
    private var cargaJob: Job? = null
    private val documentosRemotosFlow = MutableStateFlow<List<DocumentoEntity>>(emptyList())

    fun cargarEvidencias(idSiniestro: Int) {
        cargaJob?.cancel()
        cargaJob = viewModelScope.launch {
            _uiState.value = EvidenciaRoomUiState()
            documentosRemotosFlow.value = emptyList()
            try {
                val usuario = SesionUsuario.obtenerSesion()
                    ?: error("Debes iniciar sesión")

                val esAsegurado = usuario.rol.startsWith("ASEGURADO")
                val esAnalistaOAdmin = usuario.rol == "ANALISTA" || usuario.rol == "ADMINISTRADOR"
                val esLiquidador = usuario.rol.startsWith("LIQUIDADOR")

                check(esAsegurado || esAnalistaOAdmin || esLiquidador) {
                    "No tienes permiso para ver estas evidencias"
                }

                val siniestro = dao.getSiniestroPorId(idSiniestro).first()
                    ?: error("Siniestro no encontrado")

                when {
                    esAsegurado -> check(siniestro.idAsegurado == usuario.idUsuario) {
                        "No tienes acceso a este siniestro"
                    }
                    esLiquidador -> check(siniestro.idLiquidador == usuario.idUsuario) {
                        "Este siniestro no está asignado a ti"
                    }
                }

                launch(Dispatchers.IO) {
                    sincronizarDocumentosDesdeServidor(idSiniestro)
                }

                combine(
                    dao.getEvidenciasPorSiniestro(idSiniestro),
                    dao.getSolicitudesPorSiniestro(idSiniestro),
                    dao.getSiniestroPorId(idSiniestro),
                    documentosRemotosFlow
                ) { evidenciasLocales, solicitudes, casoActual, remotos ->
                    listOf(evidenciasLocales, solicitudes, casoActual, remotos)
                }.collectLatest { lista ->
                    @Suppress("UNCHECKED_CAST")
                    val evidenciasLocales = lista[0] as List<DocumentoEntity>
                    @Suppress("UNCHECKED_CAST")
                    val solicitudes = lista[1] as List<DocumentoEntity>
                    val casoActual = lista[2] as? SiniestroEntity
                    @Suppress("UNCHECKED_CAST")
                    val remotos = lista[3] as List<DocumentoEntity>

                    check(casoActual != null) { "Siniestro no encontrado" }

                    val nombresRemotos = remotos.mapNotNull { it.nombreArchivo?.lowercase() }.toSet()
                    val localesFiltrados = evidenciasLocales.filter { local ->
                        val nombre = local.nombreArchivo?.lowercase()
                        nombre == null || nombre !in nombresRemotos
                    }

                    val combinados = remotos + localesFiltrados
                    val evidenciasVisibles = if (esAsegurado) {
                        combinados
                    } else {
                        combinados.filter { it.estado != "Borrador" }
                    }

                    _uiState.update {
                        it.copy(
                            cargando = false,
                            numeroSiniestro = casoActual.numero,
                            cerrado = casoActual.etapaNombre == "Cerrado" || !esAsegurado,
                            evidencias = evidenciasVisibles,
                            solicitudes = solicitudes,
                            error = null
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(cargando = false, error = e.message ?: "No se pudo cargar la evidencia")
                }
            }
        }
    }

    private suspend fun sincronizarDocumentosDesdeServidor(idSiniestro: Int) {
        runCatching {
            val response = RetrofitClient.api.listarDocumentosSiniestro(idSiniestro.toLong())
            if (response.isSuccessful) {
                val listaRemota = response.body().orEmpty()
                documentosRemotosFlow.value = listaRemota.mapIndexed { idx, dto ->
                    mapearDocumentoRemoto(idSiniestro, idx, dto)
                }
            }
        }
    }

    private fun mapearDocumentoRemoto(
        idSiniestro: Int,
        index: Int,
        dto: DocumentoRemoteDto
    ): DocumentoEntity {
        val urlCompleta = RetrofitClient.urlCompleta(dto.urlArchivo)
            ?: dto.urlArchivo.ifBlank { "local://servidor_${dto.idDocumento ?: index}" }
        val nombreVisible = dto.nombreArchivo.ifBlank {
            dto.tipoDocumento.ifBlank { "Documento #${index + 1}" }
        }
        val esImg = !(nombreVisible.endsWith(".pdf", ignoreCase = true) ||
                urlCompleta.endsWith(".pdf", ignoreCase = true))

        return DocumentoEntity(
            idDocumento = -10000 - (dto.idDocumento?.toInt() ?: index),
            idSiniestro = idSiniestro,
            nombreTipoDocumento = dto.tipoDocumento.ifBlank { "Documento adjunto" },
            comentario = null,
            fechaSolicitud = "",
            estado = "Recepcionado",
            nombreArchivo = nombreVisible,
            rutaUri = urlCompleta,
            fechaRecepcion = dto.fechaSubida,
            esImagen = esImg
        )
    }

    fun guardarEvidencia(idSiniestro: Int, uri: Uri, tipoDocumento: String) {
        if (_uiState.value.guardando || _uiState.value.procesandoDocumentoId != null) return
        _uiState.update { it.copy(guardando = true, error = null, mensaje = null) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    validarPropietario(idSiniestro, requiereAbierto = true)
                    check(dao.contarEvidencias(idSiniestro) < 15) {
                        "Solo se permiten 15 adjuntos por siniestro"
                    }
                    require(tipoDocumento.isNotBlank()) { "Selecciona el tipo de documento" }
                    val nombreVisible = obtenerNombreOriginal(uri)
                    val archivo = copiarArchivo(uri)
                    val esArchivoImagen = archivo.extension.lowercase(Locale.ROOT) != "pdf"
                    try {
                        repository.guardarNuevaEvidencia(
                            DocumentoEntity(
                                idSiniestro = idSiniestro,
                                nombreTipoDocumento = tipoDocumento,
                                comentario = null,
                                fechaSolicitud = "",
                                estado = "Borrador",
                                nombreArchivo = nombreVisible ?: archivo.name,
                                rutaUri = archivo.absolutePath,
                                fechaRecepcion = null,
                                esImagen = esArchivoImagen
                            )
                        )
                    } catch (e: Exception) {
                        archivo.delete()
                        throw e
                    }
                }
                _uiState.update { it.copy(guardando = false, mensaje = "Evidencia guardada en borrador") }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(guardando = false) }
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(guardando = false, error = e.message ?: "No se pudo guardar el archivo")
                }
            }
        }
    }

    fun subirEvidenciaRemota(idSiniestroRemoto: Long, uri: Uri, tipoDocumento: String) {
        if (_uiState.value.guardando || _uiState.value.procesandoDocumentoId != null) return
        _uiState.update { it.copy(guardando = true, error = null, mensaje = null) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    require(tipoDocumento.isNotBlank()) { "Selecciona el tipo de documento" }
                    val part = uriToMultipart(getApplication(), uri)
                    val response = RetrofitClient.api.subirDocumentoSiniestro(idSiniestroRemoto, part)
                    if (!response.isSuccessful) {
                        val msg = RetrofitClient.extraerMensajeError(
                            response.errorBody()?.string(),
                            "No se pudo subir el archivo (${response.code()})"
                        )
                        throw Exception(msg)
                    }
                    sincronizarDocumentosDesdeServidor(idSiniestroRemoto.toInt())
                }
                _uiState.update { it.copy(guardando = false, mensaje = "Archivo subido al servidor") }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(guardando = false) }
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(guardando = false, error = e.message ?: "No se pudo subir el archivo")
                }
            }
        }
    }

    fun enviarBorrador(idSiniestro: Int, idDocumento: Int) {
        if (_uiState.value.procesandoDocumentoId != null || _uiState.value.guardando) return
        _uiState.update { it.copy(procesandoDocumentoId = idDocumento, error = null, mensaje = null) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val usuario = validarPropietario(idSiniestro, requiereAbierto = true)
                    val documento = dao.getDocumentoPorId(idDocumento)
                        ?: error("Documento no encontrado")

                    documento.rutaUri?.let { ruta ->
                        val archivo = File(ruta)
                        if (archivo.exists()) {
                            val part = uriToMultipart(getApplication(), Uri.fromFile(archivo))
                            val resp = RetrofitClient.api.subirDocumentoSiniestro(idSiniestro.toLong(), part)
                            if (!resp.isSuccessful) {
                                val msg = RetrofitClient.extraerMensajeError(
                                    resp.errorBody()?.string(),
                                    "No se pudo subir el archivo al servidor (${resp.code()})"
                                )
                                throw Exception(msg)
                            }
                        }
                    }

                    dao.enviarEvidenciaConHistorial(
                        idDocumento = idDocumento,
                        idSiniestro = idSiniestro,
                        idAsegurado = usuario.idUsuario,
                        fechaHora = fechaAhora()
                    )
                    sincronizarDocumentosDesdeServidor(idSiniestro)
                }
                _uiState.update {
                    it.copy(procesandoDocumentoId = null, mensaje = "Evidencia enviada y subida al servidor")
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(procesandoDocumentoId = null) }
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(procesandoDocumentoId = null, error = e.message ?: "No se pudo enviar la evidencia")
                }
            }
        }
    }

    fun eliminarBorrador(idSiniestro: Int, idDocumento: Int) {
        if (_uiState.value.procesandoDocumentoId != null || _uiState.value.guardando) return
        _uiState.update { it.copy(procesandoDocumentoId = idDocumento, error = null, mensaje = null) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    validarPropietario(idSiniestro, requiereAbierto = true)
                    val documento = dao.getDocumentoPorId(idDocumento)
                        ?: error("El documento ya no existe")
                    check(documento.idSiniestro == idSiniestro && documento.estado == "Borrador") {
                        "Solo se pueden eliminar borradores de este siniestro"
                    }
                    val filas = dao.eliminarDocumentoBorrador(idDocumento, idSiniestro)
                    check(filas == 1) { "No se pudo eliminar el borrador" }
                    documento.rutaUri?.let { ruta ->
                        if (!ruta.startsWith("http")) {
                            val directorio = File(getApplication<Application>().filesDir, "evidencias").canonicalFile
                            val archivo = File(ruta).canonicalFile
                            if (archivo.parentFile == directorio) archivo.delete()
                        }
                    }
                }
                _uiState.update { it.copy(procesandoDocumentoId = null, mensaje = "Borrador eliminado") }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(procesandoDocumentoId = null) }
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(procesandoDocumentoId = null, error = e.message ?: "No se pudo eliminar el borrador")
                }
            }
        }
    }

    private suspend fun validarPropietario(idSiniestro: Int, requiereAbierto: Boolean): com.andes.bpo.utils.SesionActiva {
        val usuario = SesionUsuario.obtenerSesion() ?: error("Debes iniciar sesión")
        check(usuario.rol.startsWith("ASEGURADO")) { "No tienes permiso para esta acción" }
        val siniestro = dao.getSiniestroPorId(idSiniestro).first()
            ?: error("Siniestro no encontrado")
        check(siniestro.idAsegurado == usuario.idUsuario) { "El siniestro no te pertenece" }
        if (requiereAbierto) check(siniestro.etapaNombre != "Cerrado") {
            "No puedes modificar documentos de un caso cerrado"
        }
        return usuario
    }

    private fun fechaAhora(): String = SimpleDateFormat(
        "yyyy-MM-dd HH:mm:ss", Locale.getDefault()
    ).format(Date())

    private fun obtenerNombreOriginal(uri: Uri): String? {
        val resolver = getApplication<Application>().contentResolver
        return try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        } catch (_: Exception) { null }
    }

    private fun copiarArchivo(uri: Uri): File {
        val app = getApplication<Application>()
        val resolver = app.contentResolver
        val mime = resolver.getType(uri) ?: error("No se reconoce el formato del archivo")
        val extension = when (mime.lowercase(Locale.ROOT)) {
            "application/pdf" -> "pdf"
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/heic", "image/heif" -> "heic"
            else -> if (mime.startsWith("image/")) "img" else error("Solo se permiten imágenes y PDF")
        }
        val carpeta = File(app.filesDir, "evidencias")
        check(carpeta.exists() || carpeta.mkdirs()) { "No se pudo preparar el almacenamiento" }
        val archivo = File(carpeta, "${UUID.randomUUID()}.$extension")
        try {
            val entrada = resolver.openInputStream(uri) ?: error("No se pudo leer el archivo")
            entrada.use { input ->
                FileOutputStream(archivo).use { output ->
                    val buffer = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val leidos = input.read(buffer)
                        if (leidos == -1) break
                        total += leidos
                        check(total <= 5L * 1024L * 1024L) {
                            "El archivo supera el límite de 5 MB"
                        }
                        output.write(buffer, 0, leidos)
                    }
                    check(total > 0) { "El archivo está vacío" }
                }
            }
            return archivo
        } catch (e: Exception) {
            archivo.delete()
            throw e
        }
    }

    fun limpiarMensaje() { _uiState.update { it.copy(mensaje = null) } }
    fun limpiarError() { _uiState.update { it.copy(error = null) } }
}