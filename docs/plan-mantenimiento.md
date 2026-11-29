# MEDIFAST — Plan de mantenimiento

Mecanismos que mantienen MEDIFAST funcionando y permiten recuperarlo: tareas programadas (cron jobs), backups, scripts y procedimientos.

---

## 1. Tareas programadas (cron jobs)

| Tarea | Mecanismo | Programación | Qué hace | Evidencia |
| --- | --- | --- | --- | --- |
| Generación de horarios (RF06) | Spring `@Scheduled` en `GeneracionHorarioJob` | `0 0 2 * * *` (02:00 Lima) y al iniciar la app | Crea los bloques de 30 min desde hoy hasta los días de anticipación del consultorio, sin duplicar | Log `INFO Generación de horarios completada…`; `GeneracionHorarioJobTest` |
| Vencimiento de reservas (RF16) | Evento MySQL `ev_vencer_reservas` | Cada minuto | Cancela las reservas `PENDIENTE_PAGO` con más de 15 min y libera sus bloques, en una transacción | `SHOW EVENTS`; métrica `medifast.citas{estado=PENDIENTE_PAGO}` |
| Backup de la BD | GitHub Actions `backup-bd.yml` | `0 7 * * *` UTC (02:00 Lima) + manual | `scripts/backup.sh` contra Enzonic y prueba de restauración | Historial de *Actions* + artefacto `medifast-backup-N` |
| Integración continua | GitHub Actions `ci.yml` | Cada PR y cada push a `main` | `./mvnw verify` + reporte JaCoCo | Check verde en el PR |
| Rotación de logs | Logback `RollingFileAppender` | Diaria / 10 MB | Comprime y borra logs con más de 30 días (auditoría: 90) | `logs/*.log.gz` |
| Ping de disponibilidad | UptimeRobot | Cada 5 min | Comprueba health y evita la suspensión de Render | Panel de UptimeRobot |

El evento de MySQL corre **dentro de la BD**, aunque la aplicación esté detenida. El job de Spring necesita que la instancia esté activa; UptimeRobot la mantiene despierta y, además, el job se ejecuta en cada arranque.

---

## 2. Backups

### 2.1 Estrategia

| Aspecto | Definición |
| --- | --- |
| Tipo | Lógico (`mysqldump`) completo: datos, vista, evento, triggers y rutinas |
| Consistencia | `--single-transaction` (copia coherente de InnoDB sin bloquear la app) |
| Frecuencia | Diaria a las 02:00 (hora de menor uso) + manual antes de cada migración |
| Retención | 30 días como artefacto privado de GitHub Actions; 7 días en copias locales (`MEDIFAST_BACKUP_RETENCION`) |
| Verificación | Integridad `gzip -t` + línea `Dump completed`; **restauración completa en un MySQL 8.4 temporal en cada ejecución** |
| Seguridad | Credenciales en *GitHub Secrets*; contraseña por `MYSQL_PWD` (no se ve en `ps`); los respaldos nunca se suben al repositorio (contienen datos personales y hashes) |
| RPO / RTO | Pérdida máxima: 24 h de datos. Recuperación: < 30 min |

### 2.2 Configuración (una sola vez)

1. En Enzonic, crear un usuario de backup de solo lectura:
   ```sql
   CREATE USER 'medifast_backup'@'%' IDENTIFIED BY '<contraseña-segura>';
   GRANT SELECT, SHOW VIEW, EVENT, TRIGGER, LOCK TABLES ON medifast.* TO 'medifast_backup'@'%';
   ```
   Si el proveedor no permite crear usuarios, usar el usuario asignado.
2. En GitHub → *Settings → Secrets and variables → Actions*, crear los secretos `MEDIFAST_BACKUP_HOST`, `MEDIFAST_BACKUP_PORT`, `MEDIFAST_BACKUP_USER`, `MEDIFAST_BACKUP_PASSWORD`. Si la BD de Enzonic no se llama `medifast`, crear también la variable `MEDIFAST_BACKUP_DB`.
3. *Actions → Backup BD → Run workflow* para la primera ejecución y comprobar los dos jobs en verde.

### 2.3 Backup manual

```bash
export MEDIFAST_BACKUP_HOST=<host> MEDIFAST_BACKUP_USER=<usuario> MEDIFAST_BACKUP_PASSWORD=<clave>
scripts/backup.sh
# 2026-11-28 02:00:05 [backup] Respaldo OK: backups/medifast_20261128_020001.sql.gz (180K, 10 tablas)
```

