# MEDIFAST — Cumplimiento de la rúbrica del Proyecto Final

Revisión del repositorio contra [PROY_INDICACIONES Y RUBRICA _I58N.pdf](../../PROY_INDICACIONES%20Y%20RUBRICA%20_I58N.pdf), incluyendo el despliegue realizado en Render + Enzonic + UptimeRobot.

**Fecha de revisión:** 2026-11-28 · **Rama:** `main` (commit `a0dc936`) · **App desplegada:** <https://medifast-phrl.onrender.com/>

**Leyenda:** ✅ Cumple · 🟡 Cumple parcialmente · ❌ Pendiente

> **Actualización 2026-11-28 (rama `feature/entrega-final`).** Se resolvieron la mayoría de los pendientes de este informe:
>
> - **Monitoreo:** `/actuator/health` público, `/actuator/metrics` restringido a MEDICO, métricas de negocio (`MetricasNegocio`, contador `medifast.eventos`) y [plan de monitoreo](../plan-monitoreo.md).
> - **Mantenimiento:** `scripts/backup.sh`, `restore.sh`, `verificar-salud.sh`; workflow `Backup BD` diario con prueba de restauración; [plan de mantenimiento](../plan-mantenimiento.md).
> - **Despliegue:** `medifast-app/Dockerfile` + `.dockerignore`, `server.port=${PORT:8080}`, workflow `CI`, [plan de despliegue](../despliegue.md) con observaciones levantadas.
> - **Pruebas:** 272 pruebas, 0 fallos, 95 % de líneas; [informe de pruebas](../pruebas/README.md).
> - **Coherencia:** README actualizado (despliegue dentro del alcance, RNF16–18, §15).
> - **Sustentación:** [MEDIFAST_Final_Sustentacion.pptx](MEDIFAST_Final_Sustentacion.pptx) (16 diapositivas, con notas del orador).
>
> **Actualización 2026-11-29.** Se ejecutaron OWASP ZAP (baseline: 0 altas, 2 medias, 6 bajas) y OWASP Dependency-Check (3 dependencias con 16 CVE, una de ellas falso positivo) y se corrigieron todos los hallazgos crítico, alto y medio: CSP con nonce + SRI, Spring Boot 4.1.3 (Tomcat 11.0.27, MySQL Connector/J 26.10.0) y supresión justificada del falso positivo. La re-ejecución de Dependency-Check da 0 CVE. Detalle en [`docs/pruebas/README.md` §2.2–2.3](../pruebas/README.md).
>
> **Sigue pendiente (equipo):** desplegar y repetir el escaneo ZAP, configurar los secretos `MEDIFAST_BACKUP_*` en GitHub, apuntar UptimeRobot a `/actuator/health`, pruebas manuales P0–P10 con capturas y ensayo de la sustentación. Las secciones siguientes reflejan el estado **antes** de esta actualización.

---

## 0. Resumen

| Criterio de la rúbrica | Puntaje máx. | Estado | Nivel estimado hoy | Qué falta para el máximo |
| --- | :---: | :---: | :---: | --- |
| Pruebas de software y seguridad | 2 | 🟡 | 1.5 | Reporte de pruebas de seguridad con herramienta (OWASP ZAP / Dependency-Check) y observaciones levantadas |
| Despliegue del proyecto | 2 | 🟡 | 1.5 | Subir el `Dockerfile` al repo, plan de despliegue documentado, actualizar README |
| Monitoreo del proyecto | 5 | 🟡 | 2 – 4 | Exponer `/actuator/health`, definir métricas clave, plan de monitoreo escrito |
| Mantenimiento del proyecto | 5 | 🟡 | 2 | Backups automatizados contra Enzonic, scripts versionados, plan de mantenimiento |
| Construcción del producto final | 4 | 🟡 | 2.5 | Alinear documentación con el código y el despliegue (coherencia) |
| Sustentación oral | 2 | ❌ | — | PPT final (la actual es del APF3) y ensayo |
| **Total** | **20** | | **≈ 9.5 – 11.5** (sin sustentación) | |

