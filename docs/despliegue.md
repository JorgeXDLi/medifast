# MEDIFAST — Plan de despliegue

Cómo se construye, configura y publica MEDIFAST en Internet. La arquitectura general está en el [README §15](../README.md#15-despliegue-monitoreo-y-mantenimiento); el monitoreo y el mantenimiento, en [plan-monitoreo.md](plan-monitoreo.md) y [plan-mantenimiento.md](plan-mantenimiento.md).

**URL de producción:** <https://medifast-phrl.onrender.com/>

---

## 1. Arquitectura de despliegue

| Capa | Plataforma | Plan | Función |
| --- | --- | --- | --- |
| Código fuente | GitHub | Gratuito | Repositorio, Pull Requests, CI (`ci.yml`) y backups (`backup-bd.yml`) |
| Aplicación | Render (Web Service, runtime Docker) | Free | Construye la imagen con Maven y ejecuta Spring Boot con HTTPS |
| Base de datos | Enzonic | Gratuito | MySQL 8.4 con el esquema, los datos, la vista `v_cita` y el evento `ev_vencer_reservas` |
| Monitoreo | UptimeRobot | Free | Comprueba `/actuator/health` cada 5 min y alerta por correo |

```mermaid
flowchart LR
    PR["Pull Request"] -->|"CI: ./mvnw verify"| MAIN["main"]
    MAIN -->|"auto-deploy"| BUILD["Render: docker build<br/>mvn package"]
    BUILD --> RUN["Contenedor<br/>java -jar app.jar (perfil prod)"]
    RUN -->|"JDBC"| DB[("Enzonic MySQL 8.4")]
    UR["UptimeRobot"] -->|"/actuator/health"| RUN
```

---

## 2. Construcción con Maven

El proyecto usa Maven con el wrapper incluido (`mvnw`), así que no hace falta instalar Maven en el servidor.

| Fase | Comando | Resultado |
| --- | --- | --- |
| Pruebas + cobertura | `./mvnw verify` | 272 pruebas JUnit; reporte JaCoCo en `target/site/jacoco/` |
| Empaquetado | `./mvnw package -DskipTests` | `target/medifast-app-0.0.1-SNAPSHOT.jar` (JAR ejecutable de Spring Boot con Tomcat embebido) |
| Documentación | `./mvnw javadoc:javadoc` | `target/reports/apidocs/` |
| Ejecución local | `java -jar target/medifast-app-0.0.1-SNAPSHOT.jar` | <http://localhost:8080> |

Plugins relevantes del `pom.xml`: `spring-boot-maven-plugin` (JAR ejecutable), `maven-compiler-plugin` (Lombok), `jacoco-maven-plugin` (cobertura) y `maven-javadoc-plugin`. Durante el empaquetado, Maven inyecta la versión del proyecto en `/actuator/info` (filtrado de recursos `@project.version@`).

---

## 3. Imagen Docker — [`medifast-app/Dockerfile`](../medifast-app/Dockerfile)

Construcción en dos etapas:

1. **`build`** (`maven:3.9-eclipse-temurin-21`): descarga las dependencias en una capa aparte (`dependency:go-offline`, así se reaprovecha la caché si solo cambia el código) y ejecuta `mvn package -DskipTests`. Las pruebas ya corrieron en el CI del Pull Request.
2. **Ejecución** (`eclipse-temurin:21-jre-alpine`): solo el JRE y el JAR; la imagen final es mucho más liviana que la de compilación.

Decisiones:

| Decisión | Motivo |
| --- | --- |
| Usuario `medifast` sin privilegios de root | Si la aplicación se ve comprometida, el atacante no es root en el contenedor |
| `-XX:MaxRAMPercentage=75 -XX:+UseSerialGC` | El plan gratuito de Render tiene 512 MB; el heap se ajusta a la memoria del contenedor |
| `SPRING_PROFILES_ACTIVE=prod` por defecto | Logs de la aplicación en nivel INFO (DEBUG solo en desarrollo) |
| `TZ=America/Lima` | Fechas de citas, cron jobs y logs en hora local del consultorio |
| `server.port=${PORT:8080}` | Render asigna el puerto por la variable `PORT` |
| `HEALTHCHECK` contra `/actuator/health` | Docker y Render detectan si la app dejó de responder |
| `.dockerignore` | No envía `target/`, `logs/` ni `uploads/` al contexto de construcción |

Prueba local (requiere Docker):

```bash
docker build -t medifast-app medifast-app
docker run --rm -p 8080:8080 \
  -e MEDIFAST_DB_URL="jdbc:mysql://host.docker.internal:3306/medifast?serverTimezone=America/Lima" \
  medifast-app
curl http://localhost:8080/actuator/health   # {"status":"UP"}
```

---

## 4. Configuración del servidor

### 4.1 Render (Web Service)

| Parámetro | Valor |
| --- | --- |
| Repositorio / rama | GitHub `medifast` / `main` (auto-deploy al hacer merge) |
| Runtime | Docker |
| Root Directory | `medifast-app` |
| Dockerfile Path | `./Dockerfile` |
| Health Check Path | `/actuator/health` |
| Región | La más cercana disponible en el plan gratuito |

### 4.2 Variables de entorno

Se configuran en Render → *Environment*. **Ningún secreto va en el repositorio.**

| Variable | Ejemplo / valor | Obligatoria |
| --- | --- | :---: |
| `MEDIFAST_DB_URL` | `jdbc:mysql://<host-enzonic>:<puerto>/<bd>?serverTimezone=America/Lima` | Sí |
| `MEDIFAST_DB_USER` | Usuario de aplicación (solo `SELECT, INSERT, UPDATE, DELETE`) | Sí |
| `MEDIFAST_DB_PASSWORD` | (secreto) | Sí |
| `SPRING_PROFILES_ACTIVE` | `prod` (ya definido en la imagen) | No |
| `MEDIFAST_UPLOADS_DIR` | `/app/uploads/comprobantes` (ya definido en la imagen) | No |
| `MEDIFAST_YAPE_NUMERO` | Número de Yape de ejemplo | No |

### 4.3 Base de datos en Enzonic

1. Crear la instancia MySQL 8.4 y habilitar la conexión remota.
2. Desde MySQL Workbench, ejecutar en orden `01_schema.sql`, `02_datos_prueba.sql` y `05_evento_vencimiento.sql` (adaptando el nombre de la BD y del usuario si el proveedor los asigna).
3. Verificar:
   ```sql
   SHOW TABLES;                         -- 10 tablas + vista v_cita
   SHOW VARIABLES LIKE 'event_scheduler';   -- ON
   SHOW EVENTS;                         -- ev_vencer_reservas
   ```
4. Crear un usuario de solo lectura para los backups (ver [plan de mantenimiento §2](plan-mantenimiento.md#2-backups)).

---

## 5. Procedimiento de despliegue

1. Crear una rama y abrir un Pull Request contra `main`. Los hooks de `.githooks/` impiden commits y push directos a `main`.
2. El workflow **CI** ejecuta `./mvnw verify`. Si alguna prueba falla, no se hace merge.
3. Revisión y merge del PR.
4. Render detecta el commit en `main`, construye la imagen y la despliega. El servicio pasa a *Live* cuando `/actuator/health` responde `UP`.
5. Verificación posterior:
   ```bash
   scripts/verificar-salud.sh            # health UP + tiempo de respuesta de /login
   ```
   y un recorrido rápido: login de paciente (`70000001`) y de médico (`10000001`).

### Reversión (rollback)

- **Render:** *Events* → elegir el último despliegue correcto → *Rollback*.
- **Código:** `git revert <commit>` en una rama, PR y merge; Render vuelve a desplegar.
- **Datos:** restaurar el último backup ([plan de mantenimiento §3](plan-mantenimiento.md#3-restauración)).

---

## 6. Observaciones levantadas durante el despliegue

| # | Observación | Causa | Corrección | Estado |
| :---: | --- | --- | --- | :---: |
| 1 | Errores de conexión con MySQL al desplegar | Configuración de la URL JDBC y credenciales de Enzonic | Variables de entorno `MEDIFAST_DB_*` en Render. *Completar con el detalle del error y la solución aplicada.* | ✅ |
| 2 | El `Dockerfile` usado en Render no estaba versionado | Se configuró fuera del repositorio | `medifast-app/Dockerfile` + `.dockerignore` en el repo | ✅ |
| 3 | `/actuator/health` redirigía al login (302) | `SecurityConfig` exigía sesión para todas las rutas | Health público; el resto de actuator, solo para el rol MEDICO (`SecurityConfigActuatorTest`) | ✅ |
| 4 | El puerto del contenedor no seguía la variable `PORT` | `server.port` fijo en 8080 | `server.port=${PORT:8080}` | ✅ |
| 5 | Logs en DEBUG en producción si no se activa el perfil | `SPRING_PROFILES_ACTIVE` sin definir | Valor `prod` por defecto en la imagen | ✅ |
| 6 | Constancias de pago en disco efímero | Plan gratuito sin disco persistente | Riesgo aceptado y documentado ([plan de mantenimiento §4](plan-mantenimiento.md#4-riesgos-conocidos)) | ⚠️ |
