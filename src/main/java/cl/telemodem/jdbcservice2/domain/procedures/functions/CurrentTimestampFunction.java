package cl.telemodem.jdbcservice2.domain.procedures.functions;

import java.time.Instant;
import java.time.ZoneOffset;

public class CurrentTimestampFunction {

	public Object run() {
        return Instant.now().atOffset(ZoneOffset.UTC).toInstant().toEpochMilli();
    }
}
