package com.andes.bpo.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.andes.bpo.data.local.AppDatabase
import com.andes.bpo.data.local.entity.DocumentoEntity
import com.andes.bpo.data.local.entity.SiniestroEntity
import com.andes.bpo.data.remote.DocumentoRemoteDto
import com.andes.bpo.data.remote.RetrofitClient
import com.andes.bpo.utils.SesionUsuario
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class DocumentosLiquidadorUiState(
    val cargando: Boolean = true,
    val numeroSiniestro: String = "",
    val documentos: List<DocumentoEntity> = emptyList(),
    val error: String? = null
)

class DocumentosLiquidadorViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = AppDatabase.getDatabase(application, viewModelScope).siniestroDao()
    private val _uiState = MutableStateFlow(DocumentosLiquidadorUiState())
    val uiState = _uiState.asStateFlow()
    private var cargaJob: Job? = null
    private val documentosRemotosFlow = MutableStateFlow<List<DocumentoEntity>>(emptyList())

    fun cargarDocumentos(idSiniestro: Int) {
        cargaJob?.cancel()
        _uiState.value = DocumentosLiquidadorUiState()
        documentosRemotosFlow.value = emptyList()

        cargaJob = viewModelScope.launch {
            try {
                val sesion = SesionUsuario.obtenerSesion()
                    ?: error("Debes iniciar sesión")

                check(sesion.rol.startsWith("LIQUIDADOR")) {
                    "Solo un liquidador puede consultar esta bandeja"
                }

                launch(Dispatchers.IO) {
                    sincronizarDocumentosRemotos(idSiniestro)
                }

                combine(
                    dao.getSiniestroPorId(idSiniestro),
                    dao.getDocumentosParaLiquidador(idSiniestro),
                    documentosRemotosFlow
                ) { siniestro, documentosLocales, remotos ->
                    Triple(siniestro, documentosLocales, remotos)
                }.collectLatest { (siniestro: SiniestroEntity?, documentosLocales: List<DocumentoEntity>, remotos: List<DocumentoEntity>) ->
                    check(siniestro != null) { "Siniestro no encontrado" }
                    check(siniestro.idLiquidador == sesion.idUsuario) {
                        "Este siniestro no está asignado a ti"
                    }

                    val nombresRemotos = remotos.mapNotNull { it.nombreArchivo?.lowercase() }.toSet()
                    val localesFiltrados = documentosLocales.filter { local ->
                        val nombre = local.nombreArchivo?.lowercase()
                        nombre == null || nombre !in nombresRemotos
                    }

                    _uiState.value = DocumentosLiquidadorUiState(
                        cargando = false,
                        numeroSiniestro = siniestro.numero,
                        documentos = remotos + localesFiltrados
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = DocumentosLiquidadorUiState(
                    cargando = false,
                    error = e.message ?: "No se pudieron cargar los documentos"
                )
            }
        }
    }

    private suspend fun sincronizarDocumentosRemotos(idSiniestro: Int) {
        runCatching {
            val response = RetrofitClient.api.listarDocumentosSiniestro(idSiniestro.toLong())
            if (response.isSuccessful) {
                val lista = response.body().orEmpty()
                documentosRemotosFlow.value = lista.mapIndexed { idx, dto ->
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
            idDocumento = -20000 - (dto.idDocumento?.toInt() ?: index),
            idSiniestro = idSiniestro,
            nombreTipoDocumento = dto.tipoDocumento.ifBlank { "Documento entregado" },
            comentario = null,
            fechaSolicitud = "",
            estado = "Entregado",
            nombreArchivo = nombreVisible,
            rutaUri = urlCompleta,
            fechaRecepcion = dto.fechaSubida,
            esImagen = esImg
        )
    }
}