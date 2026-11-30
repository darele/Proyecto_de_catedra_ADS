
package recursoshumanos;

import java.io.IOException;
import java.sql.Date;
import java.sql.Time;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@WebServlet("/RH/registrarPermiso")
public class PermisoServlet extends HttpServlet {

    @Override
    protected void doPost(
            HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        request.setCharacterEncoding("UTF-8");

        String idEmpleado =
                request.getParameter("idEmpleado");

        String fecha =
                request.getParameter("fechaPermiso");

        String inicio =
                request.getParameter("horaInicio");

        String fin =
                request.getParameter("horaFin");

        String comentario =
                request.getParameter("comentario");

        String mensaje;
        boolean exito = false;

        try {

            // VALIDAR EMPLEADO

            if (idEmpleado == null ||
                idEmpleado.trim().isEmpty()) {

                throw new IllegalArgumentException(
                    "Seleccioná un empleado."
                );
            }

            idEmpleado = idEmpleado.trim();

            if (idEmpleado.length() > 10) {

                throw new IllegalArgumentException(
                    "El carnet del empleado no es válido."
                );
            }

            // VALIDAR FECHA

            if (fecha == null ||
                fecha.trim().isEmpty()) {

                throw new IllegalArgumentException(
                    "Seleccioná la fecha del permiso."
                );
            }

            LocalDate fechaPermiso =
                    LocalDate.parse(fecha);

            // VALIDAR HORARIOS

            if (inicio == null ||
                inicio.trim().isEmpty() ||
                fin == null ||
                fin.trim().isEmpty()) {

                throw new IllegalArgumentException(
                    "Completá las horas del permiso."
                );
            }

            LocalTime horaInicio =
                    LocalTime.parse(inicio);

            LocalTime horaFin =
                    LocalTime.parse(fin);

            if (!horaFin.isAfter(horaInicio)) {

                throw new IllegalArgumentException(
                    "La hora final debe ser posterior "
                    + "a la hora de inicio."
                );
            }

            // VALIDAR COMENTARIO

            if (comentario == null) {
                comentario = "";
            }

            comentario = comentario.trim();

            if (comentario.length() > 78) {

                throw new IllegalArgumentException(
                    "El comentario no puede superar "
                    + "los 78 caracteres."
                );
            }

            // REGISTRAR PERMISO EN MYSQL

            PermisoDAO dao = new PermisoDAO();

            boolean registrado = dao.registrarPermiso(
                    idEmpleado,
                    Date.valueOf(fechaPermiso),
                    Time.valueOf(horaInicio),
                    Time.valueOf(horaFin),
                    comentario
            );

            if (registrado) {

                mensaje =
                    "Permiso registrado correctamente.";

                exito = true;

            } else {

                mensaje =
                    "No se pudo registrar el permiso. "
                    + "Verificá los datos ingresados.";

            }

        } catch (DateTimeParseException e) {

            mensaje =
                "La fecha o las horas no son válidas.";

        } catch (IllegalArgumentException e) {

            // MOSTRAR ERRORES DE VALIDACION,
            // PERMISOS DUPLICADOS O SUPERPUESTOS

            mensaje = e.getMessage();

        } catch (Exception e) {

            mensaje =
                "Ocurrió un error al registrar el permiso.";

            log("Error al registrar permiso", e);
        }

        // ENVIAR RESULTADO AL FORMULARIO

        request.setAttribute(
                "mensajePermiso", mensaje
        );

        request.setAttribute(
                "exitoPermiso", exito
        );

        request.getRequestDispatcher("/RH/RHindex.jsp")
               .forward(request, response);
    }
}
