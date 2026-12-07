package com.andes.bpo.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.andes.bpo.R
import com.andes.bpo.ui.theme.BackgroundAndes
import com.andes.bpo.ui.theme.MintAndes
import com.andes.bpo.ui.theme.PrimaryAndes
import com.andes.bpo.utils.AvatarUsuario
import com.andes.bpo.viewmodel.TrackingViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackingScreen(
    navController: NavController,
    rut: String,
    viewModel: TrackingViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    val nombreUsuario = uiState.nombreUsuario
    val inicialesUsuario = uiState.inicialesUsuario

    LaunchedEffect(rut) {
        viewModel.cargarDatosSiniestro(rut)
    }

    if (uiState.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = PrimaryAndes)
        }
    } else {
        val textoEstado = when (uiState.estadoActual) {
            1 -> "Recibido"
            2 -> "En evaluación"
            3 -> "En liquidación"
            4 -> "Cerrado"
            else -> "En progreso"
        }

        val etiquetaDetalleBien = when {
            uiState.tipo.contains("Salud", ignoreCase = true) ||
                    uiState.tipo.contains("Vida", ignoreCase = true) ||
                    uiState.subtipo.contains("Salud", ignoreCase = true) ||
                    uiState.subtipo.contains("Vida", ignoreCase = true) -> "Nombre del paciente"

            uiState.tipo.contains("Hogar", ignoreCase = true) ||
                    uiState.tipo.contains("Incendio", ignoreCase = true) ||
                    uiState.subtipo.contains("Hogar", ignoreCase = true) ||
                    uiState.subtipo.contains("Incendio", ignoreCase = true) -> "Dirección del inmueble"

            uiState.tipo.contains("Vehículo", ignoreCase = true) ||
                    uiState.tipo.contains("Auto", ignoreCase = true) ||
                    uiState.subtipo.contains("Vehículo", ignoreCase = true) ||
                    uiState.subtipo.contains("Auto", ignoreCase = true) -> "Modelo"

            else -> "Bien o persona asegurada"
        }

        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.mipmap.ic_launcher_foreground),
                                contentDescription = "Logo Andes BPO",
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Andes BPO",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 20.sp,
                                color = PrimaryAndes
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                navController.navigate("nuevo_siniestro/$rut")
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Nuevo Siniestro",
                                tint = PrimaryAndes
                            )
                        }
                        IconButton(onClick = { navController.navigate("perfil") }) {
                            AvatarUsuario(
                                rut = rut,
                                iniciales = inicialesUsuario,
                                size = 34.dp,
                                fontSize = 12.sp,
                                containerColor = MintAndes,
                                contentColor = PrimaryAndes
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = BackgroundAndes
                    )
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = Color.White,
                    tonalElevation = 8.dp
                ) {
                    NavigationBarItem(
                        selected = true,
                        onClick = { },
                        icon = { Icon(Icons.Default.Home, contentDescription = "Inicio") },
                        label = { Text("Inicio", fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = PrimaryAndes,
                            selectedTextColor = PrimaryAndes,
                            indicatorColor = MintAndes
                        )
                    )
                    NavigationBarItem(
                        selected = false,
                        onClick = { navController.navigate("mis_siniestros/$rut") },
                        icon = { Icon(Icons.Default.Folder, contentDescription = "Mis Siniestros") },
                        label = { Text("Siniestros", fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            unselectedIconColor = Color.Gray,
                            unselectedTextColor = Color.Gray
                        )
                    )
                    NavigationBarItem(
                        selected = false,
                        onClick = { navController.navigate("notificaciones/$rut") },
                        icon = { Icon(Icons.Default.Notifications, contentDescription = "Avisos") },
                        label = { Text("Avisos", fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            unselectedIconColor = Color.Gray,
                            unselectedTextColor = Color.Gray
                        )
                    )
                    NavigationBarItem(
                        selected = false,
                        onClick = { navController.navigate("ayuda") },
                        icon = { Icon(Icons.Default.HelpOutline, contentDescription = "Centro de Ayuda") },
                        label = { Text("Ayuda", fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            unselectedIconColor = Color.Gray,
                            unselectedTextColor = Color.Gray
                        )
                    )
                }
            },
            containerColor = BackgroundAndes
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "¡Hola, $nombreUsuario!",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF263C35),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Revisa aquí el avance y detalle de tus siniestros.",
                    fontSize = 13.sp,
                    color = Color.Gray
                )

                Spacer(modifier = Modifier.height(16.dp))

                if (uiState.numeroSiniestro.isNotEmpty()) {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = PrimaryAndes),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "ÚLTIMO SINIESTRO",
                                    color = Color.White.copy(alpha = 0.8f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                BadgeEstado(textoEstado)
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = uiState.numeroSiniestro,
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                InfoBoxItem(
                                    titulo = "Tipo",
                                    valor = uiState.tipo,
                                    modifier = Modifier.weight(1f)
                                )
                                InfoBoxItem(
                                    titulo = "Fecha ocurrencia",
                                    valor = uiState.fechaOcurrencia,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                InfoBoxItem(
                                    titulo = "Comuna",
                                    valor = uiState.comuna,
                                    modifier = Modifier.weight(1f)
                                )
                                InfoBoxItem(
                                    titulo = "Reporte",
                                    valor = uiState.fechaReporte,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(modifier = Modifier.height(20.dp))

                            StepperSiniestro(pasoActual = uiState.estadoActual)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = PrimaryAndes.copy(alpha = 0.15f),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = uiState.nombreLiquidador.take(1).uppercase(),
                                        color = PrimaryAndes,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Liquidador/a asignado/a", color = Color.Gray, fontSize = 12.sp)
                                Text(
                                    text = uiState.nombreLiquidador,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = Color(0xFF263C35),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = uiState.empresaLiquidador,
                                    color = Color.Gray,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = { navController.navigate("mis_siniestros/$rut") },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryAndes)
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Consultar evidencias de mis siniestros", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Detalles del siniestro", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF263C35))
                            Spacer(modifier = Modifier.height(12.dp))
                            DetalleFila("Subtipo", uiState.subtipo)
                            DetalleFila(etiquetaDetalleBien, uiState.modeloVehiculo.ifBlank { "No especificado" })
                            DetalleFila("Póliza", uiState.numeroPoliza)
                            DetalleFila("Aseguradora", uiState.aseguradora)
                        }
                    }
                } else {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = null,
                                tint = PrimaryAndes,
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Sin siniestros activos",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = Color(0xFF263C35)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "No registras eventos en curso asociados a tu cuenta. Si tuviste un accidente o daño vehicular, reporta tu caso aquí.",
                                fontSize = 13.sp,
                                color = Color.Gray,
                                lineHeight = 18.sp
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            Button(
                                onClick = { navController.navigate("nuevo_siniestro/$rut") },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryAndes)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Reportar Nuevo Siniestro", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MintAndes,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("ℹ️", fontSize = 18.sp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Te notificaremos de inmediato ante cualquier cambio de estado. No necesitas llamar ni visitar una oficina.",
                            color = PrimaryAndes,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InfoBoxItem(titulo: String, valor: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White.copy(alpha = 0.15f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(titulo, color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
            Text(
                text = valor,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun BadgeEstado(texto: String) {
    Surface(
        shape = RoundedCornerShape(50.dp),
        color = Color(0xFFFEF3C7)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(shape = CircleShape, color = Color(0xFFD97706), modifier = Modifier.size(6.dp)) {}
            Spacer(modifier = Modifier.width(6.dp))
            Text(texto, color = Color(0xFF92400E), fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun StepperSiniestro(pasoActual: Int) {
    val pasos = listOf("Recibido", "En evaluación", "En liquidación", "Cerrado")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        pasos.forEachIndexed { index, paso ->
            val numero = index + 1
            val completado = numero <= pasoActual
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = CircleShape,
                    color = if (completado) Color(0xFFFBBF24) else Color.White.copy(alpha = 0.3f),
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (completado && numero < pasoActual) "✓" else "$numero",
                            color = if (completado) Color.Black else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = paso,
                    color = if (completado) Color.White else Color.White.copy(alpha = 0.5f),
                    fontSize = 9.sp,
                    fontWeight = if (completado) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
fun DetalleFila(etiqueta: String, valor: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(etiqueta, color = Color.Gray, fontSize = 13.sp, modifier = Modifier.weight(0.45f))
        Text(
            text = valor,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            color = Color(0xFF263C35),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.55f)
        )
    }
}