package com.simreports.admin;

import com.simreports.PostgresEmbebido;
import com.simreports.SesionesDePrueba;
import com.simreports.actividad.Actividad;
import com.simreports.actividad.ActividadRepository;
import com.simreports.actividad.TipoActividad;
import com.simreports.reportes.ArchivosDePruebaPublicos;
import com.simreports.usuarios.Rol;
import com.simreports.usuarios.Usuario;
import com.simreports.usuarios.UsuarioRepository;
import com.simreports.usuarios.UsuarioService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.Comparator;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Registro de actividad — Fase 4 punto 4 (spec 12, D-025). */
@SpringBootTest
@AutoConfigureMockMvc
class ActividadTest extends PostgresEmbebido {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioService usuarios;
    @Autowired
    private UsuarioRepository repositorio;
    @Autowired
    private ActividadRepository actividad;

    private Usuario jefa;
    private RequestPostProcessor comoJefa;

    @BeforeEach
    void preparar() {
        actividad.deleteAll();
        repositorio.deleteAll();
        jefa = SesionesDePrueba.usuarioListo(usuarios, "jefa", Rol.SUPERADMIN);
        comoJefa = SesionesDePrueba.sesion(jefa);
    }

    @AfterEach
    void limpiar() {
        actividad.deleteAll();
        repositorio.deleteAll();
    }

    private List<Actividad> registradas() {
        return actividad.findAll().stream().sorted(Comparator.comparing(Actividad::getId)).toList();
    }

    @Test
    void registraEntradasFallosYBloqueoSinGuardarLoTecleadoComoUsuarioInexistente() throws Exception {
        SesionesDePrueba.usuarioListo(usuarios, "ana", Rol.USUARIO);

        mvc.perform(post("/api/sesion/entrar").param("usuario", "ana").param("password", SesionesDePrueba.DEFINITIVA).with(csrf()));
        mvc.perform(post("/api/sesion/entrar").param("usuario", "mi-clave-secreta").param("password", "x").with(csrf()));
        for (int i = 0; i < UsuarioService.MAXIMO_INTENTOS; i++) {
            mvc.perform(post("/api/sesion/entrar").param("usuario", "ana").param("password", "mala-" + i).with(csrf()));
        }

        List<Actividad> lista = registradas();
        assertThat(lista).extracting(Actividad::getTipo).containsExactly(
                TipoActividad.ENTRADA, TipoActividad.ENTRADA_FALLIDA,
                TipoActividad.ENTRADA_FALLIDA, TipoActividad.ENTRADA_FALLIDA, TipoActividad.ENTRADA_FALLIDA,
                TipoActividad.ENTRADA_FALLIDA, TipoActividad.BLOQUEO);
        assertThat(lista.get(0).getNombreUsuario()).isEqualTo("ana");
        assertThat(lista.get(0).getIp()).isNotBlank();
        assertThat(lista.get(1).getNombreUsuario()).isEqualTo("—");
        assertThat(lista.get(1).getUsuarioId()).isNull();
        assertThat(lista).noneMatch(a -> (a.getNombreUsuario() + a.getDetalle()).contains("mi-clave-secreta"));
        assertThat(lista.get(2).getDetalle()).isEqualTo("Contraseña incorrecta (intento 1 de 5)");
        assertThat(lista.get(6).getDetalle()).startsWith("Bloqueado 15 minutos");
    }

    @Test
    void registraElReporteSinNadaDelContenidoDeLosArchivos() throws Exception {
        mvc.perform(multipart("/api/reportes")
                        .file(new MockMultipartFile("plantilla", "p.xlsx", null, ArchivosDePruebaPublicos.plantilla()))
                        .file(new MockMultipartFile("alestra", "a.xlsx", null, ArchivosDePruebaPublicos.alestra()))
                        .file(new MockMultipartFile("telcel", "t.csv", "text/csv", ArchivosDePruebaPublicos.telcel()))
                        .file(new MockMultipartFile("att", "att.csv", "text/csv", ArchivosDePruebaPublicos.att()))
                        .param("anio", "2026").param("mes", "10").with(comoJefa).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(multipart("/api/reportes")
                        .file(new MockMultipartFile("plantilla", "p.xlsx", null, ArchivosDePruebaPublicos.plantilla()))
                        .file(new MockMultipartFile("alestra", "a.xlsx", null, ArchivosDePruebaPublicos.alestra()))
                        .file(new MockMultipartFile("telcel", "t.csv", "text/csv", ArchivosDePruebaPublicos.telcelTablaDinamica()))
                        .file(new MockMultipartFile("att", "att.csv", "text/csv", ArchivosDePruebaPublicos.att()))
                        .param("anio", "2026").param("mes", "10").with(comoJefa).with(csrf()))
                .andExpect(status().isBadRequest());

        List<Actividad> lista = registradas();
        assertThat(lista).extracting(Actividad::getTipo)
                .containsExactly(TipoActividad.REPORTE_GENERADO, TipoActividad.REPORTE_FALLIDO);
        assertThat(lista.get(0).getDetalle()).isEqualTo("Octubre 2026 · los totales cuadran · 2 claves con consumo sin cliente");
        assertThat(lista.get(1).getDetalle()).isEqualTo("Octubre 2026 · archivo de Telcel con formato inválido");
        assertThat(lista).allMatch(a -> a.getNombreUsuario().equals("jefa"));
        assertThat(lista).noneMatch(a -> a.getDetalle().matches(".*\\d{10,}.*"));
    }

    @Test
    void registraLasAccionesDelSuperadminYLasConsultaConFiltrosYPaginas() throws Exception {
        mvc.perform(post("/api/admin/usuarios").with(comoJefa).with(csrf())
                        .contentType("application/json").content("{\"usuario\":\"beto\",\"nombreCompleto\":\"Beto\",\"rol\":\"USUARIO\"}"))
                .andExpect(status().isCreated());
        Usuario beto = usuarios.buscar("beto").orElseThrow();
        mvc.perform(post("/api/admin/usuarios/" + beto.getId() + "/activo").with(comoJefa).with(csrf())
                .contentType("application/json").content("{\"activo\":false}")).andExpect(status().isOk());

        mvc.perform(get("/api/admin/actividad").with(comoJefa))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.elementos[*].tipo", contains("USUARIO_DESACTIVADO", "USUARIO_CREADO")))
                .andExpect(jsonPath("$.elementos[0].detalle").value("Desactivó a beto"))
                .andExpect(jsonPath("$.elementos[0].nombreUsuario").value("jefa"));
        mvc.perform(get("/api/admin/actividad").param("tipo", "USUARIO_CREADO").with(comoJefa))
                .andExpect(jsonPath("$.elementos", hasSize(1)));
        mvc.perform(get("/api/admin/actividad").param("usuarioId", String.valueOf(beto.getId())).with(comoJefa))
                .andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/admin/actividad").param("pagina", "1").with(comoJefa))
                .andExpect(jsonPath("$.pagina").value(1))
                .andExpect(jsonPath("$.totalPaginas").value(1))
                .andExpect(jsonPath("$.elementos", hasSize(0)));
        mvc.perform(get("/api/admin/actividad/tipos").with(comoJefa))
                .andExpect(jsonPath("$[0]").value("ENTRADA"));
    }
}
