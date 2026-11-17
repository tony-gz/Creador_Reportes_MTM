package com.simreports.admin;

import com.simreports.PostgresEmbebido;
import com.simreports.SesionesDePrueba;
import com.simreports.actividad.ActividadRepository;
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
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Administración de usuarios por el superadmin — Fase 4 punto 3 (spec 12, D-024). */
@SpringBootTest
@AutoConfigureMockMvc
class AdminTest extends PostgresEmbebido {

    private static final String TEMPORAL = "[a-hj-km-np-z2-9]{4}-[a-hj-km-np-z2-9]{4}-[a-hj-km-np-z2-9]{4}";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UsuarioService usuarios;
    @Autowired
    private UsuarioRepository repositorio;
    @Autowired
    private ActividadRepository actividad;

    private final JsonMapper json = JsonMapper.builder().build();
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

    private ResultActions postJson(String url, String cuerpo) throws Exception {
        return mvc.perform(post(url).with(comoJefa).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    /** Lo crea por la API y le pone la contraseña definitiva de prueba; devuelve su id. */
    private long crear(String usuario, String rol) throws Exception {
        String r = postJson("/api/admin/usuarios",
                "{\"usuario\":\"" + usuario + "\",\"nombreCompleto\":\"Nombre " + usuario + "\",\"rol\":\"" + rol + "\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = json.readTree(r).get("id").asLong();
        usuarios.cambiarPasswordPropia(id, json.readTree(r).get("passwordTemporal").asString(), SesionesDePrueba.DEFINITIVA);
        return id;
    }

    @Test
    void creaUnUsuarioConContrasenaTemporalAlAzarQueSoloSeVeUnaVez() throws Exception {
        String r = postJson("/api/admin/usuarios", "{\"usuario\":\"Ana.Lopez\",\"nombreCompleto\":\"Ana López\",\"rol\":\"USUARIO\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.usuario").value("ana.lopez"))
                .andExpect(jsonPath("$.debeCambiarPassword").value(true))
                .andExpect(jsonPath("$.passwordTemporal", matchesPattern(TEMPORAL)))
                .andReturn().getResponse().getContentAsString();
        String temporal = json.readTree(r).get("passwordTemporal").asString();

        mvc.perform(get("/api/admin/usuarios").with(comoJefa))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].usuario", contains("ana.lopez", "jefa")))
                .andExpect(jsonPath("$[0].passwordTemporal", nullValue()));
        mvc.perform(post("/api/sesion/entrar").param("usuario", "ana.lopez").param("password", temporal).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.debeCambiarPassword").value(true));
    }

    @Test
    void altaInvalidaDevuelveTodosLosProblemas() throws Exception {
        postJson("/api/admin/usuarios", "{\"usuario\":\"jefa\",\"nombreCompleto\":\"\",\"rol\":\"USUARIO\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.problemas", contains("Ya existe el usuario 'jefa'.",
                        "El nombre completo es obligatorio (máximo 100 caracteres).")));
        postJson("/api/admin/usuarios", "{\"usuario\":\"a b\",\"nombreCompleto\":\"X\",\"rol\":\"USUARIO\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void desactivarCierraLaSesionYImpideEntrar() throws Exception {
        long id = crear("beto", "USUARIO");
        Usuario beto = usuarios.buscar("beto").orElseThrow();
        MockHttpSession sesionBeto = (MockHttpSession) mvc.perform(post("/api/sesion/entrar")
                        .param("usuario", "beto").param("password", SesionesDePrueba.DEFINITIVA).with(csrf()))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
        assertThat(beto.getId()).isEqualTo(id);

        postJson("/api/admin/usuarios/" + id + "/activo", "{\"activo\":false}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(false));

        mvc.perform(get("/api/sesion").session(sesionBeto)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/sesion/entrar").param("usuario", "beto").param("password", SesionesDePrueba.DEFINITIVA).with(csrf()))
                .andExpect(status().isUnauthorized());

        postJson("/api/admin/usuarios/" + id + "/activo", "{\"activo\":true}").andExpect(status().isOk());
        mvc.perform(post("/api/sesion/entrar").param("usuario", "beto").param("password", SesionesDePrueba.DEFINITIVA).with(csrf()))
                .andExpect(status().isOk());
    }

    @Test
    void noPuedeDesactivarseNiCambiarseElRolNiRestablecerseASiMismo() throws Exception {
        postJson("/api/admin/usuarios/" + jefa.getId() + "/activo", "{\"activo\":false}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.problemas[0]").value("No puedes desactivarte a ti mismo."));
        postJson("/api/admin/usuarios/" + jefa.getId() + "/rol", "{\"rol\":\"USUARIO\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.problemas[0]").value("No puedes cambiar tu propio rol."));
        mvc.perform(post("/api/admin/usuarios/" + jefa.getId() + "/restablecer").with(comoJefa).with(csrf()))
                .andExpect(status().isBadRequest());
        assertThat(usuarios.buscar(jefa.getId()).orElseThrow().isActivo()).isTrue();
    }

    @Test
    void cambiarElRolDaAccesoALaAdministracion() throws Exception {
        long id = crear("carla", "USUARIO");
        Usuario carla = usuarios.buscar("carla").orElseThrow();
        mvc.perform(get("/api/admin/usuarios").with(SesionesDePrueba.sesion(carla))).andExpect(status().isForbidden());

        postJson("/api/admin/usuarios/" + id + "/rol", "{\"rol\":\"SUPERADMIN\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("SUPERADMIN"));

        Usuario carlaAdmin = usuarios.buscar(id).orElseThrow();
        mvc.perform(get("/api/admin/usuarios").with(SesionesDePrueba.sesion(carlaAdmin))).andExpect(status().isOk());
    }

    @Test
    void restablecerDaOtraTemporalYLaAnteriorDejaDeServir() throws Exception {
        long id = crear("dani", "USUARIO");

        String r = mvc.perform(post("/api/admin/usuarios/" + id + "/restablecer").with(comoJefa).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.passwordTemporal", matchesPattern(TEMPORAL)))
                .andExpect(jsonPath("$.debeCambiarPassword").value(true))
                .andReturn().getResponse().getContentAsString();
        String temporal = json.readTree(r).get("passwordTemporal").asString();

        mvc.perform(post("/api/sesion/entrar").param("usuario", "dani").param("password", SesionesDePrueba.DEFINITIVA).with(csrf()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/sesion/entrar").param("usuario", "dani").param("password", temporal).with(csrf()))
                .andExpect(status().isOk());
    }

    @Test
    void desbloquearPermiteEntrarSinEsperar() throws Exception {
        long id = crear("eli", "USUARIO");
        for (int i = 0; i < UsuarioService.MAXIMO_INTENTOS; i++) {
            mvc.perform(post("/api/sesion/entrar").param("usuario", "eli").param("password", "mala-" + i).with(csrf()));
        }
        mvc.perform(get("/api/admin/usuarios").with(comoJefa))
                .andExpect(jsonPath("$[?(@.usuario == 'eli')].bloqueadoHasta").isNotEmpty());

        mvc.perform(post("/api/admin/usuarios/" + id + "/desbloquear").with(comoJefa).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.bloqueadoHasta", nullValue()));
        mvc.perform(post("/api/sesion/entrar").param("usuario", "eli").param("password", SesionesDePrueba.DEFINITIVA).with(csrf()))
                .andExpect(status().isOk());
    }

    @Test
    void unUsuarioNormalNoPuedeAdministrar() throws Exception {
        Usuario normal = SesionesDePrueba.usuarioListo(usuarios, "normal", Rol.USUARIO);
        RequestPostProcessor comoNormal = SesionesDePrueba.sesion(normal);

        mvc.perform(get("/api/admin/usuarios").with(comoNormal)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/actividad").with(comoNormal)).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/usuarios/" + jefa.getId() + "/activo").with(comoNormal).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"activo\":false}")).andExpect(status().isForbidden());
    }
}
