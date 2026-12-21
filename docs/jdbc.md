# Driver JDBC, Hibernate/JPA y API REST (OpenAPI)

El driver se encuentra en `cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCDriver` y acepta URLs con prefijo **`jdbc:service:`** (por ejemplo, `jdbc:service:localhost:8080` o `jdbc:service:localhost:8081`).

## Propiedades de Conexión
* `user`: Nombre de usuario / esquema (ej. `admin`).
* `password`: Contraseña del usuario.
* `direct` (opcional, `"true"` | `"false"`, default `"false"`):
  * `"false"`: Si te conectas a un nodo follower, el servidor responde con la URL del líder y `JDBCConnection` redirige automáticamente (hasta 3 saltos).
  * `"true"`: Fuerza ejecución directa en el nodo indicado; si un follower intenta redirigir, lanza `SQLException`.

## Ejemplos de Uso en Java

### Conexión Básica y `Statement`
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

### Uso de `PreparedStatement` (Reutilizable y con Escape Seguro)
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

### Conexión Directa (`direct=true`) a un Nodo Específico
```java
Properties props = new Properties();
props.setProperty("user", "admin");
props.setProperty("password", "admin");
props.setProperty("direct", "true");

Connection directConn = DriverManager.getConnection("jdbc:service:localhost:8082", props);
```

## Uso vía API REST (con API Key) y Swagger / OpenAPI
```bash
curl -X POST http://localhost:8080/jdbc/execute \
  -H "Authorization: Bearer <TU_API_KEY>" \
  -H "Content-Type: application/json" \
  -d '{"sql": "SELECT * FROM BASE.TABLES"}'
```

La API REST cuenta con documentación interactiva generada con **OpenAPI 3 (`springdoc-openapi`)**:
* **Swagger UI**: `http://localhost:8080/swagger-ui.html` (botón **Authorize** para ingresar tu API Key Bearer).
* **Esquema OpenAPI JSON**: `http://localhost:8080/v3/api-docs`

## Uso desde otro servicio Spring Boot (Spring JDBC / HikariCP / Hibernate JPA)

1. **Generar el Fat JAR cliente autocontenido** (sin Spring Boot ni motor de servidor; incluye sus dependencias cliente y el SPI de driver y Hibernate):
   ```powershell
   .\mvnw.cmd package -Pdriver -DskipTests
   ```
   Esto genera `target/jdbcservice2-0.0.1-SNAPSHOT-driver.jar` (con `META-INF/services/java.sql.Driver`, `META-INF/services/org.hibernate.engine.jdbc.dialect.spi.DialectResolver` y todas las clases/dependencias del driver cliente, listo también para cargarse directamente en herramientas como **DBeaver** o **DataGrip**).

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

5. **Uso con Hibernate 6+ / Spring Data JPA** *(opcional)*:
   El driver incluye `JdbcService2Dialect` y `JdbcService2DialectResolver`, por lo que Hibernate detecta automáticamente el dialecto al conectarse (`getDatabaseProductName() == "jdbcservice2"`). Si deseas declararlo explícitamente:
   ```properties
   spring.jpa.database-platform=cl.telemodem.jdbcservice2.infraestructure.jdbc.hibernate.JdbcService2Dialect
   ```
