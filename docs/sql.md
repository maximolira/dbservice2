# Referencia SQL del Motor (`jdbcservice2`)

Esta guía es la referencia completa de uso de `jdbcservice2`. Incluye la **tabla de tipos de datos soportados** y **ejemplos concretos con el resultado exacto (tablas de salida) y comportamiento esperado** para cada sentencia, hint, función, tabla del catálogo y procedimiento interno.

---

## Cómo Procesa las Sentencias el Motor

1. **Separación de sentencias**: `EngineService` divide el SQL por `;` (respetando comillas simples), **excepto** cuando la cadena original comienza exactamente con `CREATE PROCEDURE` o `REPLACE PROCEDURE` (sensible a mayúsculas y sin espacios iniciales), caso en el que se procesa como un único bloque.
2. **Preprocesamiento (`WALQueryHandler`)**: Antes de evaluar reglas, detecta `DESCRIBE ` al inicio y hints `WITH(...)` al final de consultas `SELECT`.
3. **Evaluador Inicial (Drools `wal-evaluator`)**:
   * **`SELECT`**: Se ejecuta directamente mediante `QueryService.resolve(...)` sin escribir en el WAL.
   * **`EXECUTE`**: Valida privilegio `EXECUTE` y ejecuta el procedimiento directamente sin pasar por el WAL.
   * **DDL / DML / DCL / `CALL`**: Validan privilegios en `ProfileService`, se registran en el WAL (`WALBinOutputAdapter`), se replican por STOMP (`/topic/wal`) a los *followers* y se aplican en `query-evaluator`.
4. **Tipos de retorno**:
   * **`SELECT` / `CALL` con retorno**: Devuelven un `ResultSet` (o JSON array en REST) con columnas y filas.
   * **`UPDATE` / `DELETE`**: Devuelven un `ResultSet` de 1 fila con la columna `AFFECTED_ROWS` (`INTEGER`).
   * **DDL / DCL / `INSERT`**: No devuelven `ResultSet` (`hasResultSet = false`); completan sin error (o lanzan excepción si falla validación, sintaxis o permisos).

---

## Tipos de Datos Soportados

Definidos en `EngineService.supportedDataTypes()` y convertidos por `GenericConverter`:

| Tipo SQL | `java.sql.Types` | Precisión | Tipo Java / Calcite | Cómo se escribe en `INSERT` / `SELECT` | Notas |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `VARCHAR` | `VARCHAR` | `255` | `String` | `'Ana Pérez'` | Admite `VARCHAR(N)`, la longitud declarada se ignora en el esquema interno. |
| `INTEGER` | `INTEGER` | `10` | `Integer` | `42` | Admite `AUTO_INCREMENT` o `IDENTITY` en `CREATE TABLE`. |
| `DECIMAL` | `DECIMAL` | `18` | `Double` | `1250.75` | Números de punto flotante / decimales. |
| `BOOLEAN` | `BOOLEAN` | `0` | `Boolean` | `true` / `false` | Valores lógicos. |
| `DATE` | `DATE` | `0` | `Integer` (días epoch UTC) / `java.sql.Date` | `CAST('2026-12-21' AS DATE)` o `TO_DATE('2026-12-21', 'yyyy-MM-dd')` | Almacenado como días desde `1970-01-01`. |
| `TIMESTAMP` | `TIMESTAMP` | `0` | `Long` (ms epoch UTC) / `java.sql.Timestamp` | `CAST('2026-12-21 10:30:00' AS TIMESTAMP)` o `TO_TIMESTAMP('2026-12-21 10:30:00', 'yyyy-MM-dd HH:mm:ss')` | Almacenado como milisegundos epoch UTC. |

### Columnas de Sistema Automáticas (MVCC y MPP)
Toda tabla creada con `CREATE TABLE` incorpora automáticamente estas 5 columnas internas (e índices sobre `MVCC_ROW_ID` y `MVCC_SOURCE`):

| Columna Interna | Tipo | Descripción |
| :--- | :--- | :--- |
| `MVCC_VALID_FROM` | `DECIMAL` | Timestamp (ms epoch) desde el cual esta versión de la fila es válida. |
| `MVCC_VALID_TO` | `DECIMAL` | Timestamp hasta el cual es válida (`9223372036854775807` = `Long.MAX_VALUE` si está activa). |
| `MVCC_ROW_ID` | `VARCHAR` | ID único de fila (`MD5` Base64 URL-safe de `tabla\|queryId`). |
| `MVCC_SOURCE` | `VARCHAR` | `queryId` de la sentencia que creó o modificó la versión. |
| `MPP_PARTITION` | `VARCHAR` | ID del nodo del clúster donde reside la fila (ej. `'dev1'`, `'dev2'`). |

---

## Consultas (`SELECT`, Hints y `DESCRIBE`)

> **Privilegio requerido**: `SELECT` sobre `<ESQUEMA>.<TABLA>` o `<ESQUEMA>`.

Supongamos una tabla `VENTAS.CLIENTES` donde:
1. Se insertó `id=1` (`'Ana'`, `saldo=500.5`) y `id=2` (`'Luis'`, `saldo=200.0`).
2. Luego se ejecutó `UPDATE VENTAS.CLIENTES SET saldo = 750.0 WHERE id = 1`.
3. Luego se ejecutó `DELETE FROM VENTAS.CLIENTES WHERE id = 2`.

### 1. `SELECT` estándar (solo versiones vigentes MVCC)
```sql
SELECT id, nombre, saldo
FROM VENTAS.CLIENTES
ORDER BY id ASC;
```
**Resultado esperado**:

