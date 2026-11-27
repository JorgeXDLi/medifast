# ETAPA 1: Compilación de MEDIFAST
FROM eclipse-temurin:21-jdk-jammy AS build

WORKDIR /src

COPY . .

RUN chmod +x mvnw && \
    ./mvnw -B -DskipTests clean package

# ETAPA 2: Ejecución de MEDIFAST
FROM eclipse-temurin:21-jre-jammy

WORKDIR /app

ENV TZ=America/Lima

COPY --from=build /src/target/medifast-app-0.0.1-SNAPSHOT.jar /app/app.jar

RUN groupadd --system medifast && \
    useradd --system --gid medifast medifast && \
    mkdir -p /app/uploads/comprobantes /app/logs && \
    chown -R medifast:medifast /app

USER medifast

EXPOSE 3000

CMD ["sh", "-c", "exec java -Dserver.address=0.0.0.0 -Dserver.port=${PORT:-3000} $JAVA_OPTS -jar /app/app.jar"]
