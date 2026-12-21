# Arquitectura y Funcionamiento

## Stack Tecnológico
* **Framework**: Spring Boot `3.5.4` (`web`, `websocket`, `actuator`, `aop`) + `springdoc-openapi` `2.8.6` (Swagger UI / OpenAPI 3)
* **Motor Relacional**: Apache Calcite `1.38.0`
* **Motor de Reglas**: Drools / KIE `9.44.0.Final`
* **SQL Parser**: JSQLParser `5.1`
* **Serialización**: Kryo5 `5.6.2` y `org.json` `20250517`
* **Clúster y Coordinación**: Hazelcast `5.5` (`hazelcast`, `hazelcast-spring`)
* **Conexiones Externas**: HikariCP, MySQL Connector/J, SQLite JDBC
* **Testing & Cobertura**: JUnit 5, Mockito, JaCoCo `0.8.12`, Maven Surefire & Failsafe

## Arquitectura Hexagonal
El código fuente en `src/main/java/cl/telemodem/jdbcservice2` se organiza en:
* **`application/`**: Puertos de entrada (`EnginePort`, `ClusterPort`, `SessionPort`) y salida (`WALOutputPort`, `DataProviderOutputPort`, `PublisherOutputPort`, `ClusterOutputPort`, `BackgroundOutputPort`, `ResponseOutputPort`).
* **`domain/`**:
  * `services/`: `EngineService`, `QueryService`, `ClusterService`, `SessionService`, `ProfileService`, `ExternalService`, `MetadataService`, `ProceduresService`, `SchedulerService`.
  * `statements/`: 20 manejadores DDL/DML/DCL.
  * `types/`: `SaveableMutableTable`, `MutableTable`, `ReadTable`, `CustomTable`, `ExternalView`, `ProcedureExecutor`.
  * `index/`: `BPlusTree` y `ClusteredColumnIndexLazy`.
  * `catalog/`: 12 tablas virtuales del esquema `BASE` (expuestas también bajo el alias `INFORMATION_SCHEMA`).
  * `procedures/`: 15 procedimientos almacenados internos (`sp/`) y 7 funciones escalares (`functions/`).
  * `mpp/`: `ClusterRouter`, `ConfigClusterRouter`.
* **`infraestructure/`**:
  * `confs/`: `OpenApiConfig`, `WebSocketConfig`, `HazelcastConfig`, etc.
  * `input/`: `JdbcWebSocketHandler` (`/ws/jdbc`), `JdbcEndpointController` (`/jdbc/execute`), `JdbcMcpToolsService` (`/mcp`), `WALStompController` (`/app/wal` -> `/topic/wal`), `TriggersEventListener`.
  * `output/`: Providers (`BinDataProvider`, `ColumnarDataProvider`, `HashMapDataProvider`), `WALBinOutputAdapter`, tareas (`WALConsumerTask`, `LeaderElectionTask`, `CatalogSnapshotTask`), `StompPublisher`, `CustomProcedure`.
  * `jdbc/`: Driver JDBC cliente completo (`JDBCDriver`, `JDBCConnection`, `JDBCStatement`, `JDBCPreparedStatement`, `JDBCCallableStatement`, `JDBCResultSet`, `JDBCDatabaseMetadata`, `JDBCResultSetMetaData`, `JDBCSocketClient`, `JDBCAuth`, `JDBCParser`) y soporte Hibernate 6+ (`hibernate/JdbcService2Dialect`, `hibernate/JdbcService2DialectResolver`).

## Flujo de Ejecución de Consultas
1. **Recepción**: El cliente se conecta por WebSocket (`/ws/jdbc?token=...&direct=...`) o vía REST (`POST /jdbc/execute` con `Authorization: Bearer <API_KEY>`).
2. **Enrutamiento de Líder**: Si el nodo receptor no es líder y `direct=false`, devuelve la URL del líder para que el driver redirija automáticamente.
3. **Evaluación Inicial (`wal-evaluator`)**: Drools clasifica la sentencia:
   * **`SELECT`**: Se delega a `QueryService.resolve(...)`, que reescribe la consulta inyectando `MPP_PARTITION = '<nodeId>'` por tabla/join y ejecuta en paralelo sobre los nodos del clúster (local vía Calcite o remoto vía `JDBCDriver` con `direct=true`).
   * **DDL / DML / DCL**: Se valida autorización con `ProfileService.isAbleTo(...)` y se registra en el WAL (`WALBinOutputAdapter`) con `snapshotId` y `queryId`.
