package pe.edu.utp.medifast.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.HeaderWriterFilter;

import lombok.RequiredArgsConstructor;
import pe.edu.utp.medifast.security.RedireccionPorRol;

/**
 * Seguridad: login por n.º de documento, acceso por rol, bcrypt y CSRF (activo por defecto).
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

	private final RedireccionPorRol redireccionPorRol;

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		http
				.authorizeHttpRequests(auth -> auth
						.requestMatchers("/login", "/registro", "/error", "/css/**", "/js/**", "/img/**").permitAll()
						// Monitoreo: UptimeRobot consulta health sin sesión; el resto de actuator solo lo ve el médico
						.requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
						.requestMatchers("/actuator/**").hasRole("MEDICO")
						.requestMatchers("/paciente/**").hasRole("PACIENTE")
						.requestMatchers("/medico/**").hasRole("MEDICO")
						.anyRequest().authenticated())
				.formLogin(form -> form
						.loginPage("/login")
						.usernameParameter("numeroDocumento")
						.passwordParameter("contrasena")
						.successHandler(redireccionPorRol)
						.failureHandler((request, response, exception) -> response.sendRedirect(
								request.getContextPath()
										+ (exception instanceof LockedException ? "/login?bloqueado" : "/login?error")))
						.permitAll())
				.logout(logout -> logout
						.invalidateHttpSession(true)
						.deleteCookies("JSESSIONID")
						.logoutSuccessUrl("/login?salir")
						.permitAll())
				.sessionManagement(session -> session.invalidSessionUrl("/login?expirada"))
				// CSP con nonce por petición (hallazgo ZAP 10038)
				.addFilterAfter(new CspNonceFilter(), HeaderWriterFilter.class);
		return http.build();
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder(10);
	}
}
