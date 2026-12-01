package sv.edu.udb.rbo.rh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Time;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import sv.edu.udb.rbo.ModoDesarrollo;
import sv.edu.udb.rbo.beans.Empleado;
import sv.edu.udb.rbo.beans.Permiso;
import sv.edu.udb.rbo.beans.Tarifa;

/**
 * Pruebas de la Interfaz de RH, desacopladas de Tomcat y de la base de datos.
 * Agregue aquí un caso por cada action nuevo que registre en RHServlet.resolverVista.
 */
class RHServletTest {

    @Test
    void sinActionOConActionDesconocidoMuestraLaPortada() {
        assertEquals(RHServlet.VISTA_INICIO, RHServlet.resolverVista(null));
        assertEquals(RHServlet.VISTA_INICIO, RHServlet.resolverVista("inicio"));
        assertEquals(RHServlet.VISTA_INICIO, RHServlet.resolverVista("noExiste"));
    }

    @Test
    void actionsMuestranSuVista() {
        assertEquals(RHServlet.VISTA_EMPLEADOS, RHServlet.resolverVista("empleados"));
        assertEquals(RHServlet.VISTA_TARIFAS, RHServlet.resolverVista("tarifas"));
        assertEquals(RHServlet.VISTA_PERMISOS, RHServlet.resolverVista("permisos"));
    }

    @Test
    void soloRHYAdminPuedenEntrar() {
        assertTrue(RHServlet.puedeEntrar(new Empleado("R1", "Rita", "Gómez", "RH")));
        assertTrue(RHServlet.puedeEntrar(new Empleado("A1", "Ana", "López", "admin")));
        assertTrue(RHServlet.puedeEntrar(ModoDesarrollo.rhDePrueba()));
        assertFalse(RHServlet.puedeEntrar(new Empleado("E1", "Luis", "Pérez", "Empleado")));
        assertFalse(RHServlet.puedeEntrar(new Empleado("C1", "Carla", "Ruiz", "Contabilidad")));
        assertFalse(RHServlet.puedeEntrar(null));
    }

    @Test
    void tarifaValidaArmaElBean() {
        Tarifa t = RHServlet.validarTarifa(" E001 ", "2026-11-18", "08:00", "17:00", "4.50");
        assertEquals("E001", t.getIdEmpleado());
        assertEquals("2026-11-18", t.getFechaTarifa().toString());
        assertEquals("08:00:00", t.getHoraEntrada().toString());
        assertEquals("17:00:00", t.getHoraSalida().toString());
        assertEquals(4.50, t.getTarifa());
    }

    @Test
    void tarifaInvalidaSeRechaza() {
        // carnet
        assertThrows(IllegalArgumentException.class,
                () -> RHServlet.validarTarifa("", "2026-11-18", "08:00", "17:00", "4.50"));
        assertThrows(IllegalArgumentException.class,
                () -> RHServlet.validarTarifa("12345678901", "2026-11-18", "08:00", "17:00", "4.50"));
        // monto
        assertThrows(IllegalArgumentException.class,
                () -> RHServlet.validarTarifa("E001", "2026-11-18", "08:00", "17:00", "abc"));
        assertThrows(IllegalArgumentException.class,
                () -> RHServlet.validarTarifa("E001", "2026-11-18", "08:00", "17:00", "0"));
        assertThrows(IllegalArgumentException.class,
                () -> RHServlet.validarTarifa("E001", "2026-11-18", "08:00", "17:00", "NaN"));
        // fecha y horario
        assertThrows(IllegalArgumentException.class,
                () -> RHServlet.validarTarifa("E001", "18/11/2026", "08:00", "17:00", "4.50"));
        assertThrows(IllegalArgumentException.class,
                () -> RHServlet.validarTarifa("E001", "2026-11-18", "17:00", "08:00", "4.50"));
        assertThrows(IllegalArgumentException.class,
                () -> RHServlet.validarTarifa("E001", "2026-11-18", "08:00", "08:00", "4.50"));
    }

    // ------------------------------------------------------------ cambio de tarifa u horario

