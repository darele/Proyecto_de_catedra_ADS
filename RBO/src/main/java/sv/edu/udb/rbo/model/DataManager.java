package sv.edu.udb.rbo.model;

import com.mysql.cj.jdbc.AbandonedConnectionCleanupThread;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Enumeration;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;
import javax.servlet.ServletContext;
import javax.sql.DataSource;
import sv.edu.udb.rbo.beans.Empleado;
import sv.edu.udb.rbo.beans.Marca;
import sv.edu.udb.rbo.beans.Permiso;
import sv.edu.udb.rbo.beans.ResumenAdmin;
import sv.edu.udb.rbo.beans.ResumenRH;
import sv.edu.udb.rbo.beans.Tarifa;

/**
 * Clase central del modelo (patrón DataManager + Peer del libro, Capítulo 5).
 *
 * <ul>
 *   <li>Es el ÚNICO punto de entrada a la base de datos y oculta el SQL al resto de la
 *       aplicación. Sus métodos reciben y devuelven JavaBeans. Nadie llama a las clases
 *       *Peer directamente. En el eshop del libro lo llaman las JSP con jsp:useBean; aquí lo
 *       llaman los controladores (Model 2 del Capítulo 3), para que las vistas no tengan lógica.</li>
 *   <li>Abre las conexiones y delega el SQL de cada tabla a su clase Peer
 *       (EmpleadoPeer, MarcaPeer, TarifaPeer, EsquemaPeer).</li>
 *   <li>Hay una sola instancia por aplicación, guardada en el ámbito application con el
 *       nombre {@value #ATRIBUTO} (equivale a
 *       {@code <jsp:useBean id="dataManager" scope="application"/>}).</li>
 *   <li>La conexión sale de un pool JNDI (Capítulos 9 y 10) definido en
 *       META-INF/context.xml, no de usuario y contraseña escritos en el código.</li>
 * </ul>
 */
public class DataManager {

    /** Nombre del atributo en el ServletContext. */
    public static final String ATRIBUTO = "dataManager";

    /** Nombre JNDI del pool de conexiones, declarado en context.xml y en web.xml (resource-ref). */
    public static final String RECURSO_JNDI = "jdbc/rbo";

    private static final Logger LOG = Logger.getLogger(DataManager.class.getName());

    private DataSource dataSource;
    private volatile boolean esquemaListo;

    /**
     * Devuelve el DataManager de la aplicación y lo crea la primera vez
     * (la misma semántica que jsp:useBean con scope="application").
     */
    public static DataManager desde(ServletContext context) {
        synchronized (DataManager.class) {
            DataManager dataManager = (DataManager) context.getAttribute(ATRIBUTO);
            if (dataManager == null) {
                dataManager = new DataManager();
                context.setAttribute(ATRIBUTO, dataManager);
            }
            return dataManager;
        }
    }

    // ------------------------------------------------------------------ conexiones

    /**
     * Toma una conexión del pool. Quien la pide debe cerrarla, de preferencia con
     * try-with-resources: al cerrarla vuelve al pool (es el {@code putConnection} del libro).
     */
    public Connection getConnection() throws SQLException {
        return obtenerDataSource().getConnection();
    }

    private synchronized DataSource obtenerDataSource() throws SQLException {
        if (dataSource == null) {
            try {
                Context initContext = new InitialContext();
                Context envContext = (Context) initContext.lookup("java:comp/env");
                dataSource = (DataSource) envContext.lookup(RECURSO_JNDI);
            } catch (NamingException e) {
                throw new SQLException("No se encontró el recurso JNDI java:comp/env/" + RECURSO_JNDI
                        + ". Revise META-INF/context.xml y el resource-ref de web.xml.", e);
            }
        }
        return dataSource;
    }

    /**
     * Libera el driver JDBC al detener o redesplegar la aplicación. Como el driver va dentro
     * del WAR (WEB-INF/lib), si no se des-registra Tomcat avisa de una fuga de memoria
     * ("failed to unregister it" / "mysql-cj-abandoned-connection-cleanup").
     * Lo llama RboServlet.destroy().
     */
    public void cerrar() {
        ClassLoader cargadorApp = DataManager.class.getClassLoader();
        Enumeration<Driver> drivers = DriverManager.getDrivers();
        while (drivers.hasMoreElements()) {
            Driver driver = drivers.nextElement();
            if (driver.getClass().getClassLoader() == cargadorApp) {
                try {
                    DriverManager.deregisterDriver(driver);
                } catch (SQLException e) {
                    LOG.log(Level.WARNING, "No se pudo des-registrar el driver {0}", driver);
                }
            }
        }
        AbandonedConnectionCleanupThread.checkedShutdown();
    }

