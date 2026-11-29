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

Captura: [`jacoco-report.png`](evidencias/jacoco-report.png).

> **PENDIENTE (equipo):** adjuntar captura de la ejecución de CI en verde (hoy fallaría por `CspNonceFilterTest`, ver §2.2).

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
| Dependencias sin vulnerabilidades conocidas | A06 Componentes vulnerables | OWASP Dependency-Check (§2.3): 3 dependencias con CVE, en corrección |

### 2.2 Escaneo dinámico — OWASP ZAP

**Ejecución (2026-11-29):** ZAP 2.17.0, escaneo *baseline* (spider de 1 min + escaneo pasivo, sin ataques activos) contra `https://medifast-phrl.onrender.com`, sin sesión iniciada. Configuración: [`zap.yaml`](evidencias/zap.yaml).

```bash
docker run --rm -v "$(pwd)/docs/pruebas/evidencias:/zap/wrk:rw" -t ghcr.io/zaproxy/zaproxy:stable \
  zap-baseline.py -t https://medifast-phrl.onrender.com -r zap-baseline.html
```

Evidencia: [`zap-baseline.html`](evidencias/zap-baseline.html) · [`zap-report.pdf`](evidencias/zap-report.pdf)

| Riesgo | Alto | Medio | Bajo | Informativo | Falsos positivos |
| --- | :---: | :---: | :---: | :---: | :---: |
| N.º de alertas | **0** | 2 | 6 | 3 | 0 |

Alcance: el spider solo llegó a las páginas públicas (`/`, `/login`, `/registro`, `robots.txt`, `sitemap.xml`; 9 endpoints). Las pantallas de paciente y médico, que exigen sesión, **no** se escanearon.

| ID ZAP | Alerta | Riesgo | Instancias | Análisis | Acción | Estado |
| --- | --- | :---: | :---: | --- | --- | :---: |
| 10038 | Content Security Policy (CSP) Header Not Set | Medio | 5 | La app no envía `Content-Security-Policy`; un XSS no tendría una segunda barrera. Las plantillas tienen scripts inline, por eso no basta `script-src 'self'` | `CspNonceFilter`: CSP con *nonce* aleatorio por petición, sin `unsafe-inline` ni `unsafe-eval`. Falta registrarlo en `SecurityConfig` y añadir `th:nonce="${cspNonce}"` a los `<script>` inline de las plantillas | 🟡 En curso |
| 90003 | Sub Resource Integrity Attribute Missing | Medio | Sistémica | Bootstrap 5.3.3 se carga desde `cdn.jsdelivr.net` sin `integrity`; si el CDN se compromete, se ejecutaría código ajeno | Añadir `integrity="sha384-…"` y `crossorigin="anonymous"` en `fragments/layout.html` (hashes ya fijados en `CspNonceFilterTest`) | 🟡 En curso |
| 10054 | Cookie without SameSite Attribute | Bajo | 3 | `JSESSIONID` sin `SameSite`. El CSRF ya está mitigado por el token de Spring Security; es defensa en profundidad | `server.servlet.session.cookie.same-site: lax` en `application.yml` | ⏳ Pendiente |
| 10017 | Cross-Domain JavaScript Source File Inclusion | Bajo | 5 | Script de Bootstrap desde un CDN de terceros | Riesgo aceptado: se mitiga con SRI (90003) y con la CSP, que solo admite `cdn.jsdelivr.net` | ⏳ Aceptado tras 90003 |
| 90004 | Cross-Origin-Embedder / Opener / Resource-Policy Missing | Bajo | 4 c/u | Cabeceras de aislamiento entre orígenes ausentes | Añadir `Cross-Origin-Opener-Policy: same-origin` y `Cross-Origin-Resource-Policy: same-origin` en `SecurityConfig.headers()`. COEP `require-corp` exige que el CDN envíe CORP/CORS: evaluar | ⏳ Pendiente |
| 10063 | Permissions Policy Header Not Set | Bajo | 5 | No se restringen APIs del navegador (cámara, geolocalización…) que la app no usa | `Permissions-Policy: camera=(), microphone=(), geolocation=()` en `SecurityConfig.headers()` | ⏳ Pendiente |
| 10049 | Non-Storable Content | Info | Sistémica | Respuestas con `Cache-Control: no-store` (comportamiento deseado para páginas con datos personales) | Ninguna | ✅ Sin acción |
| 10112 | Session Management Response Identified | Info | 2 | ZAP identificó `JSESSIONID` como cookie de sesión | Ninguna | ✅ Sin acción |
| 10031 | User Controllable HTML Element Attribute (Potential XSS) | Info | 9 | Valores del formulario de registro reflejados en atributos `value`. Thymeleaf (`th:value`/`th:field`) los escapa | Ninguna; la CSP (10038) añade una segunda barrera | ✅ Sin acción |

> **Estado de la corrección (verificado 2026-11-29):** el commit *"correcciones de vulnerabilidad"* (`99684ae`) añadió `CspNonceFilter` y `CspNonceFilterTest`, pero el filtro **no está registrado** en `SecurityConfig` y las plantillas **no** tienen `th:nonce` ni `integrity`. `./mvnw test -Dtest=CspNonceFilterTest` → **3 pruebas, 3 fallos**; el CI fallará hasta completar la corrección. Una vez desplegada, repetir el escaneo y guardarlo como `zap-baseline-post.html` para evidenciar el levantamiento.

### 2.3 Análisis de dependencias — OWASP Dependency-Check