    /** Empleado como está en la base: tarifa 5.25, de 08:00 a 17:00. */
    private static Empleado actual(Double tarifa) {
        return new Empleado("E001", "Luis", "Pérez", tarifa, Time.valueOf("08:00:00"),
                Time.valueOf("17:00:00"), 60, "Empleado");
    }

    @Test
    void soloTarifaConservaElHorarioDelEmpleado() {
        Tarifa t = RHServlet.validarCambioTarifa(" E001 ", "2026-11-30", null, null, "6.00", actual(5.25));
        assertEquals("E001", t.getIdEmpleado());
        assertEquals("2026-11-30", t.getFechaTarifa().toString());
        assertEquals(6.00, t.getTarifa());
        assertEquals("08:00:00", t.getHoraEntrada().toString());
        assertEquals("17:00:00", t.getHoraSalida().toString());
    }

    @Test
    void soloHorarioConservaLaTarifaDelEmpleado() {
        // Los campos deshabilitados no se envían (null) o llegan en blanco: los dos casos conservan.
        Tarifa t = RHServlet.validarCambioTarifa("E001", "2026-11-30", "07:30", "16:30", "  ", actual(5.25));
        assertEquals(5.25, t.getTarifa());
        assertEquals("07:30:00", t.getHoraEntrada().toString());
        assertEquals("16:30:00", t.getHoraSalida().toString());
    }

    @Test
    void cadaHoraSeConservaPorSeparado() {
        Tarifa soloEntrada = RHServlet.validarCambioTarifa("E001", "2026-11-30", "09:00", null, null, actual(5.25));
        assertEquals("09:00:00", soloEntrada.getHoraEntrada().toString());
        assertEquals("17:00:00", soloEntrada.getHoraSalida().toString());
        assertEquals(5.25, soloEntrada.getTarifa());

        Tarifa soloSalida = RHServlet.validarCambioTarifa("E001", "2026-11-30", "", "18:00", null, actual(5.25));
        assertEquals("08:00:00", soloSalida.getHoraEntrada().toString());
        assertEquals("18:00:00", soloSalida.getHoraSalida().toString());
    }

    @Test
    void tarifaYHorarioJuntos() {
        Tarifa t = RHServlet.validarCambioTarifa("E001", "2026-11-30", "10:00", "19:00", "7.10", actual(5.25));
        assertEquals(7.10, t.getTarifa());
        assertEquals("10:00:00", t.getHoraEntrada().toString());
        assertEquals("19:00:00", t.getHoraSalida().toString());
    }

    @Test
    void sinNingunCambioSeRechaza() {
        rechaza("Ingrese una nueva tarifa o un nuevo horario.",
                () -> RHServlet.validarCambioTarifa("E001", "2026-11-30", null, " ", "", actual(5.25)));
    }

    @Test
    void empleadoSinTarifaDebeRecibirUna() {
        rechaza("El empleado no tiene una tarifa asignada. Ingrese una tarifa.",
                () -> RHServlet.validarCambioTarifa("E001", "2026-11-30", "07:00", "15:00", null, actual(null)));
        // Si se escribe una tarifa, el empleado sin tarifa sí puede cambiar.
        assertEquals(4.00, RHServlet.validarCambioTarifa("E001", "2026-11-30", null, null, "4", actual(null)).getTarifa());
    }

    @Test
    void laTarifaGuardadaTambienSeValida() {
        rechaza("La tarifa debe ser mayor que cero.",
                () -> RHServlet.validarCambioTarifa("E001", "2026-11-30", "07:00", "15:00", null, actual(0.0)));
    }

    @Test
    void laSalidaSeComparaConElHorarioCombinado() {
        // Cambiar solo la entrada a 18:00 deja la salida actual (17:00) antes de la entrada.
        rechaza("La hora de salida debe ser posterior a la hora de entrada.",
                () -> RHServlet.validarCambioTarifa("E001", "2026-11-30", "18:00", null, null, actual(5.25)));
    }

