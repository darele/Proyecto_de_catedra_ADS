package sv.edu.udb.rbo.beans;

import java.io.Serializable;
import java.sql.Date;
import java.sql.Time;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * JavaBean de un permiso laboral que registra RH (Interfaz de RH).
 *
 * <p>No tiene tabla propia: el permiso se guarda en la tabla Marca como un par de marcas del
 * mismo día, una {@value #TIPO_INICIO} a la hora de inicio y una {@value #TIPO_FIN} a la hora
 * final, para que el período cuente como tiempo trabajado. Las dos llevan el mismo comentario
 * ({@link #getDetalle()}), que empieza con {@value #PREFIJO}; ese prefijo es lo único que
 * distingue un permiso de las marcas que hace el propio empleado.</p>
 *
 * <p>Las reglas que no necesitan la base de datos (armar el comentario, revisar si choca con
 * otros permisos del día) viven aquí para probarlas con JUnit.</p>
 *
 * <p>ORIGEN (rama respaldo-rh): clase nueva. Reúne las reglas del antiguo
 * {@code recursoshumanos.PermisoDAO} (prefijo del comentario, largo máximo y revisión de cruces,
 * antes el método {@code existeCruce}) para usarlas con el patrón DAO-Peer de main. El SQL quedó
 * en MarcaPeer/EmpleadoPeer y la transacción en DataManager.registrarPermiso.</p>
 */
public class Permiso implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Inicio del comentario de las dos marcas de un permiso. */
    public static final String PREFIJO = "Permiso autorizado RH";

    /** Separa el prefijo del motivo que escribió RH. */
    public static final String SEPARADOR = ": ";

    /**
     * Largo máximo del motivo: lo que queda de la columna Marca.comentario (VARCHAR(100))
     * después de "Permiso autorizado RH: " (23 caracteres), o sea 77.
     */
    public static final int MAX_COMENTARIO = Marca.MAX_COMENTARIO - (PREFIJO + SEPARADOR).length();

    /** tipo_marca de la marca que abre el permiso. */
    public static final String TIPO_INICIO = "entrada";
    /** tipo_marca de la marca que cierra el permiso. */
    public static final String TIPO_FIN = "salida";

    /**
     * Orden en que se recorren las marcas de permiso de un día: por hora y, a la misma hora, la
     * salida antes que la entrada (así dos permisos seguidos, 08:00-10:00 y 10:00-12:00, se
     * emparejan bien). Es el mismo ORDER BY de MarcaPeer.listarPermisos.
     */
    private static final Comparator<Marca> ORDEN_DEL_DIA = Comparator
            .comparing((Marca m) -> m.getHoraMarca().toLocalTime())
            .thenComparing(m -> TIPO_FIN.equals(m.getTipoMarca()) ? 0 : 1)
            .thenComparingInt(Marca::getIdMarca);

    private String idEmpleado = "";
    private Date fecha;
    private Time horaInicio;
    private Time horaFin;
    private String comentario = "";

    public Permiso() {
    }

    public Permiso(String idEmpleado, Date fecha, Time horaInicio, Time horaFin, String comentario) {
        this.idEmpleado = idEmpleado;
        this.fecha = fecha;
        this.horaInicio = horaInicio;
        this.horaFin = horaFin;
        setComentario(comentario);
    }

    public String getIdEmpleado() {
        return idEmpleado;
    }

    public void setIdEmpleado(String idEmpleado) {
        this.idEmpleado = idEmpleado;
    }

    public Date getFecha() {
        return fecha;
    }

    public void setFecha(Date fecha) {
        this.fecha = fecha;
    }

    public Time getHoraInicio() {
        return horaInicio;
    }

    public void setHoraInicio(Time horaInicio) {
        this.horaInicio = horaInicio;
    }

    public Time getHoraFin() {
        return horaFin;
    }

    public void setHoraFin(Time horaFin) {
        this.horaFin = horaFin;
    }

    /** El motivo que escribió RH (puede estar vacío). */
    public String getComentario() {
        return comentario;
    }

    /** Recorta los espacios de los extremos; {@code null} queda como texto vacío. */
    public void setComentario(String comentario) {
        this.comentario = (comentario == null) ? "" : comentario.trim();
    }

    /**
     * Comentario que se guarda en las dos marcas: "Permiso autorizado RH" o
     * "Permiso autorizado RH: motivo".
     */
    public String getDetalle() {
        return comentario.isEmpty() ? PREFIJO : PREFIJO + SEPARADOR + comentario;
    }

    /** Marca que abre el permiso (tipo entrada, a la hora de inicio). */
    public Marca marcaDeInicio() {
        return crearMarca(TIPO_INICIO, horaInicio);
    }

    /** Marca que cierra el permiso (tipo salida, a la hora final). */
    public Marca marcaDeFin() {
        return crearMarca(TIPO_FIN, horaFin);
    }

    private Marca crearMarca(String tipo, Time hora) {
        Marca marca = new Marca(idEmpleado, tipo, getDetalle());
        marca.setFechaMarca(fecha);
        marca.setHoraMarca(hora);
        return marca;
    }

    /**
     * Revisa si este permiso choca con los permisos que el empleado ya tiene ese día.
     *
     * <p>Recorre las marcas en orden y las empareja entrada → salida. Hay choque si:</p>
     * <ul>
     *   <li>el período nuevo se cruza con un par existente (también si es idéntico). Que uno
     *       termine justo cuando empieza el otro (10:00) <b>no</b> es choque;</li>
     *   <li>los datos guardados están incompletos o desordenados: dos entradas seguidas, una
     *       salida sin entrada o que no es posterior a su entrada, o una entrada sin salida.
     *       Ante la duda se rechaza, para no registrar un permiso encima de otro.</li>
     * </ul>
     *
     * @param marcasDePermiso las marcas de permiso del empleado en la fecha (cualquier orden).
     */
    public boolean seCruzaCon(List<Marca> marcasDePermiso) {
        LocalTime nuevoInicio = horaInicio.toLocalTime();
        LocalTime nuevoFin = horaFin.toLocalTime();

        List<Marca> ordenadas = new ArrayList<>(marcasDePermiso);
        ordenadas.sort(ORDEN_DEL_DIA);

        LocalTime inicioExistente = null;
        for (Marca marca : ordenadas) {
            LocalTime hora = marca.getHoraMarca().toLocalTime();
            if (TIPO_INICIO.equals(marca.getTipoMarca())) {
                if (inicioExistente != null) {
                    return true; // dos entradas seguidas
                }
                inicioExistente = hora;
            } else if (TIPO_FIN.equals(marca.getTipoMarca())) {
                if (inicioExistente == null || !hora.isAfter(inicioExistente)) {
                    return true; // salida sin entrada, o no posterior a ella
                }
                if (nuevoInicio.isBefore(hora) && nuevoFin.isAfter(inicioExistente)) {
                    return true; // los períodos se cruzan
                }
                inicioExistente = null;
            }
        }
        return inicioExistente != null; // quedó una entrada sin salida
    }

    /**
     * Indica si un comentario empieza con {@value #PREFIJO}, sin importar mayúsculas. Ese texto
     * queda reservado para los permisos de RH: si un empleado lo usara en su propia marca, su
     * marca pasaría por un permiso y bloquearía los de ese día.
     *
     * <p>Es más estricta que la consulta que busca los permisos (MarcaPeer.listarPermisos), que
     * compara el prefijo exacto, byte a byte: todo comentario que esa consulta toma por permiso
     * también se rechaza aquí. Una variante con tildes ("Pérmiso autorizado RH") se acepta porque
     * la consulta no la toma por permiso.</p>
     */
    public static boolean usaPrefijoReservado(String comentario) {
        if (comentario == null) {
            return false;
        }
        String limpio = comentario.trim();
        return limpio.regionMatches(true, 0, PREFIJO, 0, PREFIJO.length());
    }
}
