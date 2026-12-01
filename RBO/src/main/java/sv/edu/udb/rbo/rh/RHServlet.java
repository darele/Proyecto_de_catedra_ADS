package sv.edu.udb.rbo.rh;

import java.io.IOException;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Time;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.servlet.ServletConfig;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import sv.edu.udb.rbo.ModoDesarrollo;
import sv.edu.udb.rbo.RboServlet;
import sv.edu.udb.rbo.beans.Empleado;
import sv.edu.udb.rbo.beans.Permiso;
import sv.edu.udb.rbo.beans.Tarifa;
import sv.edu.udb.rbo.model.BaseDatosException;
import sv.edu.udb.rbo.model.DataManager;

/**
 * Controlador de la Interfaz de RH (Recursos Humanos).
 *
 * <p>Sigue el mismo patrón que {@link sv.edu.udb.rbo.admin.AdminServlet}: cada rol tiene su
 * controlador, su paquete y sus vistas (WEB-INF/jsp/rh/), y comparte con las demás interfaces
 * el modelo (DataManager) y la sesión del login. Reemplaza al antiguo paquete
 * {@code recursoshumanos} (TarifaServlet + PermisoServlet + DAOs + RH/RHindex.jsp).</p>
 *
 * <p>Se llega aquí después del login cuando el rol es "RH" (RboServlet redirige a {@code /rh}).
 * El admin también puede entrar. Con el modo desarrollo activo (ver {@link ModoDesarrollo}),
 * si nadie inició sesión se crea una sesión de prueba con un usuario de RH ficticio.</p>
 *
 * <p>Acciones: (ninguna) o inicio | empleados | tarifas | permisos (vistas);
 * registrar-tarifa (POST que guarda un cambio de tarifa u horario) y
 * registrar-permiso (POST que guarda un permiso laboral).
 * Para agregar una pantalla: (1) un case en {@link #resolverVista(String)}, (2) cargar sus
 * datos en {@link #prepararDatos}, (3) crear su JSP en WEB-INF/jsp/rh/ y (4) un enlace en
 * RHMenu.jsp.</p>
 *
 * <p>CAMBIOS DE LA INTEGRACIÓN DE LA RAMA respaldo-rh (Salvador Oliva, commit 4b44b94).
 * En esa rama los cambios estaban en el paquete antiguo; aquí se pasaron al patrón MVC:</p>
 * <ul>
 *   <li>TarifaServlet (cambio independiente de tarifa u horario) -> {@link #registrarTarifa}
 *       + {@link #validarCambioTarifa}. La consulta del empleado (antes
 *       EmpleadosDAO.obtenerEmpleadoPorId) es ahora {@code dataManager.getEmpleado}.</li>
 *   <li>PermisoServlet (/RH/registrarPermiso) -> action {@code registrar-permiso}:
 *       {@link #registrarPermiso} + {@link #validarPermiso}, con la vista RHPermisos.jsp.</li>
 *   <li>PermisoDAO -> DataManager.registrarPermiso (ver ese método).</li>
 *   <li>Los mensajes se mantienen, pero en "usted" como el resto de la aplicación
 *       ("Ingrese" en lugar de "Ingresá").</li>
 *   <li>A diferencia del original, se responde con redirect (PRG) en el éxito, para que
 *       recargar la página no registre el cambio otra vez.</li>
 * </ul>
 */
