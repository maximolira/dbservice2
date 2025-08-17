package cl.telemodem.jdbcservice2.infraestructure.input.consumer;

import com.esotericsoftware.kryo.kryo5.Kryo;
import com.esotericsoftware.kryo.kryo5.io.Input;
import com.esotericsoftware.kryo.kryo5.io.Output;

import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;

public class KryoSerializer {

    private final Kryo kryo;

    public KryoSerializer() {
        this.kryo = new Kryo();
        kryo.register(QueryContextDTO.class);
        kryo.register(java.util.Date.class);
    }

    // Serializar objeto a byte[]
    public byte[] serialize(Object obj) {
        try (Output output = new Output(1024, -1)) { // buffer inicial de 1 KB, sin límite
            kryo.writeClassAndObject(output, obj);
            return output.toBytes();
        }
    }

    // Deserializar byte[] a objeto
    public <T> T deserialize(byte[] bytes, Class<T> clazz) {
        try (Input input = new Input(bytes)) {
            Object obj = kryo.readClassAndObject(input);
            return clazz.cast(obj);
        }
    }
}
