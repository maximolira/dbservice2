# jdbcservice2

Motor de base de datos SQL distribuido (MPP) y embebible escrito en **Java 21 + Spring Boot 3.5.4**, con optimización y ejecución relacional sobre **Apache Calcite**, evaluación de reglas con **Drools**, parsing SQL con **JSQLParser**, persistencia mediante **Write-Ahead Log (WAL)** binario serializado con **Kryo**, coordinación de clúster sobre **Hazelcast**, replicación por **WebSocket/STOMP**, un **Driver JDBC propio** (Fat JAR con soporte **Hibernate 6+ / JPA**), **API REST con OpenAPI/Swagger**, catálogo **`BASE.*` / `INFORMATION_SCHEMA.*`** y servidor **MCP** integrado.

## Secciones de la Documentación

| Sección | Contenido |
| :--- | :--- |
| [Control de Versiones](versiones.md) | Identificación del artefacto, historial de cambios y convención de ramas. |
| [Arquitectura y Funcionamiento](arquitectura.md) | Stack tecnológico, arquitectura hexagonal, flujo de consultas, motores de almacenamiento y pruebas. |
| [Despliegue y Ambientes](despliegue.md) | Cómo levantar el servidor en modo normal, Docker y clúster MPP multi-nodo. |
| [Driver JDBC, Hibernate/JPA y API REST (OpenAPI)](jdbc.md) | Uso de `JDBCDriver` (Fat JAR), `JdbcService2Dialect` para Hibernate/JPA, API REST `/jdbc/execute`, Swagger UI (`/swagger-ui.html`) e integración con Spring Boot. |
| [Referencia SQL](sql.md) | Sentencias `SELECT`, hints, funciones escalares, DDL, DML, DCL, catálogo `BASE.*` / `INFORMATION_SCHEMA.*` y procedimientos. |
| [Datasources Externos y Drivers JDBC](datasources.md) | Conexión a bases externas (`hikari:` / directa), drivers incluidos y cómo agregar otros (ej. Oracle). |
| [Integración MCP](mcp.md) | Servidor Model Context Protocol (`/mcp`) para conectar agentes de IA como Antigravity. |
