package com.simreports.actividad;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Una acción registrada — D-025 (spec 12). Solo se inserta; nunca se modifica. */
@Entity
@Table(name = "actividad")
public class Actividad {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant fecha;

    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(name = "nombre_usuario", nullable = false, length = 50)
    private String nombreUsuario;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private TipoActividad tipo;

    @Column(nullable = false, length = 500)
    private String detalle;

    @Column(length = 64)
    private String ip;

    protected Actividad() {
        // JPA
    }

    Actividad(Instant fecha, Long usuarioId, String nombreUsuario, TipoActividad tipo, String detalle, String ip) {
        this.fecha = fecha;
        this.usuarioId = usuarioId;
        this.nombreUsuario = recortar(nombreUsuario, 50);
        this.tipo = tipo;
        this.detalle = recortar(detalle, 500);
        this.ip = recortar(ip, 64);
    }

    private static String recortar(String texto, int maximo) {
        if (texto == null) {
            return null;
        }
        return texto.length() <= maximo ? texto : texto.substring(0, maximo - 1) + "…";
    }

    public Long getId() {
        return id;
    }

    public Instant getFecha() {
        return fecha;
    }

    public Long getUsuarioId() {
        return usuarioId;
    }

    public String getNombreUsuario() {
        return nombreUsuario;
    }

    public TipoActividad getTipo() {
        return tipo;
    }

    public String getDetalle() {
        return detalle;
    }

    public String getIp() {
        return ip;
    }
}
