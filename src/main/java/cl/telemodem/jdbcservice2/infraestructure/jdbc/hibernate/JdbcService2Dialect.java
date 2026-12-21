package cl.telemodem.jdbcservice2.infraestructure.jdbc.hibernate;

import org.hibernate.dialect.DatabaseVersion;
import org.hibernate.dialect.Dialect;
import org.hibernate.dialect.pagination.LimitHandler;
import org.hibernate.dialect.pagination.LimitOffsetLimitHandler;
import org.hibernate.dialect.sequence.NoSequenceSupport;
import org.hibernate.dialect.sequence.SequenceSupport;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo;
import org.hibernate.type.SqlTypes;

/**
 * Hibernate 6+ {@link Dialect} for {@code jdbcservice2} (Apache Calcite SQL engine).
 */
public class JdbcService2Dialect extends Dialect {

	public JdbcService2Dialect() {
		super(DatabaseVersion.make(1, 0));
	}

	public JdbcService2Dialect(DialectResolutionInfo info) {
		super(info);
	}

	@Override
	protected String columnType(int sqlTypeCode) {
		return switch (sqlTypeCode) {
			case SqlTypes.BOOLEAN, SqlTypes.BIT -> "BOOLEAN";
			case SqlTypes.TINYINT, SqlTypes.SMALLINT, SqlTypes.INTEGER -> "INTEGER";
			case SqlTypes.BIGINT -> "BIGINT";
			case SqlTypes.FLOAT, SqlTypes.REAL, SqlTypes.DOUBLE -> "DOUBLE";
			case SqlTypes.NUMERIC, SqlTypes.DECIMAL -> "DECIMAL";
			case SqlTypes.DATE -> "DATE";
			case SqlTypes.TIME -> "TIME";
			case SqlTypes.TIMESTAMP, SqlTypes.TIMESTAMP_WITH_TIMEZONE -> "TIMESTAMP";
			default -> "VARCHAR";
		};
	}

	@Override
	public LimitHandler getLimitHandler() {
		return LimitOffsetLimitHandler.INSTANCE;
	}

	@Override
	public SequenceSupport getSequenceSupport() {
		return NoSequenceSupport.INSTANCE;
	}

	@Override
	public boolean supportsIfExistsBeforeTableName() {
		return true;
	}

	@Override
	public String getCurrentTimestampSelectString() {
		return "SELECT CURRENT_TIMESTAMP";
	}
}
