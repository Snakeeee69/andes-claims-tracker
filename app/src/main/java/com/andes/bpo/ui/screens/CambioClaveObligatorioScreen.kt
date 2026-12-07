package com.andes.bpo.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.andes.bpo.utils.SesionUsuario
import com.andes.bpo.viewmodel.LoginViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CambioClaveObligatorioScreen(
    navController: NavController,
    viewModel: LoginViewModel = viewModel()
) {
    var codigoVerificacion by remember { mutableStateOf("") }
    var nuevaClave by remember { mutableStateOf("") }
    var confirmarClave by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = true) {
        error = "Debes cambiar tu contraseña provisoria antes de continuar."
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Activación de cuenta y cambio de clave") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Ingresaste con una clave temporal",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Ingresa el código de verificación que llegó a tu correo junto con tu nueva contraseña personal.",
                style = MaterialTheme.typography.bodyMedium
            )

            OutlinedTextField(
                value = codigoVerificacion,
                onValueChange = { codigoVerificacion = it.trim().uppercase(); error = null },
                label = { Text("Código de verificación (del correo)") },
                placeholder = { Text("Ej: A8F3K9") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                isError = error != null && codigoVerificacion.isBlank(),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = nuevaClave,
                onValueChange = { nuevaClave = it; error = null },
                label = { Text("Nueva contraseña") },
                supportingText = { Text("Mínimo 8 caracteres, letras y números") },
                visualTransformation = PasswordVisualTransformation(),
                isError = error != null,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = confirmarClave,
                onValueChange = { confirmarClave = it; error = null },
                label = { Text("Confirmar nueva contraseña") },
                visualTransformation = PasswordVisualTransformation(),
                isError = error != null,
                supportingText = { error?.let { Text(it) } },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Button(
                onClick = {
                    if (codigoVerificacion.length < 4) {
                        error = "Ingresa el código de verificación enviado a tu correo"
                        return@Button
                    }
                    viewModel.completarCambioClaveObligatorio(
                        codigoVerificacion = codigoVerificacion,
                        nuevaClave = nuevaClave,
                        confirmarClave = confirmarClave,
                        onExito = {
                            val usuario = SesionUsuario.obtenerSesion()
                            val destino = when {
                                usuario?.rol?.startsWith("ASEGURADO") == true -> "tracking/${usuario.rut}"
                                usuario?.rol?.startsWith("LIQUIDADOR") == true -> "panel_liquidador"
                                usuario?.rol == "ANALISTA" -> "panel_analista"
                                usuario?.rol == "ADMINISTRADOR" -> "panel_admin"
                                else -> "login"
                            }
                            navController.navigate(destino) {
                                popUpTo(0) { inclusive = true }
                            }
                        },
                        onError = { error = it }
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Verificar código y guardar contraseña")
            }
        }
    }
}