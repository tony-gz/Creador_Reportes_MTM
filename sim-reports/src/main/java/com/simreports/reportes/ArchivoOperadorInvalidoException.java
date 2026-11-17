package com.simreports.reportes;

import com.simreports.core.ArchivoFormatoInvalidoException;

/** Archivo de un operador que no se reconoce; dice cuál, para el mensaje y la actividad. */
public class ArchivoOperadorInvalidoException extends ArchivoFormatoInvalidoException {

    private final String operador;

    public ArchivoOperadorInvalidoException(String operador, String mensaje, Throwable causa) {
        super(mensaje, causa);
        this.operador = operador;
    }

    public String getOperador() {
        return operador;
    }
}
