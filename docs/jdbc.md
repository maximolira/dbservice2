# Driver JDBC y API REST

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

## Uso vía API REST (con API Key)
```bash
curl -X POST http://localhost:8080/jdbc/execute \
  -H "Authorization: Bearer <TU_API_KEY>" \
  -H "Content-Type: application/json" \
  -d '{"sql": "SELECT * FROM BASE.TABLES"}'
```

## Uso desde otro servicio Spring Boot (Spring JDBC / HikariCP)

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
