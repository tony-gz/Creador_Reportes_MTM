package com.simreports.actividad;

/** Qué se registra — D-025 (spec 12). */
public enum TipoActividad {
    ENTRADA,
    ENTRADA_FALLIDA,
    BLOQUEO,
    SALIDA,
    /** La app cerró la sesión porque al usuario le cambiaron la contraseña, el rol o el estado. */
    SESION_CERRADA,
    PASSWORD_CAMBIADA,
    REPORTE_GENERADO,
    REPORTE_FALLIDO,
    PLANTILLA_REVISADA,
    PLANTILLA_RECHAZADA,
    USUARIO_CREADO,
    USUARIO_ACTIVADO,
    USUARIO_DESACTIVADO,
    USUARIO_DESBLOQUEADO,
    ROL_CAMBIADO,
    PASSWORD_RESTABLECIDA
}
