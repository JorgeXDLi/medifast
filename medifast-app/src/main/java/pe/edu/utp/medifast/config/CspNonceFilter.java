package pe.edu.utp.medifast.config;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.Base64;

import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Content-Security-Policy con nonce por petición (hallazgo ZAP 10038). Los scripts inline de las plantillas
 * llevan {@code th:nonce="${cspNonce}"}; cualquier otro script inline o de otro origen queda bloqueado.
 * Se registra dentro de la cadena de Spring Security (no es @Component para no registrarse dos veces).
 */
public class CspNonceFilter extends OncePerRequestFilter {

	public static final String ATRIBUTO_NONCE = "cspNonce";

	private static final String CDN = "https://cdn.jsdelivr.net";
	private static final SecureRandom RANDOM = new SecureRandom();

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		byte[] bytes = new byte[16];
		RANDOM.nextBytes(bytes);
		String nonce = Base64.getEncoder().encodeToString(bytes);
		request.setAttribute(ATRIBUTO_NONCE, nonce);
		response.setHeader("Content-Security-Policy", politica(nonce));
		chain.doFilter(request, response);
	}

	static String politica(String nonce) {
		return "default-src 'self'; "
				+ "script-src 'self' 'nonce-" + nonce + "' " + CDN + "; "
				+ "style-src 'self' " + CDN + "; "
				+ "img-src 'self' data:; "
				+ "font-src 'self'; "
				+ "connect-src 'self'; "
				+ "object-src 'none'; "
				+ "base-uri 'self'; "
				+ "form-action 'self'; "
				+ "frame-ancestors 'none'";
	}
}