| id | nombre | saldo |
| :--- | :--- | :--- |
| 1 | Ana | 750.0 |

*Solo devuelve la versión activa de `Ana` (`id=1`). `Luis` (`id=2`) fue eliminado lógicamente y la versión anterior de `Ana` (`500.5`) fue cerrada por MVCC.*

### 2. `SELECT ... WITH(NO_MVCC)` (historial completo antes de `COMPACT`)
```sql
SELECT id, nombre, saldo, MVCC_VALID_FROM, MVCC_VALID_TO
FROM VENTAS.CLIENTES
WITH(NO_MVCC);
```
**Resultado esperado**:

| id | nombre | saldo | MVCC_VALID_FROM | MVCC_VALID_TO |
| :--- | :--- | :--- | :--- | :--- |
| 1 | Ana | 500.5 | 1797868800000 | 1797868850000 |
| 1 | Ana | 750.0 | 1797868850000 | 9223372036854775807 |
| 2 | Luis | 200.0 | 1797868810000 | 1797868890000 |

*Desactiva el filtro `MVCC_VALID_TO`, mostrando versiones cerradas por `UPDATE` y filas eliminadas por `DELETE` (hasta que se ejecute `CALL BASE.COMPACT('VENTAS', 'CLIENTES')`).*

### 3. `SELECT ... WITH(NODE <clusterID>)` (enrutado a un nodo específico)
```sql
SELECT id, nombre, MPP_PARTITION
FROM VENTAS.CLIENTES
WITH(NODE dev2);
```
**Resultado esperado** *(si `id=1` está particionado en `dev1` y `id=3` en `dev2`)*:

| id | nombre | MPP_PARTITION |
| :--- | :--- | :--- |
| 3 | Sofía | dev2 |

*Consulta únicamente al nodo `dev2` sin hacer broadcast al resto del clúster.*

### 4. `SELECT ... WITH(NO_MVCC, NODE <clusterID>)` (combinación de hints)
```sql
SELECT id, nombre, saldo, MPP_PARTITION
FROM VENTAS.CLIENTES
WITH(NO_MVCC, NODE dev1);
```
**Resultado esperado**:

| id | nombre | saldo | MPP_PARTITION |
| :--- | :--- | :--- | :--- |
| 1 | Ana | 500.5 | dev1 |
| 1 | Ana | 750.0 | dev1 |

### 5. `DESCRIBE SELECT ...` (consulta con recolección de métricas)
```sql
DESCRIBE SELECT COUNT(*) AS total FROM VENTAS.CLIENTES;
```
**Resultado esperado** *(retorna el `ResultSet` normal)*:

| total |
| :--- |
| 1 |

*Efecto adicional*: registra una fila en `BASE.STATISTICS` con `ELAPSED_NS` y `MEMORY_B`. *(Nota: `DESCRIBE` debe ir al inicio sin espacios previos).*

> **Limitaciones de `SELECT`**:
> * `WITH(...)` debe ubicarse al final de la consulta.
> * El reescritor MPP (`PlainSelect`) está pensado para consultas `SELECT` simples y con `JOIN`; consultas con `UNION` o CTEs (`WITH ... AS`) pueden fallar en el reescritor MPP.

---

## Funciones Escalares (para `SELECT` y expresiones)

### 1. `CURRENT_TMSTMP()`
```sql
SELECT CURRENT_TMSTMP() AS ahora_ms;
```
**Resultado esperado**:

| ahora_ms |
| :--- |
| 1797868800000 |

### 2. `JSONPATH(jsonText, jsonPath)`
```sql
SELECT JSONPATH('{"cliente":{"nombre":"Ana","nivel":2}}', '$.cliente.nombre') AS nombre_json;
```
**Resultado esperado**:

| nombre_json |
| :--- |
| Ana |

*(Retorna `NULL` si alguno de los argumentos es nulo o vacío).*

### 3. `XPATH(xmlText, xPath)`
```sql
SELECT XPATH('<pedido><id>901</id></pedido>', '/pedido/id/text()') AS id_xml;
```
**Resultado esperado**:

| id_xml |
| :--- |
| 901 |

*(Retorna `NULL` si alguno de los argumentos es nulo o si el XPath falla).*

### 4. `TO_DATE(input, pattern)`
```sql
SELECT TO_DATE('21/12/2026', 'dd/MM/yyyy') AS fecha_epoch_dias;
```
**Resultado esperado**:

| fecha_epoch_dias |
| :--- |
| 20808 |

### 5. `TO_TIMESTAMP(input, pattern)`
```sql
SELECT TO_TIMESTAMP('2026-12-21 14:30:00', 'yyyy-MM-dd HH:mm:ss') AS ts_epoch_ms;
```
**Resultado esperado**:

| ts_epoch_ms |
| :--- |
| 1797863400000 |

### 6. `TO_CHAR(date | timestamp, pattern)`
```sql
SELECT TO_CHAR(creado, 'dd-MM-yyyy') AS fecha_fmt FROM VENTAS.CLIENTES;
```
**Resultado esperado**:

| fecha_fmt |
| :--- |
| 21-12-2026 |

---

## DDL — Definición de Datos

### 1. `CREATE TABLE`
> **Privilegio requerido**: `CREATE` sobre `<ESQUEMA>`.

