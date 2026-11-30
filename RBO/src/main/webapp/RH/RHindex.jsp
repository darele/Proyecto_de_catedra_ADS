<%@page contentType="text/html" pageEncoding="UTF-8"%>
<%@page import="java.time.LocalDate"%>
<%@page import="java.util.List"%>
<%@page import="recursoshumanos.RHEstadisticasDAO"%>
<%@page import="recursoshumanos.HistorialTarifasDAO"%>
<%@page import="recursoshumanos.EmpleadosDAO"%>

<%
    RHEstadisticasDAO estadisticas = new RHEstadisticasDAO();

    int totalEmpleados = estadisticas.contarEmpleados();
    int totalTarifas = estadisticas.contarTarifas();

    boolean conexionCorrecta =
        totalEmpleados >= 0 && totalTarifas >= 0;

    HistorialTarifasDAO historialDAO = new HistorialTarifasDAO();

    List<String[]> historial = null;
    String errorHistorial = null;

    try {
        historial = historialDAO.obtenerHistorial();
    } catch (IllegalStateException e) {
        errorHistorial = "No se pudo cargar el historial de tarifas.";
    }

    List<String[]> empleados = null;
    String errorEmpleados = null;

    try {
        empleados = new EmpleadosDAO().obtenerEmpleados();
    } catch (IllegalStateException e) {
        errorEmpleados = "No se pudo cargar la lista de empleados.";
    }
%>

<%!
    private String escapar(String dato) {
        return dato == null ? "—" : dato.replace("&", "&amp;")
            .replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&#39;");
    }
%>

<!DOCTYPE html>
<html lang="es">

<head>

    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">

    <title>RBO | Recursos Humanos</title>

    <style>

        * {
            box-sizing: border-box;
        }

        body {
            margin: 0;
            font-family: Arial, sans-serif;
            background: #f3f6fb;
            color: #1e293b;
        }

        .sidebar {
            width: 240px;
            background: #14243a;
            color: white;
            position: fixed;
            top: 0;
            bottom: 0;
            padding: 28px 20px;
        }

        .sidebar h2 {
            margin: 0 0 8px;
        }

        .sidebar p {
            color: #a9bdd4;
            font-size: 13px;
        }

        .menu {
            margin-top: 45px;
        }

        .menu a {
            display: block;
            padding: 14px;
            margin-bottom: 8px;
            border-radius: 8px;
            color: white;
            text-decoration: none;
        }

        .menu a:hover {
            background: #243b5a;
        }

        .menu .active {
            background: #2563eb;
        }

        main {
            margin-left: 240px;
            padding: 35px;
        }

        header h1 {
            margin-bottom: 5px;
        }

        header p {
            color: #64748b;
        }

        .cards {
            display: grid;
            grid-template-columns: repeat(3, 1fr);
            gap: 20px;
            margin-top: 30px;
        }

        .card, .panel {
            background: white;
            padding: 25px;
            border-radius: 14px;
            box-shadow: 0 4px 15px #0000000a;
        }

        .card h2 {
            color: #2563eb;
        }

        .panel {
            margin-top: 30px;
        }

        .fields {
            display: grid;
            grid-template-columns: 1fr 1fr;
            gap: 20px;
        }

        .campo-completo {
            grid-column: 1 / -1;
        }

        label {
            display: block;
            margin-bottom: 8px;
            font-weight: bold;
            font-size: 14px;
        }

        input, select, textarea {
            width: 100%;
            padding: 12px;
            border: 1px solid #cbd5e1;
            border-radius: 8px;
            font-size: 14px;
            font-family: Arial, sans-serif;
        }

        textarea {
            resize: vertical;
            min-height: 90px;
        }

        input:focus, select:focus, textarea:focus {
            outline: none;
            border-color: #2563eb;
        }

        button {
            background: #2563eb;
            color: white;
            border: none;
            border-radius: 8px;
            padding: 14px 24px;
            margin-top: 20px;
            cursor: pointer;
            font-weight: bold;
        }

        button:hover {
            background: #1d4ed8;
        }

        button:disabled {
            background: #94a3b8;
            cursor: not-allowed;
        }

        .boton-permiso {
            background: #16a34a;
        }

        .boton-permiso:hover {
            background: #15803d;
        }

        .boton-permiso:disabled {
            background: #94a3b8;
        }

        .mensaje {
            background: #e0f2fe;
            color: #075985;
            padding: 15px;
            border-radius: 8px;
            margin: 20px 0;
        }

        .mensaje-exito {
            background: #dcfce7;
            color: #166534;
        }

        .mensaje-error {
            background: #fee2e2;
            color: #991b1b;
        }

        .nota {
            color: #64748b;
            font-size: 13px;
            margin-top: 15px;
        }

        .estado-ok {
            color: #16a34a !important;
        }

        .estado-error {
            color: #dc2626 !important;
        }

        .tabla-contenedor {
            overflow-x: auto;
            margin-top: 20px;
        }

        .tabla-historial {
            width: 100%;
            border-collapse: collapse;
            font-size: 14px;
        }

        .tabla-historial th {
            background: #f1f5f9;
            text-align: left;
            padding: 14px;
            color: #334155;
        }

        .tabla-historial td {
            padding: 14px;
            border-bottom: 1px solid #e2e8f0;
        }

        .tabla-historial tbody tr:hover {
            background: #f8fafc;
        }

        .tabla-historial .vacio {
            text-align: center;
            color: #64748b;
            padding: 25px;
        }

        input:disabled {
            background: #e2e8f0;
            cursor: not-allowed;
        }

        .info-permiso {
            background: #f0fdf4;
            border-left: 4px solid #16a34a;
            color: #166534;
            padding: 15px;
            border-radius: 6px;
            font-size: 14px;
            margin: 20px 0;
            line-height: 1.6;
        }

        @media(max-width: 800px) {

            .sidebar {
                position: static;
                width: 100%;
            }

            main {
                margin-left: 0;
                padding: 20px;
            }

            .cards, .fields {
                grid-template-columns: 1fr;
            }
        }

    </style>

