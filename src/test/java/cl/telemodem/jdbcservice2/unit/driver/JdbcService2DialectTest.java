package cl.telemodem.jdbcservice2.unit.driver;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.sql.Driver;
import java.util.ServiceLoader;
import java.util.stream.StreamSupport;

import org.hibernate.dialect.Dialect;
import org.hibernate.dialect.pagination.LimitOffsetLimitHandler;
import org.hibernate.dialect.sequence.NoSequenceSupport;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolver;
import org.hibernate.type.SqlTypes;
import org.junit.jupiter.api.Test;

import cl.telemodem.jdbcservice2.infraestructure.jdbc.JDBCDriver;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.hibernate.JdbcService2Dialect;
import cl.telemodem.jdbcservice2.infraestructure.jdbc.hibernate.JdbcService2DialectResolver;

class JdbcService2DialectTest {

	static class TestableJdbcService2Dialect extends JdbcService2Dialect {
		String exposedColumnType(int sqlTypeCode) {
			return super.columnType(sqlTypeCode);
		}
	}

	@Test
	void testDialectResolverMatchesJdbcService2CaseInsensitive() {
		JdbcService2DialectResolver resolver = new JdbcService2DialectResolver();

		for (String name : new String[] { "jdbcservice2", "JDBCSERVICE2", "JdbcService2" }) {
			DialectResolutionInfo matchingInfo = mock(DialectResolutionInfo.class);
			when(matchingInfo.getDatabaseName()).thenReturn(name);
			Dialect resolved = resolver.resolveDialect(matchingInfo);
			assertInstanceOf(JdbcService2Dialect.class, resolved);
		}

		DialectResolutionInfo otherInfo = mock(DialectResolutionInfo.class);
		when(otherInfo.getDatabaseName()).thenReturn("PostgreSQL");
		assertNull(resolver.resolveDialect(otherInfo));

		DialectResolutionInfo nullInfo = mock(DialectResolutionInfo.class);
		when(nullInfo.getDatabaseName()).thenReturn(null);
		assertNull(resolver.resolveDialect(nullInfo));
	}

	@Test
	void testDialectCapabilitiesAndColumnTypes() {
		TestableJdbcService2Dialect dialect = new TestableJdbcService2Dialect();
		assertSame(LimitOffsetLimitHandler.INSTANCE, dialect.getLimitHandler());
		assertSame(NoSequenceSupport.INSTANCE, dialect.getSequenceSupport());
		assertTrue(dialect.supportsIfExistsBeforeTableName());
		assertEquals("SELECT CURRENT_TIMESTAMP", dialect.getCurrentTimestampSelectString());

		assertEquals("BOOLEAN", dialect.exposedColumnType(SqlTypes.BOOLEAN));
		assertEquals("INTEGER", dialect.exposedColumnType(SqlTypes.INTEGER));
		assertEquals("BIGINT", dialect.exposedColumnType(SqlTypes.BIGINT));
		assertEquals("DOUBLE", dialect.exposedColumnType(SqlTypes.DOUBLE));
		assertEquals("DECIMAL", dialect.exposedColumnType(SqlTypes.DECIMAL));
		assertEquals("DATE", dialect.exposedColumnType(SqlTypes.DATE));
		assertEquals("TIME", dialect.exposedColumnType(SqlTypes.TIME));
		assertEquals("TIMESTAMP", dialect.exposedColumnType(SqlTypes.TIMESTAMP));
		assertEquals("VARCHAR", dialect.exposedColumnType(SqlTypes.VARCHAR));
	}

	@Test
	void testServiceLoaderDiscoversDriverAndDialectResolver() {
		boolean driverFound = StreamSupport.stream(ServiceLoader.load(Driver.class).spliterator(), false)
				.anyMatch(d -> d instanceof JDBCDriver);
		assertTrue(driverFound, "META-INF/services/java.sql.Driver must register JDBCDriver");

		boolean resolverFound = StreamSupport.stream(ServiceLoader.load(DialectResolver.class).spliterator(), false)
				.anyMatch(r -> r instanceof JdbcService2DialectResolver);
		assertTrue(resolverFound, "META-INF/services/org.hibernate.engine.jdbc.dialect.spi.DialectResolver must register JdbcService2DialectResolver");
	}
}