#### Variante A: Motor `BIN` por defecto y `AUTO_INCREMENT`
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
* **Qué hace**: Crea la tabla `CLIENTES` en `VENTAS` persistida en disco (`bin-CLIENTES.data` con Kryo), inicializa el autoincremental `id` en `0` y agrega las 5 columnas internas MVCC/MPP.
* **Resultado esperado**: Sin `ResultSet`. La tabla aparece al consultar `SELECT * FROM BASE.TABLES WHERE TABLE_SCHEM = 'VENTAS'`.

#### Variante B: Índice Único (`UPI=`) y motor columnar (`type='COLUMNS'`)
```sql
CREATE TABLE VENTAS.PRODUCTOS (
    sku VARCHAR(30),
    nombre VARCHAR(100),
    precio DECIMAL
) UPI='sku' type='COLUMNS';
```
* **Qué hace**: Crea la tabla columnar en memoria con índice único `UPI` (`ClusteredColumnIndexLazy`) sobre `sku`. Rechazará `NULL` o duplicados en `sku` al insertar/actualizar y usará `sku` para calcular `MPP_PARTITION`.
* **Resultado esperado**: Sin `ResultSet`. En `BASE.INDEXES` queda registrado `UPI` (`NON_UNIQUE = 'false'`).

#### Variante C: Índice Primario no único (`PI=`), `IDENTITY` y motor `HASHMAP`
```sql
CREATE TABLE VENTAS.LOGS (
    id INTEGER IDENTITY,
    evento VARCHAR(255),
    fecha TIMESTAMP
) PI='evento' type='HASHMAP';
```
* **Qué hace**: Crea la tabla en memoria como lista de mapas (`HashMapDataProvider`), con índice no único `PI` (`BPlusTree`) sobre `evento` y autoincremental en `id`.
* **Resultado esperado**: Sin `ResultSet`. Permite valores repetidos en `evento`.

---

### 2. `ALTER TABLE`
> **Privilegio requerido**: `ALTER` sobre `<ESQUEMA>`.

#### Agregar columna (`ADD [COLUMN]`)
```sql
ALTER TABLE VENTAS.CLIENTES ADD COLUMN email VARCHAR(120);
```
* **Qué hace**: Agrega la columna `email` al esquema de la tabla y la inicializa en `NULL` en todas las filas existentes.
* **Resultado esperado**: Sin `ResultSet`. Al hacer `SELECT id, nombre, email FROM VENTAS.CLIENTES`:

  | id | nombre | email |
  | :--- | :--- | :--- |
  | 1 | Ana | NULL |

#### Eliminar columna (`DROP [COLUMN]`)
```sql
ALTER TABLE VENTAS.CLIENTES DROP COLUMN email;
```
* **Qué hace**: Elimina `email` de la definición de la tabla y de todas las filas almacenadas.
* **Resultado esperado**: Sin `ResultSet`. `email` deja de aparecer en `BASE.COLUMNS` y en `SELECT *`. *(Nota: `MODIFY` o `RENAME` no están implementados).*

---

### 3. `DROP TABLE`
> **Privilegio requerido**: `DROP` sobre `<ESQUEMA>`.

```sql
DROP TABLE VENTAS.LOGS;
```
* **Qué hace**: Remueve la tabla del esquema `VENTAS`, cierra su `DataProvider` (`unattach()`) y actualiza `lastReadOffset`.
* **Resultado esperado**: Sin `ResultSet`. `VENTAS.LOGS` desaparece de `BASE.TABLES`. Si no existe, no lanza error.

---

### 4. `CREATE VIEW` y `DROP VIEW`
> **Privilegio requerido**: `CREATE` / `DROP` sobre `<ESQUEMA>`.

```sql
-- 1. Crear vista respaldada por un datasource externo registrado en BASE.SERVICES
CREATE VIEW VENTAS.V_CLIENTES_EXT AS
SELECT id, nombre FROM clientes_mysql
WITH('MI_MYSQL');
```
* **Qué hace**: Crea una `ExternalView` en `VENTAS` conectada al datasource `MI_MYSQL`.
* **Resultado esperado**: Sin `ResultSet` al crearla. Al ejecutar `SELECT * FROM VENTAS.V_CLIENTES_EXT`, consulta en vivo a MySQL y retorna sus filas.

```sql
-- 2. Eliminar vista
DROP VIEW VENTAS.V_CLIENTES_EXT;
```
* **Qué hace**: Elimina la vista del esquema `VENTAS`.
* **Resultado esperado**: Sin `ResultSet`. Deja de aparecer en `BASE.TABLES`.

---

### 5. `CREATE INDEX` y `DROP INDEX`
> **Privilegio requerido**: `CREATE` / `DROP` sobre `<ESQUEMA>`.

```sql
CREATE INDEX IDX_CLIENTES_RUT ON VENTAS.CLIENTES (rut);
```
* **Qué hace**: Crea un índice de columna única (`BPlusTree` en `BIN`/`HASHMAP` o `ClusteredColumnIndexLazy` en `COLUMNS`) sobre `rut` y lo puebla con los datos actuales.
* **Resultado esperado**: Sin `ResultSet`. Aparece en `BASE.INDEXES` como `IDX_CLIENTES_RUT`. *(No soporta índices multi-columna).*

```sql
DROP INDEX IDX_CLIENTES_RUT ON VENTAS.CLIENTES;
```
* **Qué hace**: Elimina el índice `IDX_CLIENTES_RUT` de `VENTAS.CLIENTES`.
* **Resultado esperado**: Sin `ResultSet`. Desaparece de `BASE.INDEXES`. *(Use el nombre en mayúsculas tal como quedó registrado).*

