# Referencia SQL del Motor (`jdbcservice2`)

Esta guía documenta **todas las sentencias SQL, variantes, hints, tipos de datos, funciones escalares, tablas del catálogo (`BASE.*`) y procedimientos almacenados internos** soportados por `jdbcservice2`, junto con ejemplos prácticos y el resultado o comportamiento exacto esperado en cada caso.

---

## Cómo Procesa las Sentencias el Motor

1. **Separación de sentencias**: `EngineService` divide el SQL por `;` (respetando comillas simples), **excepto** cuando la cadena original comienza exactamente con `CREATE PROCEDURE` o `REPLACE PROCEDURE` (sensible a mayúsculas y sin espacios iniciales), caso en el que se procesa como un único bloque.
2. **Preprocesamiento (`WALQueryHandler`)**: Antes de evaluar reglas, se detecta `DESCRIBE ` al inicio y hints `WITH(...)` al final de consultas `SELECT`.
3. **Evaluador Inicial (Drools `wal-evaluator`)**:
   * **`SELECT`**: Se ejecuta directamente mediante `QueryService.resolve(...)` sin escribir en el WAL.
   * **`EXECUTE`**: Valida privilegio `EXECUTE` y ejecuta el procedimiento directamente sin pasar por el WAL.
   * **DDL / DML / DCL / `CALL`**: Validan privilegios en `ProfileService`, se registran en el WAL (`WALBinOutputAdapter`), se replican por STOMP (`/topic/wal`) a los *followers* y se aplican en `query-evaluator`.
4. **Tipos de retorno**:
   * **`SELECT` / `CALL` con retorno**: Devuelven un `ResultSet` (o JSON array en REST) con metadatos de columnas y filas.
   * **`UPDATE` / `DELETE`**: Devuelven un `ResultSet` de 1 fila con la columna `AFFECTED_ROWS` (`INTEGER`).
   * **DDL / DCL / `INSERT`**: No devuelven `ResultSet` (`hasResultSet = false`); completan sin error (o lanzan excepción si falla validación, sintaxis o permisos).

---

## Tipos de Datos Soportados

Definidos en `EngineService.supportedDataTypes()` y convertidos por `GenericConverter`:

| Tipo SQL | `java.sql.Types` | Precisión | Tipo Java / Calcite | Formato Literal / Ejemplo |
| :--- | :--- | :--- | :--- | :--- |
| `VARCHAR` | `VARCHAR` | `255` | `String` | `'texto'` (admite `VARCHAR(N)`, se ignora la longitud declarada) |
| `INTEGER` | `INTEGER` | `10` | `Integer` | `42` |
| `DECIMAL` | `DECIMAL` | `18` | `Double` | `1250.75` |
| `BOOLEAN` | `BOOLEAN` | `0` | `Boolean` | `true` / `false` |
| `DATE` | `DATE` | `0` | `Integer` (días epoch UTC) / `java.sql.Date` | `DATE '2026-12-21'` o `CAST('2026-12-21' AS DATE)` |
| `TIMESTAMP` | `TIMESTAMP` | `0` | `Long` (ms epoch UTC) / `java.sql.Timestamp` | `'2026-12-21 10:30:00'` o `CAST('2026-12-21 10:30:00' AS TIMESTAMP)` |

### Columnas de Sistema Automáticas (MVCC y MPP)
Toda tabla creada con `CREATE TABLE` incorpora automáticamente 5 columnas internas e índices sobre `MVCC_ROW_ID` y `MVCC_SOURCE`:
* `MVCC_VALID_FROM` (`DECIMAL`): Timestamp (epoch ms) desde el cual la versión de la fila es válida.
* `MVCC_VALID_TO` (`DECIMAL`): Timestamp hasta el cual es válida (`Long.MAX_VALUE` si está activa).
* `MVCC_ROW_ID` (`VARCHAR`): Identificador único de fila (`MD5` Base64 URL-safe de `tabla|queryId`).
* `MVCC_SOURCE` (`VARCHAR`): `queryId` que originó la versión.
* `MPP_PARTITION` (`VARCHAR`): ID del nodo del clúster asignado a la fila.

---

## Consultas (`SELECT`, Hints y `DESCRIBE`)

> **Privilegio requerido**: `SELECT` sobre `<ESQUEMA>.<TABLA>` o `<ESQUEMA>`.

