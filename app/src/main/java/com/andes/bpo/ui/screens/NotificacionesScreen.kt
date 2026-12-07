package com.andes.bpo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.andes.bpo.data.local.AppDatabase
import com.andes.bpo.data.local.entity.AvisoEntity
import com.andes.bpo.data.remote.NotificacionRemoteDto
import com.andes.bpo.data.remote.RetrofitClient
import com.andes.bpo.ui.theme.BackgroundAndes
import com.andes.bpo.ui.theme.MintAndes
import com.andes.bpo.ui.theme.PrimaryAndes
import com.andes.bpo.utils.SesionUsuario
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificacionesScreen(navController: NavController, rut: String = "") {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { AppDatabase.getDatabase(context, scope) }
    val sesion = SesionUsuario.obtenerSesion()
    val rutConsulta = rut.ifBlank { sesion?.rut.orEmpty() }

    val avisosLocales by remember(sesion?.idUsuario) {
        if (sesion != null) db.siniestroDao().getAvisosPorUsuario(sesion.idUsuario)
        else db.siniestroDao().getAvisos()
    }.collectAsState(initial = emptyList())

    var avisosRemotos by remember { mutableStateOf<List<AvisoEntity>>(emptyList()) }
    var cargandoRemoto by remember { mutableStateOf(true) }

    val todosLosCasos by db.siniestroDao().getTodosLosSiniestros().collectAsState(initial = emptyList())

    var soloNoLeidas by remember { mutableStateOf(false) }
    var avisoSeleccionado by remember { mutableStateOf<AvisoEntity?>(null) }

    LaunchedEffect(rutConsulta) {
        cargandoRemoto = true
        if (rutConsulta.isNotBlank()) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val response = RetrofitClient.api.listarNotificacionesUsuario(rutConsulta)
                    if (response.isSuccessful) {
                        val lista = response.body().orEmpty()
                        avisosRemotos = lista.mapIndexed { idx, dto ->
                            mapearNotificacionRemota(sesion?.idUsuario ?: 0, idx, dto)
                        }
                    }
                }
            }
        }
        cargandoRemoto = false
    }

    val avisos = remember(avisosRemotos, avisosLocales) {
        val mensajesRemotos = avisosRemotos.map { it.mensaje.trim() }.toSet()
        val localesSinDuplicar = avisosLocales.filter { it.mensaje.trim() !in mensajesRemotos }
        (avisosRemotos + localesSinDuplicar).sortedByDescending { it.fechaHora }
    }

    val avisosFiltrados = if (soloNoLeidas) avisos.filter { !it.leido } else avisos
    val noLeidosCount = avisos.count { !it.leido }

    fun marcarComoLeido(aviso: AvisoEntity) {
        if (aviso.leido) return
        if (aviso.idAviso < 0) {
            val idRemoto = (-aviso.idAviso).toLong()
            avisosRemotos = avisosRemotos.map {
                if (it.idAviso == aviso.idAviso) it.copy(leido = true) else it
            }
            scope.launch(Dispatchers.IO) {
                runCatching { RetrofitClient.api.marcarNotificacionLeida(idRemoto) }
            }
        } else {
            scope.launch {
                db.siniestroDao().actualizarEstadoAviso(aviso.idAviso, "LEIDO")
            }
        }
    }

    avisoSeleccionado?.let { aviso ->
        val numSiniestro = Regex("SIN-[A-Z0-9-]+").find(aviso.mensaje)?.value
        val siniestroAsociado = numSiniestro?.let { num ->
            todosLosCasos.firstOrNull { it.numero == num }
        }

        AlertDialog(
            onDismissRequest = { avisoSeleccionado = null },
            containerColor = Color.White,
            title = { Text("Detalle de Notificación", fontWeight = FontWeight.Bold, color = PrimaryAndes) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(aviso.fechaHora, fontSize = 12.sp, color = Color.Gray)
                    Text(aviso.mensaje, fontSize = 14.sp)
                    siniestroAsociado?.let { sin ->
                        Surface(
                            color = MintAndes.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Caso: ${sin.numero}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = PrimaryAndes)
                                Text(sin.tipoSiniestroNombre, fontSize = 12.sp)
                                Text("Estado actual: ${sin.etapaNombre}", fontSize = 11.sp, color = PrimaryAndes)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (siniestroAsociado != null) {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryAndes),
                        onClick = {
                            avisoSeleccionado = null
                            navController.navigate("historial_siniestro/${siniestroAsociado.idSiniestro}")
                        }
                    ) {
                        Text("Ir al caso")
                    }
                } else {
                    TextButton(onClick = { avisoSeleccionado = null }) { Text("Entendido", color = PrimaryAndes) }
                }
            },
            dismissButton = {
                if (siniestroAsociado != null) {
                    TextButton(onClick = { avisoSeleccionado = null }) { Text("Cerrar", color = PrimaryAndes) }
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Notificaciones", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        if (noLeidosCount > 0) {
                            Text("$noLeidosCount sin leer", fontSize = 12.sp, color = Color.Gray)
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = PrimaryAndes)
                    }
                },
                actions = {
                    if (noLeidosCount > 0) {
                        IconButton(onClick = {
                            avisos.filter { !it.leido }.forEach { marcarComoLeido(it) }
                        }) {
                            Icon(Icons.Default.DoneAll, contentDescription = "Marcar todas como leídas", tint = PrimaryAndes)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BackgroundAndes, titleContentColor = PrimaryAndes)
            )
        },
        containerColor = BackgroundAndes
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                FilterChip(
                    selected = !soloNoLeidas,
                    onClick = { soloNoLeidas = false },
                    label = { Text("Todas (${avisos.size})") }
                )
                FilterChip(
                    selected = soloNoLeidas,
                    onClick = { soloNoLeidas = true },
                    label = { Text("No leídas ($noLeidosCount)") }
                )
            }

            if (cargandoRemoto && avisosFiltrados.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrimaryAndes)
                }
            } else if (avisosFiltrados.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No tienes notificaciones en esta vista.", color = Color.Gray)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(avisosFiltrados, key = { it.idAviso }) { aviso ->
                        val bg = if (aviso.leido) Color.White else MintAndes
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    avisoSeleccionado = aviso
                                    marcarComoLeido(aviso)
                                },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = bg)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.Top) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(if (aviso.leido) Color.LightGray else PrimaryAndes, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.Notifications, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(aviso.fechaHora, fontSize = 11.sp, color = Color.Gray)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = aviso.mensaje,
                                        fontSize = 13.sp,
                                        fontWeight = if (aviso.leido) FontWeight.Normal else FontWeight.Bold,
                                        color = Color(0xFF263C35)
                                    )
                                }
                                if (!aviso.leido) {
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(PrimaryAndes))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun mapearNotificacionRemota(
    idUsuario: Int,
    index: Int,
    dto: NotificacionRemoteDto
): AvisoEntity {
    val idNegativo = -(dto.idNotificacion?.toInt() ?: (90000 + index))
    return AvisoEntity(
        idAviso = idNegativo,
        idUsuario = idUsuario,
        mensaje = dto.mensaje,
        fechaHora = dto.fechaCreacion.orEmpty(),
        leido = dto.leida
    )
}