---

### 6. `CREATE PROCEDURE`, `REPLACE PROCEDURE` y `DROP PROCEDURE`
> **Privilegio requerido**: `CREATE_PROCEDURE` / `DROP_PROCEDURE` sobre `<ESQUEMA>`.

```sql
CREATE PROCEDURE VENTAS.REGISTRAR_CLIENTE(p_rut VARCHAR, p_nombre VARCHAR)
BEGIN
    INSERT INTO VENTAS.CLIENTES (rut, nombre, saldo, activo) VALUES ('@p_rut', '@p_nombre', 0.0, true);
    SELECT id, rut, nombre FROM VENTAS.CLIENTES WHERE rut = '@p_rut';
END
```
* **Qué hace**: Compila el procedimiento en `VENTAS`. Al ejecutarse con `CALL`, reemplaza `@p_rut` y `@p_nombre`, ejecuta cada sentencia (con *rollback* automático si falla) y retorna el `ResultSet` del último `SELECT`.
* **Regla crítica**: Debe iniciar exactamente con `CREATE PROCEDURE` o `REPLACE PROCEDURE` en mayúsculas y sin espacios previos para que el motor no divida el bloque por `;`.

```sql
REPLACE PROCEDURE VENTAS.REGISTRAR_CLIENTE(p_rut VARCHAR, p_nombre VARCHAR)
BEGIN
    INSERT INTO VENTAS.CLIENTES (rut, nombre, saldo, activo) VALUES ('@p_rut', '@p_nombre', 100.0, true);
END
```
* **Qué hace**: Reemplaza la definición previa del procedimiento.

```sql
DROP PROCEDURE VENTAS.REGISTRAR_CLIENTE;
```
* **Qué hace**: Elimina el procedimiento del esquema `VENTAS`.

---

### 7. `CREATE TRIGGER`
> **Privilegio requerido**: `CREATE` sobre `<ESQUEMA>`.

```sql
CREATE TRIGGER TRG_AUDIT_CLIENTE
AFTER INSERT ON VENTAS.CLIENTES
EXECUTE PROCEDURE VENTAS.AUDITAR(ROW.rut, ROW.nombre);
```
* **Qué hace**: Registra el trigger para eventos `INSERT`, `UPDATE` o `DELETE` (se ejecuta tras aplicar la mutación). Cuando se inserta en `VENTAS.CLIENTES`, resuelve `ROW.rut` y `ROW.nombre` y encola asíncronamente `CALL VENTAS.AUDITAR('12345678-9', 'Ana')`.
* **Resultado esperado**: Sin `ResultSet`. Si ya existe un trigger con ese nombre, lanza `IllegalArgumentException("trigger already exists")`.

---

### 8. `COMMENT ON`
> **Privilegio requerido**: `DESCRIBE` sobre `<ESQUEMA>`.

```sql
COMMENT ON TABLE VENTAS.CLIENTES IS 'Tabla maestra de clientes';
COMMENT ON COLUMN VENTAS.CLIENTES.rut IS 'Rol Único Tributario';
```
* **Qué hace**: Asocia comentarios a tablas o columnas (soporta comillas simples escapadas `''`).
* **Resultado esperado**: Sin `ResultSet`. Quedan visibles en `BASE.TABLES` (`TABLE_COMMENT`) y `BASE.COLUMNS` (`COLUMN_COMMENT`).

---

## DML — Manipulación de Datos

### 1. `INSERT INTO ... VALUES (...)`
> **Privilegio requerido**: `INSERT` sobre `<ESQUEMA>`.

```sql
INSERT INTO VENTAS.CLIENTES (rut, nombre, saldo, activo, creado)
VALUES ('12345678-9', 'Ana', 500.50, true, CAST('2026-12-21' AS DATE));
```
* **Qué hace**: Genera `id = 1` automáticamente (`AUTO_INCREMENT`), asigna metadatos MVCC y `MPP_PARTITION`, persiste la fila, actualiza índices y dispara triggers `INSERT`.
* **Resultado esperado**: Sin `ResultSet`. Al consultar `SELECT id, rut, nombre, saldo FROM VENTAS.CLIENTES`:

  | id | rut | nombre | saldo |
  | :--- | :--- | :--- | :--- |
  | 1 | 12345678-9 | Ana | 500.5 |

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
* **Qué hace**: Ejecuta el `SELECT` en el clúster e inserta en lote todas las filas resultantes en `VENTAS.CLIENTES_HISTORICO`.
* **Resultado esperado**: Sin `ResultSet`. Todas las filas inactivas quedan copiadas en `CLIENTES_HISTORICO`. *(Los nombres/alias de columna del `SELECT` deben coincidir con la tabla destino).*

---

### 3. `UPDATE`
> **Privilegio requerido**: `UPDATE` sobre `<ESQUEMA>`.

```sql
-- Soporta =, <>, !=, <, <=, >, >=, LIKE, ILIKE, IN (...), IN (SELECT ...), AND, OR
UPDATE VENTAS.CLIENTES
SET saldo = 750.0, activo = true
WHERE rut = '12345678-9' AND saldo < 600.0;
```
* **Resultado esperado**:

  | AFFECTED_ROWS |
  | :--- |
  | 1 |

* **Qué hace**: Cierra la versión anterior (`MVCC_VALID_TO = now`), inserta la nueva versión con `saldo = 750.0`, valida unicidad si se modificó un `UPI` y dispara triggers `UPDATE`. *(Nota: un `UPDATE` sin `WHERE` actualiza todas las filas pero devuelve `AFFECTED_ROWS = 0`).*

