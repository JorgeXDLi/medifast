# MEDIFAST — Plan de monitoreo

Qué se observa de MEDIFAST en producción, con qué herramienta, con qué umbrales y qué se hace ante una alerta.

**Objetivo:** detectar en menos de 10 minutos una caída de la aplicación o de la base de datos, y tener datos para diagnosticar errores y lentitud sin exponer información personal de los pacientes (RNF07).

---

## 1. Herramientas

| Herramienta | Tipo | Qué observa | Dónde se consulta |
| --- | --- | --- | --- |
| **Logback** (`logback-spring.xml`) | Logs | Errores, advertencias y eventos de negocio con niveles | Panel *Logs* de Render (consola); en local, `logs/medifast.log` y `logs/auditoria.log` |
| **Spring Boot Actuator** `/actuator/health` | Salud | Estado de la app, conexión a MySQL (`db`) y espacio en disco (`diskSpace`) | Público: `{"status":"UP"}`; detalle con sesión de médico |
| **Actuator + Micrometer** `/actuator/metrics` | Rendimiento y negocio | JVM, HTTP, pool de conexiones y métricas propias de MEDIFAST | Con sesión de médico |
| **UptimeRobot** | Disponibilidad externa | Responde / no responde, tiempo de respuesta, % de disponibilidad | Panel de UptimeRobot + alertas por correo |
| **Render** | Plataforma | CPU, memoria, reinicios y estado de los despliegues | Panel *Metrics* / *Events* de Render |
| `scripts/verificar-salud.sh` | Verificación manual | Health + tiempo de respuesta de `/login` | Terminal, después de cada despliegue |

---

## 2. Logs

### 2.1 Niveles

| Nivel | Uso en MEDIFAST | Ejemplo |
| --- | --- | --- |
| `ERROR` | Excepción no controlada (500) en `ManejadorErrores` | `Error interno MEDIFAST. Tipo: IllegalStateException, ruta: /paciente/pago` |
| `WARN` | Situaciones anómalas que no detienen el sistema | `No se generaron bloques: no hay consultorios activos.` |
| `INFO` | Eventos de negocio y de los jobs | `Generación de horarios completada: 12 bloques creados…` |
| `DEBUG` | Detalle para desarrollo (solo sin perfil `prod`) | Consultas y decisiones internas |

El perfil `prod` (activo por defecto en la imagen Docker) fija `pe.edu.utp.medifast` en `INFO`; en desarrollo se usa `DEBUG`.

### 2.2 Estructura y destinos

| Appender | Archivo | Formato | Rotación |
| --- | --- | --- | --- |
| `CONSOLE` | stdout (lo recoge Render) | Patrón de Spring Boot | — |
| `ARCHIVO` | `logs/medifast.log` | `fecha nivel [hilo] logger - mensaje` | Diaria y a los 10 MB, 30 días, máx. 500 MB |
| `AUDITORIA` | `logs/auditoria.log` | `fecha EVENTO usuario=***1234 ip=… detalle` | Diaria, 90 días |

Eventos de auditoría (`util/Auditoria`): `LOGIN_OK`, `LOGIN_FALLIDO`, `LOGOUT`, `REGISTRO`, `RESERVA`, `CONSTANCIA`, `PAGO_VALIDADO`, `PAGO_RECHAZADO`, `CANCELACION`, `ASISTENCIA`, `PERFIL`, `CONTRASENA`.

**Privacidad (RNF07):** `MensajeEnmascaradoConverter` enmascara documentos, celulares y correos en **todos** los appenders; nunca se registran contraseñas (`EnmascaradorTest`).

---

## 3. Métricas clave

