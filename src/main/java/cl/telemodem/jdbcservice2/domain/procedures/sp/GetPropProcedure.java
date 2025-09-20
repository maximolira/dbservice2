package cl.telemodem.jdbcservice2.domain.procedures.sp;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.apache.calcite.sql.type.SqlTypeName;
import cl.telemodem.jdbcservice2.domain.core.QueryResultIterator;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.procedures.VolatileProcedure;
import cl.telemodem.jdbcservice2.domain.types.ProcedureExecutor;


public class GetPropProcedure extends ProcedureExecutor implements VolatileProcedure {
    
	@Override
	public String getComments() {
		return "obtiene una propiedad desde archivo de properties";
	}

	@Override
	public LinkedHashMap<String, SqlTypeName> getTypes() {
		//obtener los typos de los parametros de entrada en formato compatible con calcite
		LinkedHashMap<String, SqlTypeName> map = new LinkedHashMap<>();
		map.put("PROPNAME", SqlTypeName.VARCHAR);
		return map;
	}

	@Override
	public QueryResultIterator run(QueryContextDTO contextq, Map<String, Object> params,Long snapshot) {
		Properties properties = new Properties();
        try (InputStream internalStream = getClass().getClassLoader().getResourceAsStream("application.properties")) {
            if (internalStream == null) {
                throw new IOException("application.properties not found inside JAR");
            }
            properties.load(internalStream);
            String propvalue = properties.getProperty(params.get("PROPNAME").toString(), ""); // Retornar el valor o vacío si no existe
            
            return new QueryResultIterator(
				    List.of(Map.of("PROPNAME", propvalue)),
				    List.of(new QueryResultIterator.ColumnMeta("PROPNAME", "VARCHAR", propvalue.length(), false))
			);
        } catch (Exception e) {
        	throw new RuntimeException(e);
        }
	}
}
