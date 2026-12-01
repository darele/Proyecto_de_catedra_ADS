package sv.edu.udb.rbo.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static sv.edu.udb.rbo.model.JdbcFalso.fila;

import java.sql.Date;
import java.sql.Time;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import sv.edu.udb.rbo.beans.Permiso;

/**
 * La transacción de DataManager.registrarPermiso contra una base de mentira ({@link JdbcFalso}):
 * confirma todo o no deja nada, y la consulta de permisos compara el prefijo exacto.
 */
class RegistrarPermisoTest {

    /** Un Error (no una Exception) a mitad de la transacción, como un OutOfMemoryError. */
    private static final class FallaGrave extends Error {
        private static final long serialVersionUID = 1L;
    }

    private static final String INSERT_MARCA = "INSERT INTO Marca";
    private static final String INSERT_AUDITORIA = "INSERT INTO auditoria";

    private static Permiso permiso(String inicio, String fin) {
        return new Permiso("E001", Date.valueOf("2026-11-30"),
                Time.valueOf(inicio + ":00"), Time.valueOf(fin + ":00"), "Cita médica");
    }

    /** El empleado existe y ese día ya tiene las marcas de permiso dadas. */
    private static JdbcFalso.Consulta empleadoConPermisos(List<Map<String, Object>> marcasDePermiso) {
        return sql -> {
            if (sql.contains("FOR UPDATE")) {
                return List.of(fila("id_empleado", "E001"));
            }
            if (sql.contains("FROM Marca")) {
                return marcasDePermiso;
            }
            return List.of();
        };
    }

    private static long contar(JdbcFalso base, String prefijo) {
        return base.eventos.stream().filter(e -> e.startsWith(prefijo)).count();
    }

    @Test
    void unPermisoValidoSeConfirmaConSusDosMarcasYSuAuditoria() throws Exception {
        JdbcFalso base = new JdbcFalso(empleadoConPermisos(List.of()), sql -> 1);

        base.dataManager().registrarPermiso(permiso("09:00", "10:00"), "RH01");

        assertEquals(2, contar(base, "actualizacion: " + INSERT_MARCA));
        assertEquals(2, contar(base, "actualizacion: " + INSERT_AUDITORIA));
        assertEquals(-1, base.primero("rollback"));
        assertTrue(base.primero("setAutoCommit(false)") < base.primero("commit"));
        assertTrue(base.primero("commit") < base.ultimo("setAutoCommit(true)"));
    }

    @Test
    void laConsultaDePermisosComparaElPrefijoExacto() throws Exception {
        // Con la collation de la columna (utf8mb4_general_ci, ...) un LIKE común ignora tildes y
        // tomaría por permiso una marca del empleado con "Pérmiso autorizado RH".
        JdbcFalso base = new JdbcFalso(empleadoConPermisos(List.of()), sql -> 1);

        base.dataManager().registrarPermiso(permiso("09:00", "10:00"), "RH01");

        assertTrue(base.eventos.stream().anyMatch(e -> e.startsWith("consulta: ") && e.contains("FROM Marca")
                && e.contains("comentario LIKE CAST(? AS BINARY)")), base.eventos.toString());
    }

    @Test
    void unErrorAMitadDelPermisoSeDeshaceAntesDeRestaurarElAutocommit() {
        // Falla la segunda marca (la salida), cuando la entrada ya se insertó.
        int[] marcas = {0};
        JdbcFalso base = new JdbcFalso(empleadoConPermisos(List.of()), sql -> {
            if (sql.startsWith(INSERT_MARCA) && ++marcas[0] == 2) {
                throw new FallaGrave();
            }
            return 1;
        });

        assertThrows(FallaGrave.class,
                () -> base.dataManager().registrarPermiso(permiso("09:00", "10:00"), "RH01"));

        // Volver a autocommit=1 confirma lo pendiente: el rollback tiene que ir antes.
        assertEquals(-1, base.primero("commit"), base.eventos.toString());
        assertTrue(base.primero("rollback") >= 0, base.eventos.toString());
        assertTrue(base.primero("rollback") < base.ultimo("setAutoCommit(true)"), base.eventos.toString());
    }

    @Test
    void unPermisoQueSeCruzaSeDeshaceYAvisaDuplicado() {
        JdbcFalso base = new JdbcFalso(empleadoConPermisos(List.of(
                fila("id_marca", 1, "hora_marca", Time.valueOf("09:00:00"), "tipo_marca", "entrada"),
                fila("id_marca", 2, "hora_marca", Time.valueOf("11:00:00"), "tipo_marca", "salida"))),
                sql -> 1);

        BaseDatosException e = assertThrows(BaseDatosException.class,
                () -> base.dataManager().registrarPermiso(permiso("10:00", "12:00"), "RH01"));

        assertEquals(BaseDatosException.Tipo.DUPLICADO, e.getTipo());
        assertEquals(DataManager.MENSAJE_PERMISO_CRUZADO, e.getMessage());
        assertEquals(0, contar(base, "actualizacion: "));
        assertEquals(-1, base.primero("commit"));
        assertTrue(base.primero("rollback") >= 0 && base.primero("rollback") < base.ultimo("setAutoCommit(true)"));
    }
}
