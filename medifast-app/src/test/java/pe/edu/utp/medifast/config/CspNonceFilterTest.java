package pe.edu.utp.medifast.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import pe.edu.utp.medifast.controller.AuthController;
import pe.edu.utp.medifast.dao.UsuarioDao;
import pe.edu.utp.medifast.security.EventosAutenticacion;
import pe.edu.utp.medifast.security.IntentosLoginService;
import pe.edu.utp.medifast.security.RedireccionPorRol;
import pe.edu.utp.medifast.security.UsuarioDetailsService;
import pe.edu.utp.medifast.service.PacienteService;
import pe.edu.utp.medifast.util.Auditoria;

/** Hallazgos ZAP medium: CSP (10038) y Sub Resource Integrity (90003). */
@WebMvcTest(AuthController.class)
@Import({ SecurityConfig.class, RedireccionPorRol.class, UsuarioDetailsService.class,
		IntentosLoginService.class, EventosAutenticacion.class, TiempoConfig.class })
class CspNonceFilterTest {

	private static final Pattern NONCE_HEADER = Pattern.compile("'nonce-([^']+)'");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private UsuarioDao usuarioDao;

	@MockitoBean
	private Auditoria auditoria;

	@MockitoBean
	private PacienteService pacienteService;

	@Test
	void loginEnviaCspYElNonceCoincideConElScriptInline() throws Exception {
		MvcResult res = mockMvc.perform(get("/login")).andExpect(status().isOk()).andReturn();

		String csp = res.getResponse().getHeader("Content-Security-Policy");
		assertThat(csp).contains("default-src 'self'", "object-src 'none'", "frame-ancestors 'none'")
				.doesNotContain("unsafe-inline", "unsafe-eval");

		Matcher m = NONCE_HEADER.matcher(csp);
		assertThat(m.find()).isTrue();
		String html = res.getResponse().getContentAsString();
		assertThat(html).contains("<script nonce=\"" + m.group(1) + "\">");
	}

	@Test
	void recursosDelCdnLlevanIntegrity() throws Exception {
		String html = mockMvc.perform(get("/login")).andReturn().getResponse().getContentAsString();
		assertThat(html).contains("integrity=\"sha384-QWTKZyjpPEjISv5WaRU9OFeRpok6YctnYmDr5pNlyT2bRjXh0JMhjY6hW+ALEwIH\"")
				.contains("integrity=\"sha384-YvpcrYf0tY3lHB60NNkmXc5s9fDVZLESaAA55NDzOxhy9GkcIdslK1eN7N6jIeHz\"");
	}

	@Test
	void elNonceCambiaEnCadaPeticion() throws Exception {
		String a = mockMvc.perform(get("/login")).andReturn().getResponse().getHeader("Content-Security-Policy");
		String b = mockMvc.perform(get("/login")).andReturn().getResponse().getHeader("Content-Security-Policy");
		assertThat(a).isNotEqualTo(b);
	}
}