---

### 4. `DELETE`
> **Privilegio requerido**: `DELETE` sobre `<ESQUEMA>`.

```sql
DELETE FROM VENTAS.CLIENTES
WHERE id = 2;
```
* **Resultado esperado**:

  | AFFECTED_ROWS |
  | :--- |
  | 1 |

* **Qué hace**: Realiza borrado lógico MVCC (`MVCC_VALID_TO = now` + flag de borrado), actualiza índices y dispara triggers `DELETE`. La fila desaparece de `SELECT` normal, pero sigue visible en `WITH(NO_MVCC)` hasta ejecutar `BASE.COMPACT`. *(Nota: un `DELETE` sin `WHERE` elimina todas las filas pero devuelve `AFFECTED_ROWS = 0`).*

---

### 5. `CALL` y `EXECUTE`
> **Privilegio requerido**: `EXECUTE` sobre `<ESQUEMA>`.

```sql
-- CALL: replicado vía WAL (recomendado para procedimientos con mutaciones)
CALL VENTAS.REGISTRAR_CLIENTE('11111111-1', 'Carlos Gómez');
```
**Resultado esperado** *(si el procedimiento termina en `SELECT id, rut, nombre ...`)*:

| id | rut | nombre |
| :--- | :--- | :--- |
| 3 | 11111111-1 | Carlos Gómez |

```sql
-- EXECUTE: ejecución directa sin WAL (lecturas/diagnósticos locales)
EXECUTE BASE.DISK_USAGE();
```
**Resultado esperado**:

| USED_DISK_GB | FREE_DISK_GB | TOTAL_DISK_GB | USABLE_DISK_GB |
| :--- | :--- | :--- | :--- |
| 120 | 380 | 500 | 375 |

---

## DCL — Usuarios y Control de Acceso

### 1. `CREATE USER`
> **Privilegio requerido**: `MAKE` sobre `BASE`.

```sql
CREATE USER ANALISTA IDENTIFIED BY 'ClaveSegura123';
```
* **Qué hace**: Crea el usuario/esquema `ANALISTA`, registra su contraseña, le otorga `SELECT` sobre `BASE` y sobre `ANALISTA`, y da `GRANT` al creador. **Importante**: `IDENTIFIED BY` debe ir en mayúsculas.
* **Resultado esperado**: Sin `ResultSet`. Aparece en `BASE.SCHEMAS`.

### 2. `DROP USER`
> **Privilegio requerido**: `MAKE` sobre `BASE`.

```sql
DROP USER ANALISTA;
```
* **Qué hace**: Revoca privilegios y elimina el esquema `ANALISTA`.
* **Resultado esperado**: Sin `ResultSet`. Desaparece de `BASE.SCHEMAS`.

### 3. `GRANT`
```sql
GRANT SELECT, INSERT, UPDATE ON VENTAS TO ANALISTA;
```
* **Qué hace**: Asigna los privilegios indicados sobre `VENTAS` a `ANALISTA`.
* **Resultado esperado**: Sin `ResultSet`. Visible en `BASE.PRIVILEGES`.

#### Tabla de Privilegios Válidos (`GRANT` / `REVOKE`)

| Privilegio | Ámbito (`ON`) | Qué autoriza |
| :--- | :--- | :--- |
| `SELECT` | `<ESQUEMA>` o `<ESQUEMA>.<TABLA>` | Ejecutar consultas `SELECT` y leer datos de tablas/vistas. |
| `INSERT` | `<ESQUEMA>` | Ejecutar `INSERT INTO ... VALUES` e `INSERT INTO ... SELECT`. |
| `UPDATE` | `<ESQUEMA>` | Ejecutar `UPDATE ... SET`. |
| `DELETE` | `<ESQUEMA>` | Ejecutar `DELETE FROM`. |
| `CREATE` | `<ESQUEMA>` | Ejecutar `CREATE TABLE`, `CREATE VIEW`, `CREATE INDEX` y `CREATE TRIGGER`. |
| `ALTER` | `<ESQUEMA>` | Ejecutar `ALTER TABLE` (`ADD`/`DROP` columnas). |
| `DROP` | `<ESQUEMA>` | Ejecutar `DROP TABLE`, `DROP VIEW` y `DROP INDEX`. |
| `EXECUTE` | `<ESQUEMA>` | Ejecutar procedimientos con `CALL` o `EXECUTE`. |
| `CREATE_PROCEDURE` | `<ESQUEMA>` | Ejecutar `CREATE PROCEDURE` y `REPLACE PROCEDURE`. |
| `DROP_PROCEDURE` | `<ESQUEMA>` | Ejecutar `DROP PROCEDURE` y `CALL BASE.DELETE_PROCEDURE(...)`. |
| `DESCRIBE` | `<ESQUEMA>` | Ejecutar `COMMENT ON` y `CALL BASE.SHOW_PROCEDURE(...)`. |
| `MAKE` | `BASE` | Ejecutar `CREATE USER` y `DROP USER`. |
| `REGISTER` | `BASE` | Ejecutar `CALL BASE.REGISTER_SERVICE(...)`. |
| `SCHEDULE` | `BASE` | Ejecutar `CALL BASE.SCHEDULE(...)` y `CALL BASE.UNSCHEDULE(...)`. |
| `COMPACT` | `BASE` | Ejecutar `CALL BASE.COMPACT(...)`. |
| `CREATE_API_KEY` | `BASE` | Ejecutar `CALL BASE.CREATE_API_KEY(...)` y `CALL BASE.DELETE_API_KEY(...)`. |
| `GRANT` | `<ESQUEMA>` / `BASE` | Otorgar privilegios mediante `GRANT`. |
| `REVOKE` | `<ESQUEMA>` / `BASE` | Revocar privilegios mediante `REVOKE`. |

