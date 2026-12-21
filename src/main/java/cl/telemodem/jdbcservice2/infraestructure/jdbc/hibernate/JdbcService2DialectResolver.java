package cl.telemodem.jdbcservice2.infraestructure.jdbc.hibernate;

import org.hibernate.dialect.Dialect;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolver;

/**
 * Automatically resolves {@link JdbcService2Dialect} when Hibernate connects
 * to a {@code jdbcservice2} database.
 */
public class JdbcService2DialectResolver implements DialectResolver {

	private static final long serialVersionUID = 1L;

	@Override
	public Dialect resolveDialect(DialectResolutionInfo info) {
		if ("jdbcservice2".equalsIgnoreCase(info.getDatabaseName())) {
			return new JdbcService2Dialect(info);
		}
		return null;
	}
}