    @Test
    void elCambioTambienValidaCarnetYFecha() {
        rechaza("Seleccione el empleado.",
                () -> RHServlet.validarCambioTarifa(" ", "2026-11-30", null, null, "6", actual(5.25)));
        rechaza("Seleccione una fecha.",
                () -> RHServlet.validarCambioTarifa("E001", "", null, null, "6", actual(5.25)));
        rechaza("La fecha o los horarios no son válidos.",
                () -> RHServlet.validarCambioTarifa("E001", "30/11/2026", null, null, "6", actual(5.25)));
        rechaza("Ingrese una tarifa numérica válida.",
                () -> RHServlet.validarCambioTarifa("E001", "2026-11-30", null, null, "seis", actual(5.25)));
    }

    // ------------------------------------------------------------ permisos

    @Test
    void permisoValidoArmaElBean() {
        Permiso p = RHServlet.validarPermiso(" E001 ", "2026-11-30", "09:00", "11:30", "  Cita médica  ");
        assertEquals("E001", p.getIdEmpleado());
        assertEquals("2026-11-30", p.getFecha().toString());
        assertEquals("09:00:00", p.getHoraInicio().toString());
        assertEquals("11:30:00", p.getHoraFin().toString());
        assertEquals("Cita médica", p.getComentario());
        assertEquals("Permiso autorizado RH: Cita médica", p.getDetalle());
    }

    @Test
    void permisoSinComentarioUsaSoloElPrefijo() {
        assertEquals("Permiso autorizado RH",
                RHServlet.validarPermiso("E001", "2026-11-30", "09:00", "10:00", null).getDetalle());
        assertEquals("Permiso autorizado RH",
                RHServlet.validarPermiso("E001", "2026-11-30", "09:00", "10:00", "   ").getDetalle());
    }

    @Test
    void permisoInvalidoSeRechaza() {
        rechaza("Seleccione el empleado.",
                () -> RHServlet.validarPermiso("", "2026-11-30", "09:00", "10:00", ""));
        rechaza("El carnet no puede superar 10 caracteres.",
                () -> RHServlet.validarPermiso("12345678901", "2026-11-30", "09:00", "10:00", ""));
        rechaza("Seleccione la fecha del permiso.",
                () -> RHServlet.validarPermiso("E001", " ", "09:00", "10:00", ""));
        rechaza("La fecha o las horas no son válidas.",
                () -> RHServlet.validarPermiso("E001", "30/11/2026", "09:00", "10:00", ""));
        rechaza("Complete las horas del permiso.",
                () -> RHServlet.validarPermiso("E001", "2026-11-30", "09:00", null, ""));
        rechaza("La fecha o las horas no son válidas.",
                () -> RHServlet.validarPermiso("E001", "2026-11-30", "9 am", "10:00", ""));
        rechaza("La hora final debe ser posterior a la hora de inicio.",
                () -> RHServlet.validarPermiso("E001", "2026-11-30", "10:00", "10:00", ""));
        rechaza("La hora final debe ser posterior a la hora de inicio.",
                () -> RHServlet.validarPermiso("E001", "2026-11-30", "23:00", "01:00", ""));
    }

    @Test
    void elComentarioCabeEnLaColumnaConElPrefijo() {
        assertEquals(77, Permiso.MAX_COMENTARIO);
        Permiso p = RHServlet.validarPermiso("E001", "2026-11-30", "09:00", "10:00", "x".repeat(77));
        assertEquals(100, p.getDetalle().length()); // justo el tamaño de Marca.comentario
        rechaza("El comentario no puede superar los 77 caracteres.",
                () -> RHServlet.validarPermiso("E001", "2026-11-30", "09:00", "10:00", "x".repeat(78)));
    }

    @Test
    void unSaltoDeLineaCuentaComoUnCaracter() {
        // El navegador permite 77 contando el salto como 1, pero lo envía como \r\n.
        String comentario = "x".repeat(38) + "\r\n" + "y".repeat(38);
        Permiso p = RHServlet.validarPermiso("E001", "2026-11-30", "09:00", "10:00", comentario);
        assertEquals(77, p.getComentario().length());
    }

    private static void rechaza(String mensaje, Executable accion) {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, accion);
        assertEquals(mensaje, e.getMessage());
    }
}