    // ------------------------------------------------------------------ esquema

    /**
     * Crea las tablas si todavía no existen (ejecuta rbo_create.sql). Solo trabaja la
     * primera vez que tiene éxito; las llamadas siguientes no hacen nada.
     */
    public void asegurarEsquema() throws SQLException {
        if (!esquemaListo) {
            synchronized (this) {
                if (!esquemaListo) {
                    EsquemaPeer.crearTablas(this);
                    esquemaListo = true;
                    LOG.info("Esquema de la base de datos verificado.");
                }
            }
        }
    }

    /**
     * Como {@link #asegurarEsquema()}, pero si falla solo deja el aviso en el log.
     * Un error del script (por ejemplo, una tabla importada con otra configuración) no debe
     * impedir el login ni las consultas que sí funcionan. Si la base de datos está caída,
     * el error aparece igual en la consulta siguiente.
     */
    private void intentarAsegurarEsquema() {
        try {
            asegurarEsquema();
        } catch (SQLException e) {
            LOG.log(Level.WARNING, "No se pudo verificar el esquema (se reintentará): {0}", e.getMessage());
        }
    }

    // ------------------------------------------------------------------ empleados

    /**
     * Valida carnet y contraseña.
     *
     * @return el empleado, o {@code null} si las credenciales no coinciden.
     * @throws SQLException si la base de datos no responde.
     * @throws IllegalStateException si falta configurar la SALT (secret.properties).
     */
    public Empleado validarCredenciales(String carnet, String passwordPlano) throws SQLException {
        intentarAsegurarEsquema();
        String hash = SeguridadUtil.encriptarSHA256(passwordPlano);
        return EmpleadoPeer.buscarPorCredenciales(this, carnet, hash);
    }

    public List<Empleado> getEmpleados() throws SQLException {
        return EmpleadoPeer.listarTodos(this);
    }

    public void logNuevoEmpleado(String signedEmpleado, String idNuevoEmpleado) throws SQLException {
        intentarAsegurarEsquema();
        AuditoriaPeer.logNuevoEmpleado(this, signedEmpleado, idNuevoEmpleado);
    }

    public void registrarEmpleado(Empleado empleado, String passwordPlano) throws SQLException{
        intentarAsegurarEsquema();
        String hash = SeguridadUtil.encriptarSHA256(passwordPlano);
        EmpleadoPeer.insertar(this, empleado, hash);
    }

    public void logEmpleadoModificado(String signedEmpleado, String idNuevoEmpleado) throws SQLException {
        intentarAsegurarEsquema();
        AuditoriaPeer.logEmpleadoModificado(this, signedEmpleado, idNuevoEmpleado);
    }

    public void logEmpleadoEliminado(String empleado, String idNuevoEmpleado) throws SQLException {
        intentarAsegurarEsquema();
        AuditoriaPeer.logEmpleadoBorrado(this, empleado, idNuevoEmpleado);
    }

    /**
     * Elimina un empleado.
     *
     * <p>Aquí se concentra el manejo de errores: la SQLException del Peer se convierte en una
     * {@link BaseDatosException} con tipo y mensaje para el usuario. Las validaciones extra
     * (por ejemplo, borrar en cascada sus marcas, o impedir borrar al último admin) van aquí,
     * antes de llamar al Peer.</p>
     *
     * @throws BaseDatosException con tipo NO_ENCONTRADO si el carnet no existe, REGISTRO_EN_USO
     *         si tiene marcas o tarifas, SIN_CONEXION si la base está caída, etc.
     */
    public void eliminarEmpleado(String idEmpleado) throws BaseDatosException {
        modificarEmpleado(idEmpleado, "eliminar el empleado " + idEmpleado,
                () -> EmpleadoPeer.eliminar(this, idEmpleado));
    }

    /** Contraseña que se asigna al reiniciarla desde la Interfaz de Admin. */
    public static final String PASSWORD_POR_DEFECTO = "password123";

