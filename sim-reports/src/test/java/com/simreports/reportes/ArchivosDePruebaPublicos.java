package com.simreports.reportes;

/** Acceso desde otros paquetes de test a {@link ArchivosDePrueba} (que es package-private). */
public final class ArchivosDePruebaPublicos {

    private ArchivosDePruebaPublicos() {
    }

    public static byte[] plantilla() {
        return ArchivosDePrueba.plantilla();
    }

    public static byte[] alestra() {
        return ArchivosDePrueba.alestra();
    }

    public static byte[] telcel() {
        return ArchivosDePrueba.telcel();
    }

    public static byte[] telcelTablaDinamica() {
        return ArchivosDePrueba.telcelTablaDinamica();
    }

    public static byte[] att() {
        return ArchivosDePrueba.att();
    }
}
