package cl.telemodem.jdbcservice2.domain.types;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.calcite.DataContext;
import org.apache.calcite.rex.RexNode;
import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.domain.services.ExternalService;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import cl.telemodem.jdbcservice2.infraestructure.confs.DatasourceExternalConfig;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;

public class ExternalView extends ReadTable {
	private final String jdbcUrl;
    private final String jdbcUser;
    private final String jdbcPwd;
    private final String sqlQuery;
	public ExternalView(String owner, String tablename, String jdbcUrl, String jdbcUser, String jdbcPwd, String sqlQuery) {
		 this.jdbcUrl = jdbcUrl;
	     this.jdbcUser = jdbcUser;
	     this.jdbcPwd = jdbcPwd;
	     this.sqlQuery = sqlQuery;
	     this.owner = owner;
	     this.tablename = tablename;
	}
	
	@Override
	public String getComments() {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public Map<String, SqlTypeName> getTypes() {
		Map<String, SqlTypeName> types = new HashMap<>();
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var service =  appCtx.getBean("externalService", ExternalService.class);
       
        	try(Connection connection = DatasourceExternalConfig.getConnection(jdbcUrl, createConnectionProperties())){
                Statement statement = connection.createStatement();
                String rquery = "";
                if (sqlQuery.toUpperCase().contains("WHERE")) {
                    // Reemplazar "WHERE" con "WHERE 1 = 0 AND"
                    rquery = sqlQuery.replaceFirst("(?i)WHERE", "WHERE 1 = 0 AND");
                } else {
                	net.sf.jsqlparser.statement.Statement stmt1 = CCJSqlParserUtil.parse(sqlQuery);
                	Select sel = (Select) stmt1;
                	PlainSelect plainSelect = (PlainSelect) sel;                	
                    EqualsTo whereCondition = new EqualsTo();
                    whereCondition.setLeftExpression(new LongValue(1)); // 1
                    whereCondition.setRightExpression(new LongValue(0)); // 0
                    plainSelect.setWhere(whereCondition);
                    rquery = plainSelect.toString();
                }
                ResultSet resultSet = statement.executeQuery(rquery);
                ResultSetMetaData metaData = resultSet.getMetaData();
                for (int i = 1; i <= metaData.getColumnCount(); i++) {
                    String columnName = metaData.getColumnLabel(i); // Get column label
                    String columnType = metaData.getColumnTypeName(i);
                    int jdbcType = metaData.getColumnType(i);
                    int precision = metaData.getPrecision(i);
                    int scale = metaData.getScale(i);
                    types.put(columnName, service.mapExternalTypeToInternal(columnType, jdbcType, precision, scale));
                }
                types.put("MPP_PARTITION", SqlTypeName.VARCHAR);
          
        } catch (Exception e) {
        	e.printStackTrace();
        	throw new RuntimeException(e);
        }
        return types;
	}
	private java.util.Properties createConnectionProperties() {
        java.util.Properties properties = new java.util.Properties();
        properties.put("user", jdbcUser);
        properties.put("password", jdbcPwd);
        return properties;
    }
	@Override
	public List<Object[]> select(DataContext root, List<RexNode> filters) {
		List<Object[]> rows = new ArrayList<>();
		ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
		var service =  appCtx.getBean("externalService", ExternalService.class);
		var engine =  appCtx.getBean("engineService", EngineService.class);
        try {
        	try(Connection connection = DatasourceExternalConfig.getConnection(jdbcUrl, createConnectionProperties())){

                Statement statement = connection.createStatement();
                ResultSet resultSet = statement.executeQuery(this.sqlQuery);
                ResultSetMetaData metaData = resultSet.getMetaData();
                int columnCount = metaData.getColumnCount()+1;
                Map<String, SqlTypeName> columnTypes = getTypes();
                List<String> columnNames = new ArrayList<>(columnTypes.keySet());
                
                Integer counter = 0;
                while (resultSet.next()) {
                    Object[] row = new Object[columnCount];
                    for (int i = 0; i < columnNames.size(); i++) {
                        String columnName = columnNames.get(i);
                        if(columnName.equals("MPP_PARTITION")) {
                        	row[i] = engine.getClusterID();
                        } else {
                        	int columnIndex = getColumnIndex(metaData, columnName);
                            Object value = resultSet.getObject(columnIndex);
                            row[i] = service.extractValue(value,columnTypes.get(columnName) );	
                        }
                        
                    }
                    rows.add(row);
                    counter++;
                }
            }
        } catch (Exception e) {
        	throw new RuntimeException(e);
        }
        return rows;
	}
	private int getColumnIndex(ResultSetMetaData metaData, String columnName) throws Exception {
	        for (int i = 1; i <= metaData.getColumnCount(); i++) {
	            if (metaData.getColumnLabel(i).equalsIgnoreCase(columnName)) {
	                return i;
	            }
	        }
	        throw new IllegalArgumentException("Column not found: " + columnName); 
	}

	@Override
	public String getTableType() {
		return "VIEW";
	}
}