### 1. `SELECT` estándar
```sql
SELECT id, nombre, total
FROM VENTAS.CLIENTES
WHERE activo = true AND total >= 100.0
ORDER BY nombre ASC;
```
* **Comportamiento**:
  * En nodo único, follower, `direct=true` o consultas a `BASE.*`: reescribe el SQL inyectando `MPP_PARTITION = '<nodeId>'` en cada tabla/`JOIN` y ejecuta en Apache Calcite.
  * En el líder de un clúster multi-nodo (`direct=false`): ejecuta un escaneo distribuido recolectando particiones remotas vía `JDBCDriver` (`direct=true`), deduplicando por `MVCC_ROW_ID` y aplicando filtro MVCC activo (`MVCC_VALID_FROM <= snapshot < MVCC_VALID_TO`).
* **Resultado**: `ResultSet` con las columnas proyectadas y las filas vigentes.

### 2. `SELECT` con Hint `WITH(NO_MVCC)`
```sql
SELECT id, nombre, MVCC_VALID_FROM, MVCC_VALID_TO
FROM VENTAS.CLIENTES
WHERE id = 10
WITH(NO_MVCC);
```
* **Comportamiento**: Desactiva el filtro de vigencia MVCC (`withMvcc = false`). Devuelve todas las versiones físicas almacenadas (actuales e históricas modificadas/eliminadas antes de ejecutar `COMPACT`).
* **Resultado**: `ResultSet` incluyendo versiones cerradas o marcadas como borradas.

### 3. `SELECT` con Hint `WITH(NODE <clusterID>)`
```sql
SELECT id, nombre
FROM VENTAS.CLIENTES
WITH(NODE dev2);
```
* **Comportamiento**: Enruta la consulta exclusivamente al nodo indicado (`dev2`) sin hacer *broadcast* al resto del clúster.
* **Resultado**: `ResultSet` con los registros residentes en ese nodo.

### 4. Combinación de Hints `WITH(NO_MVCC, NODE <clusterID>)`
```sql
SELECT id, MVCC_SOURCE
FROM VENTAS.CLIENTES
WITH(NO_MVCC, NODE dev1);
```
* **Comportamiento**: Consulta únicamente al nodo `dev1` y devuelve todas las versiones físicas sin filtrar por MVCC.

### 5. `DESCRIBE SELECT ...`
```sql
DESCRIBE SELECT COUNT(*) AS total FROM VENTAS.CLIENTES;
```
* **Comportamiento**: Activa `collectStatistics = true`, ejecuta la consulta normalmente y registra métricas de tiempo (`ELAPSED_NS`) y memoria (`MEMORY_B`) en la tabla virtual `BASE.STATISTICS`.
* **Resultado**: El mismo `ResultSet` del `SELECT`, más el registro de telemetría en `BASE.STATISTICS`.
* **Nota**: `DESCRIBE` debe estar al inicio sin espacios previos (`query.substring(9)`).

> **Limitaciones de `SELECT`**:
> * El hint `WITH(...)` debe ubicarse al final de la consulta.
> * La reescritura distribuida (`PlainSelect`) está pensada para consultas `SELECT` simples y con `JOIN`; consultas con `UNION` o CTEs (`WITH ... AS`) pueden fallar en el reescritor MPP.

---

## Funciones Escalares (para `SELECT` y expresiones)

Registradas en `BaseSchema` para uso dentro de consultas Calcite:

| Función | Firma | Ejemplo SQL | Resultado Esperado |
| :--- | :--- | :--- | :--- |
| `CURRENT_TMSTMP` | `CURRENT_TMSTMP()` | `SELECT CURRENT_TMSTMP() AS ahora` | `Long` con epoch en milisegundos UTC actuales (ej. `1797868800000`). |
| `JSONPATH` | `JSONPATH(jsonText, jsonPath)` | `SELECT JSONPATH('{"user":{"id":7}}', '$.user.id')` | `7` (evalúa Jayway JsonPath; retorna `NULL` si algún argumento es nulo o vacío). |
| `XPATH` | `XPATH(xmlText, xPath)` | `SELECT XPATH('<root><id>7</id></root>', '/root/id/text()')` | `'7'` (evalúa XPath estándar; retorna `NULL` si falla o es nulo). |
| `TO_DATE` | `TO_DATE(input, pattern)` | `SELECT TO_DATE('2026-12-21', 'yyyy-MM-dd')` | `Integer` con días epoch desde `1970-01-01` compatible con `DATE` de Calcite. |
| `TO_TIMESTAMP` | `TO_TIMESTAMP(input, pattern)` | `SELECT TO_TIMESTAMP('2026-12-21 14:30:00', 'yyyy-MM-dd HH:mm:ss')` | `Long` con milisegundos epoch UTC compatible con `TIMESTAMP` de Calcite. |
| `TO_CHAR` | `TO_CHAR(date \| ts, pattern)` | `SELECT TO_CHAR(fecha_ts, 'dd/MM/yyyy HH:mm')` | `String` formateado según `DateTimeFormatter` (o `NULL` si el valor es nulo). |

