package cl.telemodem.jdbcservice2.domain.procedures.sp;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

import org.apache.calcite.sql.type.SqlTypeName;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;

public class GetPropProcedure extends ProcedureExecutor {
    
    private static final Logger log = LoggerFactory.getLogger(GetPropProcedure.class);
    private static final String EXTERNAL_PROPERTIES_PATH = "./application.properties"; // Cambia esta ruta

    public Object run(String propname) {
        Properties properties = new Properties();
        Path externalPath = Paths.get(EXTERNAL_PROPERTIES_PATH);

        // Intentar cargar desde el archivo externo
        if (Files.exists(externalPath) && Files.isReadable(externalPath)) {
            try (InputStream fis = Files.newInputStream(externalPath)) {
                properties.load(fis);
                log.info("Loaded properties from external file: " + EXTERNAL_PROPERTIES_PATH);
                return properties.getProperty(propname, ""); // Retornar el valor o vacío si no existe
            } catch (IOException e) {
                log.warn("Error loading external properties: {}", e.getMessage());
            }
        }

        // Si falla, intentar cargar desde el JAR
        try (InputStream internalStream = getClass().getClassLoader().getResourceAsStream("application.properties")) {
            if (internalStream == null) {
                throw new IOException("application.properties not found inside JAR");
            }
            properties.load(internalStream);
            log.info("Loaded properties from internal JAR.");
            return properties.getProperty(propname, ""); // Retornar el valor o vacío si no existe
        } catch (IOException e) {
            log.error("Error loading internal properties: {}", e.getMessage());
            return ""; // Manejo de error, puedes lanzar excepción si prefieres
        }
    }

	@Override
	public String getComments() {
		return "obtiene una propiedad desde archivo de properties";
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		//obtener los typos de los parametros de entrada en formato compatible con calcite
		Map<String, SqlTypeName> map = new HashMap<>();
		map.put("PROPNAME", SqlTypeName.VARCHAR);
		return map;
	}
}
