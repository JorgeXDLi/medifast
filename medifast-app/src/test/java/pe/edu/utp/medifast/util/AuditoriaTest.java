package pe.edu.utp.medifast.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import pe.edu.utp.medifast.util.Auditoria.Evento;

class AuditoriaTest {

	private final SimpleMeterRegistry registro = new SimpleMeterRegistry();
	private final Auditoria auditoria = new Auditoria(registro);

	@Test
	void cadaEventoIncrementaSuContador() {
		auditoria.registrar(Evento.RESERVA, "70000001", "id_cita=1");
		auditoria.registrar(Evento.RESERVA, "70000001", "id_cita=2");
		auditoria.registrar(Evento.LOGIN_FALLIDO, "99999999", null);

		assertThat(registro.get(Auditoria.METRICA_EVENTOS).tag("evento", "RESERVA").counter().count())
				.isEqualTo(2.0);
		assertThat(registro.get(Auditoria.METRICA_EVENTOS).tag("evento", "LOGIN_FALLIDO").counter().count())
				.isEqualTo(1.0);
	}

	@Test
	void sinUsuarioAutenticadoTambienCuenta() {
		auditoria.registrar(Evento.LOGOUT, "detalle");

		assertThat(registro.get(Auditoria.METRICA_EVENTOS).tag("evento", "LOGOUT").counter().count())
				.isEqualTo(1.0);
	}
}