---

## DDL — Definición de Datos

### 1. `CREATE TABLE`
> **Privilegio requerido**: `CREATE` sobre `<ESQUEMA>`.

#### Variante básica (motor `BIN` por defecto)
```sql
CREATE TABLE VENTAS.CLIENTES (
    id INTEGER AUTO_INCREMENT,
    rut VARCHAR(20),
    nombre VARCHAR(100),
    saldo DECIMAL,
    activo BOOLEAN,
    creado DATE
);
```
* **Comportamiento**: Crea la tabla `CLIENTES` en el esquema `VENTAS` usando persistencia binaria en disco (`BIN`), inicializa el contador `AUTO_INCREMENT` en `0` e incorpora las 5 columnas MVCC/MPP.

#### Variante con Índice Primario (`PI=` o `UPI=`) y Motor de Almacenamiento (`type=`)
```sql
-- Índice primario único (UPI) + motor columnar en memoria
CREATE TABLE VENTAS.PRODUCTOS (
    sku VARCHAR(30),
    nombre VARCHAR(100),
    precio DECIMAL
) UPI='sku' type='COLUMNS';

-- Índice primario no único (PI) + motor HashMap en memoria
CREATE TABLE VENTAS.LOGS (
    id INTEGER IDENTITY,
    evento VARCHAR(255),
    fecha TIMESTAMP
) PI='evento' type='HASHMAP';
```
* **Opciones soportadas**:
  * `type='BIN'` *(por defecto)*: Persistencia binaria Kryo en disco (`bin-<TABLA>.data`) con *soft-delete* y soporte de `rollback()`/`compact()`.
  * `type='COLUMNS'`: Almacenamiento columnar en memoria (`ColumnarDataProvider`) con índices `ClusteredColumnIndexLazy`.
  * `type='HASHMAP'`: Lista de mapas en memoria (`HashMapDataProvider`) con índices `BPlusTree`.
  * `PI='col'`: Crea un índice secundario/primario no único llamado `PI` sobre `col`.
  * `UPI='col'`: Crea un índice único llamado `UPI`. **Valida no-nulidad y unicidad** en `INSERT`/`UPDATE` y además se usa como clave de enrutamiento para `MPP_PARTITION`.
  * `AUTO_INCREMENT` o `IDENTITY`: En columnas `INTEGER`, genera valores secuenciales automáticos al insertar.
* **Errores esperados**:
  * Tabla existente: `IllegalArgumentException("table already exists!")`.
  * `PI` y `UPI` juntos: `IllegalArgumentException("Cannot specify both PI and UPI on the same table.")`.
  * Columna de `PI`/`UPI` inexistente: `IllegalArgumentException("PI/UPI column does not exist: ...")`.

---

### 2. `ALTER TABLE`
> **Privilegio requerido**: `ALTER` sobre `<ESQUEMA>`.

#### Agregar columna
```sql
ALTER TABLE VENTAS.CLIENTES ADD COLUMN email VARCHAR(120);
-- También sin la palabra COLUMN:
ALTER TABLE VENTAS.CLIENTES ADD telefono VARCHAR(30);
```
* **Comportamiento**: Valida que el tipo sea soportado, limpia la caché de la tabla, agrega la columna al esquema y asigna `null` a esa columna en las filas existentes. Lanza `IllegalArgumentException` si la columna ya existe.

