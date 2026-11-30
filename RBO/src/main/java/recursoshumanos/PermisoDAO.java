
package recursoshumanos;

import basededatos.Conexion;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Date;
import java.sql.Time;

public class PermisoDAO {

    public boolean registrarPermiso(
            String idEmpleado,
            Date fecha,
            Time horaInicio,
            Time horaFin,
            String comentario) {

        // VALIDAR DATOS DEL PERMISO

        if (idEmpleado == null ||
            idEmpleado.trim().isEmpty() ||
            idEmpleado.length() > 10 ||
            fecha == null ||
            horaInicio == null ||
            horaFin == null ||
            !horaFin.after(horaInicio)) {

            return false;
        }

        idEmpleado = idEmpleado.trim();

        String detalle = "Permiso autorizado RH";

        if (comentario != null &&
            !comentario.trim().isEmpty()) {

            detalle += ": " + comentario.trim();
        }

        if (detalle.length() > 100) {
            return false;
        }

        String sql = "INSERT INTO marca "
                + "(fecha_marca, hora_marca, tipo_marca, "
                + "comentario, id_empleado) "
                + "VALUES (?, ?, ?, ?, ?)";

        try (Connection conn = Conexion.getConnection()) {

            conn.setAutoCommit(false);

            try {

                // VERIFICAR Y BLOQUEAR EMPLEADO

                String sqlEmpleado = "SELECT id_empleado "
                        + "FROM empleado "
                        + "WHERE id_empleado = ? FOR UPDATE";

                try (PreparedStatement psEmpleado =
                        conn.prepareStatement(sqlEmpleado)) {

                    psEmpleado.setString(1, idEmpleado);

                    try (ResultSet rs =
                            psEmpleado.executeQuery()) {

                        if (!rs.next()) {
                            conn.rollback();
                            return false;
                        }
                    }
                }

                // VERIFICAR PERMISOS EXISTENTES

                if (existeCruce(
                        conn,
                        idEmpleado,
                        fecha,
                        horaInicio,
                        horaFin)) {

                    conn.rollback();

                    throw new IllegalArgumentException(
                        "Ya existe un permiso registrado "
                        + "para ese horario o un periodo "
                        + "que se cruza con el solicitado."
                    );
                }

                try (PreparedStatement ps =
                        conn.prepareStatement(sql)) {

                    // REGISTRAR INICIO DEL PERMISO

                    ps.setDate(1, fecha);
                    ps.setTime(2, horaInicio);
                    ps.setString(3, "entrada");
                    ps.setString(4, detalle);
                    ps.setString(5, idEmpleado);

                    int entrada = ps.executeUpdate();

                    // REGISTRAR FINAL DEL PERMISO

                    ps.setDate(1, fecha);
                    ps.setTime(2, horaFin);
                    ps.setString(3, "salida");
                    ps.setString(4, detalle);
                    ps.setString(5, idEmpleado);

                    int salida = ps.executeUpdate();

                    if (entrada == 1 && salida == 1) {

                        conn.commit();
                        return true;

                    } else {

                        conn.rollback();
                        return false;
                    }
                }

            } catch (SQLException e) {

                conn.rollback();

                System.err.println(
                    "Error al registrar permiso: "
                    + e.getMessage()
                );

                return false;
            }

        } catch (SQLException | ClassNotFoundException e) {

            System.err.println(
                "Error de conexion: " + e.getMessage()
            );

            return false;
        }
    }

    // VALIDAR PERMISOS DUPLICADOS Y SUPERPUESTOS

    private boolean existeCruce(
            Connection conn,
            String idEmpleado,
            Date fecha,
            Time horaInicio,
            Time horaFin) throws SQLException {

        String sql = "SELECT hora_marca, tipo_marca "
                + "FROM marca "
                + "WHERE id_empleado = ? "
                + "AND fecha_marca = ? "
                + "AND comentario LIKE 'Permiso autorizado RH%' "
                + "AND tipo_marca IN ('entrada', 'salida') "
                + "ORDER BY hora_marca ASC, "
                + "CASE WHEN tipo_marca = 'salida' "
                + "THEN 0 ELSE 1 END, id_marca ASC";

        try (PreparedStatement ps =
                conn.prepareStatement(sql)) {

            ps.setString(1, idEmpleado);
            ps.setDate(2, fecha);

            try (ResultSet rs = ps.executeQuery()) {

                Time inicioExistente = null;

                while (rs.next()) {

                    String tipo = rs.getString("tipo_marca");
                    Time hora = rs.getTime("hora_marca");

                    if ("entrada".equals(tipo)) {

                        if (inicioExistente != null) {
                            return true;
                        }

                        inicioExistente = hora;

                    } else if ("salida".equals(tipo)) {

                        if (inicioExistente == null ||
                            !hora.after(inicioExistente)) {

                            return true;
                        }

                        Time finExistente = hora;

                        if (horaInicio.before(finExistente) &&
                            horaFin.after(inicioExistente)) {

                            return true;
                        }

                        inicioExistente = null;
                    }
                }

                return inicioExistente != null;
            }
        }
    }
}