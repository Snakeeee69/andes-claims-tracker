package com.andes.bpo.data.remote

import com.andes.bpo.data.local.entity.UsuarioEntity
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.*

data class LoginRequest(val rut: String, val clave: String)
data class AuthResponse(val token: String, val usuario: UsuarioEntity)
data class RecuperarRequest(val rut: String, val correo: String)
data class ConfirmarClaveRequest(val rut: String, val codigo: String, val nuevaClave: String)
data class CambioClaveObligatorioRequest(
    val idUsuario: Int,
    val nuevaClave: String,
    val codigoVerificacion: String? = null
)
data class CambiarRolRequest(
    val rol: String,
    val equipo: String?,
    val tipoLiquidador: String?,
    val idArea: Int?
)
data class MensajeResponse(val mensaje: String)

data class SiniestroRemoteDto(
    val idSiniestro: Long? = null,
    val numeroSiniestro: String,
    val rutAsegurado: String,
    val nombreAsegurado: String,
    val polizaNumero: String,
    val idArea: Int,
    val descripcion: String,
    val fechaOcurrencia: String? = null,
    val fechaDenuncio: String? = null,
    val estado: String = "INGRESADO",
    val montoReclamado: Double? = null,
    val rutAnalistaAsignado: String? = null,
    val rutLiquidadorAsignado: String? = null
)

data class DocumentoRemoteDto(
    val idDocumento: Long? = null,
    val siniestroId: Long? = null,
    val nombreArchivo: String,
    val tipoDocumento: String,
    val urlArchivo: String,
    val fechaSubida: String? = null
)

data class HistorialRemoteDto(
    val idHistorial: Long? = null,
    val siniestroId: Long? = null,
    val modulo: String? = null,
    val accion: String? = null,
    val detalle: String? = null,
    val usuarioResponsable: String? = null,
    val fechaRegistro: String? = null
)

data class NotificacionRemoteDto(
    val idNotificacion: Long? = null,
    val siniestroId: Long? = null,
    val rutDestinatario: String? = null,
    val tipoEvento: String? = null,
    val mensaje: String = "",
    val leida: Boolean = false,
    val fechaCreacion: String? = null
)

data class AsignarLiquidadorRequest(
    val siniestroId: Long,
    val rutLiquidador: String
)

data class AceptarCasoRequest(
    val rutLiquidador: String
)

data class RechazarCasoRequest(
    val rutLiquidador: String,
    val motivoRechazo: String
)

data class CambiarEtapaRequest(
    val etapa: String
)

data class CerrarLiquidacionRequest(
    val rutLiquidador: String,
    val montoIndemnizacion: Double = 0.0,
    val informeLiquidacion: String
)

interface AndesApiService {

    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    @POST("api/auth/cambiar-clave-obligatoria")
    suspend fun cambiarClaveObligatoria(@Body request: CambioClaveObligatorioRequest): Response<MensajeResponse>

    @POST("api/auth/recuperar/solicitar")
    suspend fun solicitarCodigo(@Body request: RecuperarRequest): Response<MensajeResponse>

    @POST("api/auth/recuperar/confirmar")
    suspend fun confirmarNuevaClave(@Body request: ConfirmarClaveRequest): Response<ResponseBody>

    @POST("api/usuarios/registro")
    suspend fun registrarUsuario(@Body usuario: UsuarioEntity): Response<UsuarioEntity>

    @POST("api/usuarios/admin")
    suspend fun crearUsuarioPorAdmin(@Body usuario: UsuarioEntity): Response<UsuarioEntity>

    @GET("api/usuarios")
    suspend fun listarUsuarios(): Response<List<UsuarioEntity>>

    @PUT("api/usuarios/{id}")
    suspend fun actualizarUsuario(@Path("id") id: Int, @Body usuario: UsuarioEntity): Response<UsuarioEntity>

    @Multipart
    @POST("api/usuarios/{id}/foto-perfil")
    suspend fun subirFotoPerfil(
        @Path("id") id: Int,
        @Part file: MultipartBody.Part
    ): Response<UsuarioEntity>

    @PUT("api/usuarios/{id}/rol")
    suspend fun cambiarRolUsuario(@Path("id") id: Int, @Body request: CambiarRolRequest): Response<UsuarioEntity>

    @DELETE("api/usuarios/{id}")
    suspend fun eliminarUsuario(@Path("id") id: Int): Response<ResponseBody>

    @GET("api/siniestros")
    suspend fun listarSiniestros(): Response<List<SiniestroRemoteDto>>

    @GET("api/siniestros/asegurado/{rut}")
    suspend fun listarSiniestrosPorAsegurado(@Path("rut") rut: String): Response<List<SiniestroRemoteDto>>

    @GET("api/siniestros/analista/{rut}")
    suspend fun listarSiniestrosPorAnalista(@Path("rut") rut: String): Response<List<SiniestroRemoteDto>>

    @GET("api/siniestros/liquidador/{rut}")
    suspend fun listarSiniestrosPorLiquidador(@Path("rut") rut: String): Response<List<SiniestroRemoteDto>>

    @POST("api/siniestros")
    suspend fun crearSiniestro(@Body siniestro: SiniestroRemoteDto): Response<SiniestroRemoteDto>

    @POST("api/liquidaciones/asignar")
    suspend fun asignarLiquidador(@Body request: AsignarLiquidadorRequest): Response<ResponseBody>

    @PUT("api/siniestros/{siniestroId}/aceptar")
    suspend fun aceptarCasoLiquidacion(
        @Path("siniestroId") siniestroId: Long,
        @Body request: AceptarCasoRequest
    ): Response<ResponseBody>

    @PUT("api/siniestros/{siniestroId}/rechazar")
    suspend fun rechazarCasoLiquidacion(
        @Path("siniestroId") siniestroId: Long,
        @Body request: RechazarCasoRequest
    ): Response<ResponseBody>

    @PUT("api/siniestros/{siniestroId}/etapa")
    suspend fun cambiarEtapaLiquidacion(
        @Path("siniestroId") siniestroId: Long,
        @Body request: CambiarEtapaRequest
    ): Response<ResponseBody>

    @PUT("api/siniestros/{siniestroId}/cerrar")
    suspend fun cerrarLiquidacion(
        @Path("siniestroId") siniestroId: Long,
        @Body request: CerrarLiquidacionRequest
    ): Response<ResponseBody>

    @Multipart
    @POST("api/siniestros/{siniestroId}/documentos/archivo")
    suspend fun subirDocumentoSiniestro(
        @Path("siniestroId") siniestroId: Long,
        @Part file: MultipartBody.Part
    ): Response<DocumentoRemoteDto>

    @GET("api/siniestros/{siniestroId}/documentos")
    suspend fun listarDocumentosSiniestro(
        @Path("siniestroId") siniestroId: Long
    ): Response<List<DocumentoRemoteDto>>

    @GET("api/siniestros/{siniestroId}/historial")
    suspend fun listarHistorialSiniestro(
        @Path("siniestroId") siniestroId: Long
    ): Response<List<HistorialRemoteDto>>

    @GET("api/notificaciones/usuario/{rut}")
    suspend fun listarNotificacionesUsuario(
        @Path("rut") rut: String
    ): Response<List<NotificacionRemoteDto>>

    @PUT("api/notificaciones/{idNotificacion}/leer")
    suspend fun marcarNotificacionLeida(
        @Path("idNotificacion") idNotificacion: Long
    ): Response<ResponseBody>
}