# Datasources Externos y Drivers JDBC (Ejemplo con Oracle)

Puedes conectar `jdbcservice2` a bases de datos externas y consultarlas como vistas SQL mediante `CREATE VIEW ... WITH('<NOMBRE_SERVICIO>')`.

## Modos de conexión (`URL`)
Al registrar el servicio con `CALL BASE.REGISTER_SERVICE(NAME, URL, USERNAME, PASSWORD)`, puedes elegir cómo gestionar las conexiones:
* **Con pool de conexiones (recomendado en producción):** antepone `hikari:` a la URL JDBC (ej. `hikari:jdbc:postgresql://host:5432/mi_db` o `hikari:jdbc:oracle:thin:@//host:1521/ORCLPDB1`). Los parámetros del pool se configuran en `application.properties` (`hikari.datasource.*`).
* **Conexión directa:** usa la URL JDBC estándar sin prefijo (ej. `jdbc:mysql://localhost:3306/db`).

## Drivers incluidos y cómo agregar otros (ej. Oracle)
El motor ya incluye soporte listo para usar para **MySQL**, **PostgreSQL** y **SQLite**.

Si necesitas conectarte a otro motor (como **Oracle** o **SQL Server**), debes disponibilizar su driver JDBC de una de estas dos formas:

### Opción A: Agregarlo en `pom.xml` y recompilar (recomendado)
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

### Opción B: Cargar el JAR externo sin recompilar
Coloca el JAR del driver (ej. `ojdbc11.jar`) dentro de una carpeta `libs/` y ejecuta el servicio indicando esa ruta:
```powershell
java -Dloader.path=libs/ -cp target\jdbcservice2-0.0.1-SNAPSHOT.jar org.springframework.boot.loader.launch.PropertiesLauncher
```

---

## Ejemplo completo: conectarse a Oracle

1. **Disponibilizar `ojdbc11.jar`** mediante Opción A o Opción B.
2. **Registrar el servicio** (usando `hikari:` para habilitar el pool de conexiones):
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

3. **Verificar el servicio registrado en `BASE.SERVICES`**:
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

> **Mapeo automático de tipos de Oracle (incluido `NUMBER`)**:
> El motor detecta automáticamente `VARCHAR2`, `NVARCHAR2`, `NUMBER` (como entero o decimal según su precisión y escala), `DATE`, `TIMESTAMP`, etc., sin necesidad de usar `CAST` en el `SELECT` de la vista.
