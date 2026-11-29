package pe.edu.utp.medifast.config;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import pe.edu.utp.medifast.controller.AuthController;
import pe.edu.utp.medifast.dao.UsuarioDao;
import pe.edu.utp.medifast.security.EventosAutenticacion;
import pe.edu.utp.medifast.security.IntentosLoginService;
import pe.edu.utp.medifast.security.RedireccionPorRol;
import pe.edu.utp.medifast.security.UsuarioDetailsService;
import pe.edu.utp.medifast.service.PacienteService;
import pe.edu.utp.medifast.util.Auditoria;

/**
 * Reglas de acceso a actuator: el slice web no carga los endpoints, así que un 404 indica que la seguridad dejó
 * pasar la petición y una redirección a /login o un 403 indican que la bloqueó.
 */
@WebMvcTest(AuthController.class)
@Import({ SecurityConfig.class, RedireccionPorRol.class, UsuarioDetailsService.class,
		IntentosLoginService.class, EventosAutenticacion.class, TiempoConfig.class })
class SecurityConfigActuatorTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private UsuarioDao usuarioDao;

	@MockitoBean
	private Auditoria auditoria;

	@MockitoBean
	private PacienteService pacienteService;

	@Test
	void healthEsPublicoParaUptimeRobot() throws Exception {
		mockMvc.perform(get("/actuator/health")).andExpect(status().isNotFound());
		mockMvc.perform(get("/actuator/health/db")).andExpect(status().isNotFound());
	}

	@Test
	void metricsSinSesionRedirigeAlLogin() throws Exception {
		mockMvc.perform(get("/actuator/metrics"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login"));
	}

	@Test
	void metricsConPacienteEstaProhibido() throws Exception {
		mockMvc.perform(get("/actuator/metrics").with(user("70000001").roles("PACIENTE")))
				.andExpect(status().isForbidden());
	}

	@Test
	void metricsConMedicoPasaLaSeguridad() throws Exception {
		mockMvc.perform(get("/actuator/metrics").with(user("10000001").roles("MEDICO")))
				.andExpect(status().isNotFound());
	}
}
