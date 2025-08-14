package cl.telemodem.jdbcservice2.integration;

import org.junit.platform.suite.api.SelectClasses;
import org.junit.platform.suite.api.Suite;
import cl.telemodem.jdbcservice2.integration.tests.*;

@Suite
@SelectClasses({
	SQLCatalogTest.class,
	SQLSchemasTest.class
	
})
public class TestLauncher {

}
