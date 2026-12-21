# Referencia SQL del Motor (`jdbcservice2`)

Esta guía documenta **todas las sentencias SQL, variantes, hints, tipos de datos, funciones escalares, tablas del catálogo (`BASE.*`) y procedimientos almacenados internos** soportados por `jdbcservice2`, con un **ejemplo concreto y el resultado/comportamiento esperado** para cada una.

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
SELECT id, nombre, saldo
FROM VENTAS.CLIENTES
WHERE activo = true AND saldo >= 100.0
ORDER BY nombre ASC;
```
* **Qué hace**:
  * En nodo único, follower, `direct=true` o consultas a `BASE.*`: reescribe el SQL inyectando `MPP_PARTITION = '<nodeId>'` en cada tabla/`JOIN` y ejecuta en Apache Calcite.
  * En el líder de un clúster multi-nodo (`direct=false`): ejecuta un escaneo distribuido recolectando particiones remotas vía `JDBCDriver` (`direct=true`), deduplicando por `MVCC_ROW_ID` y aplicando filtro MVCC activo (`MVCC_VALID_FROM <= snapshot < MVCC_VALID_TO`).
* **Resultado esperado**: `ResultSet` con las columnas `id`, `nombre`, `saldo` de las filas activas que cumplen la condición.

### 2. `SELECT ... WITH(NO_MVCC)`
```sql
SELECT id, nombre, MVCC_VALID_FROM, MVCC_VALID_TO
FROM VENTAS.CLIENTES
WHERE id = 10
WITH(NO_MVCC);
```
* **Qué hace**: Desactiva el filtro de vigencia MVCC (`withMvcc = false`).
* **Resultado esperado**: `ResultSet` con todas las versiones físicas almacenadas del registro `id = 10` (incluyendo versiones cerradas por `UPDATE` o eliminadas por `DELETE` antes de ejecutar `BASE.COMPACT`).

### 3. `SELECT ... WITH(NODE <clusterID>)`
```sql
SELECT id, nombre
FROM VENTAS.CLIENTES
WITH(NODE dev2);
```
* **Qué hace**: Enruta la consulta exclusivamente al nodo `dev2` sin hacer *broadcast* al resto del clúster.
* **Resultado esperado**: `ResultSet` únicamente con los registros cuya `MPP_PARTITION` reside en `dev2`.

### 4. `SELECT ... WITH(NO_MVCC, NODE <clusterID>)`
```sql
SELECT id, MVCC_SOURCE
FROM VENTAS.CLIENTES
WITH(NO_MVCC, NODE dev1);
```
* **Qué hace**: Combina ambos hints: consulta solo al nodo `dev1` y omite el filtro MVCC.
* **Resultado esperado**: `ResultSet` con todas las versiones físicas (activas e históricas) almacenadas en `dev1`.

### 5. `DESCRIBE SELECT ...`
```sql
DESCRIBE SELECT COUNT(*) AS total FROM VENTAS.CLIENTES;
```
* **Qué hace**: Activa `collectStatistics = true` (sin espacios antes de `DESCRIBE`), ejecuta la consulta normalmente y guarda métricas de tiempo (`ELAPSED_NS`) y memoria (`MEMORY_B`) en `BASE.STATISTICS`.
* **Resultado esperado**: Devuelve el `ResultSet` normal (`total = ...`) y deja un nuevo registro de telemetría consultable en `BASE.STATISTICS`.

> **Limitaciones de `SELECT`**:
> * El hint `WITH(...)` debe ubicarse al final de la consulta.
> * La reescritura distribuida (`PlainSelect`) está pensada para consultas `SELECT` simples y con `JOIN`; consultas con `UNION` o CTEs (`WITH ... AS`) pueden fallar en el reescritor MPP.

---

## Funciones Escalares (para `SELECT` y expresiones)

### 1. `CURRENT_TMSTMP()`
```sql
SELECT CURRENT_TMSTMP() AS ahora_ms;
```
* **Qué hace**: Obtiene el instante actual en UTC en milisegundos epoch.
* **Resultado esperado**: `ahora_ms = 1797868800000` (`Long`).

### 2. `JSONPATH(jsonText, jsonPath)`
```sql
SELECT JSONPATH('{"cliente":{"nombre":"Ana","nivel":2}}', '$.cliente.nombre') AS nombre_json;
```
* **Qué hace**: Evalúa una expresión Jayway JsonPath sobre un texto JSON. Retorna `NULL` si alguno de los argumentos es nulo o vacío.
* **Resultado esperado**: `nombre_json = 'Ana'`.

### 3. `XPATH(xmlText, xPath)`
```sql
SELECT XPATH('<pedido><id>901</id></pedido>', '/pedido/id/text()') AS id_xml;
```
* **Qué hace**: Evalúa una expresión XPath sobre un documento XML. Retorna `NULL` si alguno de los argumentos es nulo o si el XPath falla.
* **Resultado esperado**: `id_xml = '901'`.

### 4. `TO_DATE(input, pattern)`
```sql
SELECT TO_DATE('21/12/2026', 'dd/MM/yyyy') AS fecha_epoch_dias;
```
* **Qué hace**: Parsea el texto con `DateTimeFormatter.ofPattern(pattern)` y retorna los días transcurridos desde `1970-01-01` (formato `DATE` de Calcite).
* **Resultado esperado**: `fecha_epoch_dias = 20808` (`Integer`).

### 5. `TO_TIMESTAMP(input, pattern)`
```sql
SELECT TO_TIMESTAMP('2026-12-21 14:30:00', 'yyyy-MM-dd HH:mm:ss') AS ts_epoch_ms;
```
* **Qué hace**: Parsea el texto a `LocalDateTime` en UTC y retorna milisegundos epoch (formato `TIMESTAMP` de Calcite).
* **Resultado esperado**: `ts_epoch_ms = 1797863400000` (`Long`).

### 6. `TO_CHAR(date | timestamp, pattern)`
```sql
SELECT TO_CHAR(creado, 'dd-MM-yyyy') AS fecha_formateada FROM VENTAS.CLIENTES;
```
* **Qué hace**: Formatea una columna o valor `java.sql.Date` / `java.sql.Timestamp` a texto según el patrón `DateTimeFormatter`. Retorna `NULL` si el valor de entrada es nulo.
* **Resultado esperado**: `fecha_formateada = '21-12-2026'`.

---

## DDL — Definición de Datos

### 1. `CREATE TABLE`
> **Privilegio requerido**: `CREATE` sobre `<ESQUEMA>`.

#### Variante A: Tabla estándar (motor `BIN` por defecto) y columna `AUTO_INCREMENT`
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
* **Qué hace**: Crea la tabla `CLIENTES` en `VENTAS` respaldada en disco (`bin-CLIENTES.data` con Kryo), inicializa el contador `id` en `0` y agrega las 5 columnas internas MVCC/MPP.
* **Resultado esperado**: Sin `ResultSet`. La tabla aparece en `BASE.TABLES` con `TABLE_TYPE = 'TABLE'`.

#### Variante B: Con Índice Primario Único (`UPI=`) y motor columnar (`type='COLUMNS'`)
```sql
CREATE TABLE VENTAS.PRODUCTOS (
    sku VARCHAR(30),
    nombre VARCHAR(100),
    precio DECIMAL
) UPI='sku' type='COLUMNS';
```
* **Qué hace**: Crea la tabla en memoria en formato columnar (`ColumnarDataProvider`) con índice único `UPI` (`ClusteredColumnIndexLazy`) sobre `sku`. En cada `INSERT`/`UPDATE` validará que `sku` no sea `NULL` ni esté duplicado, y usará `sku` para calcular `MPP_PARTITION`.
* **Resultado esperado**: Sin `ResultSet`. En `BASE.INDEXES` queda registrado el índice `UPI` (`NON_UNIQUE = 'false'`).

#### Variante C: Con Índice Primario no único (`PI=`), `IDENTITY` y motor `HASHMAP`
```sql
CREATE TABLE VENTAS.LOGS (
    id INTEGER IDENTITY,
    evento VARCHAR(255),
    fecha TIMESTAMP
) PI='evento' type='HASHMAP';
```
* **Qué hace**: Crea la tabla en memoria como lista de mapas (`HashMapDataProvider`), con índice no único `PI` (`BPlusTree`) sobre `evento` y autoincremental en `id`.
* **Resultado esperado**: Sin `ResultSet`. Permite valores repetidos en `evento` y los indexa para búsquedas rápidas.

* **Errores esperados**:
  * Tabla ya existente -> `IllegalArgumentException("table already exists!")`.
  * `PI` y `UPI` juntos -> `IllegalArgumentException("Cannot specify both PI and UPI on the same table.")`.
  * Columna de `PI`/`UPI` inexistente -> `IllegalArgumentException("PI/UPI column does not exist: ...")`.

---

### 2. `ALTER TABLE`
> **Privilegio requerido**: `ALTER` sobre `<ESQUEMA>`.

#### Variante A: Agregar columna (`ADD [COLUMN]`)
```sql
ALTER TABLE VENTAS.CLIENTES ADD COLUMN email VARCHAR(120);
```
*(También válido sin la palabra `COLUMN`: `ALTER TABLE VENTAS.CLIENTES ADD telefono VARCHAR(30);`)*
* **Qué hace**: Limpia la caché de la tabla, agrega la columna `email` (`VARCHAR`) al esquema de la tabla y la inicializa en `NULL` en todas las filas ya existentes.
* **Resultado esperado**: Sin `ResultSet`. La nueva columna aparece en `BASE.COLUMNS`. Si ya existía, lanza `IllegalArgumentException`.

#### Variante B: Eliminar columna (`DROP [COLUMN]`)
```sql
ALTER TABLE VENTAS.CLIENTES DROP COLUMN email;
```
* **Qué hace**: Limpia la caché de la tabla, elimina la definición de `email` del esquema y borra esa clave de todas las filas almacenadas.
* **Resultado esperado**: Sin `ResultSet`. La columna desaparece de `BASE.COLUMNS` y de futuros `SELECT`. *(Nota: operaciones como `MODIFY` o `RENAME` no están implementadas).*

---

### 3. `DROP TABLE`
> **Privilegio requerido**: `DROP` sobre `<ESQUEMA>`.

```sql
DROP TABLE VENTAS.LOGS;
```
* **Qué hace**: Remueve la tabla del esquema `VENTAS`, llama a `unattach()` para cerrar el `DataProvider` asociado y actualiza `lastReadOffset`.
* **Resultado esperado**: Sin `ResultSet`. La tabla deja de existir en `BASE.TABLES`. Si la tabla no existe, no lanza error.

---

### 4. `CREATE VIEW` y `DROP VIEW`
> **Privilegio requerido**: `CREATE` / `DROP` sobre `<ESQUEMA>`.

#### Crear vista externa (`CREATE VIEW ... WITH('<datasource>')`)
```sql
CREATE VIEW VENTAS.V_CLIENTES_EXT AS
SELECT id, nombre FROM clientes_mysql
WITH('MI_MYSQL');
```
* **Qué hace**: Busca el datasource `MI_MYSQL` (registrado previamente con `CALL BASE.REGISTER_SERVICE(...)`) y crea una `ExternalView` en `VENTAS` que delega consultas al origen JDBC externo.
* **Resultado esperado**: Sin `ResultSet`. Al consultar `SELECT * FROM VENTAS.V_CLIENTES_EXT`, los datos se leen en vivo desde `MI_MYSQL`.

#### Eliminar vista (`DROP VIEW`)
```sql
DROP VIEW VENTAS.V_CLIENTES_EXT;
```
* **Qué hace**: Elimina la vista del mapa de tablas del esquema `VENTAS` y actualiza `lastReadOffset`.
* **Resultado esperado**: Sin `ResultSet`. La vista deja de aparecer en `BASE.TABLES`.

---

### 5. `CREATE INDEX` y `DROP INDEX`
> **Privilegio requerido**: `CREATE` / `DROP` sobre `<ESQUEMA>`.

#### Crear índice (`CREATE INDEX`)
```sql
CREATE INDEX IDX_CLIENTES_RUT ON VENTAS.CLIENTES (rut);
```
* **Qué hace**: Crea un índice de columna única (`BPlusTree` en `BIN`/`HASHMAP` o `ClusteredColumnIndexLazy` en `COLUMNS`) sobre `rut` y lo puebla con todas las filas actuales.
* **Resultado esperado**: Sin `ResultSet`. El índice queda visible en `BASE.INDEXES`. Si se indican múltiples columnas, lanza `IllegalArgumentException("multi columns index not supported")`.

#### Eliminar índice (`DROP INDEX`)
```sql
DROP INDEX IDX_CLIENTES_RUT ON VENTAS.CLIENTES;
```
* **Qué hace**: Remueve el índice `IDX_CLIENTES_RUT` de `VENTAS.CLIENTES` (requiere la cláusula `ON [schema.]tabla`).
* **Resultado esperado**: Sin `ResultSet`. El índice desaparece de `BASE.INDEXES`. *(Nota: escriba el nombre del índice en mayúsculas tal como quedó registrado).*

---

### 6. `CREATE PROCEDURE`, `REPLACE PROCEDURE` y `DROP PROCEDURE`
> **Privilegio requerido**: `CREATE_PROCEDURE` / `DROP_PROCEDURE` sobre `<ESQUEMA>`.

#### Crear procedimiento (`CREATE PROCEDURE`)
```sql
CREATE PROCEDURE VENTAS.REGISTRAR_CLIENTE(p_rut VARCHAR, p_nombre VARCHAR)
BEGIN
    INSERT INTO VENTAS.CLIENTES (rut, nombre, saldo, activo) VALUES ('@p_rut', '@p_nombre', 0.0, true);
    SELECT id, rut, nombre FROM VENTAS.CLIENTES WHERE rut = '@p_rut';
