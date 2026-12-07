package com.andes.bpo.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.andes.bpo.viewmodel.RegistroViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegistroScreen(
    navController: NavController,
    viewModel: RegistroViewModel = viewModel()
) {
    val estado by viewModel.uiState.collectAsState()
    val esEmpresa = estado.rolSeleccionado == "ASEGURADO_EMPRESA"
    val esAsegurado = estado.rolSeleccionado.startsWith("ASEGURADO")
    val esLiquidador = estado.rolSeleccionado.startsWith("LIQUIDADOR")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Crear nueva cuenta") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver"
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (estado.registrado) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "Cuenta creada con éxito",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Se envió un correo a ${estado.correo} con la clave provisoria. El usuario tendrá 23 horas para iniciar sesión y cambiar su contraseña.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = { navController.popBackStack() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Volver al panel de administración")
                }

                OutlinedButton(
                    onClick = { viewModel.reiniciarFormulario() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Registrar otro usuario")
                }
            } else {
                Text(
                    text = "Selecciona el perfil e ingresa los datos del usuario. El sistema generará automáticamente una clave provisoria válida por 23 horas y la enviará por correo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                TituloSeccion("1. Perfil de Cuenta")

                val etiquetaRolActual = RegistroViewModel.ROLES_DISPONIBLES
                    .firstOrNull { it.first == estado.rolSeleccionado }?.second ?: ""

                SelectorDesplegable(
                    etiqueta = "Tipo de cuenta / Rol",
                    seleccionado = etiquetaRolActual,
                    opciones = RegistroViewModel.ROLES_DISPONIBLES.map { it.second },
                    onSeleccionar = { etiquetaElegida ->
                        val codigo = RegistroViewModel.ROLES_DISPONIBLES
                            .firstOrNull { it.second == etiquetaElegida }?.first
                        if (codigo != null) viewModel.cambiarRol(codigo)
                    },
                    error = null
                )

                if (esLiquidador) {
                    SelectorDesplegable(
                        etiqueta = "Especialidad del Liquidador",
                        seleccionado = estado.equipoLiquidador,
                        opciones = RegistroViewModel.EQUIPOS_LIQUIDADOR,
                        onSeleccionar = { viewModel.cambiarEquipoLiquidador(it) },
                        error = estado.errores["equipo"]
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                TituloSeccion("2. Identificación")

                CampoRegistro(
                    etiqueta = if (esEmpresa) "RUT Empresa" else "RUT",
                    valor = estado.rut,
                    onCambio = { viewModel.cambiarCampo("rut", it) },
                    error = estado.errores["rut"],
                    capitalizacion = KeyboardCapitalization.Characters,
                    transformacionVisual = RutVisualTransformation()
                )

                CampoRegistro(
                    etiqueta = if (esEmpresa) "Razón Social" else "Nombre (solo letras)",
                    valor = estado.nombre,
                    onCambio = { viewModel.cambiarCampo("nombre", it) },
                    error = estado.errores["nombre"],
                    capitalizacion = KeyboardCapitalization.Words
                )

                CampoRegistro(
                    etiqueta = if (esEmpresa) "Tipo de sociedad (ej. SpA, Ltda.)" else "Apellido (solo letras)",
                    valor = estado.apellido,
                    onCambio = { viewModel.cambiarCampo("apellido", it) },
                    error = estado.errores["apellido"],
                    capitalizacion = KeyboardCapitalization.Words
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                TituloSeccion("3. Contacto")

                CampoRegistro(
                    etiqueta = "Correo electrónico (recibirá clave provisoria)",
                    valor = estado.correo,
                    onCambio = { viewModel.cambiarCampo("correo", it) },
                    error = estado.errores["correo"],
                    tipoTeclado = KeyboardType.Email
                )

                if (esAsegurado) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    TituloSeccion("4. Seguro y Ubicación")

                    SelectorDesplegable(
                        etiqueta = "Aseguradora",
                        seleccionado = estado.aseguradora,
                        opciones = RegistroViewModel.ASEGURADORAS,
                        onSeleccionar = { viewModel.cambiarCampo("aseguradora", it) },
                        error = estado.errores["aseguradora"]
                    )

                    SelectorDesplegable(
                        etiqueta = "Región",
                        seleccionado = estado.region,
                        opciones = RegistroViewModel.REGIONES_CHILE,
                        onSeleccionar = { viewModel.cambiarCampo("region", it) },
                        error = estado.errores["region"]
                    )

                    CampoRegistro(
                        etiqueta = "Dirección (Calle y número - opcional)",
                        valor = estado.direccion,
                        onCambio = { viewModel.cambiarCampo("direccion", it) },
                        error = estado.errores["direccion"]
                    )
                }

                if (estado.errorGeneral != null) {
                    Text(
                        text = estado.errorGeneral!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = { viewModel.registrar() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    enabled = !estado.guardando
                ) {
                    if (estado.guardando) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Crear cuenta y enviar clave")
                    }
                }
            }
        }
    }
}

@Composable
private fun TituloSeccion(texto: String) {
    Text(
        text = texto,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectorDesplegable(
    etiqueta: String,
    seleccionado: String,
    opciones: List<String>,
    onSeleccionar: (String) -> Unit,
    error: String?
) {
    var expandido by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expandido,
        onExpandedChange = { expandido = !expandido },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = seleccionado,
            onValueChange = {},
            readOnly = true,
            label = { Text(etiqueta) },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandido)
            },
            isError = error != null,
            supportingText = if (error != null) {
                { Text(error) }
            } else {
                null
            },
            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )

        ExposedDropdownMenu(
            expanded = expandido,
            onDismissRequest = { expandido = false }
        ) {
            opciones.forEach { opcion ->
                DropdownMenuItem(
                    text = { Text(opcion) },
                    onClick = {
                        onSeleccionar(opcion)
                        expandido = false
                    }
                )
            }
        }
    }
}

@Composable
private fun CampoRegistro(
    etiqueta: String,
    valor: String,
    onCambio: (String) -> Unit,
    error: String?,
    tipoTeclado: KeyboardType = KeyboardType.Text,
    capitalizacion: KeyboardCapitalization = KeyboardCapitalization.None,
    transformacionVisual: VisualTransformation = VisualTransformation.None
) {
    OutlinedTextField(
        value = valor,
        onValueChange = onCambio,
        label = { Text(etiqueta) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        isError = error != null,
        supportingText = if (error != null) {
            { Text(error) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = tipoTeclado,
            capitalization = capitalizacion
        ),
        visualTransformation = transformacionVisual
    )
}