    /**
     * Lee todos los datos de un empleado (menos la contraseña).
     *
     * @throws BaseDatosException NO_ENCONTRADO si el carnet no existe, u otro tipo si falla la base.
     */
    public Empleado getEmpleado(String idEmpleado) throws BaseDatosException {
        Empleado empleado;
        try {
            empleado = EmpleadoPeer.buscarPorId(this, idEmpleado);
        } catch (SQLException e) {
            throw registrar(BaseDatosException.desde(e, "leer el empleado " + idEmpleado), e);
        }
        if (empleado == null) {
            throw noEncontrado(idEmpleado);
        }
        return empleado;
    }

    /** Edita una sola columna. El valor debe venir de {@link CampoEmpleado#convertir(String)}. */
    public void actualizarCampoEmpleado(String idEmpleado, CampoEmpleado campo, Object valor)
            throws BaseDatosException {
        modificarEmpleado(idEmpleado, "actualizar " + campo.getEtiqueta().toLowerCase() + " del empleado " + idEmpleado,
                () -> EmpleadoPeer.actualizarCampo(this, idEmpleado, campo, valor));
    }

    /** Edita todos los campos editables de una vez (no cambia carnet ni contraseña). */
    public void actualizarEmpleado(Empleado empleado) throws BaseDatosException {
        modificarEmpleado(empleado.getIdEmpleado(), "actualizar el empleado " + empleado.getIdEmpleado(),
                () -> EmpleadoPeer.actualizar(this, empleado));
    }

    /** Reinicia la contraseña a {@value #PASSWORD_POR_DEFECTO}. */
    public void reiniciarPassword(String idEmpleado) throws BaseDatosException {
        String hash = SeguridadUtil.encriptarSHA256(PASSWORD_POR_DEFECTO);
        modificarEmpleado(idEmpleado, "reiniciar la contraseña del empleado " + idEmpleado,
                () -> EmpleadoPeer.actualizarPassword(this, idEmpleado, hash));
    }

    /** Una llamada a un Peer que devuelve filas afectadas. */
    @FunctionalInterface
    private interface Modificacion {
        int ejecutar() throws SQLException;
    }

    /**
     * Manejo de errores común a INSERT/UPDATE/DELETE de empleados: convierte la SQLException en
     * BaseDatosException (y la deja en el log) y trata "0 filas" como NO_ENCONTRADO.
     */
    private void modificarEmpleado(String idEmpleado, String operacion, Modificacion modificacion)
            throws BaseDatosException {
        int filas;
        try {
            filas = modificacion.ejecutar();
        } catch (SQLException e) {
            throw registrar(BaseDatosException.desde(e, operacion), e);
        }
        if (filas == 0) {
            throw noEncontrado(idEmpleado);
        }
    }

    private static BaseDatosException registrar(BaseDatosException error, SQLException causa) {
        LOG.log(Level.WARNING, "{0} [{1}]: {2}", new Object[]{error.getMessage(), error.getTipo(), causa.getMessage()});
        return error;
    }

    private static BaseDatosException noEncontrado(String idEmpleado) {
        return new BaseDatosException(BaseDatosException.Tipo.NO_ENCONTRADO,
                "No existe un empleado con el carnet " + idEmpleado + ". Puede que se haya eliminado.");
    }

    // ------------------------------------------------------------------ marcas

    public int registrarMarca(Marca marca) throws SQLException {
        return MarcaPeer.insertarMarca(this, marca);
    }

    public void logMarca(String signedUser, Marca marca) throws SQLException {
        AuditoriaPeer.logMarca(this, signedUser, marca);
    }

    // ------------------------------------------------------------------ tarifas (Interfaz de RH)

    /**
     * Registra una tarifa (un cambio de tarifa u horario: cada fila es el registro completo de
     * fecha, horario y tarifa). Antes de insertar revisa que el empleado exista, para dar un
     * mensaje claro en lugar del error de llave foránea. No modifica la tabla Empleado.
     *
     * <p>CAMBIO (rama respaldo-rh): solo cambió la documentación y el texto del error. La
     * combinación de "lo nuevo" con los valores actuales se hace antes, en
     * RHServlet.validarCambioTarifa, así que aquí siempre llega una fila completa.</p>
     *
     * @throws BaseDatosException NO_ENCONTRADO si el carnet no existe, u otro tipo si falla la base.
     */
    public void registrarTarifa(Tarifa tarifa) throws BaseDatosException {
        intentarAsegurarEsquema();
        String operacion = "registrar el cambio de tarifa u horario del empleado " + tarifa.getIdEmpleado();
        try {
            if (EmpleadoPeer.buscarPorId(this, tarifa.getIdEmpleado()) == null) {
                throw noEncontrado(tarifa.getIdEmpleado());
            }
            TarifaPeer.insertar(this, tarifa);
        } catch (SQLException e) {
            throw registrar(BaseDatosException.desde(e, operacion), e);
        }
    }