#### Eliminar columna
```sql
ALTER TABLE VENTAS.CLIENTES DROP COLUMN telefono;
```
* **Comportamiento**: Limpia la caché, elimina la columna de la definición de la tabla y la remueve de las filas existentes en memoria/provider.
* **Nota**: Operaciones como `MODIFY` o `RENAME` no están implementadas (solo se limpia la caché).

---

### 3. `DROP TABLE`
> **Privilegio requerido**: `DROP` sobre `<ESQUEMA>`.

```sql
DROP TABLE VENTAS.LOGS;
```
* **Comportamiento**: Remueve la tabla del esquema, invoca `unattach()` para cerrar el `DataProvider` asociado y actualiza `lastReadOffset`. No lanza error si la tabla no existe.

---

### 4. `CREATE VIEW` y `DROP VIEW`
> **Privilegio requerido**: `CREATE` / `DROP` sobre `<ESQUEMA>`.

```sql
-- Requiere haber registrado previamente el datasource con CALL BASE.REGISTER_SERVICE(...)
CREATE VIEW VENTAS.V_CLIENTES_EXT AS
SELECT id, nombre FROM clientes_mysql
WITH('MI_MYSQL');

DROP VIEW VENTAS.V_CLIENTES_EXT;
```
* **Comportamiento**:
  * `CREATE VIEW` exige la cláusula final `WITH('<nombre_datasource>')` correspondiente a un servicio registrado en `ExternalService`. Crea una `ExternalView` consultable vía `SELECT * FROM VENTAS.V_CLIENTES_EXT`.
  * `DROP VIEW` elimina la vista del mapa de tablas del esquema.

---

### 5. `CREATE INDEX` y `DROP INDEX`
> **Privilegio requerido**: `CREATE` / `DROP` sobre `<ESQUEMA>`.

```sql
CREATE INDEX IDX_CLIENTES_RUT ON VENTAS.CLIENTES (rut);

DROP INDEX IDX_CLIENTES_RUT ON VENTAS.CLIENTES;
```
* **Comportamiento**:
  * `CREATE INDEX` crea un índice de columna única (`BPlusTree` en `BIN`/`HASHMAP` o `ClusteredColumnIndexLazy` en `COLUMNS`), lo puebla con los datos actuales y lo registra en `BASE.INDEXES`. Índices multi-columna lanzan `IllegalArgumentException("multi columns index not supported")`.
  * `DROP INDEX` requiere especificar `ON [schema.]tabla` y elimina el índice de la tabla. *(Nota: use exactamente el mismo nombre en mayúsculas con el que quedó registrado).*

---

### 6. `CREATE PROCEDURE`, `REPLACE PROCEDURE` y `DROP PROCEDURE`
> **Privilegio requerido**: `CREATE_PROCEDURE` / `DROP_PROCEDURE` sobre `<ESQUEMA>`.

```sql
CREATE PROCEDURE VENTAS.REGISTRAR_CLIENTE(p_rut VARCHAR, p_nombre VARCHAR)
BEGIN
    INSERT INTO VENTAS.CLIENTES (rut, nombre, activo) VALUES ('@p_rut', '@p_nombre', true);
    SELECT id, rut, nombre FROM VENTAS.CLIENTES WHERE rut = '@p_rut';
END
```
```sql
REPLACE PROCEDURE VENTAS.REGISTRAR_CLIENTE(p_rut VARCHAR, p_nombre VARCHAR)
BEGIN
    INSERT INTO VENTAS.CLIENTES (rut, nombre, activo) VALUES ('@p_rut', '@p_nombre', true);
END
```
```sql
DROP PROCEDURE VENTAS.REGISTRAR_CLIENTE;
```
* **Comportamiento**:
  * Sustituye las referencias `@parametro` dentro del bloque `BEGIN ... END` al ejecutarse.
  * Si la última sentencia del cuerpo es un `SELECT`, el procedimiento retorna su `ResultSet`.
  * Ante un fallo durante la ejecución de un `CustomProcedure`, se ejecuta *rollback* automático del snapshot.
* **Regla crítica**: Para evitar que `EngineService` divida el cuerpo por `;`, la sentencia debe iniciar exactamente con `CREATE PROCEDURE` o `REPLACE PROCEDURE` en mayúsculas y sin espacios iniciales.

---

### 7. `CREATE TRIGGER`
> **Privilegio requerido**: `CREATE` sobre `<ESQUEMA>`.