El código y las pruebas están en buen nivel. Lo que más resta puntos son **los entregables documentales** (reportes y planes) y **dos huecos técnicos** en monitoreo y mantenimiento. Monitoreo y Mantenimiento valen 10 de los 20 puntos, así que conviene priorizarlos.

---

## 1. Pruebas de software y seguridad (2 pts)

### Cumplido

- ✅ **Suite automatizada en verde.** `./mvnw test` ejecutado el 2026-11-28: **264 pruebas, 0 fallos, 0 errores** en 33 clases de prueba (JUnit 5 + Mockito + Spring Security Test).
- ✅ **Cobertura JaCoCo** (`target/site/jacoco/`): **94.4 % de líneas en total**, 95.5 % en `service.impl`, 94.3 % en `controller`, 100 % en `security`. Supera holgadamente la meta de ≥ 60 % en `service`.
- ✅ **Pruebas de seguridad en código:** `PasswordEncoderTest` (bcrypt), `IntentosLoginServiceTest` (bloqueo tras 5 intentos), `UsuarioDetailsServiceTest`, `UsuarioActualTest`, `EventosAutenticacionTest`, `EnmascaradorTest` (RNF07, datos sensibles en logs), pruebas de acceso por rol en los `*ControllerTest`.
- ✅ **Controles de seguridad comprobados en producción** (cabeceras de `/login` en Render):
  - `Strict-Transport-Security: max-age=31536000; includeSubDomains`
  - `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`
  - Cookie `JSESSIONID` con `Secure; HttpOnly`
  - `Cache-Control: no-store`; rutas protegidas redirigen a login (302).
- ✅ Usuario de BD con privilegios mínimos (`medifast_app`), consultas parametrizadas (JPA), CSRF activo, validación de constancias (tipo y tamaño).

### Pendiente

- ❌ **Reporte de pruebas de seguridad con herramienta.** La rúbrica pide "conceptos y herramientas de apoyo a las pruebas de seguridad" y un "reporte detallado". No hay en el repo un escaneo con OWASP ZAP, OWASP Dependency-Check, SonarQube/SonarCloud ni similar.
  - Sugerencia rápida: escaneo *baseline* de OWASP ZAP contra la URL de Render + `mvn org.owasp:dependency-check-maven:check`. Guardar los HTML en `docs/pruebas/`.
- ❌ **Observaciones levantadas.** Falta una tabla hallazgo → severidad → corrección → evidencia (commit/PR).
- 🟡 **Informe de pruebas de software.** El reporte JaCoCo existe solo en `target/` (no versionado). Exportar captura/HTML al informe o a `docs/pruebas/`.
- 🟡 **Pruebas manuales de aceptación P0–P10** (listadas en [checklist-apf3.md §3.5](checklist-apf3.md)) siguen sin marcar. Ahora pueden ejecutarse sobre la URL pública.

---

## 2. Despliegue del proyecto (2 pts)

### Cumplido (según el reporte del compañero y verificación en vivo)

- ✅ **Aplicación pública con HTTPS:** `https://medifast-phrl.onrender.com/login` responde **200** (~0.2 s con la instancia activa).
- ✅ **Base de datos en la nube:** MySQL 8.4 en Enzonic, scripts importados; tablas, vistas y eventos verificados.
- ✅ **Construcción con Maven:** `pom.xml` con Spring Boot 4.1.1, Java 21, Maven Wrapper (`mvnw`), `spring-boot-maven-plugin` (JAR ejecutable).
- ✅ **Configuración externalizada:** `application.yml` lee `MEDIFAST_DB_URL`, `MEDIFAST_DB_USER`, `MEDIFAST_DB_PASSWORD`, `MEDIFAST_UPLOADS_DIR` desde variables de entorno (configuradas en Render).
- ✅ **Control de versiones:** GitHub con flujo de ramas + Pull Requests y hooks `pre-commit`/`pre-push` que bloquean `main`.

### Pendiente

