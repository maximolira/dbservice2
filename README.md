# jdbcservice2

Motor de base de datos SQL distribuido (MPP) y embebible escrito en **Java 21 + Spring Boot 3.5.4**, con optimización y ejecución relacional sobre **Apache Calcite**, evaluación de reglas con **Drools**, parsing SQL con **JSQLParser**, persistencia mediante **Write-Ahead Log (WAL)** binario serializado con **Kryo**, coordinación de clúster sobre **Hazelcast**, replicación por **WebSocket/STOMP** y un **Driver JDBC propio** compatible con `java.sql.*`.

---

## Documentación

La documentación completa está organizada en [`docs/`](docs/) y preparada para **GitHub Pages** con **Docsify** (sin paso de compilación):

* **Sitio en GitHub Pages:** https://maximolira.github.io/dbservice2/ *(habilitar en `Settings > Pages > Deploy from a branch` seleccionando `main` y `/docs`)*
* [Control de Versiones](docs/versiones.md)
* [Arquitectura y Funcionamiento](docs/arquitectura.md)
* [Despliegue y Ambientes (Normal, Docker y MPP)](docs/despliegue.md)
* [Driver JDBC y API REST](docs/jdbc.md)
* [Referencia SQL y Catálogo `BASE.*`](docs/sql.md)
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

