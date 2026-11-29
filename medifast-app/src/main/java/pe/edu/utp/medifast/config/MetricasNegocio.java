package pe.edu.utp.medifast.config;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

import pe.edu.utp.medifast.dao.CitaDao;
import pe.edu.utp.medifast.dao.PagoDao;
import pe.edu.utp.medifast.model.enums.EstadoCitaEnum;
import pe.edu.utp.medifast.model.enums.EstadoPagoEnum;

/**
 * Métricas de negocio para el plan de monitoreo (docs/plan-monitoreo.md), visibles en
 * {@code /actuator/metrics/medifast.citas} y {@code /actuator/metrics/medifast.pagos}.
 * <ul>
 * <li>{@code medifast.citas{estado=PENDIENTE_PAGO}}: reservas esperando constancia; si crece y no baja, el evento
 * {@code ev_vencer_reservas} (RF16) no está corriendo.</li>
 * <li>{@code medifast.citas{estado=PROGRAMADA}}: citas confirmadas por atender.</li>
 * <li>{@code medifast.pagos{estado=POR_VALIDAR}}: constancias que el médico aún no revisa (RN-07).</li>
 * </ul>
 * Cada gauge hace un {@code COUNT} indexado solo cuando se consulta la métrica.
 */
@Component
public class MetricasNegocio implements MeterBinder {

	static final String METRICA_CITAS = "medifast.citas";
	static final String METRICA_PAGOS = "medifast.pagos";

	private final CitaDao citaDao;
	private final PagoDao pagoDao;

	public MetricasNegocio(CitaDao citaDao, PagoDao pagoDao) {
		this.citaDao = citaDao;
		this.pagoDao = pagoDao;
	}

	@Override
	public void bindTo(MeterRegistry registro) {
		for (EstadoCitaEnum estado : new EstadoCitaEnum[] { EstadoCitaEnum.PENDIENTE_PAGO,
				EstadoCitaEnum.PROGRAMADA }) {
			Gauge.builder(METRICA_CITAS, citaDao, dao -> dao.countByEstado(estado))
					.tag("estado", estado.name())
					.description("Citas en el estado indicado")
					.register(registro);
		}
		Gauge.builder(METRICA_PAGOS, pagoDao, dao -> dao.countByEstado(EstadoPagoEnum.POR_VALIDAR))
				.tag("estado", EstadoPagoEnum.POR_VALIDAR.name())
				.description("Constancias de pago pendientes de validación")
				.register(registro);
	}
}