- ❌ **El `Dockerfile` no está en el repositorio.** No existe en ninguna rama de `origin` (verificado con `git fetch --all`). Render debe estar construyendo desde otro repo/fork o desde una copia local. El docente no puede ver cómo se usa Maven en el despliegue. **Subirlo mediante PR** (junto con `.dockerignore`).
- ❌ **Plan de despliegue documentado.** Falta un documento (p. ej. `docs/despliegue.md`) con: arquitectura de despliegue (Render ↔ Enzonic ↔ UptimeRobot), pasos, variables de entorno (sin secretos), perfil `prod`, cómo redeplegar y cómo revertir.
- ❌ **Incoherencia con el README:** [README.md:97](../../README.md#L97) dice que el "despliegue en la nube" está **fuera del alcance**, y la PPT del APF3 lo repite. Actualizar ambos y añadir la URL pública en README §14.
- 🟡 **Confirmar el perfil `prod`:** `logback-spring.xml` baja el nivel a INFO solo con `SPRING_PROFILES_ACTIVE=prod`. Verificar que esa variable está en Render (si no, producción escribe logs DEBUG).
- 🟡 **Observaciones de despliegue levantadas:** documentar los "errores de conexión" que mencionó el compañero y cómo se resolvieron. Eso es justamente lo que pide la rúbrica.

---

## 3. Monitoreo del proyecto (5 pts)

Rúbrica, nivel máximo: logs estructurados con niveles + herramienta de rendimiento y salud + métricas clave + plan documentado.

| Requisito | Estado | Evidencia / brecha |
| --- | :---: | --- |
| Logs estructurados con niveles | ✅ | `logback-spring.xml`: consola + archivo rotativo (10 MB, 30 días, tope 500 MB) + log de **auditoría** separado (90 días); niveles por perfil (DEBUG/INFO); enmascarado de documentos, correos y celulares (`MensajeEnmascaradoConverter`). Uso de `WARN`/`INFO`/`ERROR` en servicios y `ManejadorErrores`. |
| Herramienta de salud del sistema | 🟡 | **UptimeRobot** cada 5 min + alertas por correo (externo). `spring-boot-starter-actuator` está en el `pom.xml`, **pero `/actuator/health` no es accesible**: responde **302 → /login** porque `SecurityConfig` no lo permite. UptimeRobot hoy solo vigila que la página responda, no el estado de la BD. |
| Herramienta de rendimiento | 🟡 | UptimeRobot mide el tiempo de respuesta. No hay `/actuator/metrics` ni Prometheus expuestos, y no hay métricas de negocio. |
| Métricas clave alineadas al sistema | ❌ | No están definidas. Propuesta: disponibilidad (%), tiempo de respuesta p95, estado de BD (`health.db`), reservas creadas/hora, reservas vencidas por el evento, pagos pendientes de validar, errores 5xx, intentos de login bloqueados. |
| Plan de monitoreo documentado | ❌ | No existe. |

**Acciones recomendadas (en orden):**

1. En `SecurityConfig` permitir `/actuator/health` (solo ese endpoint) y en `application.yml` añadir:
   ```yaml
   management:
     endpoints.web.exposure.include: health,info,metrics
     endpoint.health.show-details: never   # o when-authorized
   ```
   Apuntar el monitor de UptimeRobot a `/actuator/health` (palabra clave `"UP"`), así una caída de la BD de Enzonic dispara alerta.
2. Proteger `/actuator/metrics` con rol MEDICO o dejarlo solo interno, y capturar evidencias (JVM memoria, `http.server.requests`).
3. Redactar `docs/plan-monitoreo.md`: qué se monitorea, herramienta, umbral, frecuencia, quién recibe la alerta y qué hace.
4. Advertir en el plan que en Render (plan gratuito) **los archivos `logs/*.log` se pierden en cada reinicio o redeploy**: la fuente de verdad son los logs de consola en el panel de Render.

---

## 4. Mantenimiento del proyecto (5 pts)

Rúbrica, nivel máximo: cron jobs automatizados + backups programados + scripts funcionales + procedimientos documentados.

| Requisito | Estado | Evidencia / brecha |
| --- | :---: | --- |
| Cron jobs funcionales y automatizados | ✅ | (1) `GeneracionHorarioJob` con `@Scheduled(cron = "0 0 2 * * *", zone = "America/Lima")` + ejecución al arrancar: genera bloques de horario. (2) Evento MySQL `ev_vencer_reservas` cada minuto ([05_evento_vencimiento.sql](../sql/05_evento_vencimiento.sql)): cancela reservas vencidas y libera bloques. Ambos con prueba (`GeneracionHorarioJobTest`). |
| Backups programados | ❌ | Solo hay comandos **manuales** de `mysqldump` en [comandos.txt §3–4](../sql/comandos.txt), escritos para el contenedor Docker local (`docker exec medifast-mysql`), no para Enzonic. No hay backup automático de la BD de producción. |
| Scripts funcionales | 🟡 | Scripts SQL versionados (`01`–`08`). No hay scripts de operación (`.sh`) para backup, restauración, limpieza o verificación de salud. |
| Procedimientos documentados | 🟡 | Backup/restauración documentados solo para entorno local. Falta el plan de mantenimiento. |

**Riesgos detectados por el despliegue en Render:**

- ⚠️ **Constancias de pago se pierden.** `medifast.uploads-dir` apunta al disco del contenedor; en Render gratuito el disco es efímero, así que cada redeploy o reinicio borra los comprobantes subidos, mientras la BD sigue apuntando a ellos. Hay que documentarlo como limitación o mover los archivos a un almacenamiento persistente.
- ⚠️ **Suspensión por inactividad.** Render gratuito suspende la instancia tras ~15 min sin tráfico. El ping de UptimeRobot cada 5 min la mantiene activa, y eso además es lo que permite que el job de las 02:00 se ejecute. Conviene explicarlo en la sustentación.

**Acciones recomendadas:**

1. `scripts/backup.sh`: `mysqldump` contra Enzonic (credenciales por variables de entorno), con compresión `gzip`, fecha en el nombre y rotación (borrar backups > 7 días).
2. Programarlo: un **GitHub Actions** con `schedule: cron` (diario) que suba el `.sql.gz` como artefacto es la opción gratuita y demostrable. Alternativa: `crontab` en una máquina del equipo (con captura).
3. `scripts/restore.sh` y una **prueba de restauración** documentada (restaurar en el MySQL local de `docker-compose` y verificar conteos).
4. `docs/plan-mantenimiento.md`: tareas (diarias/semanales/mensuales), cron jobs existentes, backups (frecuencia, retención, ubicación), actualización de dependencias, rotación de logs, procedimiento ante incidentes.

---

## 5. Construcción del producto final (4 pts)

| Subcriterio | Estado | Evidencia |
| --- | :---: | --- |
| 1) Completa (alcance) | ✅ | 11 pantallas P0–P10 en Thymeleaf, 7 controladores, 9 servicios con implementación, 11 DAO; PDF (OpenPDF) y Excel (POI); app funcionando en la nube. Faltan las pruebas manuales de aceptación como evidencia. |
| 2) Coherente (doc ↔ código) | 🟡 | Hay desalineaciones: README declara el despliegue en la nube fuera de alcance; `checklist-apf3.md` dice 260 pruebas y la PPT 168 pruebas / 86 % (hoy son **264 pruebas / 94.4 %**); el checklist marca Javadoc y cobertura como pendientes aunque ya están hechos. |
| 3) Buenas prácticas | ✅ | MVC + Service/Impl + DAO (`JpaRepository`), inyección por constructor (SOLID: DIP/SRP), DTOs con validadores propios, manejo centralizado de errores, Guava / Commons Lang3 / Commons IO / POI / OpenPDF / Logback / Lombok, Git con PRs y ramas protegidas. |
| 4) Autoría | ✅ | 121 commits de 5–6 integrantes; cada uno debe poder explicar sus módulos en la sustentación. |