END
```
* **Qué hace**: Compila y registra un `CustomProcedure` en `VENTAS`. Al invocarse con `CALL`, reemplaza `@p_rut` y `@p_nombre` y ejecuta las sentencias en secuencia (con *rollback* automático si alguna falla).
* **Resultado esperado**: Sin `ResultSet` al crearlo. Al ejecutarlo con `CALL`, devolverá el `ResultSet` de la última sentencia `SELECT`.
* **Regla crítica**: Debe empezar exactamente con `CREATE PROCEDURE` en mayúsculas y sin espacios previos para que el motor no divida el cuerpo por `;`.

#### Reemplazar procedimiento (`REPLACE PROCEDURE`)
```sql
REPLACE PROCEDURE VENTAS.REGISTRAR_CLIENTE(p_rut VARCHAR, p_nombre VARCHAR)
BEGIN
    INSERT INTO VENTAS.CLIENTES (rut, nombre, saldo, activo) VALUES ('@p_rut', '@p_nombre', 100.0, true);
END
```
* **Qué hace**: Sobrescribe la definición existente de `VENTAS.REGISTRAR_CLIENTE`.
* **Resultado esperado**: Sin `ResultSet`. Las próximas invocaciones usarán el nuevo cuerpo.

#### Eliminar procedimiento (`DROP PROCEDURE`)
```sql
DROP PROCEDURE VENTAS.REGISTRAR_CLIENTE;
```
* **Qué hace**: Elimina el procedimiento `REGISTRAR_CLIENTE` del esquema `VENTAS`.
* **Resultado esperado**: Sin `ResultSet`. Deja de aparecer en `BASE.PROCEDURES`.

---

### 7. `CREATE TRIGGER`
> **Privilegio requerido**: `CREATE` sobre `<ESQUEMA>`.

```sql
CREATE TRIGGER TRG_AUDIT_CLIENTE
AFTER INSERT ON VENTAS.CLIENTES
EXECUTE PROCEDURE VENTAS.AUDITAR(ROW.rut, ROW.nombre);
```
* **Qué hace**: Registra un disparador para eventos `INSERT`, `UPDATE` o `DELETE` (acepta `AFTER` o `BEFORE`, ejecutándose siempre tras aplicar la mutación). Cuando ocurre el evento, resuelve `ROW.<COL>` con los datos de cada fila y encola asíncronamente `CALL VENTAS.AUDITAR(...)` en `TriggersEventListener`.
* **Resultado esperado**: Sin `ResultSet`. Si ya existe un trigger con el mismo nombre en la tabla, lanza `IllegalArgumentException("trigger already exists")`.

---

### 8. `COMMENT ON`
> **Privilegio requerido**: `DESCRIBE` sobre `<ESQUEMA>`.

#### Comentario en tabla (`COMMENT ON TABLE`)
```sql
COMMENT ON TABLE VENTAS.CLIENTES IS 'Tabla maestra de clientes';
```
* **Qué hace**: Guarda el comentario en los metadatos de la tabla `CLIENTES`.
* **Resultado esperado**: Sin `ResultSet`. El texto queda visible en la columna `TABLE_COMMENT` de `BASE.TABLES`.

#### Comentario en columna (`COMMENT ON COLUMN`)
```sql
COMMENT ON COLUMN VENTAS.CLIENTES.rut IS 'Rol Único Tributario del cliente';
```
* **Qué hace**: Guarda el comentario asociado a `CLIENTES.rut` en `schema.getColumnComments()` (soporta comillas simples escapadas como `''`).
* **Resultado esperado**: Sin `ResultSet`. El texto queda visible en `COLUMN_COMMENT` de `BASE.COLUMNS`.

---

## DML — Manipulación de Datos

### 1. `INSERT INTO ... VALUES (...)`
> **Privilegio requerido**: `INSERT` sobre `<ESQUEMA>`.

#### Variante A: Inserción estándar con tipos y `CAST`
```sql
INSERT INTO VENTAS.CLIENTES (rut, nombre, saldo, activo, creado)
VALUES ('12345678-9', 'Ana Pérez', 500.50, true, CAST('2026-12-21' AS DATE));
```
* **Qué hace**: Valida permisos, convierte tipos, genera automáticamente `id` (`AUTO_INCREMENT`), asigna `MVCC_ROW_ID`, `MVCC_VALID_FROM = now`, `MVCC_VALID_TO = Long.MAX_VALUE`, calcula `MPP_PARTITION`, persiste en el nodo dueño de la partición, actualiza índices y dispara triggers `INSERT`.
* **Resultado esperado**: Sin `ResultSet`. La fila queda inmediatamente consultable con `SELECT`.

#### Variante B: Inserción con expresión / función escalar y `TIMESTAMP`
```sql
INSERT INTO VENTAS.LOGS (evento, fecha)
VALUES ('LOGIN_OK', CAST('2026-12-21 12:00:00' AS TIMESTAMP));
```
* **Qué hace**: Evalúa expresiones/funciones o `CAST(... AS TIMESTAMP)` a epoch ms UTC, genera el `IDENTITY` y persiste la fila.
* **Resultado esperado**: Sin `ResultSet`. La fila se almacena con `fecha` convertida a milisegundos epoch UTC.

> **Notas importantes de `INSERT ... VALUES`**:
> * La lista de columnas `(col1, ...)` es obligatoria.
> * Si la tabla tiene `UPI`, rechaza `NULL` o valores duplicados respecto a filas activas.
> * Solo se procesa la **primera tupla** si se escriben múltiples tuplas `VALUES (...), (...)`.
> * Si el texto de la consulta contiene la palabra `SELECT` (incluso dentro de un literal), Drools la enrutará a `InsertSelectStatement`.

---

### 2. `INSERT INTO ... SELECT ...`
> **Privilegio requerido**: `INSERT` en destino y `SELECT` en origen.

```sql
INSERT INTO VENTAS.CLIENTES_HISTORICO
SELECT id, rut, nombre, saldo, activo, creado
FROM VENTAS.CLIENTES
WHERE activo = false;
```
* **Qué hace**: Ejecuta primero el `SELECT` sobre el clúster e inserta en lote todas las filas resultantes en `VENTAS.CLIENTES_HISTORICO` con nuevos metadatos MVCC, `AUTO_INCREMENT` y validación `UPI`.
* **Resultado esperado**: Sin `ResultSet`. Todas las filas inactivas quedan copiadas en `CLIENTES_HISTORICO`. *(Los nombres/alias de columna del `SELECT` deben coincidir con las columnas de la tabla destino).*

---

### 3. `UPDATE`
> **Privilegio requerido**: `UPDATE` sobre `<ESQUEMA>`.

#### Variante A: Con condición `WHERE` (operadores `=`, `<>`, `!=`, `<`, `<=`, `>`, `>=`, `LIKE`, `ILIKE`, `IN`, `AND`, `OR`)
```sql
UPDATE VENTAS.CLIENTES
SET saldo = 750.0, activo = true
WHERE rut = '12345678-9' AND saldo < 600.0;
```
* **Qué hace**: Localiza las filas coincidentes, valida unicidad si se modifica una columna `UPI`, cierra la versión anterior (`MVCC_VALID_TO = now`), inserta la nueva versión con `saldo = 750.0` y `activo = true`, actualiza índices y dispara triggers `UPDATE`.
* **Resultado esperado**: `ResultSet` de 1 fila: `AFFECTED_ROWS = 1` (o la cantidad de filas actualizadas).

#### Variante B: Con subconsulta `IN (SELECT ...)`
```sql
UPDATE VENTAS.CLIENTES
SET activo = false
WHERE id IN (SELECT id_cliente FROM VENTAS.MOROSOS);
```
* **Qué hace**: Resuelve la subconsulta `IN` y actualiza todas las filas cuyo `id` esté en el conjunto retornado.
* **Resultado esperado**: `ResultSet` de 1 fila con `AFFECTED_ROWS`. *(Nota: un `UPDATE` sin `WHERE` actualiza todas las filas pero devuelve `AFFECTED_ROWS = 0`).*

---

### 4. `DELETE`
> **Privilegio requerido**: `DELETE` sobre `<ESQUEMA>`.

```sql
DELETE FROM VENTAS.CLIENTES
WHERE activo = false AND saldo <= 0;
```
* **Qué hace**: Marca las filas coincidentes como cerradas/borradas (MVCC `MVCC_VALID_TO = now` y flag de borrado en el provider), actualiza índices y dispara triggers `DELETE`. Los registros siguen siendo visibles con `WITH(NO_MVCC)` hasta ejecutar `CALL BASE.COMPACT(...)`.
* **Resultado esperado**: `ResultSet` de 1 fila: `AFFECTED_ROWS = <cantidad_eliminada>`. *(Nota: un `DELETE` sin `WHERE` elimina todas las filas pero devuelve `AFFECTED_ROWS = 0`).*

---

### 5. `CALL` y `EXECUTE`
> **Privilegio requerido**: `EXECUTE` sobre `<ESQUEMA>`.

#### Variante A: `CALL` (replicado vía WAL)
```sql
CALL VENTAS.REGISTRAR_CLIENTE('11111111-1', 'Carlos Gómez');
```
* **Qué hace**: Envía la invocación al WAL y la replica a los *followers* antes de ejecutar el procedimiento.
* **Resultado esperado**: Ejecuta el procedimiento y, si termina en `SELECT` (o retorna filas como los SP de `BASE`), devuelve su `ResultSet` (`id`, `rut`, `nombre`).

#### Variante B: `EXECUTE` (ejecución directa sin WAL)
```sql
EXECUTE BASE.DISK_USAGE();
```
* **Qué hace**: Invoca el procedimiento directamente en el nodo receptor sin escribir ni replicar en el WAL (ideal para diagnósticos locales o lecturas rápidas).
* **Resultado esperado**: Devuelve el `ResultSet` del procedimiento (`USED_DISK_GB`, `FREE_DISK_GB`, `TOTAL_DISK_GB`, `USABLE_DISK_GB`).

---

## DCL — Usuarios y Control de Acceso

### 1. `CREATE USER`
> **Privilegio requerido**: `MAKE` sobre `BASE`.

```sql
CREATE USER ANALISTA IDENTIFIED BY 'ClaveSegura123';
```
* **Qué hace**: Crea el usuario y su esquema `ANALISTA`, registra la contraseña, le asigna `SELECT` sobre `BASE` y sobre `ANALISTA`, y otorga `GRANT` al creador. **Importante**: `IDENTIFIED BY` debe ir en mayúsculas.
* **Resultado esperado**: Sin `ResultSet`. El usuario ya puede autenticarse por JDBC/WebSocket y aparece en `BASE.SCHEMAS`. Si ya existe, lanza `IllegalArgumentException("USER ALREADY EXISTS")`.

### 2. `DROP USER`
> **Privilegio requerido**: `MAKE` sobre `BASE`.

```sql
DROP USER ANALISTA;
```
* **Qué hace**: Revoca los privilegios del usuario y elimina su esquema `ANALISTA` del motor.
* **Resultado esperado**: Sin `ResultSet`. Si el usuario no existe, lanza `IllegalArgumentException("USER NOT EXISTS")`.

### 3. `GRANT`
```sql
GRANT SELECT, INSERT, UPDATE ON VENTAS TO ANALISTA;
```
* **Qué hace**: Agrega los privilegios indicados sobre el objeto/esquema `VENTAS` para el usuario `ANALISTA`.
* **Resultado esperado**: Sin `ResultSet`. Los nuevos permisos quedan visibles en `BASE.PRIVILEGES`.
* **Privilegios válidos**: `SELECT`, `INSERT`, `UPDATE`, `DELETE`, `CREATE`, `ALTER`, `DROP`, `EXECUTE`, `CREATE_PROCEDURE`, `DROP_PROCEDURE`, `DESCRIBE`, `MAKE`, `REGISTER`, `SCHEDULE`, `COMPACT`, `CREATE_API_KEY`, `GRANT`, `REVOKE`.

### 4. `REVOKE`
```sql
REVOKE UPDATE ON VENTAS FROM ANALISTA;
```
* **Qué hace**: Retira el privilegio `UPDATE` sobre `VENTAS` al usuario `ANALISTA`.
* **Resultado esperado**: Sin `ResultSet`. El permiso desaparece de `BASE.PRIVILEGES` y futuros `UPDATE` de `ANALISTA` serán rechazados.

---

## Catálogo del Sistema (`BASE.*`)

Todas las tablas virtuales de `BASE` son de solo lectura. A continuación se muestra un ejemplo y las columnas retornadas para cada una:

1. **`BASE.TABLES`** — Lista tablas y vistas registradas:
   ```sql
   SELECT TABLE_SCHEM, TABLE_NAME, TABLE_TYPE, TABLE_LINK, TABLE_COMMENT FROM BASE.TABLES WHERE TABLE_SCHEM = 'VENTAS';
   ```
   *Retorna*: filas con `TABLE_SCHEM`, `TABLE_NAME`, `TABLE_TYPE` (`'TABLE'`/`'VIEW'`), `TABLE_LINK`, `TABLE_COMMENT`, `MPP_PARTITION`.

2. **`BASE.COLUMNS`** — Lista columnas de todas las tablas:
   ```sql
   SELECT TABLE_NAME, COLUMN_NAME, TYPE_NAME, SIZE, IS_NULLABLE, COLUMN_COMMENT FROM BASE.COLUMNS WHERE TABLE_NAME = 'CLIENTES';
   ```
   *Retorna*: `TABLE_NAME`, `COLUMN_TYPE`, `COLUMN_NAME`, `TYPE_NAME`, `SIZE` (`INTEGER`), `IS_NULLABLE` (`BOOLEAN`), `COLUMN_COMMENT`, `MPP_PARTITION`.

3. **`BASE.SCHEMAS`** — Lista esquemas/usuarios y su último offset WAL:
   ```sql
   SELECT TABLE_SCHEM, TABLE_CAT, SCHEM_LAST_OFFSET FROM BASE.SCHEMAS;
   ```
   *Retorna*: `TABLE_SCHEM`, `TABLE_CAT`, `SCHEM_LAST_OFFSET`, `MPP_PARTITION`.

4. **`BASE.INDEXES`** — Lista índices `PI`, `UPI`, secundarios e internos MVCC:
   ```sql
   SELECT TABLE_SCHEM, TABLE_NAME, INDEX_NAME, COLUMN_NAME, NON_UNIQUE FROM BASE.INDEXES WHERE TABLE_NAME = 'CLIENTES';
   ```
   *Retorna*: `TABLE_CAT`, `TABLE_SCHEM`, `TABLE_NAME`, `NON_UNIQUE`, `INDEX_QUALIFIER`, `INDEX_NAME`, `TYPE`, `ORDINAL_POSITION`, `COLUMN_NAME`, `ASC_OR_DESC`, `CARDINALITY` (`INTEGER`), `PAGES` (`INTEGER`), `FILTER_CONDITION`, `MPP_PARTITION`.

5. **`BASE.DATATYPES`** — Lista los tipos de datos SQL soportados por el motor:
   ```sql
   SELECT TYPE_NAME, DATA_TYPE, PRECISION FROM BASE.DATATYPES;
   ```
   *Retorna*: `TYPE_NAME` (`VARCHAR`, `INTEGER`, `DECIMAL`, `BOOLEAN`, `DATE`, `TIMESTAMP`), `DATA_TYPE` (`INTEGER`), `PRECISION` (`INTEGER`), `MPP_PARTITION`.

6. **`BASE.PRIVILEGES`** — Lista los permisos asignados por esquema y usuario:
   ```sql
   SELECT PRIVILEGE, ON1, TO1 FROM BASE.PRIVILEGES WHERE TO1 = 'ANALISTA';
   ```
   *Retorna*: `PRIVILEGE`, `ON1` (objeto/esquema), `TO1` (usuario), `MPP_PARTITION`.

7. **`BASE.PROCEDURES`** — Lista procedimientos almacenados (internos y de usuario):
   ```sql
   SELECT TABLE_SCHEM, PROCEDURE_NAME, PROCEDURE_TYPE FROM BASE.PROCEDURES;
   ```
   *Retorna*: `PROCEDURE_NAME`, `PROCEDURE_TYPE`, `TABLE_CAT`, `TABLE_SCHEM`, `MPP_PARTITION`.

8. **`BASE.API_KEYS`** — Lista las API Keys generadas para el endpoint REST:
   ```sql
   SELECT NAME, API_KEY, SCHEMA FROM BASE.API_KEYS;
   ```
   *Retorna*: `NAME`, `API_KEY`, `SCHEMA`, `MPP_PARTITION`.

9. **`BASE.SERVICES`** — Lista datasources externos registrados:
   ```sql
   SELECT NAME, URL, USER FROM BASE.SERVICES;
   ```
   *Retorna*: `NAME`, `URL`, `USER`, `MPP_PARTITION`.

10. **`BASE.SCHEDULED`** — Lista tareas cron activas en `SchedulerService`:
    ```sql
    SELECT NAME, SQL, CRON FROM BASE.SCHEDULED;
    ```
    *Retorna*: `NAME`, `SQL`, `CRON`, `MPP_PARTITION`.

11. **`BASE.STATISTICS`** — Lista métricas recolectadas por `DESCRIBE SELECT ...`:
    ```sql
    SELECT QUERY_ID, CREATED_AT, TYPE, METHOD, ELAPSED_NS, MEMORY_B FROM BASE.STATISTICS;
    ```
    *Retorna*: `QUERY_ID`, `CREATED_AT`, `TYPE`, `METHOD`, `ELAPSED_NS` (`INTEGER`), `MEMORY_B` (`INTEGER`), `MPP_PARTITION`.

12. **`BASE.CATALOG`** — Lista los catálogos disponibles:
    ```sql
    SELECT TABLE_CAT, MPP_PARTITION FROM BASE.CATALOG;
    ```
    *Retorna*: `MPP_PARTITION`, `TABLE_CAT`.

---

## Procedimientos Almacenados Internos (`CALL BASE.<SP>(...)`)

1. **`BASE.COMPACT(SCHEMA, TABLENAME)`** *(Privilegio: `COMPACT` en `BASE`)*
   ```sql
   CALL BASE.COMPACT('VENTAS', 'CLIENTES');
   ```
   * **Qué hace**: Elimina físicamente las filas marcadas como borradas/cerradas en `BIN`/`COLUMNS`/`HASHMAP` y reconstruye los índices de la tabla.
   * **Resultado esperado**: `OUTPUT_CODE = 'OK'`.

2. **`BASE.SAVE_SNAPSHOT(SNAPSHOT_FILE)`** *(Sin privilegio especial)*
   ```sql
   CALL BASE.SAVE_SNAPSHOT('/backups/snap_ventas.zip');
   ```
   * **Qué hace**: Serializa todos los esquemas con Kryo y los guarda comprimidos en un archivo `.zip`.
   * **Resultado esperado**: 1 fila con `OUTPUT_CODE = 'OK'`, `SNAPSHOT_FILE = '/backups/snap_ventas.zip'` y total de esquemas (`INTEGER`).

3. **`BASE.LOAD_SNAPSHOT(SNAPSHOT_FILE)`** *(Sin privilegio especial)*
   ```sql
   CALL BASE.LOAD_SNAPSHOT('/backups/snap_ventas.zip');
   ```
   * **Qué hace**: Restaura los esquemas desde el `.zip`, re-atacha sus `DataProvider` (`BIN`/`COLUMNS`/`HASHMAP`), reconecta Calcite y sincroniza el offset del WAL.
   * **Resultado esperado**: `OUTPUT_CODE = 'OK'`.

4. **`BASE.DISK_USAGE()`** *(Sin privilegio especial)*
   ```sql
   CALL BASE.DISK_USAGE();
   ```
   * **Qué hace**: Consulta el espacio en disco del directorio de trabajo del nodo (en GB).
   * **Resultado esperado**: 1 fila con `USED_DISK_GB`, `FREE_DISK_GB`, `TOTAL_DISK_GB`, `USABLE_DISK_GB` (`INTEGER`).

5. **`BASE.MEMORY_USAGE()`** *(Sin privilegio especial)*
   ```sql
   CALL BASE.MEMORY_USAGE();
   ```
   * **Qué hace**: Consulta la memoria de la JVM (`Runtime.getRuntime()`) en MB.
   * **Resultado esperado**: 1 fila con `USED_MEMORY_MB`, `FREE_MEMORY_MB`, `TOTAL_MEMORY_MB`, `MAX_MEMORY_MB` (`VARCHAR`).

6. **`BASE.GET_ENV(ENVNAME)`** *(Sin privilegio especial)*
   ```sql
   CALL BASE.GET_ENV('JAVA_HOME');
   ```
   * **Qué hace**: Lee la variable de entorno solicitada del sistema operativo (`''` si no existe).
   * **Resultado esperado**: 1 fila con columna `ENVNAME` (`VARCHAR`, ej. `'C:\Program Files\Java\jdk-21'`).

7. **`BASE.GET_PROP(PROPNAME)`** *(Sin privilegio especial)*
   ```sql
   CALL BASE.GET_PROP('server.port');
   ```
   * **Qué hace**: Lee la propiedad indicada desde `application.properties` (`''` si no existe).
   * **Resultado esperado**: 1 fila con columna `PROPNAME` (`VARCHAR`, ej. `'8080'`).

8. **`BASE.CREATE_API_KEY(NAME, SCHEMA)`** *(Privilegio: `CREATE_API_KEY` en `BASE`)*
   ```sql
   CALL BASE.CREATE_API_KEY('app_web', 'VENTAS');
   ```
   * **Qué hace**: Crea una API Key asociada al esquema `VENTAS` para autenticar peticiones REST en `POST /jdbc/execute`. El valor generado se consulta luego en `BASE.API_KEYS`.
   * **Resultado esperado**: `OUTPUT_CODE = 'OK'`.

9. **`BASE.DELETE_API_KEY(NAME)`** *(Privilegio: `CREATE_API_KEY` en `BASE`)*
   ```sql
   CALL BASE.DELETE_API_KEY('app_web');
   ```
   * **Qué hace**: Revoca y elimina la API Key llamada `app_web`.
   * **Resultado esperado**: `OUTPUT_CODE = 'OK'`.

10. **`BASE.REGISTER_SERVICE(NAME, URL, USERNAME, PASSWORD)`** *(Privilegio: `REGISTER` en `BASE`)*
    ```sql
    CALL BASE.REGISTER_SERVICE('MI_MYSQL', 'jdbc:mysql://localhost:3306/db', 'root', 'secreto');
    ```
    * **Qué hace**: Registra un pool HikariCP hacia una base de datos externa para poder crear vistas con `CREATE VIEW ... WITH('MI_MYSQL')`.
    * **Resultado esperado**: `OUTPUT_CODE = 'OK'`.

11. **`BASE.SCHEDULE(NAME, CRONSTR, SQLSTR)`** *(Privilegio: `SCHEDULE` en `BASE`)*
    ```sql
    CALL BASE.SCHEDULE('compact_nocturno', '0 0 2 * * *', 'CALL BASE.COMPACT(''VENTAS'', ''CLIENTES'')');
    ```
    * **Qué hace**: Registra una tarea programada en `SchedulerService` para ejecutar el SQL indicado según la expresión cron.
    * **Resultado esperado**: `OUTPUT_CODE = 'OK'`.

12. **`BASE.UNSCHEDULE(NAME)`** *(Privilegio: `SCHEDULE` en `BASE`)*
    ```sql
    CALL BASE.UNSCHEDULE('compact_nocturno');
    ```
    * **Qué hace**: Detiene y elimina la tarea programada `compact_nocturno`.
    * **Resultado esperado**: `OUTPUT_CODE = 'OK'`.

13. **`BASE.SHOW_PROCEDURE(OWNER, PROCEDURENAME)`** *(Privilegio: `DESCRIBE` en `<OWNER>`)*
    ```sql
    CALL BASE.SHOW_PROCEDURE('VENTAS', 'REGISTRAR_CLIENTE');
    ```
    * **Qué hace**: Recupera la definición registrada del procedimiento almacenado del usuario.
    * **Resultado esperado**: 1 fila con columna `DESCRIBE` (`VARCHAR`) conteniendo los metadatos/cuerpo del procedimiento.

14. **`BASE.DELETE_PROCEDURE(OWNER, PROCEDURENAME)`** *(Privilegio: `DROP_PROCEDURE` en `<OWNER>`)*
    ```sql
    CALL BASE.DELETE_PROCEDURE('VENTAS', 'REGISTRAR_CLIENTE');
    ```
    * **Qué hace**: Elimina el procedimiento almacenado del esquema indicado.
    * **Resultado esperado**: `OUTPUT_CODE = 'OK'`.
