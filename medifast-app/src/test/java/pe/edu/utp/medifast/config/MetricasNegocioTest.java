package pe.edu.utp.medifast.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import pe.edu.utp.medifast.dao.CitaDao;
import pe.edu.utp.medifast.dao.PagoDao;
import pe.edu.utp.medifast.model.enums.EstadoCitaEnum;
import pe.edu.utp.medifast.model.enums.EstadoPagoEnum;

class MetricasNegocioTest {

	@Test
	void exponeCitasYPagosPendientesDesdeLaBd() {
		CitaDao citaDao = mock(CitaDao.class);
		PagoDao pagoDao = mock(PagoDao.class);
		when(citaDao.countByEstado(EstadoCitaEnum.PENDIENTE_PAGO)).thenReturn(3L);
		when(citaDao.countByEstado(EstadoCitaEnum.PROGRAMADA)).thenReturn(7L);
		when(pagoDao.countByEstado(EstadoPagoEnum.POR_VALIDAR)).thenReturn(2L);
		SimpleMeterRegistry registro = new SimpleMeterRegistry();

		new MetricasNegocio(citaDao, pagoDao).bindTo(registro);

		assertThat(registro.get(MetricasNegocio.METRICA_CITAS).tag("estado", "PENDIENTE_PAGO").gauge().value())
				.isEqualTo(3.0);
		assertThat(registro.get(MetricasNegocio.METRICA_CITAS).tag("estado", "PROGRAMADA").gauge().value())
				.isEqualTo(7.0);
		assertThat(registro.get(MetricasNegocio.METRICA_PAGOS).tag("estado", "POR_VALIDAR").gauge().value())
				.isEqualTo(2.0);
	}

	@Test
	void elValorSeLeeEnCadaConsulta() {
		CitaDao citaDao = mock(CitaDao.class);
		PagoDao pagoDao = mock(PagoDao.class);
		when(citaDao.countByEstado(EstadoCitaEnum.PENDIENTE_PAGO)).thenReturn(1L, 0L);
		SimpleMeterRegistry registro = new SimpleMeterRegistry();
		new MetricasNegocio(citaDao, pagoDao).bindTo(registro);

		var gauge = registro.get(MetricasNegocio.METRICA_CITAS).tag("estado", "PENDIENTE_PAGO").gauge();

		assertThat(gauge.value()).isEqualTo(1.0);
		assertThat(gauge.value()).isZero();
	}
}
