# Control de Versiones

## Identificación del Artefacto
* **GroupId**: `cl.telemodem`
* **ArtifactId**: `jdbcservice2`
* **Versión actual**: `0.0.1-SNAPSHOT`
* **Java**: `21` (compilación `release 21`)
* **Licencia**: Elastic License 2.0 (ELv2)

## Historial Reciente de Cambios (Git)
| Commit | Fecha | Descripción |
| :--- | :--- | :--- |
| `02312e5` | 2026-08-29 | Soporte de Docker (`Dockerfile` multi-stage y `.dockerignore`) |
| `06c2344` | 2025-10-13 | Case-insensitive `INSERT` en `ResponseSerializer` |
| `96dd1e8` | 2025-10-08 | Implementación de `soft_delete` y `compact` en providers en memoria |
| `88e97bb` | 2025-10-03 | Limpieza en `ReadTable` |
| `5e7dc40` | 2025-10-02 | Ajustes de conversión de tipos y tests SQL |

## Convención de Ramas y Versionamiento Recomendada
* `main`: rama estable lista para empaquetado (`mvn verify -Pmpp`).
* `feature/<nombre>` / `fix/<nombre>`: desarrollo aislado validado con `mvn test jacoco:report`.
* Tags semánticos (`vMAJOR.MINOR.PATCH`) generados al cerrar hitos de funcionalidades o parches críticos.