4. **Replicación y Consumo (`query-evaluator`)**:
   * El líder publica el commit vía STOMP (`/topic/wal`) hacia los followers (que deduplican por `queryId` en `handleWalCommit`).
   * `WALConsumerTask` lee lotes del WAL en disco y dispara el grupo `query-evaluator` de Drools para aplicar la mutación en memoria/disco, resolviendo el `CompletableFuture` del cliente.

```mermaid
sequenceDiagram
    autonumber
    actor Cliente as Cliente / JDBCDriver
    participant Nodo as Nodo Receptor / Líder
    participant Drools as Drools (KIE)
    participant MPP as QueryService / Nodos MPP
    participant WAL as WAL (Disco) & WALConsumerTask
    participant Followers as Nodos Followers

    Cliente->>Nodo: SQL vía WS (/ws/jdbc) o REST (/jdbc/execute)

    alt Nodo no es líder y direct=false
        Nodo-->>Cliente: Devuelve URL del líder
        Cliente->>Nodo: Redirige consulta al líder
    end

    Nodo->>Drools: Evalúa sentencia (agenda-group "wal-evaluator")

    alt Sentencia SELECT
        Drools->>MPP: QueryService.resolve(queryDTO)
        Note over MPP: Reescribe SQL con MPP_PARTITION = '<nodeId>'
        par Ejecución local
            MPP->>MPP: Ejecuta en Apache Calcite
        and Ejecución remota
            MPP->>Followers: Consulta vía JDBCDriver (direct=true)
            Followers-->>MPP: Resultados parciales
        end
        MPP-->>Nodo: Resultado consolidado
        Nodo-->>Cliente: ResultSet / JSON
    else Sentencia DDL / DML / DCL
        Drools->>Drools: Valida permisos (ProfileService.isAbleTo)
        Drools->>WAL: Registra en WAL (snapshotId, queryId)
        par Replicación STOMP
            Nodo->>Followers: Publica commit en /topic/wal
            Followers->>Followers: Deduplica por queryId (handleWalCommit) y guarda en WAL
        and Consumo local
            WAL->>Drools: WALConsumerTask lee lote y dispara "query-evaluator"
            Drools->>Nodo: Aplica mutación en storage e índices
            WAL-->>Nodo: Completa CompletableFuture
        end
        Nodo-->>Cliente: Confirmación / Filas afectadas
    end
```

## Motores de Almacenamiento e Indexación
Cada tabla mutable puede definir su backend con `type='...'`:
* **`BIN`** (`BinDataProvider`): Persistencia binaria en disco (`bin-<TABLA>.data`) serializada con Kryo, soporta soft-delete (flag `0`/`1`), `compact()` y `rollback()`.
* **`COLUMNS`** (`ColumnarDataProvider`): Almacenamiento columnar en memoria (`Map<String, List<Object>>`) con columna `__DELETED__` y `compact()`.
* **`HASHMAP`** (`HashMapDataProvider`): Lista de filas en memoria (`List<Map<String, Object>>`) con soft-delete vía `__DELETED__` y `compact()`.

Sobre los registros se mantienen índices `BPlusTree` (para columnas `PI=...` y `CREATE INDEX`) y `ClusteredColumnIndexLazy`, además de soporte **MVCC** (`MVCC_ROW_ID`, `MVCC_VALID_FROM`, `MVCC_VALID_TO`, `MVCC_SOURCE`, `MPP_PARTITION`).

## Pruebas y Cobertura (JaCoCo)
* **Suite unitaria e integración single-node**: `.\mvnw.cmd test jacoco:report` (excluye `SQLMppTest` por defecto).
* **Suite MPP multi-nodo**: `.\mvnw.cmd verify -Pmpp` (empaqueta el JAR, levanta 3 nodos JVM con `dev1`, `dev2`, `dev3` y ejecuta `SQLMppTest` vía `maven-failsafe-plugin`).
* Reporte HTML generado en `target/site/jacoco/index.html` y CSV en `target/site/jacoco/jacoco.csv`.
