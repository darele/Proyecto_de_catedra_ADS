<%@page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8"%>
<%@taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core"%>
<%--
    Fragmento: menú lateral de la Interfaz de RH (como AdminMenu.jsp).
    Cada enlace llama al controlador /rh con su action.
    requestScope.seccion indica qué opción resaltar.
    Para agregar una pantalla, agregue aquí su enlace (ver RHServlet).
    CAMBIO (rama respaldo-rh): nueva opción "Permisos" (action=permisos) y "Tarifas" pasa a
    llamarse "Tarifas y horarios". En la rama eran secciones de RH/RHindex.jsp.
--%>
<c:url var="urlInicio" value="/rh"/>
<c:url var="urlEmpleados" value="/rh">
    <c:param name="action" value="empleados"/>
</c:url>
<c:url var="urlTarifas" value="/rh">
    <c:param name="action" value="tarifas"/>
</c:url>
<c:url var="urlPermisos" value="/rh">
    <c:param name="action" value="permisos"/>
</c:url>
<c:url var="urlMarca" value="/rbo">
    <c:param name="action" value="marca"/>
</c:url>
<nav class="admin-menu">
    <h3>Recursos Humanos</h3>
    <a href="${urlInicio}" class="${seccion == 'inicio' ? 'activo' : ''}">Inicio</a>
    <a href="${urlEmpleados}" class="${seccion == 'empleados' ? 'activo' : ''}">Empleados</a>
    <a href="${urlTarifas}" class="${seccion == 'tarifas' ? 'activo' : ''}">Tarifas y horarios</a>
    <a href="${urlPermisos}" class="${seccion == 'permisos' ? 'activo' : ''}">Permisos</a>
    <%-- La sesión de prueba (modo desarrollo) no tiene un empleado real que pueda marcar --%>
    <c:if test="${empty sessionScope.sesionDePrueba}">
        <a href="${urlMarca}">Mi marca de asistencia</a>
    </c:if>
</nav>