    /** Historial: las tarifas más recientes (ver {@link TarifaPeer#LIMITE_HISTORIAL}). */
    public List<Tarifa> getTarifasRecientes() throws SQLException {
        return TarifaPeer.listarRecientes(this);
    }

    // ------------------------------------------------------------------ permisos (Interfaz de RH)
    //
    // ORIGEN (rama respaldo-rh): esta sección reemplaza a recursoshumanos.PermisoDAO, que abría su
    // propia conexión con basededatos.Conexion (clase que ya no existe en main). La lógica es la
    // misma (bloquear empleado, revisar cruces, insertar entrada y salida, commit o rollback),
    // repartida según el patrón DAO-Peer:
    //   - SQL                 -> EmpleadoPeer.bloquearPorId, MarcaPeer.listarPermisos e insertarConFechaYHora
    //   - reglas sin base     -> beans.Permiso (seCruzaCon, getDetalle)
    //   - transacción         -> este DataManager
    // Diferencias con el original: se agrega la auditoría de cada marca (como las marcas del
    // empleado, rama darwin) y los errores llegan como BaseDatosException, igual que en el resto.

    /** Mensaje cuando el permiso choca con otro que el empleado ya tiene ese día. */
    public static final String MENSAJE_PERMISO_CRUZADO =
            "Ya existe un permiso registrado para ese horario o un periodo que se cruza con el solicitado.";

    /** Mensaje cuando el permiso llega incompleto o no se pudo insertar. */
    static final String MENSAJE_PERMISO_INVALIDO =
            "No se pudo registrar el permiso. Verifique los datos ingresados.";

    /**
     * Registra un permiso laboral como dos marcas del mismo día (entrada a la hora de inicio y
     * salida a la hora final, ver {@link Permiso}). Todo va en una sola transacción:
     * <ol>
     *   <li>bloquea la fila del empleado ({@code SELECT ... FOR UPDATE}): si llegan dos permisos
     *       a la vez para el mismo empleado, el segundo espera a que termine el primero y luego
     *       ve sus marcas, así que los dos no pueden pasar la revisión de cruces;</li>
     *   <li>revisa que no choque con otro permiso de ese día ({@link Permiso#seCruzaCon});</li>
     *   <li>inserta las dos marcas y su auditoría (la misma que la de las marcas del empleado,
     *       con {@code usuario} = quien registra el permiso);</li>
     *   <li>confirma. Si algo falla se deshace todo: nunca queda medio permiso ni un permiso sin
     *       auditoría.</li>
     * </ol>
     *
     * @param usuario carnet de quien registra el permiso (columna usuario de la auditoría).
     * @throws IllegalArgumentException si el permiso viene incompleto (el controlador ya lo valida).
     * @throws BaseDatosException NO_ENCONTRADO si el empleado no existe, DUPLICADO si choca con
     *         otro permiso, BLOQUEO si la fila sigue bloqueada, u otro tipo si falla la base.
     */
    public void registrarPermiso(Permiso permiso, String usuario) throws BaseDatosException {
        verificarPermiso(permiso);
        intentarAsegurarEsquema();
        String operacion = "registrar el permiso del empleado " + permiso.getIdEmpleado();
        try (Connection connection = getConnection()) {
            boolean autoCommitOriginal = connection.getAutoCommit();
            connection.setAutoCommit(false);
            boolean confirmado = false;
            try {
                registrarPermisoEnTransaccion(connection, permiso, usuario);
                connection.commit();
                confirmado = true;
            } finally {
                // Se deshace ANTES de restaurar el autocommit, pase lo que pase (también ante un
                // Error como OutOfMemoryError): volver a autocommit=1 confirma lo pendiente (JDBC y
                // MySQL), y una entrada sin su salida bloquearía los permisos de ese día.
                if (!confirmado) {
                    deshacer(connection);
                }
                restaurarAutoCommit(connection, autoCommitOriginal);
            }
        } catch (SQLException e) {
            throw registrar(BaseDatosException.desde(e, operacion), e);
        }
    }

