# MEDIFAST — imagen para Render (docs/despliegue.md)
# Construir localmente:  docker build -t medifast-app medifast-app
# Ejecutar:              docker run -p 8080:8080 -e MEDIFAST_DB_URL=... -e MEDIFAST_DB_USER=... \
#                          -e MEDIFAST_DB_PASSWORD=... medifast-app

# ---------- Etapa 1: compilación con Maven (Java 21) ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

# Las dependencias se descargan en una capa aparte: si solo cambia el código, no se vuelven a bajar
COPY pom.xml lombok.config ./
RUN mvn -B -q dependency:go-offline

COPY src ./src
# Las pruebas corren antes del despliegue (./mvnw test en el PR); aquí solo se empaqueta el JAR
RUN mvn -B -q package -DskipTests

# ---------- Etapa 2: ejecución con JRE liviano ----------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

ENV TZ=America/Lima \
    SPRING_PROFILES_ACTIVE=prod \
    MEDIFAST_UPLOADS_DIR=/app/uploads/comprobantes \
    LOG_DIR=/app/logs \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC"

RUN apk add --no-cache tzdata \
    && addgroup -S medifast && adduser -S medifast -G medifast \
    && mkdir -p /app/uploads/comprobantes /app/logs \
    && chown -R medifast:medifast /app

COPY --from=build --chown=medifast:medifast /app/target/medifast-app-*.jar app.jar

# Sin privilegios de root (prueba de seguridad del contenedor)
USER medifast

# Render inyecta PORT; en local se usa 8080 (application.yml: server.port=${PORT:8080})
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
    CMD wget -qO- http://localhost:${PORT:-8080}/actuator/health | grep -q '"UP"' || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
