package com.simreports.plantilla;

import com.simreports.actividad.ActividadService;
import com.simreports.actividad.TipoActividad;
import com.simreports.core.plantilla.MapeoPlantilla;
import com.simreports.core.plantilla.PlantillaInvalidaException;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Objects;

/**
 * Revisar la plantilla sin guardarla — D-023 (spec 12). Con problemas → 400
 * con la lista {@code problemas} ({@code ManejadorErrores}). Queda en la
 * actividad (D-025) solo cuántas tablas o problemas hubo.
 */
@RestController
@RequestMapping("/api/plantilla")
public class PlantillaController {

    private final PlantillaService servicio;
    private final ActividadService actividad;

    public PlantillaController(PlantillaService servicio, ActividadService actividad) {
        this.servicio = Objects.requireNonNull(servicio, "servicio no puede ser null");
        this.actividad = Objects.requireNonNull(actividad, "actividad no puede ser null");
    }

    /** Cómo lee la app la plantilla del campo {@code plantilla}: hojas, tablas y columnas. */
    @PostMapping(path = "/revisar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public MapeoPlantilla revisar(@RequestParam("plantilla") MultipartFile plantilla) {
        try {
            MapeoPlantilla mapeo = servicio.revisar(plantilla.getBytes());
            actividad.registrar(TipoActividad.PLANTILLA_REVISADA, mapeo.tablas().size() + " tablas reconocidas");
            return mapeo;
        } catch (PlantillaInvalidaException e) {
            actividad.registrar(TipoActividad.PLANTILLA_RECHAZADA, e.getProblemas().size() + " problema(s)");
            throw e;
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer el archivo subido", e);
        }
    }
}
