package com.simreports.admin;

import com.simreports.usuarios.Rol;
import com.simreports.usuarios.Usuario;

import java.time.Instant;

/** Un usuario en la pantalla del superadmin. {@code passwordTemporal} solo al crear o restablecer. */
public record UsuarioAdminRespuesta(
        Long id,
        String usuario,
        String nombreCompleto,
        Rol rol,
        boolean activo,
        boolean debeCambiarPassword,
        Instant bloqueadoHasta,
        Instant ultimoAcceso,
        Instant fechaCreacion,
        String passwordTemporal) {

    static UsuarioAdminRespuesta de(Usuario u, Instant ahora) {
        return de(u, ahora, null);
    }

    static UsuarioAdminRespuesta de(Usuario u, Instant ahora, String passwordTemporal) {
        return new UsuarioAdminRespuesta(u.getId(), u.getNombreUsuario(), u.getNombreCompleto(), u.getRol(),
                u.isActivo(), u.isDebeCambiarPassword(), u.bloqueadoEn(ahora) ? u.getBloqueadoHasta() : null,
                u.getUltimoAcceso(), u.getFechaCreacion(), passwordTemporal);
    }
}