</head>

<body>

    <!-- MENU LATERAL -->

    <aside class="sidebar">

        <h2>RBO</h2>

        <p>Sistema de Recursos Humanos</p>

        <div class="menu">

            <a href="#panel" class="active">
                Panel principal
            </a>

            <a href="#empleados">
                Empleados
            </a>

            <a href="#registro">
                Registro de tarifas
            </a>

            <a href="#permisos">
                Registro de permisos
            </a>

            <a href="#historial">
                Historial
            </a>

        </div>

    </aside>

    <main>

        <header id="panel">

            <h1>Recursos Humanos</h1>

            <p>
                Administración de empleados, tarifas,
                horarios y permisos
            </p>

        </header>

        <!-- TARJETAS CON DATOS REALES -->

        <section class="cards">

            <div class="card">

                <p>Empleados registrados</p>

                <h2>
                    <%= totalEmpleados >= 0
                        ? totalEmpleados : "No disponible" %>
                </h2>

            </div>

            <div class="card">

                <p>Tarifas registradas</p>

                <h2>
                    <%= totalTarifas >= 0
                        ? totalTarifas : "No disponible" %>
                </h2>

            </div>

            <div class="card">

                <p>Estado del sistema</p>

                <h2 class="<%= conexionCorrecta
                        ? "estado-ok" : "estado-error" %>">

                    <%= conexionCorrecta
                        ? "Conectado" : "Error de conexión" %>

                </h2>

            </div>

        </section>

        <!-- CONSULTA DE EMPLEADOS -->

        <section class="panel" id="empleados">

            <h2>Empleados registrados</h2>

            <p>
                Consulta de hasta 100 empleados
                ordenados alfabéticamente.
            </p>

            <div class="tabla-contenedor">

                <table class="tabla-historial">

                    <thead>

                        <tr>

                            <th>Carnet</th>
                            <th>Nombre</th>
                            <th>Apellido</th>
                            <th>Rol</th>
                            <th>Entrada</th>
                            <th>Salida</th>

                        </tr>

                    </thead>

                    <tbody>

                        <% if (errorEmpleados != null) { %>

                            <tr>

                                <td colspan="6" class="vacio">

                                    <%= escapar(errorEmpleados) %>

                                </td>

                            </tr>

                        <% } else if (empleados == null ||
                                      empleados.isEmpty()) { %>

                            <tr>

                                <td colspan="6" class="vacio">

                                    No hay empleados registrados.

                                </td>

                            </tr>

                        <% } else { %>

                            <% for (String[] empleado : empleados) { %>

                                <tr>

                                    <% for (String dato : empleado) { %>

                                        <td>

                                            <%= escapar(dato) %>

                                        </td>

                                    <% } %>

                                </tr>

                            <% } %>

                        <% } %>

                    </tbody>

                </table>

            </div>

        </section>

        <!-- FORMULARIO DE TARIFAS Y HORARIOS -->

        <section class="panel" id="registro">

            <h2>Registrar cambio de tarifa u horario</h2>

            <p>
                Seleccioná qué deseás modificar.
                Los campos deshabilitados conservarán
                los valores de la tabla empleado.
            </p>

            <%
                Object mensaje = request.getAttribute("mensaje");

                if (mensaje != null) {
            %>

                <div class="mensaje">

                    <%= escapar(mensaje.toString()) %>

                </div>

            <%
                }
            %>

            <form
                action="${pageContext.request.contextPath}/RH/registrarTarifa"
                method="POST">

                <div class="fields">

                    <div>

                        <label for="idEmpleado">
                            Carnet del empleado
                        </label>

                        <input type="text"
                               id="idEmpleado"
                               name="idEmpleado"
                               maxlength="10"
                               placeholder="Ej. TEST001"
                               required>

                    </div>

                    <div>

                        <label for="tipoCambio">
                            ¿Qué deseás modificar?
                        </label>

                        <select id="tipoCambio">

                            <option value="tarifa">
                                Solo tarifa
                            </option>

                            <option value="horario">
                                Solo horario
                            </option>

                            <option value="ambos">
                                Tarifa y horario
                            </option>

                        </select>

                    </div>

                    <div>

                        <label for="fecha">
                            Fecha de aplicación
                        </label>

                        <input type="date"
                               id="fecha"
                               name="fecha"
                               value="<%= LocalDate.now() %>"
                               required>

                    </div>

                    <div>

                        <label for="tarifa">
                            Tarifa ($)
                        </label>

                        <input type="number"
                               id="tarifa"
                               name="tarifa"
                               step="0.01"
                               min="0.01"
                               placeholder="0.00"
                               required>

                    </div>

                    <div>

                        <label for="horaEntrada">
                            Hora de entrada
                        </label>

                        <input type="time"
                               id="horaEntrada"
                               name="horaEntrada"
                               disabled>

                    </div>

                    <div>

                        <label for="horaSalida">
                            Hora de salida
                        </label>

                        <input type="time"
                               id="horaSalida"
                               name="horaSalida"
                               disabled>

                    </div>

                </div>

                <button type="submit">

                    Guardar cambio

                </button>

                <p class="nota">

                    Se agregará un nuevo registro
                    al historial de tarifas.

                    Los datos originales del empleado
                    no se modificarán.

                </p>

            </form>

        </section>

        <!-- FORMULARIO DE PERMISOS -->

        <section class="panel" id="permisos">

            <h2>Registro de permisos</h2>

            <p>

                Registrá los permisos autorizados
                para los empleados de la empresa.

            </p>

            <div class="info-permiso">

                <strong>Permisos laborales</strong>

                <p>

                    El período autorizado se registrará
                    en la tabla marca para que pueda
                    ser considerado como tiempo trabajado.

                </p>

            </div>

            <!-- MENSAJES DE EXITO Y ERROR -->

            <%
                Object mensajePermiso =
                    request.getAttribute("mensajePermiso");

                if (mensajePermiso != null) {

                    boolean permisoExitoso =
                        Boolean.TRUE.equals(
                            request.getAttribute("exitoPermiso")
                        );
            %>

                <div class="mensaje <%= permisoExitoso
                    ? "mensaje-exito" : "mensaje-error" %>">

                    <%= escapar(mensajePermiso.toString()) %>

                </div>

            <%
                }
            %>

            <form
                action="${pageContext.request.contextPath}/RH/registrarPermiso"
                method="POST">

                <div class="fields">

                    <!-- SELECCIONAR EMPLEADO -->

                    <div>

                        <label for="empleadoPermiso">

                            Seleccionar empleado

                        </label>

                        <select id="empleadoPermiso"
                                name="idEmpleado"
                                required>

                            <option value="">

                                Seleccioná un empleado

                            </option>

                            <% if (empleados != null) { %>

                                <% for (String[] empleado : empleados) { %>

                                    <option value="<%= escapar(empleado[0]) %>">

                                        <%= escapar(empleado[0]) %>
                                        -
                                        <%= escapar(empleado[1]) %>
                                        <%= escapar(empleado[2]) %>

                                    </option>

                                <% } %>

                            <% } %>

                        </select>

                    </div>

                    <!-- FECHA DEL PERMISO -->

                    <div>

                        <label for="fechaPermiso">

                            Fecha del permiso

                        </label>

                        <input type="date"
                               id="fechaPermiso"
                               name="fechaPermiso"
                               value="<%= LocalDate.now() %>"
                               required>

                    </div>

                    <!-- HORA DE INICIO -->

                    <div>

                        <label for="horaInicio">

                            Hora de inicio del permiso

                        </label>

                        <input type="time"
                               id="horaInicio"
                               name="horaInicio"
                               required>

                    </div>

                    <!-- HORA DE FINALIZACION -->

                    <div>

                        <label for="horaFin">

                            Hora de finalización del permiso

                        </label>

                        <input type="time"
                               id="horaFin"
                               name="horaFin"
                               required>

                    </div>

                    <!-- COMENTARIO -->

                    <div class="campo-completo">

                        <label for="comentario">

                            Motivo o comentario del permiso

                        </label>

                        <textarea id="comentario"
                                  name="comentario"
                                  maxlength="78"
                                  placeholder="Ej. Cita médica, trámite personal o permiso autorizado."></textarea>

                        <p class="nota">

                            Máximo 78 caracteres.

                        </p>

                    </div>

                </div>

                <button type="submit"
                        class="boton-permiso"
                        <%= empleados == null || empleados.isEmpty()
                            ? "disabled" : "" %>>

                    Registrar permiso

                </button>

                <p class="nota">

                    El permiso será almacenado
                    en la tabla marca.

                    No se modificarán las tarifas
                    ni los datos originales del empleado.

                </p>

            </form>

        </section>

        <!-- HISTORIAL DE TARIFAS -->

        <section class="panel" id="historial">

            <h2>Historial de tarifas</h2>

            <p>Últimos 100 registros de tarifas.</p>

            <div class="tabla-contenedor">

                <table class="tabla-historial">

                    <thead>

                        <tr>

                            <th>ID</th>
                            <th>Empleado</th>
                            <th>Fecha</th>
                            <th>Entrada</th>
                            <th>Salida</th>
                            <th>Tarifa</th>

                        </tr>

                    </thead>

                    <tbody>

                        <% if (errorHistorial != null) { %>

                            <tr>

                                <td colspan="6" class="vacio">

                                    <%= escapar(errorHistorial) %>

                                </td>

                            </tr>

                        <% } else if (historial == null ||
                                      historial.isEmpty()) { %>

                            <tr>

                                <td colspan="6" class="vacio">

                                    No hay tarifas registradas.

                                </td>

                            </tr>

                        <% } else { %>

                            <% for (String[] registro : historial) { %>

                                <tr>

                                    <td><%= escapar(registro[0]) %></td>

                                    <td><%= escapar(registro[1]) %></td>

                                    <td><%= escapar(registro[2]) %></td>

                                    <td><%= escapar(registro[3]) %></td>

                                    <td><%= escapar(registro[4]) %></td>

                                    <td>$<%= escapar(registro[5]) %></td>

                                </tr>

                            <% } %>

                        <% } %>

                    </tbody>

                </table>

            </div>

        </section>

    </main>

    <script>

        // CONTROL DE TARIFAS Y HORARIOS

        const tipoCambio =
            document.getElementById('tipoCambio');

        const tarifa =
            document.getElementById('tarifa');

        const entrada =
            document.getElementById('horaEntrada');

        const salida =
            document.getElementById('horaSalida');

        function actualizarCampos() {

            const cambiarTarifa =
                tipoCambio.value !== 'horario';

            const cambiarHorario =
                tipoCambio.value !== 'tarifa';

            tarifa.disabled = !cambiarTarifa;
            tarifa.required = cambiarTarifa;

            entrada.disabled = !cambiarHorario;
            entrada.required = cambiarHorario;

            salida.disabled = !cambiarHorario;
            salida.required = cambiarHorario;

        }

        tipoCambio.addEventListener(
            'change', actualizarCampos
        );

        actualizarCampos();

        // VALIDACION DE HORAS DEL PERMISO

        const horaInicio =
            document.getElementById('horaInicio');

        const horaFin =
            document.getElementById('horaFin');

        function validarHorasPermiso() {

            if (horaInicio.value &&
                horaFin.value &&
                horaFin.value <= horaInicio.value) {

                horaFin.setCustomValidity(
                    'La hora final debe ser posterior a la hora de inicio.'
                );

            } else {

                horaFin.setCustomValidity('');

            }

        }

        horaInicio.addEventListener(
            'change', validarHorasPermiso
        );

        horaFin.addEventListener(
            'change', validarHorasPermiso
        );

        // MENU LATERAL ACTIVO

        const enlaces =
            document.querySelectorAll('.menu a');

        enlaces.forEach(function(enlace) {

            enlace.addEventListener('click', function() {

                enlaces.forEach(function(item) {

                    item.classList.remove('active');

                });

                enlace.classList.add('active');

            });

        });

        // MOSTRAR RESULTADO DEL REGISTRO DE PERMISO

        <% if (request.getAttribute("mensajePermiso") != null) { %>

            document.getElementById('permisos')
                    .scrollIntoView();

        <% } %>

    </script>

</body>

</html>