Con 3 de 4 subcriterios el nivel es 2.5. **Corregir la coherencia documental permite llegar a 4.**

---

## 6. Sustentación oral (2 pts)

- ❌ **PPT final.** [MEDIFAST_APF3_Sustentacion.pptx](MEDIFAST_APF3_Sustentacion.pptx) es la del APF3: no cubre despliegue, monitoreo ni mantenimiento, y dice que el despliegue en la nube está fuera de alcance.
- Estructura sugerida (≈ 10 min, todos exponen): contexto y problema → alternativas → arquitectura (MVC/DAO/SOLID) → demo en la URL pública → pruebas (264 pruebas, JaCoCo, seguridad + ZAP) → despliegue (Maven → Docker → Render + Enzonic) → monitoreo (logs, actuator, UptimeRobot, métricas) → mantenimiento (cron jobs, evento MySQL, backups) → conclusiones.
- Asignar un responsable por bloque y ensayar con cronómetro.

---

## 7. Anexos exigidos (sección 6 de la consigna)

| Anexo | Estado | Ubicación / brecha |
| --- | :---: | --- |
| Diagramas de arquitectura (MVC, SOLID, DAO) | ✅ | `docs/diagramas/T-01_arquitectura_mvc.drawio`, `tecnicos.md`, `T-03` clases, `T-04`/`T-05` secuencia. Falta un **diagrama de despliegue** (Render / Enzonic / UptimeRobot / GitHub). |
| Documentación de código (Javadoc) | ✅ | `maven-javadoc-plugin` configurado (`./mvnw javadoc:javadoc`); 114 de 120 clases tienen comentario Javadoc. Adjuntar el HTML o capturas al informe. |
| Informes de pruebas de software | 🟡 | Suite + JaCoCo disponibles; falta el informe formal con resultados actualizados. |
| Informes de pruebas de seguridad | ❌ | Ver §1. |
| Plan de despliegue | ❌ | Ver §2. El texto del compañero sirve de base. |
| Plan de monitoreo | ❌ | Ver §3. |
| Plan de mantenimiento | ❌ | Ver §4. |
| Referencias bibliográficas | 🟡 | Presentes en el informe APF3 (`APF3_Medifast_Grupo2_v2.docx`); añadir fuentes de Spring Boot Actuator, Render, OWASP ZAP y backups de MySQL. |

