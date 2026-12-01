<%@page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8"%>
<%@taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core"%>
<%--
    Vista: registrar un permiso laboral.
    Datos que recibe del controlador (RHServlet):
      requestScope.empleados       (List<beans.Empleado>) opciones del select de empleado.
      requestScope.errorEmpleados  (String, opcional)     error al leer los empleados.
      requestScope.hoy             (String yyyy-MM-dd)    fecha por defecto del formulario.
      requestScope.maxComentario   (Integer)              largo máximo del motivo (beans.Permiso.MAX_COMENTARIO).
      requestScope.error           (String, opcional)     error al registrar (validación, permiso que se
                                                          cruza con otro, o base de datos).
      requestScope.errorDetalle    (String, opcional)     mensaje original del driver, para depurar.
      requestScope.mensajeOk       (String, opcional)     confirmación tras registrar (llega con ?ok=1).
    Si hubo error, el formulario conserva lo que se escribió (param.*).
    El permiso se guarda como dos marcas (entrada y salida) en la tabla Marca.

    ORIGEN (rama respaldo-rh): vista nueva. Es la sección "Registro de permisos" de
    RH/RHindex.jsp pasada al esquema de vistas de main (TopMenu + RHMenu + JSTL, sin scriptlets).
    El formulario ahora va a /rh?action=registrar-permiso en lugar de /RH/registrarPermiso.
    El máximo del motivo es 77 (antes 78), para que quepa en Marca.comentario (ver RHServlet).
--%>
<!DOCTYPE html>
<html lang="es">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Permisos - Interfaz de RH - RBO</title>
    <link rel="stylesheet" href="<c:url value='/css/rbo.css'/>">
</head>
<body class="pagina-app pagina-admin">

<jsp:include page="/WEB-INF/jsp/TopMenu.jsp" flush="true"/>

<div class="admin-layout">
    <jsp:include page="/WEB-INF/jsp/rh/RHMenu.jsp" flush="true"/>

    <main class="admin-contenido">
        <h2>Registro de permisos</h2>
        <p>Registre los permisos autorizados para los empleados de la empresa.</p>

        <div class="alert-info">
            <strong>Permisos laborales:</strong>
            el período autorizado se registrará en la tabla marca para que pueda ser considerado
            como tiempo trabajado.
        </div>

        <c:if test="${not empty mensajeOk}">
            <div class="exito-msg"><c:out value="${mensajeOk}"/></div>
        </c:if>
        <c:if test="${not empty error}">
            <div class="error-msg error-detallado">
                <strong><c:out value="${error}"/></strong>
                <c:if test="${not empty errorDetalle}">
                    <details>
                        <summary>Detalle técnico</summary>
                        <code><c:out value="${errorDetalle}"/></code>
                    </details>
                </c:if>
            </div>
        </c:if>
        <c:if test="${not empty errorEmpleados}">
            <div class="error-msg"><c:out value="${errorEmpleados}"/></div>
        </c:if>

        <%-- Valores por defecto del formulario; si hubo error se conserva lo que se escribió. --%>
        <c:set var="valorFecha" value="${empty param.fechaPermiso ? hoy : param.fechaPermiso}"/>

        <form action="<c:url value='/rh'/>" method="POST" class="formulario">
            <input type="hidden" name="action" value="registrar-permiso">

            <div class="campo">
                <label for="empleadoPermiso">Empleado:</label>
                <select id="empleadoPermiso" name="idEmpleado" required>
                    <option value="">-- Seleccione --</option>
                    <c:forEach var="emp" items="${empleados}">
                        <option value="<c:out value='${emp.idEmpleado}'/>"
                            ${param.idEmpleado == emp.idEmpleado ? 'selected' : ''}>
                            <c:out value="${emp.idEmpleado}"/> - <c:out value="${emp.nombreCompleto}"/>
                        </option>
                    </c:forEach>
                </select>
            </div>

            <div class="campo">
                <label for="fechaPermiso">Fecha del permiso:</label>
                <input type="date" id="fechaPermiso" name="fechaPermiso" required
                       value="<c:out value='${valorFecha}'/>">
            </div>

            <div class="campo">
                <label for="horaInicio">Hora de inicio del permiso:</label>
                <input type="time" id="horaInicio" name="horaInicio" required
                       value="<c:out value='${param.horaInicio}'/>">
            </div>

            <div class="campo">
                <label for="horaFin">Hora de finalización del permiso:</label>
                <input type="time" id="horaFin" name="horaFin" required
                       value="<c:out value='${param.horaFin}'/>">
            </div>

            <div class="campo">
                <label for="comentario">Motivo o comentario del permiso:</label>
                <div>
                    <textarea id="comentario" name="comentario" maxlength="${maxComentario}"
                              placeholder="Ej. Cita médica, trámite personal o permiso autorizado."><c:out value="${param.comentario}"/></textarea>
                    <span class="helper-text">Opcional. Máximo <c:out value="${maxComentario}"/> caracteres.</span>
                </div>
            </div>

            <div class="acciones">
                <%-- Sin empleados no hay a quién registrarle el permiso. --%>
                <button type="submit" class="btn" ${empty empleados ? 'disabled' : ''}>Registrar permiso</button>
            </div>
            <p class="texto-tenue">
                El permiso será almacenado en la tabla marca.
                No se modificarán las tarifas ni los datos originales del empleado.
            </p>
        </form>
    </main>
</div>

<script>
    (function () {
        var horaInicio = document.getElementById('horaInicio');
        var horaFin = document.getElementById('horaFin');

        // Aviso inmediato; el servidor vuelve a validarlo.
        function validarHorasPermiso() {
            if (horaInicio.value && horaFin.value && horaFin.value <= horaInicio.value) {
                horaFin.setCustomValidity('La hora final debe ser posterior a la hora de inicio.');
            } else {
                horaFin.setCustomValidity('');
            }
        }

        horaInicio.addEventListener('change', validarHorasPermiso);
        horaFin.addEventListener('change', validarHorasPermiso);
        validarHorasPermiso();
    })();
</script>

</body>
</html>
