package com.stellar.musicplayer.ui

import androidx.compose.runtime.Composable

/*
 * Apoyo al desarrollo en la versión de GOOGLE PLAY.
 *
 * Por ahora no muestra nada: las reglas de Google limitan los enlaces a otras formas de pago.
 * Aquí irá la propina con el sistema de cobro de Google cuando la app esté dada de alta en Play Console.
 *
 * La versión de GitHub tiene su propio archivo con los mismos nombres: app/src/github/.../ui/Support.kt.
 * Las funciones deben llamarse igual en los dos, porque el resto de la app las usa sin saber cuál versión es.
 */

/** Aviso que aparece tras muchos minutos escuchados. En esta versión no sale. */
@Composable
fun DonationPrompt() = Unit

/** Botón de apoyo en Ajustes → Acerca de. En esta versión no sale. */
@Composable
fun SupportButton() = Unit
