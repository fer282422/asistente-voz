package com.asistentevoz.app

import android.service.notification.NotificationListenerService

/**
 * Android solo deja mover la reproducción de otra app a quien tiene "acceso a
 * notificaciones", y para pedirlo hace falta este servicio. Está vacío a
 * propósito: la app no lee ninguna notificación.
 */
class AccesoMultimedia : NotificationListenerService()