```sql
CREATE TRIGGER TRG_AUDIT_CLIENTE
AFTER INSERT ON VENTAS.CLIENTES
EXECUTE PROCEDURE VENTAS.AUDITAR(ROW.rut, ROW.nombre);
```
* **Comportamiento**:
  * Soporta eventos `INSERT`, `UPDATE` y `DELETE` (la sintaxis acepta `AFTER` o `BEFORE`, aunque internamente se dispara tras aplicar la mutación).
  * Resuelve parámetros `ROW.<COLUMNA>` con los valores de la fila afectada y encola de forma asíncrona la llamada `CALL <procedimiento>(...)` mediante `TriggersEventListener`.
  * Si el trigger ya existe en la tabla, lanza `IllegalArgumentException("trigger already exists")`.

---

### 8. `COMMENT ON`
> **Privilegio requerido**: `DESCRIBE` sobre `<ESQUEMA>`.

```sql
COMMENT ON TABLE VENTAS.CLIENTES IS 'Tabla maestra de clientes';
COMMENT ON COLUMN VENTAS.CLIENTES.rut IS 'Rol Único Tributario';
```
* **Comportamiento**: Asocia comentarios descriptivos (soporta escape de comillas simples con `''`), visibles luego en `BASE.TABLES` (`TABLE_COMMENT`) y `BASE.COLUMNS` (`COLUMN_COMMENT`).

---

## DML — Manipulación de Datos

### 1. `INSERT INTO ... VALUES (...)`
> **Privilegio requerido**: `INSERT` sobre `<ESQUEMA>`.

```sql
-- Inserción básica
INSERT INTO VENTAS.CLIENTES (rut, nombre, saldo, activo, creado)
VALUES ('12345678-9', 'Ana Pérez', 500.50, true, CAST('2026-12-21' AS DATE));

-- Con función escalar y CAST a TIMESTAMP
INSERT INTO VENTAS.LOGS (evento, fecha)
VALUES ('LOGIN', CAST('2026-12-21 12:00:00' AS TIMESTAMP));
```
* **Comportamiento**:
  * La lista de columnas `(col1, col2, ...)` es obligatoria.
  * Columnas `AUTO_INCREMENT`/`IDENTITY` se generan automáticamente (`+1`) incluso si se pasa un valor en `VALUES`.
  * Si la tabla tiene `UPI`, valida que el valor no sea `NULL` ni exista en otra fila activa (`MVCC_VALID_TO = Long.MAX_VALUE`).
  * Calcula `MPP_PARTITION` (por `UPI` si existe, o por `MVCC_ROW_ID`) y solo persiste localmente en los nodos dueños de esa partición.
  * Dispara triggers `INSERT` si existen.
* **Notas importantes**:
  * Actualmente `INSERT INTO ... VALUES (...), (...)` solo procesa la **primera tupla** de `VALUES`.
  * Si el texto de la consulta contiene la palabra `SELECT` (incluso dentro de un literal), Drools la enrutará a `InsertSelectStatement`.

---

### 2. `INSERT INTO ... SELECT ...`
> **Privilegio requerido**: `INSERT` sobre la tabla destino y `SELECT` sobre el origen.

```sql
INSERT INTO VENTAS.CLIENTES_HISTORICO
SELECT id, rut, nombre, saldo, activo, creado
FROM VENTAS.CLIENTES
WHERE activo = false;
```
* **Comportamiento**: Ejecuta primero la subconsulta `SELECT` en el clúster e inserta en lote todas las filas resultantes con nuevos metadatos MVCC, `AUTO_INCREMENT` y validación `UPI`.
* **Nota**: Los alias/nombres de columna devueltos por el `SELECT` deben coincidir con los nombres de columna de la tabla destino.

---

### 3. `UPDATE`
> **Privilegio requerido**: `UPDATE` sobre `<ESQUEMA>`.

```sql
-- Con condición WHERE (operadores: =, <>, !=, <, <=, >, >=, LIKE, ILIKE, IN, AND, OR)
UPDATE VENTAS.CLIENTES
SET saldo = 750.0, activo = true
WHERE rut = '12345678-9' AND activo = false;

-- Con subconsulta IN
UPDATE VENTAS.CLIENTES
SET activo = false
WHERE id IN (SELECT id_cliente FROM VENTAS.MOROSOS);
```
* **Comportamiento**:
  * Valida unicidad si se actualiza una columna `UPI`.
  * En MVCC, cierra la versión anterior (`MVCC_VALID_TO = now`) e inserta una nueva versión con los valores actualizados (`MVCC_VALID_FROM = now`, `MVCC_VALID_TO = Long.MAX_VALUE`).
  * Dispara triggers `UPDATE`.