Para el MySQL local de `docker-compose`, siguen vigentes los comandos de [`docs/sql/comandos.txt`](sql/comandos.txt) §3.

---

## 3. Restauración

1. Descargar el artefacto `medifast-backup-N` desde *Actions → Backup BD* (o usar una copia local).
2. Probar primero en local (MySQL de `docker compose up -d`):
   ```bash
   scripts/restore.sh backups/medifast_20261128_070001.sql.gz
   # pide confirmación; al final muestra el conteo de usuario, paciente, medico, cita, pago, horario y eventos
   ```
3. En producción, solo ante pérdida de datos: detener el tráfico (suspender el servicio en Render), restaurar con las variables `MEDIFAST_RESTORE_HOST/PORT/USER/PASSWORD/DB` apuntando a Enzonic, verificar que `ev_vencer_reservas` existe y está habilitado, y reactivar el servicio.
4. Comprobar con `scripts/verificar-salud.sh` y un login de prueba.

> Un backup antiguo puede traer citas "futuras" que ya pasaron y reservas `PENDIENTE_PAGO` vencidas; el evento las cancela en el siguiente minuto.

---

## 4. Riesgos conocidos

| Riesgo | Impacto | Mitigación actual | Mejora futura (fuera de alcance) |
| --- | --- | --- | --- |
| Disco efímero en Render (plan gratuito) | Las constancias de pago (`uploads/`) y los archivos de log se pierden en cada redeploy o reinicio; el registro del pago sigue en la BD | Los logs se consultan en la consola de Render; el médico valida los pagos el mismo día | Disco persistente de Render o almacenamiento de objetos (S3, Cloudinary) |
| Suspensión por inactividad | Primer acceso lento (~1 min); el job de las 02:00 no corre si la instancia duerme | Ping de UptimeRobot cada 5 min; el job también corre al arrancar | Plan pagado |
| Caída de Enzonic | App sin datos | Alerta por health `db`; backup diario | Réplica o proveedor gestionado |
| Bloqueo de login en memoria | Los bloqueos por intentos fallidos se pierden al reiniciar | Aceptado (README §6) | Caché compartida |

---

## 5. Scripts — [`scripts/`](../scripts/)

| Script | Uso | Variables principales |
| --- | --- | --- |
| [`backup.sh`](../scripts/backup.sh) | Respaldo comprimido, verificado y con rotación | `MEDIFAST_BACKUP_HOST/PORT/USER/PASSWORD/DB/DIR/RETENCION` |
| [`restore.sh`](../scripts/restore.sh) | Restauración con confirmación y verificación de tablas y eventos | `MEDIFAST_RESTORE_HOST/PORT/USER/PASSWORD/DB` |
| [`verificar-salud.sh`](../scripts/verificar-salud.sh) | Health check y tiempo de respuesta tras un despliegue | URL base (argumento) |
| [`docs/sql/05_evento_vencimiento.sql`](sql/05_evento_vencimiento.sql) | Recrear el evento de vencimiento (re-ejecutable) | — |
| [`docs/sql/04_migracion_auditoria.sql`](sql/04_migracion_auditoria.sql), [`08_migracion_rendimiento.sql`](sql/08_migracion_rendimiento.sql) | Migraciones de esquema re-ejecutables | — |

Todos usan `set -euo pipefail` (se detienen ante el primer error) y registran cada paso con fecha.

---

## 6. Mantenimiento periódico

| Frecuencia | Tarea |
| --- | --- |
| Diaria (automática) | Backup + prueba de restauración; generación de horarios; vencimiento de reservas cada minuto |
| Semanal | Revisar que el workflow `Backup BD` esté en verde; revisar las alertas de Dependabot y aplicar actualizaciones de parche mediante PR |
| Mensual | Restaurar un backup en local y recorrer la app (simulacro); revisar logs `WARN`/`ERROR`; actualizar dependencias menores (`./mvnw versions:display-dependency-updates`) |
| Antes de cada migración | Backup manual; aplicar el script SQL en local y luego en Enzonic |
| Semestral | Revisar la versión de Spring Boot y de Java LTS; rotar las contraseñas de BD y los secretos de GitHub |

### Procedimiento para cambios en la BD

1. Escribir el script re-ejecutable en `docs/sql/NN_migracion_*.sql`.
2. Probarlo en local sobre una copia restaurada de producción.
3. Backup manual de producción (`Actions → Backup BD → Run workflow`).
4. Aplicarlo en Enzonic y desplegar el código que lo usa.
5. Verificar con health, las métricas y un recorrido funcional.
