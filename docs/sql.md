# Referencia SQL y Funcionamiento Interno

Todas las sentencias pasan por el evaluador de reglas Drools (`wal-evaluator`), verifican privilegios en `ProfileService` y, salvo `SELECT`, se registran en el WAL antes de aplicarse en `query-evaluator`.

## Consultas (`SELECT` y Hints)

| Sentencia / Hint | Funcionamiento Interno |
| :--- | :--- |
| `SELECT ... FROM ... [WHERE ...]` | Se ejecuta directamente vía `QueryService.resolve(...)` sin escribir en WAL. Reescribe el SQL inyectando `MPP_PARTITION = '<node>'` en cada tabla/JOIN, consulta en paralelo los nodos del clúster y fusiona filas y metadatos. |
| `SELECT ... WITH(NO_MVCC)` | `WALQueryHandler.resolveWith` detecta `NO_MVCC`, desactiva el filtrado por versión activa (`MVCC_VALID_TO`) y devuelve todas las versiones históricas de los registros. |
| `SELECT ... WITH(NODE <clusterID>)` | Dirige la ejecución únicamente al nodo especificado en lugar de hacer broadcast a `all`. |
| `DESCRIBE SELECT ...` | `WALQueryHandler.resolveDescribe` marca `collectStatistics=true` para recolectar métricas/estadísticas de ejecución junto con la consulta. |

### Funciones Escalares Soportadas en `SELECT`
* `JSONPATH(jsonText, jsonPath)`: Evalúa expresiones Jayway JsonPath sobre texto JSON.
* `XPATH(xmlText, xPath)`: Evalúa expresiones XPath sobre documentos XML.
* `TO_DATE(input, pattern)` / `TO_TIMESTAMP(input, pattern)`: Convierte strings a días/milisegundos epoch compatibles con Calcite.
* `TO_CHAR_DATE(date, pattern)` / `TO_CHAR_TIMESTAMP(ts, pattern)`: Formatea fechas/timestamps a texto.
* `CURRENT_TIMESTAMP()`: Retorna el timestamp actual en milisegundos.

---

## DDL — Definición de Datos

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

## DML — Manipulación de Datos

| Sentencia | Funcionamiento Interno |
| :--- | :--- |
| `INSERT INTO [schema.]tabla [(cols)] VALUES (...)` | `InsertIntoStatement` valida privilegio `INSERT`, convierte tipos con `GenericConverter`, valida unicidad si la tabla tiene `UPI`, asigna columnas MVCC (`MVCC_ROW_ID`, `MVCC_VALID_FROM`, `MVCC_VALID_TO`, `MVCC_SOURCE`, `MPP_PARTITION`) y escribe vía `DataProvider.addAll(...)`, actualizando índices y autonuméricos. |
| `INSERT INTO [schema.]tabla [(cols)] SELECT ...` | `InsertSelectStatement` ejecuta primero la subconsulta `SELECT` sobre Calcite/clúster e inserta las filas resultantes en la tabla destino con sus metadatos MVCC. |
| `UPDATE [schema.]tabla SET col=val [WHERE ...]` | `UpdateStatement` valida privilegio `UPDATE`, localiza las filas coincidentes, valida que no haya colisión si se modifica una columna `UPI`, marca la versión anterior como cerrada/borrada (soft-delete MVCC) e inserta la nueva versión actualizada en el provider. |
| `DELETE FROM [schema.]tabla [WHERE ...]` | `DeleteStatement` valida privilegio `DELETE`, marca las filas coincidentes como eliminadas (`__DELETED__` / flag `0` en `BIN`) y actualiza el estado MVCC. |
| `CALL [schema.]procedimiento(arg1, ...)` | `CallStatement` resuelve si es un procedimiento interno (`BASE`) o un `CustomProcedure` del usuario, valida privilegio `EXECUTE`, mapea parámetros y retorna un `QueryResultIterator` (con rollback automático ante fallo en `CustomProcedure`). |

---

## DCL — Usuarios y Control de Acceso

| Sentencia | Funcionamiento Interno |
| :--- | :--- |
| `CREATE USER usuario IDENTIFIED BY 'pwd'` | `CreateUserStatement` -> `SessionService.createUser(...)` crea un nuevo `JdbcSchema` con su contraseña, lo registra en Calcite y le otorga privilegios base (`GRANT` al creador, `SELECT` sobre `BASE` y su propio esquema). |
| `DROP USER usuario` | `DropUserStatement` -> `SessionService.dropUser(...)` revoca privilegios del usuario y elimina su `JdbcSchema` de `EngineService`. |
| `GRANT <PRIVILEGIO> ON <ESQUEMA> TO <USUARIO>` | `GrantStatement` -> `ProfileService.addPrivilege(...)` asigna permisos (`SELECT`, `INSERT`, `UPDATE`, `DELETE`, `CREATE`, `ALTER`, `DROP`, `EXECUTE`, `GRANT`) sobre un esquema a un usuario. |
| `REVOKE <PRIVILEGIO> ON <ESQUEMA> FROM <USUARIO>` | `RevokeStatement` -> `ProfileService.removePrivilege(...)` revoca permisos previamente otorgados. |

---

## Catálogo del Sistema (`BASE.*`) y Procedimientos Internos

### Tablas Virtuales de Sistema (`BASE`)
Consultables con `SELECT * FROM BASE.<TABLA>`:
* `TABLES`, `COLUMNS`, `SCHEMAS`, `INDEXES`, `DATATYPES`, `PRIVILEGES`, `PROCEDURES`, `API_KEYS`, `SERVICES`, `SCHEDULED`, `STATISTICS`, `CATALOG`.

### Procedimientos Almacenados Internos (`CALL BASE.<SP>(...)`)
* **Mantenimiento y Almacenamiento**: `COMPACT` (compacta físicamente registros borrados en `BIN`/`COLUMNS`/`HASHMAP`), `DELETE`, `SHOW`, `DISK_USAGE`, `MEMORY_USAGE`.
* **Respaldo / Snapshots**: `SAVE_SNAPSHOT` (exporta esquemas a `.zip` con Kryo), `LOAD_SNAPSHOT` (restaura esquemas desde `.zip`, re-atacha providers y reconecta Calcite).
* **Configuración y Seguridad**: `GET_ENV`, `GET_PROP`, `CREATE_API_KEY`, `DELETE_API_KEY`.
* **Integraciones y Automatización**: `REGISTER_SERVICE` (registra datasources externos vía HikariCP), `SCHEDULE` / `UNSCHEDULE` (tareas cron en `SchedulerService`).