**Ejecución (2026-11-29):** Dependency-Check 13.0.0 (`./mvnw org.owasp:dependency-check-maven:check`). 128 dependencias analizadas (73 únicas), **3 vulnerables, 16 CVE**, 0 suprimidas.

Evidencia: [`dependency-check-report.html`](evidencias/dependency-check-report.html) · [`owasp-reporte.png`](evidencias/owasp-reporte.png)

| Dependencia | Origen | CVE | Severidad máx. | ¿Aplica a MEDIFAST? | Acción | Estado |
| --- | --- | :---: | :---: | --- | --- | :---: |
| `tomcat-embed-core` 11.0.24 | Transitiva de Spring Boot 4.1.1 | 12 | Crítica (9.8) | **Parcialmente.** La mayoría afecta funciones que la app no usa: autenticación DIGEST/CLIENT-CERT/SPNEGO de Tomcat, `DataSourceRealm`, `security-role-ref`, *rewrite valve*, sockets Unix, ejemplos WebSocket (la autenticación la hace Spring Security, no Tomcat). Sí aplican CVE-2026-65637 (validación de entrada, crítica) y CVE-2026-68763 (HTTP/2, DoS) | Subir a una versión de Tomcat posterior a 11.0.24 con la propiedad `<tomcat.version>` en `pom.xml`, o al siguiente parche de Spring Boot que la incluya | ⏳ Pendiente |
| `mysql-connector-j` 9.7.0 | Directa (`runtime`) | 4 | Alta (7.7) | Sí: es el driver usado contra la BD de producción (afecta 9.7.0–9.7.1) | Subir a una versión posterior a 9.7.1 con `<mysql.version>` en `pom.xml` | ⏳ Pendiente |
| `spring-boot-devtools` 4.1.1 | Directa (`runtime`, `optional`) | 1 | Crítica (9.8) | **No — falso positivo.** CVE-2022-31691 afecta a los plugins *Spring Tools 4* de Eclipse/VS Code; se asoció por coincidencia de nombre en el CPE. Además, devtools no se empaqueta en el JAR de producción | Suprimir con un `dependency-check-suppressions.xml` justificado | ⏳ Pendiente |

Detalle de CVE:

- **Tomcat:** CVE-2026-65637 (9.8), CVE-2026-65905 (9.8), CVE-2026-65182 (9.1), CVE-2026-68525 (9.1), CVE-2026-65183 (8.1), CVE-2026-66422 (8.1), CVE-2026-68569 (8.1), CVE-2026-65927 (7.5), CVE-2026-68763 (7.5), CVE-2026-73180 (6.8), CVE-2026-66299 (5.3), CVE-2026-32990.
- **MySQL Connector/J:** CVE-2026-60586 (7.7), CVE-2026-60623 (7.1), CVE-2026-60624 (6.5), CVE-2026-61082 (6.5).
- **devtools:** CVE-2022-31691 (9.8, falso positivo).

Tras actualizar, volver a ejecutar Dependency-Check y la suite completa (`./mvnw verify`) para confirmar 0 CVE aplicables sin regresiones. Dependabot sigue recomendado para el seguimiento continuo ([plan de mantenimiento](../plan-mantenimiento.md)).

---

## 3. Observaciones levantadas

| # | Observación | Origen | Corrección | Evidencia | Estado |
| :---: | --- | --- | --- | --- | :---: |
| 1 | `/actuator/health` inaccesible para el monitoreo externo | Revisión del despliegue | Health público; resto de actuator restringido al rol MEDICO | `SecurityConfigActuatorTest` | ✅ |
| 2 | Logs en DEBUG en producción si no se define el perfil | Revisión del despliegue | `SPRING_PROFILES_ACTIVE=prod` por defecto en la imagen | `Dockerfile` | ✅ |
| 3 | Imagen de producción no versionada | Revisión del despliegue | `Dockerfile` multi-etapa sin root en el repo | `medifast-app/Dockerfile` | ✅ |
| 4 | Sin respaldo automático de la BD de producción | Revisión de mantenimiento | `backup-bd.yml` + `backup.sh` con prueba de restauración | Workflow *Backup BD* | ✅ |
| 5 | Sin cabecera Content-Security-Policy (ZAP 10038, medio) | OWASP ZAP | `CspNonceFilter` con nonce por petición; falta registrarlo y marcar los scripts inline | `CspNonceFilterTest` (hoy en rojo) | 🟡 |
| 6 | Bootstrap desde CDN sin Subresource Integrity (ZAP 90003, medio) | OWASP ZAP | `integrity` + `crossorigin` en `layout.html` | `CspNonceFilterTest` (hoy en rojo) | 🟡 |
| 7 | Cookie de sesión sin `SameSite` (ZAP 10054, bajo) | OWASP ZAP | `same-site: lax` | Re-escaneo ZAP | ⏳ |
| 8 | Faltan cabeceras COOP/CORP/Permissions-Policy (ZAP 90004, 10063, bajo) | OWASP ZAP | `SecurityConfig.headers()` | Re-escaneo ZAP | ⏳ |
| 9 | Tomcat 11.0.24 con 12 CVE (4 críticas) | Dependency-Check | Subir `tomcat.version` | Re-ejecución Dependency-Check | ⏳ |
| 10 | MySQL Connector/J 9.7.0 con 4 CVE (2 altas) | Dependency-Check | Subir `mysql.version` | Re-ejecución Dependency-Check | ⏳ |
| 11 | CVE-2022-31691 reportada en `spring-boot-devtools` | Dependency-Check | Falso positivo: supresión documentada | `dependency-check-suppressions.xml` | ⏳ |
