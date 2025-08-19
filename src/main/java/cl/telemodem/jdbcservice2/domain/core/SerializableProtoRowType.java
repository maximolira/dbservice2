package cl.telemodem.jdbcservice2.domain.core;

import org.apache.calcite.rel.type.RelDataType;
import org.apache.calcite.rel.type.RelDataTypeFactory;
import org.apache.calcite.rel.type.RelProtoDataType;
import org.apache.calcite.sql.type.SqlTypeName;

import java.util.LinkedHashMap;
import java.util.Map;

public class SerializableProtoRowType implements RelProtoDataType {

    private Map<String, SqlTypeName> columnSchema = new LinkedHashMap<>();

    // Constructor público sin argumentos (obligatorio para Kryo)
    public SerializableProtoRowType() {}

    public SerializableProtoRowType(Map<String, SqlTypeName> columnSchema) {
        this.columnSchema = columnSchema;
    }

    @Override
    public RelDataType apply(RelDataTypeFactory typeFactory) {
        RelDataTypeFactory.Builder builder = typeFactory.builder();
        for (Map.Entry<String, SqlTypeName> entry : columnSchema.entrySet()) {
            RelDataType type = typeFactory.createSqlType(entry.getValue());
            builder
                .add(entry.getKey(), type) 
                .nullable(true);
        }
        return builder.build();
    }

    public void setColumnSchema(Map<String, SqlTypeName> columnSchema) {
        this.columnSchema = columnSchema;
    }

    public Map<String, SqlTypeName> getColumnSchema() {
        return columnSchema;
    }
}
