# MEDIFAST — Informe de pruebas de software y seguridad

Evidencia de las pruebas realizadas, los resultados y las observaciones levantadas.

---

## 1. Pruebas de software

### 1.1 Estrategia

| Nivel | Herramientas | Qué cubre |
| --- | --- | --- |
| Unitarias | JUnit 5 + Mockito + AssertJ | Reglas de negocio RN-01 a RN-14 en `service/impl`, utilidades, validadores, métricas |
| Web (slice MVC) | `@WebMvcTest` + MockMvc + Spring Security Test | Controladores, vistas, validación de formularios, CSRF, acceso por rol |
| Persistencia | `@DataJpaTest` | Consultas propias de los DAO (`MedicoDaoTest`) |
| Cobertura | JaCoCo 0.8.15 | Líneas e instrucciones por paquete |
| Integración continua | GitHub Actions (`ci.yml`) | Toda la suite en cada Pull Request |
| Aceptación manual | Recorridos P0–P10 sobre la URL de producción | Flujos de paciente y médico ([checklist-apf3 §3.4–3.5](../entregables/checklist-apf3.md)) |

Enfoque TDD en las reglas de negocio: las pruebas de cada RN se escribieron junto con (o antes de) su implementación.

### 1.2 Resultados (2026-11-28)

`./mvnw test`: **272 pruebas, 0 fallos, 0 errores, 0 omitidas** en 36 clases de prueba.

| Paquete | Cobertura de líneas |
| --- | ---: |
| `service.impl` | 95.5 % |
| `controller` | 94.3 % |
| `security` | 100 % |
| `config` | 100 % |
| `dto` / `dto.validacion` | 100 % / 96.7 % |
| `util` | 92.8 % |
| **Total** | **95.0 %** |

Meta de RNF11: ≥ 60 % en `service`, **superada**.

Reporte HTML: `medifast-app/target/site/jacoco/index.html` (también como artefacto `jacoco-report` en cada ejecución de CI).

> **PENDIENTE (equipo):** adjuntar captura del reporte JaCoCo y de la ejecución de CI en verde en `docs/pruebas/evidencias/`.

---

## 2. Pruebas de seguridad

### 2.1 Controles implementados y cómo se prueban

| Control | Riesgo OWASP Top 10 | Prueba automatizada / verificación |
| --- | --- | --- |
| Contraseñas con bcrypt (coste 10) | A02 Fallas criptográficas | `PasswordEncoderTest` |
| Bloqueo de 15 min tras 5 intentos fallidos | A07 Fallas de autenticación | `IntentosLoginServiceTest`, `AuthControllerTest` |
| Acceso por rol (`/paciente/**`, `/medico/**`, `/actuator/**`) | A01 Control de acceso roto | `*ControllerTest`, `SecurityConfigActuatorTest` |
| Constancias y PDF visibles solo para el dueño y el médico | A01 | `PagoControllerTest`, `ConstanciaServiceImplTest` |
| CSRF en todos los formularios | A01 | MockMvc con y sin `csrf()` |
| Consultas parametrizadas (JPA) | A03 Inyección | Revisión de código: no hay SQL concatenado |
| Validación en servidor (Bean Validation + validadores propios) | A03 / A04 | `RegistroDtoValidationTest`, `PerfilValidationTest` |
| Subida de archivos: tipo real, tamaño ≤ 5 MB, nombre UUID, fuera de `static/` | A04 Diseño inseguro | `PagoServiceImplTest` |
| Logs sin datos sensibles | A09 Fallas de registro | `EnmascaradorTest` |
| Cabeceras HTTP seguras en producción | A05 Configuración incorrecta | Verificado en Render: `Strict-Transport-Security`, `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, cookie `Secure; HttpOnly` |
| Usuario de BD con privilegios mínimos | A05 | `01_schema.sql` (`medifast_app`: solo DML) |
| Contenedor sin root | A05 | `Dockerfile` (`USER medifast`) |
| Dependencias sin vulnerabilidades conocidas | A06 Componentes vulnerables | Dependabot / OWASP Dependency-Check (§2.3) |

### 2.2 Escaneo dinámico — OWASP ZAP

> **PENDIENTE (equipo):** ejecutar y adjuntar el reporte.
>
> Ejecutar desde la raíz del repo (el volumen `-v` es obligatorio: ZAP escribe el reporte en `/zap/wrk`):
>
> ```bash
> mkdir -p docs/pruebas/evidencias
> docker run --rm -v "$(pwd)/docs/pruebas/evidencias:/zap/wrk:rw" -t ghcr.io/zaproxy/zaproxy:stable \
>   zap-baseline.py -t https://medifast-phrl.onrender.com -r zap-baseline.html
> ```
>
> El reporte queda en `docs/pruebas/evidencias/zap-baseline.html`; resumir abajo. Código de salida `2` = hay advertencias (normal), no un error de ejecución.

| Alerta ZAP | Riesgo | URL | Acción | Estado |
| --- | --- | --- | --- | --- |
| *(completar)* | | | | |

### 2.3 Análisis de dependencias — Dependabot / OWASP Dependency-Check

> **PENDIENTE (equipo):** activar Dependabot (*Settings → Code security*) y/o ejecutar `./mvnw org.owasp:dependency-check-maven:check`; adjuntar captura o `dependency-check-report.html` en `docs/pruebas/evidencias/`.

| Dependencia | CVE | Severidad | Acción | Estado |
| --- | --- | --- | --- | --- |
| *(completar)* | | | | |

---

## 3. Observaciones levantadas

| # | Observación | Origen | Corrección | Evidencia | Estado |
| :---: | --- | --- | --- | --- | :---: |
| 1 | `/actuator/health` inaccesible para el monitoreo externo | Revisión del despliegue | Health público; resto de actuator restringido al rol MEDICO | `SecurityConfigActuatorTest` | ✅ |
| 2 | Logs en DEBUG en producción si no se define el perfil | Revisión del despliegue | `SPRING_PROFILES_ACTIVE=prod` por defecto en la imagen | `Dockerfile` | ✅ |
| 3 | Imagen de producción no versionada | Revisión del despliegue | `Dockerfile` multi-etapa sin root en el repo | `medifast-app/Dockerfile` | ✅ |
| 4 | Sin respaldo automático de la BD de producción | Revisión de mantenimiento | `backup-bd.yml` + `backup.sh` con prueba de restauración | Workflow *Backup BD* | ✅ |
| 5 | *(hallazgos de ZAP)* | OWASP ZAP | | | ⏳ |
| 6 | *(hallazgos de Dependabot / Dependency-Check)* | Análisis de dependencias | | | ⏳ |