---

## 8. Plan de trabajo priorizado

| # | Tarea | Impacto en la nota | Esfuerzo |
| :---: | --- | --- | :---: |
| 1 | Backup automatizado de Enzonic (script + GitHub Actions cron) + plan de mantenimiento | Mantenimiento 2 → 5 | Medio |
| 2 | Exponer `/actuator/health`, apuntar UptimeRobot ahí, definir métricas, plan de monitoreo | Monitoreo 2 → 5 | Bajo-medio |
| 3 | Subir `Dockerfile` al repo + `docs/despliegue.md` + diagrama de despliegue | Despliegue 1.5 → 2 | Bajo |
| 4 | Escaneo OWASP ZAP + Dependency-Check, tabla de observaciones levantadas | Pruebas 1.5 → 2 | Bajo-medio |
| 5 | Actualizar README, checklist y cifras (264 pruebas, 94.4 %, despliegue dentro de alcance) | Producto 2.5 → 4 | Bajo |
| 6 | PPT final + ensayo | Sustentación | Medio |
| 7 | Pruebas manuales P0–P10 sobre la URL pública, con capturas | Producto / Pruebas | Medio |

---

## 9. Verificaciones realizadas para este informe

- Lectura de la consigna y la rúbrica (8 páginas).
- Revisión de `pom.xml`, `application.yml`, `logback-spring.xml`, `SecurityConfig`, jobs programados, scripts SQL, README, checklist APF3, informe APF3 y PPT APF3.
- `./mvnw test`: 264 pruebas, 0 fallos; reporte JaCoCo regenerado.
- Peticiones HTTP a la app desplegada: `/login` 200; `/`, `/actuator/health`, `/actuator/metrics` 302 (redirigen a login); cabeceras de seguridad verificadas.
- `git fetch --all` + búsqueda en todas las ramas remotas: no hay `Dockerfile` en el historial.
- **No verificado:** las variables de entorno de Render (incluido `SPRING_PROFILES_ACTIVE`), la configuración interna de Enzonic (`event_scheduler`) ni el panel de UptimeRobot. Se toma como válido lo que reporta el compañero.