* **Resultado**: `ResultSet` de 1 fila con columna `AFFECTED_ROWS` (`INTEGER`). *(Nota: un `UPDATE` sin cláusula `WHERE` actualiza todas las filas pero devuelve `AFFECTED_ROWS = 0`).*

---

### 4. `DELETE`
> **Privilegio requerido**: `DELETE` sobre `<ESQUEMA>`.

```sql
DELETE FROM VENTAS.CLIENTES
WHERE activo = false AND saldo <= 0;
```
* **Comportamiento**: Realiza borrado lógico MVCC (marca `MVCC_VALID_TO = now` y flag de borrado en el provider), actualiza índices y dispara triggers `DELETE`. Los registros siguen siendo visibles con `WITH(NO_MVCC)` hasta ejecutar `CALL BASE.COMPACT(...)`.
* **Resultado**: `ResultSet` de 1 fila con columna `AFFECTED_ROWS` (`INTEGER`). *(Nota: un `DELETE` sin `WHERE` elimina todas las filas pero devuelve `AFFECTED_ROWS = 0`).*

---

### 5. `CALL` y `EXECUTE`
> **Privilegio requerido**: `EXECUTE` sobre `<ESQUEMA>`.

```sql
-- Replicado vía WAL (recomendado para procedimientos con mutaciones o estado compartido)
CALL VENTAS.REGISTRAR_CLIENTE('11111111-1', 'Carlos Gómez');

-- Ejecución directa sin WAL (útil para consultas/diagnósticos locales)
EXECUTE BASE.DISK_USAGE();
```
* **Comportamiento**:
  * `CALL` pasa por `engineService.commit(...)` (WAL + replicación STOMP en clúster).
  * `EXECUTE` invoca `callStatement.execute(...)` directamente sin escribir en el WAL.
  * Siempre requieren paréntesis `(...)` al final, incluso sin argumentos.
* **Resultado**: Si el procedimiento retorna datos, devuelve su `ResultSet`; en caso contrario completa sin `ResultSet`.

---

## DCL — Usuarios y Control de Acceso

### 1. `CREATE USER` y `DROP USER`
> **Privilegio requerido**: `MAKE` sobre `BASE`.

```sql
CREATE USER ANALISTA IDENTIFIED BY 'ClaveSegura123';

DROP USER ANALISTA;
```
* **Comportamiento**:
  * `CREATE USER` crea el esquema `ANALISTA`, registra su contraseña, le otorga `SELECT` sobre `BASE` y sobre su propio esquema, y da `GRANT` al creador. **Importante**: `IDENTIFIED BY` debe escribirse en mayúsculas.
  * `DROP USER` revoca privilegios y elimina el esquema del usuario.

---

### 2. `GRANT` y `REVOKE`
```sql
GRANT SELECT, INSERT, UPDATE ON VENTAS TO ANALISTA;
GRANT EXECUTE ON BASE TO ANALISTA;

REVOKE UPDATE ON VENTAS FROM ANALISTA;
```
* **Privilegios utilizados por el motor**:
  * **Datos y objetos**: `SELECT`, `INSERT`, `UPDATE`, `DELETE`, `CREATE`, `ALTER`, `DROP`, `EXECUTE`, `CREATE_PROCEDURE`, `DROP_PROCEDURE`, `DESCRIBE`.
  * **Administración (`BASE`)**: `MAKE` (usuarios), `REGISTER` (datasources), `SCHEDULE` (cron), `COMPACT` (compactación), `CREATE_API_KEY` (API keys), `GRANT`, `REVOKE`.

---

## Catálogo del Sistema (`BASE.*`)

Todas las tablas virtuales de `BASE` son de solo lectura y se consultan con `SELECT`:

```sql
SELECT TABLE_SCHEM, TABLE_NAME, TABLE_TYPE, TABLE_COMMENT
FROM BASE.TABLES
WHERE TABLE_SCHEM = 'VENTAS';
```