### 4. `REVOKE`
```sql
REVOKE UPDATE ON VENTAS FROM ANALISTA;
```
* **Qué hace**: Retira el privilegio `UPDATE` sobre `VENTAS` a `ANALISTA`.
* **Resultado esperado**: Sin `ResultSet`. Desaparece de `BASE.PRIVILEGES`.

---

## Catálogo del Sistema (`BASE.*`)

Todas las tablas virtuales de `BASE` son de solo lectura y se consultan con `SELECT`:

1. **`BASE.TABLES`**
   ```sql
   SELECT TABLE_SCHEM, TABLE_NAME, TABLE_TYPE, TABLE_COMMENT FROM BASE.TABLES WHERE TABLE_SCHEM = 'VENTAS';
   ```
   | TABLE_SCHEM | TABLE_NAME | TABLE_TYPE | TABLE_COMMENT |
   | :--- | :--- | :--- | :--- |
   | VENTAS | CLIENTES | TABLE | Tabla maestra de clientes |

2. **`BASE.COLUMNS`**
   ```sql
   SELECT TABLE_NAME, COLUMN_NAME, TYPE_NAME, SIZE, IS_NULLABLE FROM BASE.COLUMNS WHERE TABLE_NAME = 'CLIENTES';
   ```
   | TABLE_NAME | COLUMN_NAME | TYPE_NAME | SIZE | IS_NULLABLE |
   | :--- | :--- | :--- | :--- | :--- |
   | CLIENTES | ID | INTEGER | 10 | true |
   | CLIENTES | RUT | VARCHAR | 255 | true |

3. **`BASE.SCHEMAS`**
   ```sql
   SELECT TABLE_SCHEM, TABLE_CAT, SCHEM_LAST_OFFSET FROM BASE.SCHEMAS;
   ```
   | TABLE_SCHEM | TABLE_CAT | SCHEM_LAST_OFFSET |
   | :--- | :--- | :--- |
   | BASE | BASE | 0 |
   | VENTAS | VENTAS | 14 |

4. **`BASE.INDEXES`**
   ```sql
   SELECT TABLE_SCHEM, TABLE_NAME, INDEX_NAME, COLUMN_NAME, NON_UNIQUE FROM BASE.INDEXES WHERE TABLE_NAME = 'CLIENTES';
   ```
   | TABLE_SCHEM | TABLE_NAME | INDEX_NAME | COLUMN_NAME | NON_UNIQUE |
   | :--- | :--- | :--- | :--- | :--- |
   | VENTAS | CLIENTES | IDX_CLIENTES_RUT | RUT | true |

5. **`BASE.DATATYPES`**
   ```sql
   SELECT TYPE_NAME, DATA_TYPE, PRECISION FROM BASE.DATATYPES;
   ```
   | TYPE_NAME | DATA_TYPE | PRECISION |
   | :--- | :--- | :--- |
   | VARCHAR | 12 | 255 |
   | INTEGER | 4 | 10 |
   | DECIMAL | 3 | 18 |

6. **`BASE.PRIVILEGES`**
   ```sql
   SELECT PRIVILEGE, ON1, TO1 FROM BASE.PRIVILEGES WHERE TO1 = 'ANALISTA';
   ```
   | PRIVILEGE | ON1 | TO1 |
   | :--- | :--- | :--- |
   | SELECT | VENTAS | ANALISTA |
   | INSERT | VENTAS | ANALISTA |

7. **`BASE.PROCEDURES`**
   ```sql
   SELECT TABLE_SCHEM, PROCEDURE_NAME, PROCEDURE_TYPE FROM BASE.PROCEDURES;
   ```
   | TABLE_SCHEM | PROCEDURE_NAME | PROCEDURE_TYPE |
   | :--- | :--- | :--- |
   | VENTAS | REGISTRAR_CLIENTE | 1 |

8. **`BASE.API_KEYS`**
   ```sql
   SELECT NAME, API_KEY, SCHEMA FROM BASE.API_KEYS;
   ```
   | NAME | API_KEY | SCHEMA |
   | :--- | :--- | :--- |
   | app_web | 9f8a7b6c5d4e3f2a1b0c... | VENTAS |

9. **`BASE.SERVICES`**
   ```sql
   SELECT NAME, URL, USER FROM BASE.SERVICES;
   ```
   | NAME | URL | USER |
   | :--- | :--- | :--- |
   | MI_MYSQL | jdbc:mysql://localhost:3306/db | root |

10. **`BASE.SCHEDULED`**
    ```sql
    SELECT NAME, SQL, CRON FROM BASE.SCHEDULED;
    ```
    | NAME | SQL | CRON |
    | :--- | :--- | :--- |
    | compact_nocturno | CALL BASE.COMPACT('VENTAS', 'CLIENTES') | 0 0 2 * * * |

11. **`BASE.STATISTICS`**
    ```sql
    SELECT QUERY_ID, TYPE, METHOD, ELAPSED_NS, MEMORY_B FROM BASE.STATISTICS;
    ```
    | QUERY_ID | TYPE | METHOD | ELAPSED_NS | MEMORY_B |
    | :--- | :--- | :--- | :--- | :--- |
    | q-10293 | SELECT | resolve | 1450200 | 32768 |