    private static void registrarPermisoEnTransaccion(Connection connection, Permiso permiso, String usuario)
            throws SQLException, BaseDatosException {
        String idEmpleado = permiso.getIdEmpleado();
        // Primera consulta de la transacción: así la lectura de marcas que sigue ya ve los
        // permisos que otro registro haya confirmado mientras se esperaba el bloqueo.
        if (!EmpleadoPeer.bloquearPorId(connection, idEmpleado)) {
            throw noEncontrado(idEmpleado);
        }
        if (permiso.seCruzaCon(MarcaPeer.listarPermisos(connection, idEmpleado, permiso.getFecha()))) {
            throw new BaseDatosException(BaseDatosException.Tipo.DUPLICADO, MENSAJE_PERMISO_CRUZADO);
        }
        for (Marca marca : List.of(permiso.marcaDeInicio(), permiso.marcaDeFin())) {
            int idMarca = MarcaPeer.insertarConFechaYHora(connection, marca);
            if (idMarca <= 0) {
                throw new BaseDatosException(BaseDatosException.Tipo.OTRO, MENSAJE_PERMISO_INVALIDO);
            }
            marca.setIdMarca(idMarca);
            AuditoriaPeer.logMarca(connection, usuario, marca);
        }
    }

    /**
     * Revisión defensiva de los datos (la misma del antiguo PermisoDAO). El controlador ya los
     * valida con mensajes específicos, así que aquí solo llega un permiso mal armado.
     */
    private static void verificarPermiso(Permiso permiso) {
        String id = (permiso == null) ? null : permiso.getIdEmpleado();
        if (id == null || id.trim().isEmpty() || id.length() > 10
                || permiso.getFecha() == null || permiso.getHoraInicio() == null || permiso.getHoraFin() == null
                || !permiso.getHoraFin().toLocalTime().isAfter(permiso.getHoraInicio().toLocalTime())
                || permiso.getDetalle().length() > Marca.MAX_COMENTARIO) {
            throw new IllegalArgumentException(MENSAJE_PERMISO_INVALIDO);
        }
    }

    private static void deshacer(Connection connection) {
        try {
            connection.rollback();
        } catch (SQLException e) {
            LOG.log(Level.WARNING, "No se pudo deshacer la transacción: {0}", e.getMessage());
        }
    }

    /** Deja la conexión como estaba antes de devolverla al pool. Un error aquí no tapa el original. */
    private static void restaurarAutoCommit(Connection connection, boolean autoCommit) {
        try {
            connection.setAutoCommit(autoCommit);
        } catch (SQLException e) {
            LOG.log(Level.WARNING, "No se pudo restaurar el autocommit de la conexión: {0}", e.getMessage());
        }
    }

    /**
     * Datos de la portada de RH. Nunca lanza excepción: si la base de datos falla,
     * devuelve un resumen con {@code baseDisponible=false}.
     */
    public ResumenRH getResumenRH() {
        intentarAsegurarEsquema();
        try {
            ResumenRH resumen = new ResumenRH();
            resumen.setTotalEmpleados(EmpleadoPeer.contar(this));
            resumen.setTotalTarifas(TarifaPeer.contar(this));
            resumen.setBaseDisponible(true);
            return resumen;
        } catch (SQLException e) {
            LOG.log(Level.WARNING, "No se pudo leer el resumen de RH: {0}", e.getMessage());
            return ResumenRH.sinBase();
        }
    }

    // ------------------------------------------------------------------ administración

    /**
     * Datos de la portada de administración. Nunca lanza excepción: si la base de datos
     * falla, devuelve un resumen con {@code baseDisponible=false}.
     */
    public ResumenAdmin getResumenAdmin() {
        intentarAsegurarEsquema();
        try {
            ResumenAdmin resumen = new ResumenAdmin();
            resumen.setTotalEmpleados(EmpleadoPeer.contar(this));
            resumen.setMarcasHoy(MarcaPeer.contarDeHoy(this));
            resumen.setBaseDisponible(true);
            return resumen;
        } catch (SQLException e) {
            LOG.log(Level.WARNING, "No se pudo leer el resumen de administración: {0}", e.getMessage());
            return ResumenAdmin.sinBase();
        }
    }
}
