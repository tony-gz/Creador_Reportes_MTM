package com.simreports.usuarios;

import java.security.SecureRandom;

/**
 * Contraseñas temporales al azar, p. ej. {@code k7mq-x3ta-9pwe}: 12 caracteres
 * sin los que se confunden (0/o, 1/l/i), fáciles de dictar o copiar.
 */
public final class GeneradorPassword {

    private static final String ALFABETO = "abcdefghjkmnpqrstuvwxyz23456789";
    private static final SecureRandom AZAR = new SecureRandom();

    private GeneradorPassword() {
    }

    public static String temporal() {
        StringBuilder sb = new StringBuilder(14);
        for (int i = 0; i < 12; i++) {
            if (i > 0 && i % 4 == 0) {
                sb.append('-');
            }
            sb.append(ALFABETO.charAt(AZAR.nextInt(ALFABETO.length())));
        }
        return sb.toString();
    }
}
