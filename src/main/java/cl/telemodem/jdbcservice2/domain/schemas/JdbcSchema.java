package cl.telemodem.jdbcservice2.domain.schemas;

import java.util.HashMap;
import java.util.Map;
import org.apache.calcite.schema.Function;
import org.apache.calcite.schema.Table;
import org.apache.calcite.schema.impl.AbstractSchema;
import com.google.common.collect.ArrayListMultimap;
import com.google.common.collect.Multimap;

import lombok.Getter;
import lombok.Setter;

public class JdbcSchema  extends AbstractSchema {

	@Getter
	@Setter
	protected String name;
	
	@Getter
	@Setter
	protected String pwd;
	
	@Getter
	@Setter
	protected Map<String, Table> tableMap = new HashMap<>();
	
	@Getter
	@Setter
	protected Multimap<String, Function> functionMap = ArrayListMultimap.create();
	
	@Getter
	@Setter
	private Map<String, String> columnComments = new HashMap<>();
	
	@Override
    protected Multimap<String, Function> getFunctionMultimap() {   
        return functionMap;
    }
}
