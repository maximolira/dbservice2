# jdbcservice2

Motor de base de datos SQL distribuido (MPP) y embebible escrito en **Java 21 + Spring Boot 3.5.4**, con optimización y ejecución relacional sobre **Apache Calcite**, evaluación de reglas con **Drools**, parsing SQL con **JSQLParser**, persistencia mediante **Write-Ahead Log (WAL)** binario serializado con **Kryo**, coordinación de clúster sobre **Hazelcast**, replicación por **WebSocket/STOMP**, un **Driver JDBC propio** (empaquetado como Fat JAR con soporte **Hibernate 6+ / JPA**), **API REST documentada con OpenAPI/Swagger**, catálogo **`BASE.*` / `INFORMATION_SCHEMA.*`** y servidor **MCP** integrado.

---

## Documentación

La documentación completa está organizada en [`docs/`](docs/) y preparada para **GitHub Pages** con **Docsify** (sin paso de compilación):

* **Sitio en GitHub Pages:** https://maximolira.github.io/dbservice2/
* [Control de Versiones](docs/versiones.md)
* [Arquitectura y Funcionamiento](docs/arquitectura.md)
* [Despliegue y Ambientes (Normal, Docker y MPP)](docs/despliegue.md)
* [Driver JDBC, Hibernate/JPA y API REST (OpenAPI)](docs/jdbc.md)
* [Referencia SQL y Catálogo `BASE.*` / `INFORMATION_SCHEMA.*`](docs/sql.md)
* [Datasources Externos y Drivers JDBC](docs/datasources.md)
* [Integración con Agentes de IA mediante MCP](docs/mcp.md)

---

## Inicio Rápido

### Requisitos
* **JDK 21** (o superior compatible) configurado en `JAVA_HOME`.
* **Maven Wrapper** incluido (`.\mvnw.cmd` en Windows o `./mvnw` en Linux/macOS).

### Levantar en Modo Normal
```powershell
.\mvnw.cmd spring-boot:run
```

### Levantar con Docker
```bash
docker build -t jdbcservice2:latest .
docker run -d --name jdbcservice2 -p 8080:8080 -p 5701:5701 -v jdbcservice_data:/data jdbcservice2:latest
```

### Ejecutar Tests
```powershell
# Suite unitaria e integración single-node + cobertura JaCoCo
.\mvnw.cmd test jacoco:report

# Suite MPP multi-nodo (3 nodos)
.\mvnw.cmd verify -Pmpp
```

---

## Licencia

Este proyecto está licenciado bajo **Elastic License 2.0 (ELv2)**. Consulta el archivo [LICENSE](LICENSE) para más detalles.

