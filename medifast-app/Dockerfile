# ETAPA 1: Compilación de MEDIFAST
FROM eclipse-temurin:21-jdk-jammy AS build

WORKDIR /src

COPY . .

RUN chmod +x mvnw && \
    ./mvnw -B -DskipTests clean package

# Extraer el JAR para optimizar el arranque
RUN java -Djarmode=tools \
    -jar target/medifast-app-0.0.1-SNAPSHOT.jar \
    extract --destination /extracted

# ETAPA 2: Ejecución de MEDIFAST
FROM eclipse-temurin:21-jre-jammy

WORKDIR /app

ENV TZ=America/Lima

RUN groupadd --system medifast && \
    useradd --system --gid medifast medifast && \
    mkdir -p /app/uploads/comprobantes /app/logs && \
    chown -R medifast:medifast /app

COPY --from=build --chown=medifast:medifast /extracted/ /app/

USER medifast

EXPOSE 3000

CMD ["sh", "-c", "exec java -Dserver.address=0.0.0.0 -Dserver.port=${PORT:-3000} $JAVA_OPTS -jar /app/medifast-app-0.0.1-SNAPSHOT.jar"]