| Métrica | Fuente | Qué indica | Umbral de alerta |
| --- | --- | --- | --- |
| Disponibilidad | UptimeRobot | % del tiempo en que `/actuator/health` responde `UP` | < 99 % mensual |
| Tiempo de respuesta | UptimeRobot / `http.server.requests` | Latencia de las páginas | > 2 s sostenido (RNF08); el primer acceso tras suspensión puede tardar ~1 min |
| Estado de la BD | `/actuator/health` (componente `db`) | Conexión con Enzonic | `DOWN` → alerta inmediata |
| Errores 5xx | `http.server.requests{status=5xx}` + logs `ERROR` | Fallos no controlados | Cualquier aumento tras un despliegue |
| Reservas sin pagar | `medifast.citas{estado=PENDIENTE_PAGO}` | Reservas esperando constancia | Si crece de forma sostenida, el evento `ev_vencer_reservas` (RF16) no está corriendo |
| Citas programadas | `medifast.citas{estado=PROGRAMADA}` | Carga de la agenda | Informativo |
| Pagos por validar | `medifast.pagos{estado=POR_VALIDAR}` | Constancias que el médico no ha revisado (RN-07) | > 10 → avisar al médico |
| Eventos de negocio | `medifast.eventos{evento=RESERVA, PAGO_VALIDADO, …}` | Uso real del sistema desde el último arranque | Informativo |
| Logins fallidos | `medifast.eventos{evento=LOGIN_FALLIDO}` | Posible ataque de fuerza bruta | Pico anómalo → revisar `auditoria` por IP |
| Memoria JVM | `jvm.memory.used` | Consumo frente a los 512 MB del plan | > 85 % del heap |
| Conexiones a BD | `hikaricp.connections.active` / `.pending` | Saturación del pool | `pending` > 0 sostenido |

Consulta (con sesión de médico en el navegador):

```text
/actuator/metrics/medifast.citas?tag=estado:PENDIENTE_PAGO
/actuator/metrics/medifast.pagos
/actuator/metrics/medifast.eventos?tag=evento:RESERVA
/actuator/metrics/http.server.requests?tag=status:500
/actuator/health                       (con sesión de médico: detalle de db y diskSpace)
```

Implementación: `config/MetricasNegocio` (gauges que consultan `CitaDao.countByEstado` y `PagoDao.countByEstado` al leerse) y `util/Auditoria` (contador por evento). Pruebas: `MetricasNegocioTest`, `AuditoriaTest`, `SecurityConfigActuatorTest`.

---

## 4. UptimeRobot

| Parámetro | Valor |
| --- | --- |
| Tipo de monitor | HTTP(s) — *Keyword* `"UP"` (o HTTP 200) |
| URL | `https://medifast-phrl.onrender.com/actuator/health` |
| Intervalo | 5 minutos |
| Alertas | Correo a los integrantes del equipo |
| Efecto adicional | Mantiene activa la instancia de Render (se suspende tras ~15 min sin tráfico), así el job de las 02:00 sí se ejecuta |

> **Acción:** si el monitor creado durante el despliegue apunta a `/`, cambiarlo a `/actuator/health`. La raíz responde 302 aunque la BD esté caída; health responde `DOWN` (503) en ese caso.

---

## 5. Respuesta ante alertas

| Alerta | Primer paso | Diagnóstico | Solución habitual |
| --- | --- | --- | --- |
| Monitor DOWN | Abrir la URL y `scripts/verificar-salud.sh` | Render → *Events* (¿despliegue fallido?, ¿reinicio por memoria?) y *Logs* | Rollback en Render o redeploy |
| Health `DOWN` por `db` | Con sesión de médico, `/actuator/health` | ¿Enzonic caído? ¿Cambiaron las credenciales? | Revisar `MEDIFAST_DB_*`; contactar al proveedor; restaurar backup si hay pérdida |
| Errores 500 | Logs `ERROR` de `ManejadorErrores` (ruta y tipo) | Reproducir en local con los mismos datos | Corrección en una rama → PR → CI → deploy |
| `PENDIENTE_PAGO` crece | `SHOW EVENTS; SHOW VARIABLES LIKE 'event_scheduler';` | El evento está deshabilitado o el scheduler está apagado | Re-ejecutar `05_evento_vencimiento.sql` |
| Lentitud | `http.server.requests` por URI; `hikaricp.connections.pending` | ¿Instancia recién despertada? ¿Consulta pesada? | Revisar índices (`08_migracion_rendimiento.sql`) |

---

## 6. Rutina de revisión

| Frecuencia | Tarea | Responsable |
| --- | --- | --- |
| Cada despliegue | `scripts/verificar-salud.sh` + login de paciente y de médico | Quien hace el merge |
| Diaria | Revisar correos de UptimeRobot y la ejecución de `Backup BD` | Responsable de operación |
| Semanal | Revisar logs `ERROR`/`WARN` en Render y las métricas `medifast.*` | Responsable de operación |
| Mensual | Informe de disponibilidad de UptimeRobot | Equipo |
