package com.simreports.actividad;

import com.simreports.seguridad.UsuarioAutenticado;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * Registro de actividad — D-025 (spec 12). Quién, cuándo, desde qué IP y qué
 * hizo. <b>Nunca</b> recibe contenido de los archivos: quien llama solo pasa
 * periodos, títulos de error y nombres de usuario.
 *
 * <p>Si no se puede guardar, solo se anota en el log: registrar la actividad
 * nunca hace fallar lo que el usuario estaba haciendo.</p>
 */
@Service
public class ActividadService {

    public static final int TAMANO_PAGINA = 50;
    private static final Logger log = LoggerFactory.getLogger(ActividadService.class);

    private final ActividadRepository repositorio;
    private final Clock reloj;

    public ActividadService(ActividadRepository repositorio, Clock reloj) {
        this.repositorio = Objects.requireNonNull(repositorio, "repositorio");
        this.reloj = Objects.requireNonNull(reloj, "reloj");
    }

    /** Acción de quien tiene la sesión en esta petición. */
    public void registrar(TipoActividad tipo, String detalle) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UsuarioAutenticado u) {
            registrar(tipo, u.getId(), u.getUsername(), detalle);
        } else {
            registrar(tipo, null, "—", detalle);
        }
    }

    /** Acción de un usuario dado (al entrar, todavía no hay sesión). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrar(TipoActividad tipo, Long usuarioId, String nombreUsuario, String detalle) {
        try {
            repositorio.save(new Actividad(Instant.now(reloj).truncatedTo(ChronoUnit.MICROS), usuarioId,
                    nombreUsuario == null || nombreUsuario.isBlank() ? "—" : nombreUsuario, tipo,
                    detalle == null ? "" : detalle, ipActual()));
        } catch (RuntimeException e) {
            log.warn("No se pudo registrar la actividad {} de {}: {}", tipo, nombreUsuario, e.getMessage());
        }
    }

    /** Página {@code pagina} (desde 0), la más reciente primero. */
    @Transactional(readOnly = true)
    public Page<Actividad> buscar(Long usuarioId, TipoActividad tipo, int pagina) {
        return repositorio.buscar(usuarioId, tipo, PageRequest.of(Math.max(pagina, 0), TAMANO_PAGINA));
    }

    /** IP del cliente; detrás de Render la resuelve Tomcat con X-Forwarded-For. */
    private static String ipActual() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes atributos) {
            HttpServletRequest req = atributos.getRequest();
            return req.getRemoteAddr();
        }
        return null;
    }
}
