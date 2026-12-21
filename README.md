# jdbcservice2

Motor de base de datos SQL distribuido (MPP) y embebible escrito en **Java 21 + Spring Boot 3.5.4**, con optimización y ejecución relacional sobre **Apache Calcite**, evaluación de reglas con **Drools**, parsing SQL con **JSQLParser**, persistencia mediante **Write-Ahead Log (WAL)** binario serializado con **Kryo**, coordinación de clúster sobre **Hazelcast**, replicación por **WebSocket/STOMP** y un **Driver JDBC propio** compatible con `java.sql.*`.

---

## Tabla de Contenidos

1. [Control de Versiones](#1-control-de-versiones)
2. [Documentación Técnica del Proyecto](#2-documentación-técnica-del-proyecto)
3. [Cómo Levantar Ambientes (Modo Normal y Modo MPP)](#3-cómo-levantar-ambientes-modo-normal-y-modo-mpp)
4. [Cómo Utilizar el JDBC Driver Incluido](#4-cómo-utilizar-el-jdbc-driver-incluido)
5. [Sentencias Soportadas y Funcionamiento Interno](#5-sentencias-soportadas-y-funcionamiento-interno)
6. [Integración con Agentes de IA mediante MCP](#6-integración-con-agentes-de-ia-mediante-mcp)

---

## 1. Control de Versiones

### Identificación del Artefacto
* **GroupId**: `cl.telemodem`
* **ArtifactId**: `jdbcservice2`
* **Versión actual**: `0.0.1-SNAPSHOT`
* **Java**: `21` (compilación `release 21`)

### Historial Reciente de Cambios (Git)
| Commit | Fecha | Descripción |
| :--- | :--- | :--- |
| `02312e5` | 2026-08-29 | Soporte de Docker (`Dockerfile` multi-stage y `.dockerignore`) |
| `06c2344` | 2025-10-13 | Case-insensitive `INSERT` en `ResponseSerializer` |
| `96dd1e8` | 2025-10-08 | Implementación de `soft_delete` y `compact` en providers en memoria |
| `88e97bb` | 2025-10-03 | Limpieza en `ReadTable` |
| `5e7dc40` | 2025-10-02 | Ajustes de conversión de tipos y tests SQL |

### Convención de Ramas y Versionamiento Recomendada
* `main`: rama estable lista para empaquetado (`mvn verify -Pmpp`).
* `feature/<nombre>` / `fix/<nombre>`: desarrollo aislado validado con `mvn test jacoco:report`.
* Tags semánticos (`vMAJOR.MINOR.PATCH`) generados al cerrar hitos de funcionalidades o parches críticos.

---

## 2. Documentación Técnica del Proyecto

### 2.1 Stack Tecnológico
* **Framework**: Spring Boot `3.5.4` (`web`, `websocket`, `actuator`, `aop`)
* **Motor Relacional**: Apache Calcite `1.38.0`
* **Motor de Reglas**: Drools / KIE `9.44.0.Final`
* **SQL Parser**: JSQLParser `5.1`
* **Serialización**: Kryo5 `5.6.2` y `org.json` `20250517`
* **Clúster y Coordinación**: Hazelcast `5.5` (`hazelcast`, `hazelcast-spring`)
* **Conexiones Externas**: HikariCP, MySQL Connector/J, SQLite JDBC
* **Testing & Cobertura**: JUnit 5, Mockito, JaCoCo `0.8.12`, Maven Surefire & Failsafe

### 2.2 Arquitectura Hexagonal
El código fuente en `src/main/java/cl/telemodem/jdbcservice2` se organiza en:
* **`application/`**: Puertos de entrada (`EnginePort`, `ClusterPort`, `SessionPort`) y salida (`WALOutputPort`, `DataProviderOutputPort`, `PublisherOutputPort`, `ClusterOutputPort`, `BackgroundOutputPort`, `ResponseOutputPort`).
* **`domain/`**:
  * `services/`: `EngineService`, `QueryService`, `ClusterService`, `SessionService`, `ProfileService`, `ExternalService`, `MetadataService`, `ProceduresService`, `SchedulerService`.
  * `statements/`: 20 manejadores DDL/DML/DCL.
  * `types/`: `SaveableMutableTable`, `MutableTable`, `ReadTable`, `CustomTable`, `ExternalView`, `ProcedureExecutor`.
  * `index/`: `BPlusTree` y `ClusteredColumnIndexLazy`.
  * `catalog/`: 12 tablas virtuales del esquema `BASE`.
  * `procedures/`: 15 procedimientos almacenados internos (`sp/`) y 7 funciones escalares (`functions/`).
  * `mpp/`: `ClusterRouter`, `ConfigClusterRouter`.
* **`infraestructure/`**:
  * `input/`: `JdbcWebSocketHandler` (`/ws/jdbc`), `JdbcEndpointController` (`/jdbc/execute`), `WALStompController` (`/app/wal` -> `/topic/wal`), `TriggersEventListener`.
  * `output/`: Providers (`BinDataProvider`, `ColumnarDataProvider`, `HashMapDataProvider`), `WALBinOutputAdapter`, tareas (`WALConsumerTask`, `LeaderElectionTask`, `CatalogSnapshotTask`), `StompPublisher`, `CustomProcedure`.
  * `jdbc/`: Driver JDBC cliente completo (`JDBCDriver`, `JDBCConnection`, `JDBCStatement`, `JDBCPreparedStatement`, `JDBCCallableStatement`, `JDBCResultSet`, `JDBCSocketClient`, `JDBCAuth`, `JDBCParser`).

### 2.3 Flujo de Ejecución de Consultas
1. **Recepción**: El cliente se conecta por WebSocket (`/ws/jdbc?token=...&direct=...`) o vía REST (`POST /jdbc/execute` con `Authorization: Bearer <API_KEY>`).
2. **Enrutamiento de Líder**: Si el nodo receptor no es líder y `direct=false`, devuelve la URL del líder para que el driver redirija automáticamente.
3. **Evaluación Inicial (`wal-evaluator`)**: Drools clasifica la sentencia:
   * **`SELECT`**: Se delega a `QueryService.resolve(...)`, que reescribe la consulta inyectando `MPP_PARTITION = '<nodeId>'` por tabla/join y ejecuta en paralelo sobre los nodos del clúster (local vía Calcite o remoto vía `JDBCDriver` con `direct=true`).
   * **DDL / DML / DCL**: Se valida autorización con `ProfileService.isAbleTo(...)` y se registra en el WAL (`WALBinOutputAdapter`) con `snapshotId` y `queryId`.
4. **Replicación y Consumo (`query-evaluator`)**:
   * El líder publica el commit vía STOMP (`/topic/wal`) hacia los followers (que deduplican por `queryId` en `handleWalCommit`).
   * `WALConsumerTask` lee lotes del WAL en disco y dispara el grupo `query-evaluator` de Drools para aplicar la mutación en memoria/disco, resolviendo el `CompletableFuture` del cliente.

### 2.4 Motores de Almacenamiento e Indexación
Cada tabla mutable puede definir su backend con `type='...'`:
* **`BIN`** (`BinDataProvider`): Persistencia binaria en disco (`bin-<TABLA>.data`) serializada con Kryo, soporta soft-delete (flag `0`/`1`), `compact()` y `rollback()`.
* **`COLUMNS`** (`ColumnarDataProvider`): Almacenamiento columnar en memoria (`Map<String, List<Object>>`) con columna `__DELETED__` y `compact()`.
* **`HASHMAP`** (`HashMapDataProvider`): Lista de filas en memoria (`List<Map<String, Object>>`) con soft-delete vía `__DELETED__` y `compact()`.

Sobre los registros se mantienen índices `BPlusTree` (para columnas `PI=...` y `CREATE INDEX`) y `ClusteredColumnIndexLazy`, además de soporte **MVCC** (`MVCC_ROW_ID`, `MVCC_VALID_FROM`, `MVCC_VALID_TO`, `MVCC_SOURCE`, `MPP_PARTITION`).

### 2.5 Pruebas y Cobertura (JaCoCo)
* **Suite unitaria e integración single-node**: `.\mvnw.cmd test jacoco:report` (excluye `SQLMppTest` por defecto).
* **Suite MPP multi-nodo**: `.\mvnw.cmd verify -Pmpp` (empaqueta el JAR, levanta 3 nodos JVM con `dev1`, `dev2`, `dev3` y ejecuta `SQLMppTest` vía `maven-failsafe-plugin`).
* Reporte HTML generado en `target/site/jacoco/index.html` y CSV en `target/site/jacoco/jacoco.csv`.

---

## 3. Cómo Levantar Ambientes (Modo Normal y Modo MPP)

### Requisitos Previos
* **JDK 21** (o superior compatible, p. ej. JDK 22) configurado en `JAVA_HOME`.
* **Maven Wrapper** incluido (`./mvnw` en Linux/macOS o `.\mvnw.cmd` en Windows).
* **Docker** (opcional, para despliegue en contenedor).

### 3.1 Modo Normal (Single-Node / Standalone)

#### Opción A: Con Maven Wrapper
```powershell
# Compilar y ejecutar en puerto 8080
.\mvnw.cmd spring-boot:run
```

#### Opción B: Empaquetar y ejecutar JAR
```powershell
.\mvnw.cmd clean package -DskipTests
java -jar target\jdbcservice2-0.0.1-SNAPSHOT.jar
```

#### Opción C: Con Docker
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

#### Variables de Entorno Principales (`application.properties`)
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

### 3.2 Modo MPP (Clúster Multi-Nodo)

El repositorio incluye 3 perfiles preconfigurados para un clúster local de 3 nodos que se descubren mediante Hazelcast y replican vía STOMP:
* **Nodo 1 (`dev1`)**: puerto `8081` — `cluster.clusterID=dev1-484ed21a-ea84-4ad8-b086-ddb11e754be7`
* **Nodo 2 (`dev2`)**: puerto `8082` — `cluster.clusterID=dev2-484ed21a-ea84-4ad8-b086-ddb11e754be7`
* **Nodo 3 (`dev3`)**: puerto `8083` — `cluster.clusterID=dev3-484ed21a-ea84-4ad8-b086-ddb11e754be7`

#### Opción A: Levantar los 3 nodos manualmente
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

#### Opción B: Ejecutar la suite MPP automatizada (`SQLMppTest`)
El perfil Maven `mpp` empaqueta el JAR, levanta los 3 nodos automáticamente y ejecuta `SQLMppTest`:
```powershell
.\mvnw.cmd verify -Pmpp
```

---

## 4. Cómo Utilizar el JDBC Driver Incluido

El driver se encuentra en `cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCDriver` y acepta URLs con prefijo **`jdbc:service:`** (por ejemplo, `jdbc:service:localhost:8080` o `jdbc:service:localhost:8081`).

### 4.1 Propiedades de Conexión
* `user`: Nombre de usuario / esquema (ej. `admin`).
* `password`: Contraseña del usuario.
* `direct` (opcional, `"true"` | `"false"`, default `"false"`):
  * `"false"`: Si te conectas a un nodo follower, el servidor responde con la URL del líder y `JDBCConnection` redirige automáticamente (hasta 3 saltos).
  * `"true"`: Fuerza ejecución directa en el nodo indicado; si un follower intenta redirigir, lanza `SQLException`.

### 4.2 Ejemplos de Uso en Java

#### Conexión Básica y `Statement`
```java
import java.sql.*;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCDriver;

DriverManager.registerDriver(new JDBCDriver());

try (Connection conn = DriverManager.getConnection("jdbc:service:localhost:8080", "admin", "admin");
     Statement stmt = conn.createStatement()) {

    stmt.execute("CREATE TABLE admin.usuarios (ID INTEGER, NOMBRE VARCHAR(100), EDAD INTEGER) PI=ID type='BIN'");
    stmt.executeUpdate("INSERT INTO admin.usuarios (ID, NOMBRE, EDAD) VALUES (1, 'Ana', 30)");

    try (ResultSet rs = stmt.executeQuery("SELECT ID, NOMBRE, EDAD FROM admin.usuarios WHERE ID = 1")) {
        while (rs.next()) {
            System.out.println(rs.getInt("ID") + " - " + rs.getString("NOMBRE") + " (" + rs.getInt("EDAD") + ")");
        }
    }
}
```

#### Uso de `PreparedStatement` (Reutilizable y con Escape Seguro)
```java
String sql = "SELECT ID, NOMBRE FROM admin.usuarios WHERE EDAD >= ? AND NOMBRE = ?";
try (PreparedStatement ps = conn.prepareStatement(sql)) {
    ps.setInt(1, 18);
    ps.setString(2, "Ana");
    try (ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {
            System.out.println(rs.getString("NOMBRE"));
        }
    }

    // Reutilizable con nuevos parámetros
    ps.setInt(1, 25);
    ps.setString(2, "Carlos");
    try (ResultSet rs2 = ps.executeQuery()) { ... }
}
```

#### Conexión Directa (`direct=true`) a un Nodo Específico
```java
Properties props = new Properties();
props.setProperty("user", "admin");
props.setProperty("password", "admin");
props.setProperty("direct", "true");

Connection directConn = DriverManager.getConnection("jdbc:service:localhost:8082", props);
```

#### Uso vía API REST (con API Key)
```bash
curl -X POST http://localhost:8080/jdbc/execute \
  -H "Authorization: Bearer <TU_API_KEY>" \
  -H "Content-Type: application/json" \
  -d '{"sql": "SELECT * FROM BASE.TABLES"}'
```

### 4.3 Uso desde otro servicio Spring Boot (Spring JDBC / HikariCP)

1. **Generar el JAR cliente ligero** (sin Spring Boot ni motor de servidor):
   ```powershell
   .\mvnw.cmd package -Pdriver -DskipTests
   ```
   Esto genera `target/jdbcservice2-0.0.1-SNAPSHOT-driver.jar` (con `META-INF/services/java.sql.Driver` y solo las clases del driver cliente).

2. **Instalarlo en tu repositorio Maven local (`~/.m2`)**:
   ```bash
   mvn install:install-file -Dfile=target/jdbcservice2-0.0.1-SNAPSHOT-driver.jar -DgroupId=cl.telemodem -DartifactId=jdbcservice2-driver -Dversion=0.0.1-SNAPSHOT -Dpackaging=jar
   ```

3. **Agregar la dependencia en el `pom.xml` del servicio consumidor**:
   ```xml
   <dependency>
       <groupId>cl.telemodem</groupId>
       <artifactId>jdbcservice2-driver</artifactId>
       <version>0.0.1-SNAPSHOT</version>
   </dependency>
   ```

4. **Configurar `application.properties` del servicio consumidor**:
   ```properties
   spring.datasource.url=jdbc:service:localhost:8080
   spring.datasource.driver-class-name=cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCDriver
   spring.datasource.username=admin
   spring.datasource.password=admin
   ```

---

## 5. Sentencias Soportadas y Funcionamiento Interno

Todas las sentencias pasan por el evaluador de reglas Drools (`wal-evaluator`), verifican privilegios en `ProfileService` y, salvo `SELECT`, se registran en el WAL antes de aplicarse en `query-evaluator`.

### 5.1 Consultas (`SELECT` y Hints)

| Sentencia / Hint | Funcionamiento Interno |
| :--- | :--- |
| `SELECT ... FROM ... [WHERE ...]` | Se ejecuta directamente vía `QueryService.resolve(...)` sin escribir en WAL. Reescribe el SQL inyectando `MPP_PARTITION = '<node>'` en cada tabla/JOIN, consulta en paralelo los nodos del clúster y fusiona filas y metadatos. |
| `SELECT ... WITH(NO_MVCC)` | `WALQueryHandler.resolveWith` detecta `NO_MVCC`, desactiva el filtrado por versión activa (`MVCC_VALID_TO`) y devuelve todas las versiones históricas de los registros. |
| `SELECT ... WITH(NODE <clusterID>)` | Dirige la ejecución únicamente al nodo especificado en lugar de hacer broadcast a `all`. |
| `DESCRIBE SELECT ...` | `WALQueryHandler.resolveDescribe` marca `collectStatistics=true` para recolectar métricas/estadísticas de ejecución junto con la consulta. |

#### Funciones Escalares Soportadas en `SELECT`
* `JSONPATH(jsonText, jsonPath)`: Evalúa expresiones Jayway JsonPath sobre texto JSON.
* `XPATH(xmlText, xPath)`: Evalúa expresiones XPath sobre documentos XML.
* `TO_DATE(input, pattern)` / `TO_TIMESTAMP(input, pattern)`: Convierte strings a días/milisegundos epoch compatibles con Calcite.
* `TO_CHAR_DATE(date, pattern)` / `TO_CHAR_TIMESTAMP(ts, pattern)`: Formatea fechas/timestamps a texto.
* `CURRENT_TIMESTAMP()`: Retorna el timestamp actual en milisegundos.

---

### 5.2 DDL — Definición de Datos

| Sentencia | Funcionamiento Interno |
| :--- | :--- |
| `CREATE TABLE [schema.]tabla (col TIPO, ...) [PI=col \| UPI=col] [type='BIN'\|'COLUMNS'\|'HASHMAP'] [AUTONUMBER]` | `CreateTableStatement` valida privilegio `CREATE`, parsea columnas y tipos soportados (`VARCHAR`, `INTEGER`, `DOUBLE`, `BOOLEAN`, `LONG`, `DATE`, `TIMESTAMP`), crea una `SaveableMutableTable` con el backend elegido (`BIN` por defecto), registra índice primario no único (`PI=`) o único (`UPI=`, mutuamente excluyentes; valida unicidad y no-nulidad en `INSERT`/`UPDATE` y enruta particiones MPP por su valor) y la añade al `JdbcSchema` y a Calcite. |
| `ALTER TABLE [schema.]tabla ADD col TIPO` / `DROP COLUMN col` | `AlterTableStatement` valida permisos `ALTER`, agrega o elimina la definición de columna en el esquema de la tabla y actualiza su metadato en Calcite. |
| `DROP TABLE [schema.]tabla` | `DropTableStatement` valida privilegio `DROP`, remueve la tabla del `JdbcSchema`, llama a `unattach()` para liberar el provider/archivos asociados y actualiza el offset del esquema. |
| `CREATE VIEW [schema.]vista AS SELECT ...` | `CreateViewStatement` valida privilegio `CREATE` y registra una vista lógica en el esquema de Calcite respaldada por la consulta `SELECT` definida. |
| `DROP VIEW [schema.]vista` | `DropViewStatement` valida privilegio `DROP` y elimina la vista del mapa de tablas del esquema. |
| `CREATE INDEX idx ON [schema.]tabla (col)` | `CreateIndexStatement` crea un índice secundario (`BPlusTree`) sobre la columna indicada y lo puebla con los registros existentes de la tabla. |
| `DROP INDEX [schema.]idx` | `DropIndexStatement` elimina el índice secundario registrado en la tabla/esquema correspondiente. |
| `CREATE PROCEDURE [schema.]proc(params) BEGIN ... END` / `REPLACE PROCEDURE ...` | `CreateProcedureStatement` compila un `CustomProcedure` con cuerpo multi-sentencia SQL (sustituyendo parámetros `@NOMBRE`) y lo registra en el esquema para ser invocado con `CALL`. *(Nota: `EngineService` no divide por `;` las sentencias `CREATE/REPLACE PROCEDURE`).* |
| `DROP PROCEDURE [schema.]proc` | `DropProcedureStatement` elimina un procedimiento almacenado personalizado del esquema. |
| `CREATE TRIGGER trg ...` | `CreateTriggerStatement` registra disparadores que emiten `EventSQLStatement` procesados asíncronamente por `TriggersEventListener`. |
| `COMMENT ON TABLE\|COLUMN ... IS '...'` | `CommentOnStatement` asocia comentarios descriptivos a tablas o columnas, visibles luego en `BASE.TABLES` y `BASE.COLUMNS`. |

---

### 5.3 DML — Manipulación de Datos

| Sentencia | Funcionamiento Interno |
| :--- | :--- |
| `INSERT INTO [schema.]tabla [(cols)] VALUES (...)` | `InsertIntoStatement` valida privilegio `INSERT`, convierte tipos con `GenericConverter`, valida unicidad si la tabla tiene `UPI`, asigna columnas MVCC (`MVCC_ROW_ID`, `MVCC_VALID_FROM`, `MVCC_VALID_TO`, `MVCC_SOURCE`, `MPP_PARTITION`) y escribe vía `DataProvider.addAll(...)`, actualizando índices y autonuméricos. |
| `INSERT INTO [schema.]tabla [(cols)] SELECT ...` | `InsertSelectStatement` ejecuta primero la subconsulta `SELECT` sobre Calcite/clúster e inserta las filas resultantes en la tabla destino con sus metadatos MVCC. |
| `UPDATE [schema.]tabla SET col=val [WHERE ...]` | `UpdateStatement` valida privilegio `UPDATE`, localiza las filas coincidentes, valida que no haya colisión si se modifica una columna `UPI`, marca la versión anterior como cerrada/borrada (soft-delete MVCC) e inserta la nueva versión actualizada en el provider. |
| `DELETE FROM [schema.]tabla [WHERE ...]` | `DeleteStatement` valida privilegio `DELETE`, marca las filas coincidentes como eliminadas (`__DELETED__` / flag `0` en `BIN`) y actualiza el estado MVCC. |
| `CALL [schema.]procedimiento(arg1, ...)` | `CallStatement` resuelve si es un procedimiento interno (`BASE`) o un `CustomProcedure` del usuario, valida privilegio `EXECUTE`, mapea parámetros y retorna un `QueryResultIterator` (con rollback automático ante fallo en `CustomProcedure`). |

---

### 5.4 DCL — Usuarios y Control de Acceso

| Sentencia | Funcionamiento Interno |
| :--- | :--- |
| `CREATE USER usuario IDENTIFIED BY 'pwd'` | `CreateUserStatement` -> `SessionService.createUser(...)` crea un nuevo `JdbcSchema` con su contraseña, lo registra en Calcite y le otorga privilegios base (`GRANT` al creador, `SELECT` sobre `BASE` y su propio esquema). |
| `DROP USER usuario` | `DropUserStatement` -> `SessionService.dropUser(...)` revoca privilegios del usuario y elimina su `JdbcSchema` de `EngineService`. |
| `GRANT <PRIVILEGIO> ON <ESQUEMA> TO <USUARIO>` | `GrantStatement` -> `ProfileService.addPrivilege(...)` asigna permisos (`SELECT`, `INSERT`, `UPDATE`, `DELETE`, `CREATE`, `ALTER`, `DROP`, `EXECUTE`, `GRANT`) sobre un esquema a un usuario. |
| `REVOKE <PRIVILEGIO> ON <ESQUEMA> FROM <USUARIO>` | `RevokeStatement` -> `ProfileService.removePrivilege(...)` revoca permisos previamente otorgados. |

---

### 5.5 Catálogo del Sistema (`BASE.*`) y Procedimientos Internos

#### Tablas Virtuales de Sistema (`BASE`)
Consultables con `SELECT * FROM BASE.<TABLA>`:
* `TABLES`, `COLUMNS`, `SCHEMAS`, `INDEXES`, `DATATYPES`, `PRIVILEGES`, `PROCEDURES`, `API_KEYS`, `SERVICES`, `SCHEDULED`, `STATISTICS`, `CATALOG`.

#### Procedimientos Almacenados Internos (`CALL BASE.<SP>(...)`)
* **Mantenimiento y Almacenamiento**: `COMPACT` (compacta físicamente registros borrados en `BIN`/`COLUMNS`/`HASHMAP`), `DELETE`, `SHOW`, `DISK_USAGE`, `MEMORY_USAGE`.
* **Respaldo / Snapshots**: `SAVE_SNAPSHOT` (exporta esquemas a `.zip` con Kryo), `LOAD_SNAPSHOT` (restaura esquemas desde `.zip`, re-atacha providers y reconecta Calcite).
* **Configuración y Seguridad**: `GET_ENV`, `GET_PROP`, `CREATE_API_KEY`, `DELETE_API_KEY`.
* **Integraciones y Automatización**: `REGISTER_SERVICE` (registra datasources externos vía HikariCP), `SCHEDULE` / `UNSCHEDULE` (tareas cron en `SchedulerService`), `DAG_EXECUTOR` (invoca DAGs remotos vía HTTP en DAGServer).

---

## 6. Integración con Agentes de IA mediante MCP

`jdbcservice2` incluye un servidor **Model Context Protocol (MCP)** integrado sobre **Spring AI (`spring-ai-starter-mcp-server-webmvc`)** utilizando el transporte **Streamable HTTP** en el endpoint `/mcp`. Esto permite que agentes de IA (como Antigravity u otros clientes MCP compatibles) inspeccionen esquemas y ejecuten consultas SQL directamente sobre el motor.

### 6.1 Herramientas MCP Expuestas (`JdbcMcpToolsService`)

| Herramienta | Parámetros | Descripción |
| :--- | :--- | :--- |
| `execute_sql` | `sql` (requerido), `username` (opcional) | Ejecuta una o más sentencias SQL (`SELECT`, `INSERT`, `UPDATE`, `DELETE`, `CREATE`, etc.) vía `EnginePort.executeStatements(...)` y retorna el resultado en JSON. Si no se indica `username`, usa `default.credentials.username` (`admin`). |
| `list_schemas` | *(ninguno)* | Lista todos los esquemas registrados en `EnginePort.getAllSchemas()` junto con sus tablas. |
| `describe_table` | `schemaName` (requerido), `tableName` (requerido) | Retorna los nombres de columnas, tipos SQL y nulabilidad de la tabla indicada. |

### 6.2 Configuración en `application.properties`

El servidor MCP viene habilitado por defecto en `src/main/resources/application.properties` y puede controlarse mediante la variable de entorno `MCP_ENABLED`:

```properties
spring.ai.mcp.server.enabled=${MCP_ENABLED:true}
spring.ai.mcp.server.name=jdbcservice2
spring.ai.mcp.server.version=0.0.1
spring.ai.mcp.server.type=SYNC
spring.ai.mcp.server.protocol=STREAMABLE
spring.ai.mcp.server.streamable-http.mcp-endpoint=/mcp
spring.ai.mcp.server.streamable-http.keep-alive-interval=30s
spring.ai.mcp.server.request-timeout=60s
```

### 6.3 Cómo Conectar con Antigravity

1. **Levanta el motor de base de datos** (asegurándote de usar JDK 21 o superior):
   ```powershell
   .\mvnw.cmd spring-boot:run
   ```
   *(El servidor quedará escuchando por defecto en `http://localhost:8080/mcp`).*

2. **Registra el servidor MCP** en tu archivo global `~/.gemini/config/mcp_config.json` (en Windows: `%USERPROFILE%\.gemini\config\mcp_config.json`):
   ```json
   {
     "mcpServers": {
       "jdbcservice2": {
         "url": "http://localhost:8080/mcp"
       }
     }
   }
   ```

3. **Verifica la conexión** en la interfaz de Antigravity desde **Additional Options (...) > MCP Servers**: debería aparecer `jdbcservice2` activo con las herramientas `execute_sql`, `list_schemas` y `describe_table`.
