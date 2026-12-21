# Despliegue y Ambientes

## Requisitos Previos
* **JDK 21** (o superior compatible, p. ej. JDK 22) configurado en `JAVA_HOME`.
* **Maven Wrapper** incluido (`./mvnw` en Linux/macOS o `.\mvnw.cmd` en Windows).
* **Docker** (opcional, para despliegue en contenedor).

---

## Modo Normal (Single-Node / Standalone)

### Opción A: Con Maven Wrapper
```powershell
# Compilar y ejecutar en puerto 8080
.\mvnw.cmd spring-boot:run
```

### Opción B: Empaquetar y ejecutar JAR
```powershell
.\mvnw.cmd clean package -DskipTests
java -jar target\jdbcservice2-0.0.1-SNAPSHOT.jar
```

### Opción C: Con Docker
El `Dockerfile` incluido compila con Maven y ejecuta sobre `eclipse-temurin:21-jre-jammy` persistiendo datos en `/data`:
```bash
docker build -t jdbcservice2:latest .
docker run -d --name jdbcservice2 \
  -p 8080:8080 -p 5701:5701 \
  -v jdbcservice_data:/data \
  -e DEFAULT_USERNAME=admin \
  -e DEFAULT_PWD=admin \
  jdbcservice2:latest
```

### Variables de Entorno Principales (`application.properties`)
| Variable | Valor por defecto | Descripción |
| :--- | :--- | :--- |
| `PORT` | `8080` | Puerto HTTP, Actuator y WebSockets (`/ws/jdbc`, `/ws/wal`) |
| `DEFAULT_USERNAME` / `DEFAULT_PWD` | `admin` / `admin` | Usuario y contraseña del esquema inicial |
| `WAL_ACTIVE` | `1` | Habilita (`1`) o deshabilita (`0`) el consumidor WAL |
| `WAL_FILEPATH` | `C:\tmp\dbservice\alone\` | Directorio del archivo `wal.log` y rotados |
| `WAL_MAX_SIZE` | `10485760` (10 MB) | Tamaño máximo antes de rotar `wal.log` |
| `CATALOG_FILEPATH` | `C:\tmp\dbservice\alone\` | Directorio de snapshots del catálogo |
| `TABLES_FILEPATH` | `C:\tmp\dbservice\alone\` | Directorio de archivos binarios de tablas `BIN` |
| `CLUSTERID` | UUID por defecto | Identificador único del nodo en el clúster |
| `PARTITIONS` | Igual a `CLUSTERID` | Lista separada por comas de particiones asignadas |
| `STOMPENDPOINT` | `ws://localhost:8080/ws/wal` | Endpoint WebSocket STOMP del nodo |
| `DRIVERENDPOINT` | `ws://localhost:8080/ws/jdbc` | Endpoint WebSocket JDBC del nodo |

---

## Modo MPP (Clúster Multi-Nodo)

El repositorio incluye 3 perfiles preconfigurados para un clúster local de 3 nodos que se descubren mediante Hazelcast y replican vía STOMP:
* **Nodo 1 (`dev1`)**: puerto `8081` — `cluster.clusterID=dev1-484ed21a-ea84-4ad8-b086-ddb11e754be7`
* **Nodo 2 (`dev2`)**: puerto `8082` — `cluster.clusterID=dev2-484ed21a-ea84-4ad8-b086-ddb11e754be7`
* **Nodo 3 (`dev3`)**: puerto `8083` — `cluster.clusterID=dev3-484ed21a-ea84-4ad8-b086-ddb11e754be7`

### Opción A: Levantar los 3 nodos manualmente
Primero empaqueta el JAR:
```powershell
.\mvnw.cmd clean package -DskipTests
```
Luego abre 3 terminales y ejecuta cada nodo:
```powershell
# Terminal 1 (Nodo 1 - puerto 8081)
java -Dspring.profiles.active=dev1 -jar target\jdbcservice2-0.0.1-SNAPSHOT.jar

# Terminal 2 (Nodo 2 - puerto 8082)
java -Dspring.profiles.active=dev2 -jar target\jdbcservice2-0.0.1-SNAPSHOT.jar

# Terminal 3 (Nodo 3 - puerto 8083)
java -Dspring.profiles.active=dev3 -jar target\jdbcservice2-0.0.1-SNAPSHOT.jar
```

### Opción B: Ejecutar la suite MPP automatizada (`SQLMppTest`)
El perfil Maven `mpp` empaqueta el JAR, levanta los 3 nodos automáticamente y ejecuta `SQLMppTest`:
```powershell
.\mvnw.cmd verify -Pmpp
```
