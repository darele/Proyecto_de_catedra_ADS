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

@WebServlet("/RH/registrarTarifa")
public class TarifaServlet extends HttpServlet {

    @Override
    protected void doPost(
            HttpServletRequest request,
            HttpServletResponse response)
            throws ServletException, IOException {

        request.setCharacterEncoding("UTF-8");

        String idEmpleado = request.getParameter("idEmpleado");
        String fecha = request.getParameter("fecha");
        String entrada = request.getParameter("horaEntrada");
        String salida = request.getParameter("horaSalida");
        String monto = request.getParameter("tarifa");

        String mensaje;

        try {

            // VALIDAR CARNET DEL EMPLEADO

            if (idEmpleado == null ||
                idEmpleado.trim().isEmpty()) {

                throw new IllegalArgumentException(
                    "Ingresá el carnet del empleado."
                );
            }

            idEmpleado = idEmpleado.trim();

            if (idEmpleado.length() > 10) {

                throw new IllegalArgumentException(
                    "El carnet no puede superar 10 caracteres."
                );
            }

            // CONSULTAR DATOS ACTUALES DEL EMPLEADO

            EmpleadosDAO empleadosDAO = new EmpleadosDAO();

            String[] empleado =
                    empleadosDAO.obtenerEmpleadoPorId(idEmpleado);

            if (empleado == null) {

                throw new IllegalArgumentException(
                    "El empleado ingresado no existe."
                );
            }

            // VALIDAR QUE EXISTA ALGUN DATO NUEVO

            boolean cambiarTarifa =
                    monto != null && !monto.trim().isEmpty();

            boolean cambiarEntrada =
                    entrada != null && !entrada.trim().isEmpty();

            boolean cambiarSalida =
                    salida != null && !salida.trim().isEmpty();

            if (!cambiarTarifa &&
                !cambiarEntrada &&
                !cambiarSalida) {

                throw new IllegalArgumentException(
                    "Ingresá una nueva tarifa o un nuevo horario."
                );
            }

            // CONSERVAR TARIFA ACTUAL SI NO SE MODIFICA

            if (!cambiarTarifa) {
                monto = empleado[3];
            }

            // CONSERVAR HORARIO ACTUAL SI NO SE MODIFICA

            if (!cambiarEntrada) {
                entrada = empleado[4];
            }

            if (!cambiarSalida) {
                salida = empleado[5];
            }

            // VALIDAR TARIFA

            if (monto == null || monto.trim().isEmpty()) {

                throw new IllegalArgumentException(
                    "El empleado no tiene una tarifa asignada. "
                    + "Ingresá una tarifa."
                );
            }

            double valorTarifa =
                    Double.parseDouble(monto.trim());

            if (!Double.isFinite(valorTarifa) ||
                valorTarifa <= 0) {

                throw new IllegalArgumentException(
                    "La tarifa debe ser mayor que cero."
                );
            }

            // VALIDAR FECHA

            if (fecha == null || fecha.trim().isEmpty()) {

                throw new IllegalArgumentException(
                    "Seleccioná una fecha."
                );
            }

            LocalDate fechaTarifa =
                    LocalDate.parse(fecha.trim());

            // VALIDAR HORARIOS

            if (entrada == null || entrada.trim().isEmpty() ||
                salida == null || salida.trim().isEmpty()) {

                throw new IllegalArgumentException(
                    "El empleado no tiene un horario completo. "
                    + "Ingresá las horas correspondientes."
                );
            }

            LocalTime horaEntrada =
                    LocalTime.parse(entrada.trim());

            LocalTime horaSalida =
                    LocalTime.parse(salida.trim());

            if (!horaSalida.isAfter(horaEntrada)) {

                throw new IllegalArgumentException(
                    "La hora de salida debe ser posterior "
                    + "a la hora de entrada."
                );
            }

            // REGISTRAR NUEVA TARIFA EN MYSQL

            TarifaDAO dao = new TarifaDAO();

            boolean registrado = dao.registrarTarifa(
                idEmpleado,
                Date.valueOf(fechaTarifa),
                Time.valueOf(horaEntrada),
                Time.valueOf(horaSalida),
                valorTarifa
            );

            if (registrado) {

                mensaje = "Tarifa u horario registrado "
                        + "correctamente.";

            } else {

                mensaje = "No se pudo registrar el cambio.";
            }

        } catch (DateTimeParseException e) {

            mensaje = "La fecha o los horarios no son válidos.";

        } catch (NumberFormatException e) {

            mensaje = "Ingresá una tarifa numérica válida.";

        } catch (IllegalArgumentException e) {

            mensaje = e.getMessage();

        } catch (Exception e) {

            mensaje = "Ocurrió un error al registrar el cambio.";

            log("Error al registrar tarifa u horario", e);
        }

        request.setAttribute("mensaje", mensaje);

        request.getRequestDispatcher("/RH/RHindex.jsp")
               .forward(request, response);
    }
}