package com.simreports.admin;

import com.simreports.actividad.Actividad;
import com.simreports.actividad.ActividadService;
import com.simreports.actividad.TipoActividad;
import com.simreports.seguridad.UsuarioAutenticado;
import com.simreports.usuarios.Rol;
import com.simreports.usuarios.Usuario;
import com.simreports.usuarios.UsuarioService;
import com.simreports.web.SolicitudInvalidaException;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Pantallas del superadmin — Fase 4 puntos 3 y 4 (spec 12, D-024/D-025).
 * {@code /api/admin/**} solo lo puede usar un SUPERADMIN ({@code ConfiguracionSeguridad}).
 * Toda acción sobre un usuario queda en la actividad.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final UsuarioService usuarios;
    private final ActividadService actividad;

    public AdminController(UsuarioService usuarios, ActividadService actividad) {
        this.usuarios = Objects.requireNonNull(usuarios, "usuarios");
        this.actividad = Objects.requireNonNull(actividad, "actividad");
    }

    /** Cuerpo de alta. */
    public record AltaSolicitud(String usuario, String nombreCompleto, Rol rol) {
    }

    /** Cuerpo de {@code /activo}. */
    public record ActivoSolicitud(Boolean activo) {
    }

    /** Cuerpo de {@code /rol}. */
    public record RolSolicitud(Rol rol) {
    }

    /** Página de actividad. */
    public record PaginaActividad(List<Actividad> elementos, int pagina, int totalPaginas, long total) {

        static PaginaActividad de(Page<Actividad> p) {
            return new PaginaActividad(p.getContent(), p.getNumber(), p.getTotalPages(), p.getTotalElements());
        }
    }

    @GetMapping("/usuarios")
    public List<UsuarioAdminRespuesta> listar() {
        Instant ahora = usuarios.horaActual();
        return usuarios.listar().stream().map(u -> UsuarioAdminRespuesta.de(u, ahora)).toList();
    }

    /** Alta con contraseña temporal al azar, que viene en la respuesta (solo esta vez). */
    @PostMapping("/usuarios")
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioAdminRespuesta crear(@RequestBody AltaSolicitud solicitud) {
        UsuarioService.ConPasswordTemporal r = usuarios.crearConTemporal(
                solicitud.usuario(), solicitud.nombreCompleto(), solicitud.rol());
        actividad.registrar(TipoActividad.USUARIO_CREADO, "Creó a " + r.usuario().getNombreUsuario()
                + " (" + r.usuario().getRol() + ")");
        return UsuarioAdminRespuesta.de(r.usuario(), usuarios.horaActual(), r.passwordTemporal());
    }

    @PostMapping("/usuarios/{id}/activo")
    public UsuarioAdminRespuesta cambiarActivo(@AuthenticationPrincipal UsuarioAutenticado yo, @PathVariable Long id,
                                               @RequestBody ActivoSolicitud solicitud) {
        if (solicitud.activo() == null) {
            throw new SolicitudInvalidaException("Falta 'activo'.");
        }
        Usuario u = usuarios.cambiarActivo(yo.getId(), id, solicitud.activo());
        actividad.registrar(u.isActivo() ? TipoActividad.USUARIO_ACTIVADO : TipoActividad.USUARIO_DESACTIVADO,
                (u.isActivo() ? "Activó a " : "Desactivó a ") + u.getNombreUsuario());
        return UsuarioAdminRespuesta.de(u, usuarios.horaActual());
    }

    @PostMapping("/usuarios/{id}/rol")
    public UsuarioAdminRespuesta cambiarRol(@AuthenticationPrincipal UsuarioAutenticado yo, @PathVariable Long id,
                                            @RequestBody RolSolicitud solicitud) {
        Usuario u = usuarios.cambiarRol(yo.getId(), id, solicitud.rol());
        actividad.registrar(TipoActividad.ROL_CAMBIADO, "Cambió el rol de " + u.getNombreUsuario() + " a " + u.getRol());
        return UsuarioAdminRespuesta.de(u, usuarios.horaActual());
    }

    /** Nueva contraseña temporal al azar, en la respuesta (solo esta vez). */
    @PostMapping("/usuarios/{id}/restablecer")
    public UsuarioAdminRespuesta restablecer(@AuthenticationPrincipal UsuarioAutenticado yo, @PathVariable Long id) {
        UsuarioService.ConPasswordTemporal r = usuarios.restablecer(yo.getId(), id);
        actividad.registrar(TipoActividad.PASSWORD_RESTABLECIDA, "Restableció la contraseña de " + r.usuario().getNombreUsuario());
        return UsuarioAdminRespuesta.de(r.usuario(), usuarios.horaActual(), r.passwordTemporal());
    }

    @PostMapping("/usuarios/{id}/desbloquear")
    public UsuarioAdminRespuesta desbloquear(@PathVariable Long id) {
        Usuario u = usuarios.desbloquear(id);
        actividad.registrar(TipoActividad.USUARIO_DESBLOQUEADO, "Desbloqueó a " + u.getNombreUsuario());
        return UsuarioAdminRespuesta.de(u, usuarios.horaActual());
    }

    /** Actividad, la más reciente primero; filtros opcionales por usuario y tipo. */
    @GetMapping("/actividad")
    public PaginaActividad actividad(@RequestParam(required = false) Long usuarioId,
                                     @RequestParam(required = false) TipoActividad tipo,
                                     @RequestParam(defaultValue = "0") int pagina) {
        return PaginaActividad.de(actividad.buscar(usuarioId, tipo, pagina));
    }

    /** Los tipos de actividad, para el filtro de la pantalla. */
    @GetMapping("/actividad/tipos")
    public TipoActividad[] tipos() {
        return TipoActividad.values();
    }
}
