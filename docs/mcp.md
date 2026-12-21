# Integración con Agentes de IA mediante MCP

`jdbcservice2` incluye un servidor **Model Context Protocol (MCP)** integrado sobre **Spring AI (`spring-ai-starter-mcp-server-webmvc`)** utilizando el transporte **Streamable HTTP** en el endpoint `/mcp`. Esto permite que agentes de IA (como Antigravity u otros clientes MCP compatibles) inspeccionen esquemas y ejecuten consultas SQL directamente sobre el motor.

## Herramientas MCP Expuestas (`JdbcMcpToolsService`)

| Herramienta | Parámetros | Descripción |
| :--- | :--- | :--- |
| `execute_sql` | `sql` (requerido), `username` (opcional) | Ejecuta una o más sentencias SQL (`SELECT`, `INSERT`, `UPDATE`, `DELETE`, `CREATE`, etc.) vía `EnginePort.executeStatements(...)` y retorna el resultado en JSON. Si no se indica `username`, usa `default.credentials.username` (`admin`). |
| `list_schemas` | *(ninguno)* | Lista todos los esquemas registrados en `EnginePort.getAllSchemas()` junto con sus tablas. |
| `describe_table` | `schemaName` (requerido), `tableName` (requerido) | Retorna los nombres de columnas, tipos SQL y nulabilidad de la tabla indicada. |

## Configuración en `application.properties`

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

## Cómo Conectar con Antigravity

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
