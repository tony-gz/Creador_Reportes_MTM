package com.simreports.usuarios;

import com.simreports.web.SolicitudInvalidaException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Usuarios y contraseñas — D-024 y D-026 (spec 12).
 *
 * <ul>
 *   <li>Nombre de usuario: 3 a 50 caracteres {@code a-z 0-9 . _ -}, se guarda
 *       en minúsculas.</li>
 *   <li>Contraseñas con BCrypt ({@link PoliticaPassword}). Las que asigna
 *       otra persona (alta, restablecer) son temporales: hay que cambiarlas al
 *       entrar.</li>
 *   <li>{@value #MAXIMO_INTENTOS} intentos fallidos seguidos bloquean el
 *       usuario {@link #BLOQUEO}.</li>
 * </ul>
 */
@Service
public class UsuarioService {

    public static final int MAXIMO_INTENTOS = 5;
    public static final Duration BLOQUEO = Duration.ofMinutes(15);
    private static final Pattern NOMBRE_VALIDO = Pattern.compile("[a-z0-9._-]{3,50}");

    private final UsuarioRepository repositorio;
    private final PasswordEncoder encoder;
    private final Clock reloj;

    public UsuarioService(UsuarioRepository repositorio, PasswordEncoder encoder, Clock reloj) {
        this.repositorio = Objects.requireNonNull(repositorio, "repositorio");
        this.encoder = Objects.requireNonNull(encoder, "encoder");
        this.reloj = Objects.requireNonNull(reloj, "reloj");
    }

    public static String normalizar(String nombreUsuario) {
        return nombreUsuario == null ? "" : nombreUsuario.strip().toLowerCase(Locale.ROOT);
    }

    /** Postgres guarda microsegundos: así lo que queda en memoria es igual a lo que se relee. */
    Instant ahora() {
        return Instant.now(reloj).truncatedTo(ChronoUnit.MICROS);
    }

    /** Alta con contraseña temporal. */
    @Transactional
    public Usuario crear(String nombreUsuario, String nombreCompleto, String passwordTemporal, Rol rol) {
        String nombre = normalizar(nombreUsuario);
        String completo = nombreCompleto == null ? "" : nombreCompleto.strip();
        List<String> problemas = new ArrayList<>();
        if (!NOMBRE_VALIDO.matcher(nombre).matches()) {
            problemas.add("El nombre de usuario debe tener de 3 a 50 caracteres: letras sin acentos, números, punto, guion o guion bajo.");
        } else if (repositorio.findByNombreUsuario(nombre).isPresent()) {
            problemas.add("Ya existe el usuario '" + nombre + "'.");
        }
        if (completo.isEmpty() || completo.length() > 100) {
            problemas.add("El nombre completo es obligatorio (máximo 100 caracteres).");
        }
        if (rol == null) {
            problemas.add("Falta el rol.");
        }
        problemas.addAll(PoliticaPassword.problemas(passwordTemporal, nombre));
        if (!problemas.isEmpty()) {
            throw new SolicitudInvalidaException(problemas);
        }
        return repositorio.save(new Usuario(nombre, completo, encoder.encode(passwordTemporal), rol, ahora()));
    }

    /** El propio usuario cambia su contraseña; deja de ser temporal. */
    @Transactional
    public Usuario cambiarPasswordPropia(Long id, String actual, String nueva) {
        Usuario usuario = repositorio.findById(id)
                .orElseThrow(() -> new SolicitudInvalidaException("El usuario ya no existe."));
        if (actual == null || !encoder.matches(actual, usuario.getPasswordHash())) {
            throw new SolicitudInvalidaException("La contraseña actual no es correcta.");
        }
        List<String> problemas = new ArrayList<>(PoliticaPassword.problemas(nueva, usuario.getNombreUsuario()));
        if (problemas.isEmpty() && encoder.matches(nueva, usuario.getPasswordHash())) {
            problemas.add("La contraseña nueva debe ser distinta de la actual.");
        }
        if (!problemas.isEmpty()) {
            throw new SolicitudInvalidaException(problemas);
        }
        usuario.cambiarPassword(encoder.encode(nueva), false, ahora());
        return usuario;
    }

    /** Contraseña incorrecta: cuenta el intento y bloquea al llegar al máximo. */
    @Transactional
    public void registrarFallo(String nombreUsuario) {
        repositorio.findByNombreUsuario(normalizar(nombreUsuario))
                .ifPresent(u -> u.registrarFallo(MAXIMO_INTENTOS, ahora().plus(BLOQUEO)));
    }

    /** Entrada correcta: reinicia los intentos y guarda la hora. */
    @Transactional
    public void registrarAcceso(String nombreUsuario) {
        repositorio.findByNombreUsuario(normalizar(nombreUsuario)).ifPresent(u -> u.registrarAcceso(ahora()));
    }

    // ---------- Administración (superadmin, D-024) ----------

    /** Todos, por nombre de usuario. */
    @Transactional(readOnly = true)
    public List<Usuario> listar() {
        return repositorio.findAllByOrderByNombreUsuarioAsc();
    }

    /** Alta con una contraseña temporal al azar; devuelve el usuario y esa contraseña (solo se ve una vez). */
    @Transactional
    public ConPasswordTemporal crearConTemporal(String nombreUsuario, String nombreCompleto, Rol rol) {
        String temporal = GeneradorPassword.temporal();
        return new ConPasswordTemporal(crear(nombreUsuario, nombreCompleto, temporal, rol), temporal);
    }

    /** Nueva contraseña temporal al azar; desbloquea y cierra sus sesiones. */
    @Transactional
    public ConPasswordTemporal restablecer(Long actorId, Long id) {
        Usuario u = otro(actorId, id, "restablecer tu propia contraseña (usa \"Mi cuenta\")");
        String temporal = GeneradorPassword.temporal();
        u.cambiarPassword(encoder.encode(temporal), true, ahora());
        return new ConPasswordTemporal(u, temporal);
    }

    /** Activa o desactiva; desactivar cierra sus sesiones. */
    @Transactional
    public Usuario cambiarActivo(Long actorId, Long id, boolean activo) {
        Usuario u = otro(actorId, id, "desactivarte a ti mismo");
        u.setActivo(activo);
        return u;
    }

    /** Cambia el rol; cierra sus sesiones para que entre con el rol nuevo. */
    @Transactional
    public Usuario cambiarRol(Long actorId, Long id, Rol rol) {
        if (rol == null) {
            throw new SolicitudInvalidaException("Falta el rol.");
        }
        Usuario u = otro(actorId, id, "cambiar tu propio rol");
        u.setRol(rol);
        return u;
    }

    /** Quita el bloqueo por intentos fallidos sin cambiar la contraseña. */
    @Transactional
    public Usuario desbloquear(Long id) {
        Usuario u = repositorio.findById(id).orElseThrow(() -> new SolicitudInvalidaException("El usuario no existe."));
        u.desbloquear();
        return u;
    }

    /**
     * El usuario {@code id}, siempre que no sea quien actúa: así el superadmin
     * no puede quitarse a sí mismo el acceso ni el rol, y siempre queda al
     * menos uno activo.
     */
    private Usuario otro(Long actorId, Long id, String queNoPuede) {
        if (Objects.equals(actorId, id)) {
            throw new SolicitudInvalidaException("No puedes " + queNoPuede + ".");
        }
        return repositorio.findById(id).orElseThrow(() -> new SolicitudInvalidaException("El usuario no existe."));
    }

    /** Un usuario y la contraseña temporal que se le acaba de asignar. */
    public record ConPasswordTemporal(Usuario usuario, String passwordTemporal) {
    }

    @Transactional(readOnly = true)
    public Optional<Usuario> buscar(Long id) {
        return repositorio.findById(id);
    }

    @Transactional(readOnly = true)
    public Optional<Usuario> buscar(String nombreUsuario) {
        return repositorio.findByNombreUsuario(normalizar(nombreUsuario));
    }

    @Transactional(readOnly = true)
    public boolean hayUsuarios() {
        return repositorio.count() > 0;
    }

    public Instant horaActual() {
        return ahora();
    }
}