12. **`BASE.CATALOG`**
    ```sql
    SELECT TABLE_CAT, MPP_PARTITION FROM BASE.CATALOG;
    ```
    | TABLE_CAT | MPP_PARTITION |
    | :--- | :--- |
    | BASE | dev1 |

---

## Procedimientos Almacenados Internos (`CALL BASE.<SP>(...)`)

1. **`BASE.COMPACT(SCHEMA, TABLENAME)`** *(Privilegio: `COMPACT` en `BASE`)*
   ```sql
   CALL BASE.COMPACT('VENTAS', 'CLIENTES');
   ```
   *Compacta físicamente registros borrados en `BIN`/`COLUMNS`/`HASHMAP` y reconstruye índices.*
   | OUTPUT_CODE |
   | :--- |
   | OK |

2. **`BASE.SAVE_SNAPSHOT(SNAPSHOT_FILE)`** *(Sin privilegio especial)*
   ```sql
   CALL BASE.SAVE_SNAPSHOT('/backups/snap_ventas.zip');
   ```
   *Exporta todos los esquemas serializados con Kryo a un archivo `.zip`.*
   | OUTPUT_CODE | SNAPSHOT_FILE | TOTAL_SCHEMAS |
   | :--- | :--- | :--- |
   | OK | /backups/snap_ventas.zip | 3 |

3. **`BASE.LOAD_SNAPSHOT(SNAPSHOT_FILE)`** *(Sin privilegio especial)*
   ```sql
   CALL BASE.LOAD_SNAPSHOT('/backups/snap_ventas.zip');
   ```
   *Restaura los esquemas desde el `.zip`, re-atacha providers y sincroniza el offset del WAL.*
   | OUTPUT_CODE |
   | :--- |
   | OK |

4. **`BASE.DISK_USAGE()`** *(Sin privilegio especial)*
   ```sql
   CALL BASE.DISK_USAGE();
   ```
   | USED_DISK_GB | FREE_DISK_GB | TOTAL_DISK_GB | USABLE_DISK_GB |
   | :--- | :--- | :--- | :--- |
   | 120 | 380 | 500 | 375 |

5. **`BASE.MEMORY_USAGE()`** *(Sin privilegio especial)*
   ```sql
   CALL BASE.MEMORY_USAGE();
   ```
   | USED_MEMORY_MB | FREE_MEMORY_MB | TOTAL_MEMORY_MB | MAX_MEMORY_MB |
   | :--- | :--- | :--- | :--- |
   | 215 | 297 | 512 | 4096 |

6. **`BASE.GET_ENV(ENVNAME)`** *(Sin privilegio especial)*
   ```sql
   CALL BASE.GET_ENV('JAVA_HOME');
   ```
   | ENVNAME |
   | :--- |
   | C:\Program Files\Java\jdk-21 |

7. **`BASE.GET_PROP(PROPNAME)`** *(Sin privilegio especial)*
   ```sql
   CALL BASE.GET_PROP('server.port');
   ```
   | PROPNAME |
   | :--- |
   | 8080 |

8. **`BASE.CREATE_API_KEY(NAME, SCHEMA)`** *(Privilegio: `CREATE_API_KEY` en `BASE`)*
   ```sql
   CALL BASE.CREATE_API_KEY('app_web', 'VENTAS');
   ```
   *Genera una API Key para `POST /jdbc/execute`, consultable luego en `BASE.API_KEYS`.*
   | OUTPUT_CODE |
   | :--- |
   | OK |

9. **`BASE.DELETE_API_KEY(NAME)`** *(Privilegio: `CREATE_API_KEY` en `BASE`)*
   ```sql
   CALL BASE.DELETE_API_KEY('app_web');
   ```
   | OUTPUT_CODE |
   | :--- |
   | OK |

