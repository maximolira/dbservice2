package cl.telemodem.jdbcservice2.unit.core;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.sql.Date;
import java.sql.Timestamp;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import cl.telemodem.jdbcservice2.domain.core.GenericConverter;
import cl.telemodem.jdbcservice2.domain.core.WALQueryHandler;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import cl.telemodem.jdbcservice2.domain.services.ProfileService;
import cl.telemodem.jdbcservice2.domain.statements.DropTableStatement;
import cl.telemodem.jdbcservice2.infraestructure.serializers.KryoSerializer;

class CoreAndStatementsHardeningTest {

    @Test
    void walQueryHandlerResolvesDescribeAndWithHints() {
        WALQueryHandler handler = new WALQueryHandler();

        QueryContextDTO dto1 = new QueryContextDTO();
        dto1.setQuery("DESCRIBE SELECT * FROM T WITH(NO_MVCC, NODE node-2)");
        handler.resolveDescribe(dto1);
        assertTrue(dto1.getCollectStatistics());
        assertEquals("SELECT * FROM T WITH(NO_MVCC, NODE node-2)", dto1.getQuery());

        handler.resolveWith(dto1);
        assertFalse(dto1.getWithMvcc());
        assertEquals("node-2", dto1.getAffectedNode());
        assertEquals("SELECT * FROM T", dto1.getQuery());

        // Non-SELECT with WITH(...) is not stripped
        QueryContextDTO dto2 = new QueryContextDTO();
        dto2.setQuery("INSERT INTO T VALUES (1)");
        handler.resolveDescribe(dto2);
        assertFalse(dto2.getCollectStatistics());
        handler.resolveWith(dto2);
        assertTrue(dto2.getWithMvcc());
        assertEquals("all", dto2.getAffectedNode());
    }

    @Test
    void genericConverterHandlesAllSupportedTypesAndInvalidValues() {
        assertEquals("abc", new GenericConverter(String.class).apply("'abc'"));
        assertEquals(42, new GenericConverter(Integer.class).apply("42"));
        assertEquals(3.14, new GenericConverter(Double.class).apply("3.14"));
        assertEquals(true, new GenericConverter(Boolean.class).apply("true"));
        assertEquals(123L, new GenericConverter(Long.class).apply("123"));
        assertNotNull(new GenericConverter(Date.class).apply("2026-01-15"));
        assertNotNull(new GenericConverter(Timestamp.class).apply("2026-01-15 10:20:30"));
        assertNotNull(new GenericConverter(Timestamp.class).apply("2026-01-15 10:20:30.5"));
        assertEquals("raw", new GenericConverter(Object.class).apply("raw"));

        assertThrows(NumberFormatException.class, () -> new GenericConverter(Integer.class).apply("nope"));
        assertThrows(IllegalArgumentException.class, () -> new GenericConverter(Date.class).apply("bad-date"));
    }

    @Test
    void kryoSerializerRoundTripsAndFailsOnCorruptBytes() {
        KryoSerializer kryo = new KryoSerializer();
        QueryContextDTO dto = new QueryContextDTO();
        dto.setQueryId("k1");
        dto.setQuery("SELECT 1");

        byte[] bytes = kryo.serialize(dto);
        QueryContextDTO back = kryo.deserialize(bytes, QueryContextDTO.class);
        assertEquals("k1", back.getQueryId());
        assertEquals("SELECT 1", back.getQuery());

        assertThrows(Exception.class, () -> kryo.deserialize(new byte[]{0x01, 0x02}, QueryContextDTO.class));
    }

    @Test
    void dropTableIsAbleToEnforcesPermissionsAndRejectsInvalidStatements() {
        ProfileService pservice = mock(ProfileService.class);
        DropTableStatement stmt = new DropTableStatement();
        ReflectionTestUtils.setField(stmt, "pservice", pservice);

        when(pservice.isAbleTo("DROP", "SALES", "ADMIN")).thenReturn(true);
        when(pservice.isAbleTo("DROP", "ADMIN", "ADMIN")).thenReturn(false);

        QueryContextDTO q1 = new QueryContextDTO();
        q1.setQuery("DROP TABLE SALES.ORDERS");
        q1.setOwner("admin");
        assertTrue(stmt.isAbleTo(q1));

        QueryContextDTO q2 = new QueryContextDTO();
        q2.setQuery("DROP TABLE ORDERS");
        q2.setOwner("admin");
        assertFalse(stmt.isAbleTo(q2));

        QueryContextDTO qView = new QueryContextDTO();
        qView.setQuery("DROP VIEW V1");
        qView.setOwner("admin");
        assertThrows(IllegalAccessError.class, () -> stmt.isAbleTo(qView));

        QueryContextDTO qBad = new QueryContextDTO();
        qBad.setQuery("NOT VALID SQL");
        qBad.setOwner("admin");
        assertThrows(IllegalAccessError.class, () -> stmt.isAbleTo(qBad));
    }
}
