package sv.edu.udb.rbo.beans;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Date;
import java.sql.Time;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Reglas de los permisos de RH (beans.Permiso), sin Tomcat ni base de datos.
 * La revisión de cruces es la del antiguo PermisoDAO.existeCruce.
 */
class PermisoTest {

    private static final Date FECHA = Date.valueOf("2026-11-30");

    private static Permiso permiso(String inicio, String fin) {
        return new Permiso("E001", FECHA, Time.valueOf(inicio + ":00"), Time.valueOf(fin + ":00"), "");
    }

    private static int siguienteId = 1;

    private static Marca marca(String tipo, String hora) {
        Marca m = new Marca("E001", tipo, Permiso.PREFIJO);
        m.setIdMarca(siguienteId++);
        m.setFechaMarca(FECHA);
        m.setHoraMarca(Time.valueOf(hora + ":00"));
        return m;
    }

    /** Las dos marcas de un permiso ya registrado. */
    private static List<Marca> par(String inicio, String fin) {
        return List.of(marca("entrada", inicio), marca("salida", fin));
    }

    @SafeVarargs
    private static List<Marca> dia(List<Marca>... pares) {
        List<Marca> marcas = new ArrayList<>();
        for (List<Marca> p : pares) {
            marcas.addAll(p);
        }
        return marcas;
    }

    @Test
    void sinPermisosEseDiaNoHayCruce() {
        assertFalse(permiso("09:00", "10:00").seCruzaCon(Collections.emptyList()));
    }

    @Test
    void unPermisoIdenticoEsDuplicado() {
        assertTrue(permiso("09:00", "11:00").seCruzaCon(par("09:00", "11:00")));
    }

    @Test
    void cualquierSuperposicionEsCruce() {
        List<Marca> existentes = par("09:00", "11:00");
        assertTrue(permiso("08:00", "09:30").seCruzaCon(existentes));  // empieza antes y termina dentro
        assertTrue(permiso("10:30", "12:00").seCruzaCon(existentes));  // empieza dentro
        assertTrue(permiso("09:30", "10:30").seCruzaCon(existentes));  // queda adentro
        assertTrue(permiso("08:00", "12:00").seCruzaCon(existentes));  // lo cubre entero
    }

    @Test
    void permisosQueSoloSeTocanSePermiten() {
        List<Marca> existentes = par("08:00", "10:00");
        assertFalse(permiso("10:00", "12:00").seCruzaCon(existentes));
        assertFalse(permiso("06:00", "08:00").seCruzaCon(existentes));
    }

    @Test
    void variosPermisosSeguidosSeEmparejanAunqueLleguenDesordenados() {
        // 08:00-10:00 y 10:00-12:00: a las 10:00 la salida va antes que la entrada.
        List<Marca> existentes = dia(par("08:00", "10:00"), par("10:00", "12:00"));
        Collections.reverse(existentes);
        assertFalse(permiso("12:00", "13:00").seCruzaCon(existentes));
        assertFalse(permiso("07:00", "08:00").seCruzaCon(existentes));
        assertTrue(permiso("11:00", "13:00").seCruzaCon(existentes));
    }

    @Test
    void datosIncompletosODesordenadosSeTratanComoCruce() {
        // una entrada sin salida bloquea el día
        assertTrue(permiso("15:00", "16:00").seCruzaCon(List.of(marca("entrada", "09:00"))));
        // una salida sin entrada
        assertTrue(permiso("15:00", "16:00").seCruzaCon(List.of(marca("salida", "09:00"))));
        // dos entradas seguidas
        assertTrue(permiso("15:00", "16:00").seCruzaCon(
                List.of(marca("entrada", "08:00"), marca("entrada", "09:00"), marca("salida", "10:00"))));
        // salida a la misma hora que la entrada
        assertTrue(permiso("15:00", "16:00").seCruzaCon(par("09:00", "09:00")));
    }

    @Test
    void lasMarcasDelPermisoLlevanFechaHoraYComentario() {
        Permiso p = new Permiso("E001", FECHA, Time.valueOf("09:00:00"), Time.valueOf("10:00:00"), " Trámite ");
        Marca inicio = p.marcaDeInicio();
        Marca fin = p.marcaDeFin();
        assertEquals("entrada", inicio.getTipoMarca());
        assertEquals("salida", fin.getTipoMarca());
        assertEquals("2026-11-30", inicio.getFechaMarca().toString());
        assertEquals("09:00:00", inicio.getHoraMarca().toString());
        assertEquals("10:00:00", fin.getHoraMarca().toString());
        assertEquals("Permiso autorizado RH: Trámite", inicio.getComentario());
        assertEquals(inicio.getComentario(), fin.getComentario());
        assertEquals("E001", fin.getIdEmpleado());
    }

    @Test
    void elPrefijoQuedaReservadoParaRH() {
        assertTrue(Permiso.usaPrefijoReservado("Permiso autorizado RH"));
        assertTrue(Permiso.usaPrefijoReservado("  permiso AUTORIZADO rh: me fui"));
        assertFalse(Permiso.usaPrefijoReservado("Tengo permiso autorizado RH"));
        assertFalse(Permiso.usaPrefijoReservado("Cita médica"));
        assertFalse(Permiso.usaPrefijoReservado(""));
        assertFalse(Permiso.usaPrefijoReservado(null));
        // Los comentarios por defecto de la marca del empleado no chocan con el prefijo.
        assertFalse(Permiso.usaPrefijoReservado(AccionMarca.RETORNO.comentarioPara("Permiso autorizado RH")));
        // Con tildes ya no es el prefijo: MarcaPeer.listarPermisos lo compara byte a byte (ver
        // RegistrarPermisoTest), así que esa marca no se toma por permiso y se puede aceptar.
        assertFalse(Permiso.usaPrefijoReservado("Pérmiso autorizado RH"));
    }
}