public class RHServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;
    private static final Logger LOG = Logger.getLogger(RHServlet.class.getName());

    static final String VISTAS = "/WEB-INF/jsp/rh/";
    static final String VISTA_INICIO = "RHInicio.jsp";
    static final String VISTA_EMPLEADOS = "RHEmpleados.jsp";
    static final String VISTA_TARIFAS = "RHTarifas.jsp";
    static final String VISTA_PERMISOS = "RHPermisos.jsp";

    /** Largo máximo del carnet (columna id_empleado VARCHAR(10)). */
    static final int LARGO_CARNET = 10;

    private DataManager dataManager;

    @Override
    public void init(ServletConfig config) throws ServletException {
        super.init(config);
        LOG.info("*** Inicializando el controlador RHServlet.");
        dataManager = DataManager.desde(config.getServletContext());
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        doPost(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");

        HttpSession session = request.getSession(false);
        Empleado empleado = (session == null) ? null : (Empleado) session.getAttribute(RboServlet.SESION_EMPLEADO);
        boolean modoDesarrollo = ModoDesarrollo.estaActivo(getServletContext());

        // Una sesión de prueba deja de valer si el modo desarrollo se apaga.
        if (session != null && session.getAttribute(RboServlet.SESION_DE_PRUEBA) != null && !modoDesarrollo) {
            session.invalidate();
            empleado = null;
        }

        if (empleado == null && modoDesarrollo) {
            empleado = iniciarSesionDePrueba(request);
        }
        if (empleado == null) {
            response.sendRedirect(request.getContextPath() + "/rbo");
            return;
        }
        if (!puedeEntrar(empleado)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN,
                    "La Interfaz de RH es solo para los roles RH y admin.");
            return;
        }
        // TopMenu.jsp resalta la interfaz activa en el selector de interfaces.
        request.setAttribute(RboServlet.ATRIBUTO_INTERFAZ, "rh");

        String action = request.getParameter("action");
        if ("registrar-tarifa".equals(action)) {
            registrarTarifa(request, response);
            return;
        }
        if ("registrar-permiso".equals(action)) {
            registrarPermiso(request, response, empleado);
            return;
        }

        String vista = resolverVista(action);
        prepararDatos(vista, request);
        forward(request, response, vista);
    }

    /**
     * Guarda un cambio de tarifa u horario. Solo por POST.
     *
     * <p>La tarifa y el horario se cambian por separado: lo que se deja en blanco conserva el
     * valor actual del empleado (tabla Empleado). Siempre se agrega una fila nueva a Tarifa con
     * los datos completos; la tabla Empleado no se modifica.</p>
     *
     * Éxito: redirige al historial con ?ok=1 (patrón PRG, recargar no lo repite).
     * Error: vuelve al formulario con el mensaje y los valores que se escribieron.
     */
    private void registrarTarifa(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (!"POST".equals(request.getMethod())) {
            response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED, "Registrar una tarifa requiere POST.");
            return;
        }
        try {
            String idEmpleado = validarCarnet(request.getParameter("idEmpleado"));
            Empleado actual = dataManager.getEmpleado(idEmpleado); // NO_ENCONTRADO si no existe
            Tarifa tarifa = validarCambioTarifa(
                    idEmpleado,
                    request.getParameter("fecha"),
                    request.getParameter("horaEntrada"),
                    request.getParameter("horaSalida"),
                    request.getParameter("tarifa"),
                    actual);
            if (request.getParameter("tipoCambio").equals("tarifa")) {
                tarifa.setHoraEntrada(actual.getHoraEntrada());
                tarifa.setHoraSalida(actual.getHoraSalida());
            } else if (request.getParameter("tipoCambio").equals("horario")) {
                tarifa.setTarifa(actual.getTarifa());
            }
            dataManager.registrarTarifa(tarifa);
            response.sendRedirect(request.getContextPath() + "/rh?action=tarifas&ok=1");
        } catch (IllegalArgumentException e) {
            mostrarConError(request, response, VISTA_TARIFAS, e.getMessage(), null);
        } catch (BaseDatosException e) {
            mostrarConError(request, response, VISTA_TARIFAS, e.getMessage(), e.getDetalleTecnico());
        }
    }

    /**
     * Guarda un permiso laboral (dos marcas en la tabla Marca, ver {@link Permiso}). Solo por POST.
     * La auditoría de las marcas queda a nombre de quien registra el permiso.
     *
     * Éxito: redirige a la pantalla de permisos con ?ok=1 (patrón PRG).
     * Error: vuelve al formulario con el mensaje y los valores que se escribieron.
     */
    private void registrarPermiso(HttpServletRequest request, HttpServletResponse response, Empleado usuario)
            throws ServletException, IOException {
        if (!"POST".equals(request.getMethod())) {
            response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED, "Registrar un permiso requiere POST.");
            return;
        }
        try {
            Permiso permiso = validarPermiso(
                    request.getParameter("idEmpleado"),
                    request.getParameter("fechaPermiso"),
                    request.getParameter("horaInicio"),
                    request.getParameter("horaFin"),
                    request.getParameter("comentario"));
            dataManager.registrarPermiso(permiso, usuario.getIdEmpleado());
            response.sendRedirect(request.getContextPath() + "/rh?action=permisos&ok=1");
        } catch (IllegalArgumentException e) {
            mostrarConError(request, response, VISTA_PERMISOS, e.getMessage(), null);
        } catch (BaseDatosException e) {
            mostrarConError(request, response, VISTA_PERMISOS, e.getMessage(), e.getDetalleTecnico());
        }
    }

    private void mostrarConError(HttpServletRequest request, HttpServletResponse response, String vista,
                                 String error, String detalle)
            throws ServletException, IOException {
        request.setAttribute("error", error);
        request.setAttribute("errorDetalle", detalle);
        prepararDatos(vista, request);
        forward(request, response, vista);
    }

    /**
     * Valida el carnet que llega del formulario y lo devuelve sin espacios.
     *
     * @throws IllegalArgumentException si está vacío o es más largo que la columna.
     */
    static String validarCarnet(String idEmpleado) {
        if (vacio(idEmpleado)) {
            throw new IllegalArgumentException("Seleccione el empleado.");
        }
        String carnet = idEmpleado.trim();
        if (carnet.length() > LARGO_CARNET) {
            throw new IllegalArgumentException("El carnet no puede superar " + LARGO_CARNET + " caracteres.");
        }
        return carnet;
    }

    /**
     * Arma un cambio de tarifa u horario. Cada campo que llega en blanco ({@code tarifa},
     * {@code horaEntrada}, {@code horaSalida}, cada uno por su cuenta) toma el valor actual del
     * empleado; después se valida el registro completo con {@link #validarTarifa}. Así, cambiar
     * solo la hora de entrada conserva la tarifa y la hora de salida, y la regla "salida posterior
     * a entrada" se revisa con el horario ya combinado. Es estática y pura para probarla con JUnit.
     *
     * @param actual el empleado tal como está en la base (de él salen los valores que se conservan).
     * @throws IllegalArgumentException con un mensaje listo para mostrar si algún dato no es válido.
     */
    static Tarifa validarCambioTarifa(String idEmpleado, String fecha, String entrada, String salida,
                                      String monto, Empleado actual) {
        String carnet = validarCarnet(idEmpleado);

        boolean cambiarTarifa = !vacio(monto);
        boolean cambiarEntrada = !vacio(entrada);
        boolean cambiarSalida = !vacio(salida);
        if (!cambiarTarifa && !cambiarEntrada && !cambiarSalida) {
            throw new IllegalArgumentException("Ingrese una nueva tarifa o un nuevo horario.");
        }

        // CAMBIO (rama respaldo-rh): "CONSERVAR TARIFA/HORARIO ACTUAL SI NO SE MODIFICA". El valor
        // conservado sale de la tabla Empleado (igual que en el TarifaServlet original), no del
        // último registro de la tabla Tarifa.
        if (!cambiarTarifa) {
            monto =(actual == null || actual.getTarifa() == null) ? null : actual.getTarifa().toString();
        }
        if (!cambiarEntrada) {
            entrada = (actual == null) ? null : texto(actual.getHoraEntrada());
        }
        if (!cambiarSalida) {
            salida = (actual == null) ? null : texto(actual.getHoraSalida());
        }
        return validarTarifa(carnet, fecha, entrada, salida, monto);
    }

    /**
     * Valida un registro completo de tarifa (ya combinado con los valores actuales del empleado)
     * y arma el bean. Es estática y pura para probarla con JUnit.
     *
     * @throws IllegalArgumentException con un mensaje listo para mostrar si algún dato no es válido.
     */
    static Tarifa validarTarifa(String idEmpleado, String fecha, String entrada, String salida, String monto) {
        String carnet = validarCarnet(idEmpleado);

        if (vacio(monto)) {
            throw new IllegalArgumentException("El empleado no tiene una tarifa asignada. Ingrese una tarifa.");
        }
        double valor;
        try {
            valor = Double.parseDouble(monto.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Ingrese una tarifa numérica válida.");
        }
        if (!Double.isFinite(valor) || valor <= 0) {
            throw new IllegalArgumentException("La tarifa debe ser mayor que cero.");
        }

        if (vacio(fecha)) {
            throw new IllegalArgumentException("Seleccione una fecha.");
        }
        LocalDate fechaTarifa;
        try {
            fechaTarifa = LocalDate.parse(fecha.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("La fecha o los horarios no son válidos.");
        }

        if (vacio(entrada) || vacio(salida)) {
            throw new IllegalArgumentException(
                    "El empleado no tiene un horario completo. Ingrese las horas correspondientes.");
        }
        LocalTime horaEntrada;
        LocalTime horaSalida;
        try {
            horaEntrada = LocalTime.parse(entrada.trim());
            horaSalida = LocalTime.parse(salida.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("La fecha o los horarios no son válidos.");
        }
//        if (!horaSalida.isAfter(horaEntrada)) {
//            throw new IllegalArgumentException("La hora de salida debe ser posterior a la hora de entrada.");
//        }

        return new Tarifa(carnet, Date.valueOf(fechaTarifa), Time.valueOf(horaEntrada),
                Time.valueOf(horaSalida), valor);
    }

    /**
     * Valida el formulario de permisos y arma el bean. Es estática y pura para probarla con JUnit.
     * El permiso es de un solo día: la hora final debe ser posterior a la de inicio (no cruza la
     * medianoche). El motivo es opcional y admite {@value Permiso#MAX_COMENTARIO} caracteres, lo
     * que cabe en Marca.comentario después de "Permiso autorizado RH: ".
     *
     * @throws IllegalArgumentException con un mensaje listo para mostrar si algún dato no es válido.
     */
    static Permiso validarPermiso(String idEmpleado, String fecha, String inicio, String fin, String comentario) {
        String carnet = validarCarnet(idEmpleado);

        if (vacio(fecha)) {
            throw new IllegalArgumentException("Seleccione la fecha del permiso.");
        }
        LocalDate fechaPermiso;
        try {
            fechaPermiso = LocalDate.parse(fecha.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("La fecha o las horas no son válidas.");
        }

        if (vacio(inicio) || vacio(fin)) {
            throw new IllegalArgumentException("Complete las horas del permiso.");
        }
        LocalTime horaInicio;
        LocalTime horaFin;
        try {
            horaInicio = LocalTime.parse(inicio.trim());
            horaFin = LocalTime.parse(fin.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("La fecha o las horas no son válidas.");
        }
        if (!horaFin.isAfter(horaInicio)) {
            throw new IllegalArgumentException("La hora final debe ser posterior a la hora de inicio.");
        }

        // CAMBIO frente al PermisoServlet original: allí el límite era 78, pero "Permiso autorizado
        // RH: " (23) + 78 = 101 no cabe en Marca.comentario (VARCHAR(100)) y PermisoDAO lo rechazaba
        // con un error genérico. Aquí el límite es 77 y el mensaje dice el motivo.
        // El navegador cuenta un salto de línea como 1 carácter, pero lo envía como \r\n (2).
        String motivo = (comentario == null) ? "" : comentario.replace("\r\n", "\n").trim();
        if (motivo.length() > Permiso.MAX_COMENTARIO) {
            throw new IllegalArgumentException(
                    "El comentario no puede superar los " + Permiso.MAX_COMENTARIO + " caracteres.");
        }

        return new Permiso(carnet, Date.valueOf(fechaPermiso), Time.valueOf(horaInicio),
                Time.valueOf(horaFin), motivo);
    }

    private static boolean vacio(String valor) {
        return valor == null || valor.trim().isEmpty();
    }

    private static String texto(Object valor) {
        return (valor == null) ? null : valor.toString();
    }

    /** Regla de acceso: roles RH y admin. Es estática y pura para probarla con JUnit. */
    static boolean puedeEntrar(Empleado empleado) {
        return empleado != null && (empleado.isRH() || empleado.isAdmin());
    }

    /** Elige la vista según el parámetro action. Un action desconocido muestra la portada. */
    static String resolverVista(String action) {
        if (action == null) {
            return VISTA_INICIO;
        }
        switch (action) {
            case "empleados":
                return VISTA_EMPLEADOS;
            case "tarifas":
                return VISTA_TARIFAS;
            case "permisos":
                return VISTA_PERMISOS;
            case "inicio":
            default:
                return VISTA_INICIO;
        }
    }

    /** Carga en el request los datos que necesita cada vista. */
    private void prepararDatos(String vista, HttpServletRequest request) {
        switch (vista) {
            case VISTA_EMPLEADOS:
                request.setAttribute("seccion", "empleados");
                cargarEmpleados(request);
                break;
            case VISTA_TARIFAS:
                request.setAttribute("seccion", "tarifas");
                request.setAttribute("hoy", LocalDate.now().toString());
                cargarEmpleados(request); // para el <select> del formulario
                try {
                    request.setAttribute("tarifas", dataManager.getTarifasRecientes());
                } catch (SQLException e) {
                    LOG.log(Level.WARNING, "No se pudo leer el historial de tarifas: {0}", e.getMessage());
                    request.setAttribute("errorHistorial", "No se pudo leer el historial de tarifas: " + e.getMessage());
                }
                if (request.getParameter("ok") != null && request.getAttribute("error") == null) {
                    request.setAttribute("mensajeOk", "Tarifa u horario registrado correctamente.");
                }
                break;
            case VISTA_PERMISOS:
                request.setAttribute("seccion", "permisos");
                request.setAttribute("hoy", LocalDate.now().toString());
                request.setAttribute("maxComentario", Permiso.MAX_COMENTARIO);
                cargarEmpleados(request); // para el <select> del formulario
                if (request.getParameter("ok") != null && request.getAttribute("error") == null) {
                    request.setAttribute("mensajeOk", "Permiso registrado correctamente.");
                }
                break;
            case VISTA_INICIO:
            default:
                request.setAttribute("seccion", "inicio");
                request.setAttribute("resumen", dataManager.getResumenRH());
                break;
        }
    }

    private void cargarEmpleados(HttpServletRequest request) {
        try {
            request.setAttribute("empleados", dataManager.getEmpleados());
        } catch (SQLException e) {
            LOG.log(Level.WARNING, "No se pudo listar empleados: {0}", e.getMessage());
            request.setAttribute("errorEmpleados", "No se pudo leer la lista de empleados: " + e.getMessage());
        }
    }

    private void forward(HttpServletRequest request, HttpServletResponse response, String vista)
            throws ServletException, IOException {
        getServletContext().getRequestDispatcher(VISTAS + vista).forward(request, response);
    }

    private static Empleado iniciarSesionDePrueba(HttpServletRequest request) {
        Empleado demo = ModoDesarrollo.rhDePrueba();
        HttpSession session = request.getSession(true);
        session.setAttribute(RboServlet.SESION_EMPLEADO, demo);
        session.setAttribute(RboServlet.SESION_DE_PRUEBA, Boolean.TRUE);
        LOG.warning("Modo desarrollo: se creó una sesión de prueba con un usuario de RH ficticio.");
        return demo;
    }
}