| Tabla | Columnas y Tipos |
| :--- | :--- |
| `BASE.TABLES` | `TABLE_SCHEM` (`VARCHAR`), `TABLE_NAME` (`VARCHAR`), `TABLE_TYPE` (`VARCHAR`), `TABLE_LINK` (`VARCHAR`), `TABLE_COMMENT` (`VARCHAR`), `MPP_PARTITION` (`VARCHAR`) |
| `BASE.COLUMNS` | `TABLE_NAME` (`VARCHAR`), `COLUMN_TYPE` (`VARCHAR`), `COLUMN_NAME` (`VARCHAR`), `TYPE_NAME` (`VARCHAR`), `SIZE` (`INTEGER`), `IS_NULLABLE` (`BOOLEAN`), `COLUMN_COMMENT` (`VARCHAR`), `MPP_PARTITION` (`VARCHAR`) |
| `BASE.SCHEMAS` | `TABLE_SCHEM` (`VARCHAR`), `TABLE_CAT` (`VARCHAR`), `SCHEM_LAST_OFFSET` (`VARCHAR`), `MPP_PARTITION` (`VARCHAR`) |
| `BASE.INDEXES` | `TABLE_CAT`, `TABLE_SCHEM`, `TABLE_NAME`, `NON_UNIQUE`, `INDEX_QUALIFIER`, `INDEX_NAME`, `TYPE`, `ORDINAL_POSITION`, `COLUMN_NAME`, `ASC_OR_DESC`, `FILTER_CONDITION`, `MPP_PARTITION` (`VARCHAR`); `CARDINALITY`, `PAGES` (`INTEGER`) |
| `BASE.DATATYPES` | `TYPE_NAME` (`VARCHAR`), `DATA_TYPE` (`INTEGER`), `PRECISION` (`INTEGER`), `MPP_PARTITION` (`VARCHAR`) |
| `BASE.PRIVILEGES` | `PRIVILEGE` (`VARCHAR`), `ON1` (`VARCHAR`), `TO1` (`VARCHAR`), `MPP_PARTITION` (`VARCHAR`) |
| `BASE.PROCEDURES` | `PROCEDURE_NAME` (`VARCHAR`), `PROCEDURE_TYPE` (`VARCHAR`), `TABLE_CAT` (`VARCHAR`), `TABLE_SCHEM` (`VARCHAR`), `MPP_PARTITION` (`VARCHAR`) |
| `BASE.API_KEYS` | `NAME` (`VARCHAR`), `API_KEY` (`VARCHAR`), `SCHEMA` (`VARCHAR`), `MPP_PARTITION` (`VARCHAR`) |
| `BASE.SERVICES` | `NAME` (`VARCHAR`), `URL` (`VARCHAR`), `USER` (`VARCHAR`), `MPP_PARTITION` (`VARCHAR`) |
| `BASE.SCHEDULED` | `NAME` (`VARCHAR`), `SQL` (`VARCHAR`), `CRON` (`VARCHAR`), `MPP_PARTITION` (`VARCHAR`) |
| `BASE.STATISTICS` | `QUERY_ID`, `CREATED_AT`, `TYPE`, `METHOD`, `MPP_PARTITION` (`VARCHAR`); `ELAPSED_NS`, `MEMORY_B` (`INTEGER`) |
| `BASE.CATALOG` | `MPP_PARTITION` (`VARCHAR`), `TABLE_CAT` (`VARCHAR`) |

---

## Procedimientos Almacenados Internos (`CALL BASE.<SP>(...)`)

