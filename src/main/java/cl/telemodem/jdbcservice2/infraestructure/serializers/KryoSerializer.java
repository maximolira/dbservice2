package cl.telemodem.jdbcservice2.infraestructure.serializers;

import com.esotericsoftware.kryo.kryo5.Kryo;
import com.esotericsoftware.kryo.kryo5.io.Input;
import com.esotericsoftware.kryo.kryo5.io.Output;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.schemas.JdbcSchema;


public class KryoSerializer {

    private final ThreadLocal<Kryo> kryoLocal = ThreadLocal.withInitial(KryoSerializer::createKryo);

    private static Kryo createKryo() {
        Kryo kryo = new Kryo();
        kryo.setClassLoader(KryoSerializer.class.getClassLoader());
        kryo.register(QueryContextDTO.class);
        kryo.register(java.util.Date.class);
        kryo.register(JdbcSchema.class);
        kryo.register(java.util.ArrayList.class);
        kryo.register(java.util.HashMap.class);
        kryo.register(java.util.List.class);
        kryo.register(java.util.Map.class);
        kryo.register(org.apache.calcite.schema.Function.class);
        kryo.register(org.apache.calcite.schema.Table.class);
        kryo.register(org.apache.calcite.schema.impl.AbstractSchema.class);
        kryo.register(com.google.common.collect.ArrayListMultimap.class);
        kryo.register(com.google.common.collect.Multimap.class);
        kryo.register(cl.telemodem.jdbcservice2.infraestructure.output.procedures.CustomProcedure.class);
        kryo.register(cl.telemodem.jdbcservice2.domain.schemas.BaseSchema.class);
        kryo.register(cl.telemodem.jdbcservice2.domain.services.EngineService.class);
        kryo.register(cl.telemodem.jdbcservice2.domain.catalog.ProcedureTables.class);
        kryo.register(cl.telemodem.jdbcservice2.domain.catalog.CatalogTable.class);
        kryo.register(cl.telemodem.jdbcservice2.domain.catalog.TablesTable.class);
        kryo.register(cl.telemodem.jdbcservice2.domain.catalog.ColumnsTable.class);
        kryo.register(cl.telemodem.jdbcservice2.domain.catalog.SchemasTable.class);
        kryo.register(cl.telemodem.jdbcservice2.domain.catalog.DatatypesTable.class);
        kryo.register(cl.telemodem.jdbcservice2.domain.catalog.PrivilegesTable.class);
        kryo.setRegistrationRequired(false);
        return kryo;
    }

    // Serializar objeto a byte[]
    public byte[] serialize(Object obj) {
        try (Output output = new Output(1024, -1)) { // buffer inicial de 1 KB, sin límite
            kryoLocal.get().writeClassAndObject(output, obj);
            return output.toBytes();
        }
    }

    // Deserializar byte[] a objeto
    public <T> T deserialize(byte[] bytes, Class<T> clazz) {
        try (Input input = new Input(bytes)) {
            Object obj = kryoLocal.get().readClassAndObject(input);
            return clazz.cast(obj);
        }
    }
}
