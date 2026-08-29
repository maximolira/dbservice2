# ==========================================
# Etapa 1: Compilación y empaquetado (Builder)
# ==========================================
FROM maven:3.9-eclipse-temurin-21 AS builder

WORKDIR /build

# Configurar mirror para redirigir todo a Maven Central y evitar timeouts en repositorios transitivos externos
RUN mkdir -p /root/.m2 && \
    printf '<settings>\n  <mirrors>\n    <mirror>\n      <id>central-mirror</id>\n      <mirrorOf>*</mirrorOf>\n      <url>https://repo.maven.apache.org/maven2</url>\n    </mirror>\n  </mirrors>\n</settings>\n' > /root/.m2/settings.xml

# Copiar el descriptor del proyecto y código fuente
COPY pom.xml .
COPY src ./src

# Empaquetar la aplicación en un JAR ejecutable (omitiendo tests para optimizar el tiempo de construcción)
RUN mvn clean package -DskipTests

# ==========================================
# Etapa 2: Imagen final de ejecución (Runtime)
# ==========================================
FROM eclipse-temurin:21-jre-jammy

WORKDIR /app

# Crear directorios de datos para persistencia en Linux
RUN mkdir -p /data/wal /data/catalog /data/tables

# Copiar el archivo model.json de Calcite
COPY src/main/resources/model.json /app/model.json

# Copiar el artefacto JAR generado desde la etapa de construcción
COPY --from=builder /build/target/jdbcservice2-0.0.1-SNAPSHOT.jar /app/app.jar

# Variables de entorno por defecto para el contenedor
ENV PORT=8080 \
    WAL_FILEPATH=/data/wal/ \
    CATALOG_FILEPATH=/data/catalog/ \
    TABLES_FILEPATH=/data/tables/ \
    DEFAULT_MODEL_FILE=/app/model.json \
    CLUSTERID=node-alone \
    PARTITIONS=node-alone \
    STOMPENDPOINT=ws://localhost:8080/ws/wal \
    DRIVERENDPOINT=ws://localhost:8080/ws/jdbc \
    JAVA_OPTS="-Xms256m -Xmx1024m"

# Volumen para persistir los datos (WAL, catálogo y tablas)
VOLUME ["/data"]

# Puertos expuestos:
# 8080: Web API, Actuator y WebSockets (STOMP / JDBC Driver)
# 5701: Puerto por defecto de cluster Hazelcast
EXPOSE 8080 5701

# Comando de inicio
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