10. **`BASE.REGISTER_SERVICE(NAME, URL, USERNAME, PASSWORD)`** *(Privilegio: `REGISTER` en `BASE`)*
    ```sql
    CALL BASE.REGISTER_SERVICE('MI_MYSQL', 'hikari:jdbc:mysql://localhost:3306/db', 'root', 'secreto');
    ```
    *Registra un datasource externo para usar en `CREATE VIEW ... WITH('MI_MYSQL')`. Si la URL inicia con `hikari:`, usa un pool `HikariDataSource`; de lo contrario, conecta vía `DriverManager`. Ver [Datasources Externos y Drivers JDBC](#datasources-externos-y-drivers-jdbc-ejemplo-con-oracle).*

    | OUTPUT_CODE |
    | :--- |
    | OK |

11. **`BASE.SCHEDULE(NAME, CRONSTR, SQLSTR)`** *(Privilegio: `SCHEDULE` en `BASE`)*
    ```sql
    CALL BASE.SCHEDULE('compact_nocturno', '0 0 2 * * *', 'CALL BASE.COMPACT(''VENTAS'', ''CLIENTES'')');
    ```
    | OUTPUT_CODE |
    | :--- |
    | OK |

12. **`BASE.UNSCHEDULE(NAME)`** *(Privilegio: `SCHEDULE` en `BASE`)*
    ```sql
    CALL BASE.UNSCHEDULE('compact_nocturno');
    ```
    | OUTPUT_CODE |
    | :--- |
    | OK |

13. **`BASE.SHOW_PROCEDURE(OWNER, PROCEDURENAME)`** *(Privilegio: `DESCRIBE` en `<OWNER>`)*
    ```sql
    CALL BASE.SHOW_PROCEDURE('VENTAS', 'REGISTRAR_CLIENTE');
    ```
    | DESCRIBE |
    | :--- |
    | {NAME=REGISTRAR_CLIENTE, BODY=..., PARAMETERS=...} |

14. **`BASE.DELETE_PROCEDURE(OWNER, PROCEDURENAME)`** *(Privilegio: `DROP_PROCEDURE` en `<OWNER>`)*
    ```sql
    CALL BASE.DELETE_PROCEDURE('VENTAS', 'REGISTRAR_CLIENTE');
    ```
    | OUTPUT_CODE |
    | :--- |
    | OK |

---

## Datasources Externos y Drivers JDBC (Ejemplo con Oracle)

### ¿Cómo funciona la conexión externa?
1. **`BASE.REGISTER_SERVICE(NAME, URL, USERNAME, PASSWORD)`** guarda los metadatos de conexión en `ExternalService`.
2. Al crear o consultar una vista con `CREATE VIEW ... AS SELECT ... WITH('<NAME>')`, `DatasourceExternalConfig.getConnection(...)` evalúa la `URL`:
   * **Con prefijo `hikari:`** (recomendado en producción, ej. `hikari:jdbc:oracle:thin:@//host:1521/ORCLPDB1`): remueve `hikari:` y gestiona un pool **`HikariDataSource`** cacheado por URL (usando `hikari.datasource.*` de `application.properties`).
   * **Sin prefijo `hikari:`** (ej. `jdbc:mysql://...` o `jdbc:oracle:thin:...`): abre la conexión directamente con **`DriverManager.getConnection(...)`**.
3. En ambos casos, **el driver JDBC del motor destino debe estar en el classpath** de `jdbcservice2` (descubierto automáticamente vía `META-INF/services/java.sql.Driver`).

### ¿Qué drivers vienen incluidos y cómo agregar uno externo?
Por defecto, `pom.xml` incluye **`mysql-connector-j`** (MySQL), **`sqlite-jdbc`** (SQLite) y **`postgresql`** (PostgreSQL). Para conectarse a otros motores (como **Oracle** o SQL Server), debes disponibilizar su JAR de una de estas dos formas:

#### Opción A: Agregarlo en `pom.xml` y recompilar (recomendado)
Agrega la dependencia en `pom.xml` (por ejemplo, para Oracle):
```xml
<dependency>
    <groupId>com.oracle.database.jdbc</groupId>
    <artifactId>ojdbc11</artifactId>
    <version>23.4.0.24.05</version>
</dependency>
```
Luego vuelve a empaquetar:
```powershell
.\mvnw.cmd clean package -DskipTests
```

#### Opción B: Cargar el JAR externo sin recompilar (`PropertiesLauncher`)
El fat JAR estándar de Spring Boot ignora `-cp` cuando se ejecuta con `-jar`. Para cargar `ojdbc11.jar` desde una carpeta externa `libs/`, inicia el servicio usando `PropertiesLauncher`:
```powershell
java -Dloader.path=libs/ -cp target\jdbcservice2-0.0.1-SNAPSHOT.jar org.springframework.boot.loader.launch.PropertiesLauncher
```

---

### Ejemplo completo: conectarse a Oracle

1. **Disponibilizar `ojdbc11.jar`** mediante Opción A o Opción B.
2. **Registrar el servicio en `jdbcservice2`** (usando `hikari:` para habilitar el pool de conexiones):
   ```sql
   CALL BASE.REGISTER_SERVICE(
       'MI_ORACLE',
       'hikari:jdbc:oracle:thin:@//192.168.1.50:1521/ORCLPDB1',
       'usuario_ora',
       'secreto'
   );
   ```
   | OUTPUT_CODE |
   | :--- |
   | OK |

3. **Verificar el registro en `BASE.SERVICES`**:
   ```sql
   SELECT NAME, URL, USER FROM BASE.SERVICES WHERE NAME = 'MI_ORACLE';
   ```
   | NAME | URL | USER |
   | :--- | :--- | :--- |
   | MI_ORACLE | hikari:jdbc:oracle:thin:@//192.168.1.50:1521/ORCLPDB1 | usuario_ora |

4. **Crear la vista externa y consultarla**:
   ```sql
   CREATE VIEW VENTAS.V_CLIENTES_ORA AS
   SELECT ID, NOMBRE, FECHA_ALTA
   FROM CLIENTES_ORA
   WITH('MI_ORACLE');

   SELECT ID, NOMBRE, FECHA_ALTA FROM VENTAS.V_CLIENTES_ORA;
   ```
   | ID | NOMBRE | FECHA_ALTA |
   | :--- | :--- | :--- |
   | 101 | Empresa Sur | 1797868800000 |

> **Nota sobre tipos de datos en Oracle (`ExternalService.sqlTypeToInternal`)**:
> El motor mapea automáticamente `VARCHAR2`, `CHAR`, `VARCHAR`, `NUMERIC`, `INTEGER`, `DECIMAL`, `FLOAT`, `DATE` y `TIMESTAMP`. Si una columna en Oracle es de tipo `NUMBER` y el driver reporta el nombre literal `NUMBER` en `ResultSetMetaData`, envuélvela con `CAST` en el `SELECT` de la vista (por ejemplo, `CAST(MONTO AS DECIMAL(18,2))` o `CAST(ID AS NUMERIC(10))`) para evitar `Unsupported SQL type: NUMBER`.