| Procedimiento | Parámetros | Privilegio | Ejemplo y Resultado Esperado |
| :--- | :--- | :--- | :--- |
| `BASE.COMPACT` | `(SCHEMA, TABLENAME)` | `COMPACT` en `BASE` | `CALL BASE.COMPACT('VENTAS', 'CLIENTES');`<br>Compacta físicamente filas borradas (`BIN`/`COLUMNS`/`HASHMAP`) y reconstruye índices.<br>**Retorna**: `OUTPUT_CODE = 'OK'`. |
| `BASE.SAVE_SNAPSHOT` | `(SNAPSHOT_FILE)` | Ninguno | `CALL BASE.SAVE_SNAPSHOT('/backups/snap1.zip');`<br>Exporta todos los esquemas serializados con Kryo a un ZIP.<br>**Retorna**: `OUTPUT_CODE = 'OK'`, `SNAPSHOT_FILE`, total de esquemas (`INTEGER`). |
| `BASE.LOAD_SNAPSHOT` | `(SNAPSHOT_FILE)` | Ninguno | `CALL BASE.LOAD_SNAPSHOT('/backups/snap1.zip');`<br>Restaura esquemas desde el ZIP, re-atacha providers y sincroniza el offset del WAL.<br>**Retorna**: `OUTPUT_CODE = 'OK'`. |
| `BASE.DISK_USAGE` | `()` | Ninguno | `CALL BASE.DISK_USAGE();`<br>**Retorna**: `USED_DISK_GB`, `FREE_DISK_GB`, `TOTAL_DISK_GB`, `USABLE_DISK_GB` (`INTEGER`). |
| `BASE.MEMORY_USAGE` | `()` | Ninguno | `CALL BASE.MEMORY_USAGE();`<br>**Retorna**: `USED_MEMORY_MB`, `FREE_MEMORY_MB`, `TOTAL_MEMORY_MB`, `MAX_MEMORY_MB` (`VARCHAR`). |
| `BASE.GET_ENV` | `(ENVNAME)` | Ninguno | `CALL BASE.GET_ENV('JAVA_HOME');`<br>**Retorna**: columna `ENVNAME` (`VARCHAR`) con el valor de la variable de entorno (o `''`). |
| `BASE.GET_PROP` | `(PROPNAME)` | Ninguno | `CALL BASE.GET_PROP('server.port');`<br>**Retorna**: columna `PROPNAME` (`VARCHAR`) con el valor de `application.properties`. |
| `BASE.CREATE_API_KEY` | `(NAME, SCHEMA)` | `CREATE_API_KEY` en `BASE` | `CALL BASE.CREATE_API_KEY('app_web', 'VENTAS');`<br>Genera una API Key para acceso REST (`/jdbc/execute`), visible en `BASE.API_KEYS`.<br>**Retorna**: `OUTPUT_CODE = 'OK'`. |
| `BASE.DELETE_API_KEY` | `(NAME)` | `CREATE_API_KEY` en `BASE` | `CALL BASE.DELETE_API_KEY('app_web');`<br>Elimina la API Key indicada.<br>**Retorna**: `OUTPUT_CODE = 'OK'`. |
| `BASE.REGISTER_SERVICE` | `(NAME, URL, USERNAME, PASSWORD)` | `REGISTER` en `BASE` | `CALL BASE.REGISTER_SERVICE('MI_MYSQL', 'jdbc:mysql://localhost:3306/db', 'root', 'pwd');`<br>Registra un datasource externo vía HikariCP para usar en `CREATE VIEW ... WITH('MI_MYSQL')`.<br>**Retorna**: `OUTPUT_CODE = 'OK'`. |
| `BASE.SCHEDULE` | `(NAME, CRONSTR, SQLSTR)` | `SCHEDULE` en `BASE` | `CALL BASE.SCHEDULE('compact_nocturno', '0 0 2 * * *', 'CALL BASE.COMPACT(''VENTAS'', ''CLIENTES'')');`<br>Programa una tarea cron en `SchedulerService` (visible en `BASE.SCHEDULED`).<br>**Retorna**: `OUTPUT_CODE = 'OK'`. |
| `BASE.UNSCHEDULE` | `(NAME)` | `SCHEDULE` en `BASE` | `CALL BASE.UNSCHEDULE('compact_nocturno');`<br>Cancela la tarea programada.<br>**Retorna**: `OUTPUT_CODE = 'OK'`. |
| `BASE.SHOW_PROCEDURE` | `(OWNER, PROCEDURENAME)` | `DESCRIBE` en `<OWNER>` | `CALL BASE.SHOW_PROCEDURE('VENTAS', 'REGISTRAR_CLIENTE');`<br>**Retorna**: columna `DESCRIBE` (`VARCHAR`) con la definición del procedimiento. |
| `BASE.DELETE_PROCEDURE` | `(OWNER, PROCEDURENAME)` | `DROP_PROCEDURE` en `<OWNER>` | `CALL BASE.DELETE_PROCEDURE('VENTAS', 'REGISTRAR_CLIENTE');`<br>Elimina el procedimiento del esquema.<br>**Retorna**: `OUTPUT_CODE = 'OK'`. |
