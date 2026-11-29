package pe.edu.utp.medifast.util;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import io.micrometer.core.instrument.MeterRegistry;

/**
 * Registra los eventos de auditoría en {@code logs/auditoria.log} (RNF13). Cada línea lleva el evento, el usuario
 * enmascarado, la IP de origen y un detalle con IDs internos: nunca contraseñas, documentos completos ni nombres
 * (RNF07). Además incrementa el contador {@code medifast.eventos{evento=...}} expuesto en
 * {@code /actuator/metrics} (plan de monitoreo, docs/plan-monitoreo.md).
 */
@Component
public class Auditoria {

	private static final Logger LOG = LoggerFactory.getLogger("AUDITORIA");
	private static final int ANCHO_EVENTO = 15;
	private static final String SIN_DATO = "-";
	static final String METRICA_EVENTOS = "medifast.eventos";

	private final MeterRegistry registro;

	public Auditoria(MeterRegistry registro) {
		this.registro = registro;
	}

	public enum Evento {
		LOGIN_OK, LOGIN_FALLIDO, LOGOUT, REGISTRO, RESERVA, CONSTANCIA, PAGO_VALIDADO, PAGO_RECHAZADO, CANCELACION, ASISTENCIA, PERFIL, CONTRASENA
	}

	/** Registra un evento del usuario autenticado en la petición actual. */
	public void registrar(Evento evento, String detalle) {
		Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
		registrar(evento, autenticacion != null ? autenticacion.getName() : null, detalle);
	}

	/** Registra un evento de un usuario dado por su n.º de documento (p. ej. durante el login). */
	public void registrar(Evento evento, String numeroDocumento, String detalle) {
		String linea = String.join(" ", StringUtils.rightPad(evento.name(), ANCHO_EVENTO),
				"usuario=" + Enmascarador.documento(numeroDocumento), "ip=" + ipActual(),
				StringUtils.defaultString(detalle));
		LOG.info(linea.strip());
		registro.counter(METRICA_EVENTOS, "evento", evento.name()).increment();
	}

	private static String ipActual() {
		if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes atributos) {
			return atributos.getRequest().getRemoteAddr();
		}
		return SIN_DATO;
	}
}
