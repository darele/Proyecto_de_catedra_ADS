package sv.edu.udb.rbo.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static sv.edu.udb.rbo.model.JdbcFalso.fila;

import java.sql.Time;
import java.util.List;
import org.junit.jupiter.api.Test;
import sv.edu.udb.rbo.beans.Empleado;

/** EmpleadoPeer.buscarPorId contra una base de mentira ({@link JdbcFalso}). */
class EmpleadoPeerTest {

    private static Empleado buscarConTarifa(Double tarifa) throws Exception {
        JdbcFalso base = new JdbcFalso(
                sql -> List.of(fila(
                        "id_empleado", "E001",
                        "nombre", "Ana",
                        "Apellido", "Pérez",
                        "tarifa", tarifa,
                        "hora_entrada", Time.valueOf("08:00:00"),
                        "hora_salida", Time.valueOf("17:00:00"),
                        "tiempo_receso", 60,
                        "rol", "Empleado")),
                sql -> 0);
        return EmpleadoPeer.buscarPorId(base.dataManager(), "E001");
    }

    @Test
    void unaTarifaNullSeLeeComoSinTarifa() throws Exception {
        // Antes wasNull() se preguntaba después de leer Apellido, y la tarifa NULL llegaba como
        // 0.0: el cambio de horario de RH decía "La tarifa debe ser mayor que cero." en lugar de
        // "El empleado no tiene una tarifa asignada."
        Empleado empleado = buscarConTarifa(null);
        assertNull(empleado.getTarifa());
        assertEquals("Pérez", empleado.getApellido());
        assertEquals(60, empleado.getTiempoReceso());
    }

    @Test
    void unaTarifaGuardadaSeConserva() throws Exception {
        assertEquals(4.5, buscarConTarifa(4.5).getTarifa());
        // Una tarifa 0 guardada no es lo mismo que no tener tarifa.
        assertEquals(0.0, buscarConTarifa(0.0).getTarifa());
    }
}
