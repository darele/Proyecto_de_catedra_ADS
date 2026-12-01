package sv.edu.udb.rbo.model;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import sv.edu.udb.rbo.beans.Marca;
import sv.edu.udb.rbo.beans.Permiso;

/**
 * SQL de la tabla Marca (clase "Peer" del libro, Capítulo 5).
 *
 * <p>Los métodos que reciben una {@link Connection} en lugar del DataManager trabajan dentro
 * de una transacción que abre el DataManager (registro de permisos de RH): no abren ni cierran
 * la conexión.</p>
 *
 * <p>CAMBIOS (integración respaldo-rh): {@link #insertarConFechaYHora} y {@link #listarPermisos}
 * son nuevos (vienen del INSERT y de existeCruce del antiguo PermisoDAO); getMarcaPorId ahora lee
 * fecha_marca con getDate (antes getTime sobre una columna DATE).</p>
 */
public final class MarcaPeer {

    private MarcaPeer() {
    }

    /**
     * Inserta una marca con la fecha y la hora que trae el bean (no las de la base). Lo usa el
     * registro de permisos de RH, dentro de su transacción.
     *
     * @return el id_marca generado, o -1 si no se insertó.
     */
    public static int insertarConFechaYHora(Connection connection, Marca marca) throws SQLException {
        String sql = "INSERT INTO Marca (fecha_marca, hora_marca, tipo_marca, comentario, id_empleado)"
                + " VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setDate(1, marca.getFechaMarca());
            ps.setTime(2, marca.getHoraMarca());
            ps.setString(3, marca.getTipoMarca());
            ps.setString(4, marca.getComentario());
            ps.setString(5, marca.getIdEmpleado());
            if (ps.executeUpdate() != 1) {
                return -1;
            }
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? keys.getInt(1) : -1;
            }
        }
    }

    /**
     * Marcas de permiso (comentario que empieza con {@value Permiso#PREFIJO}) de un empleado en
     * una fecha, en el orden en que se emparejan: por hora y, a la misma hora, la salida antes
     * que la entrada. Las marcas normales del empleado no se incluyen.
     *
     * <p>El prefijo se compara byte a byte ({@code LIKE CAST(? AS BINARY)}), no con la collation
     * de la columna: con utf8mb4_general_ci, utf8mb4_unicode_ci o latin1_swedish_ci un LIKE común
     * ignora mayúsculas y tildes, y tomaría por permiso una marca del empleado con el comentario
     * "Pérmiso autorizado RH". RH siempre escribe el prefijo exacto.</p>
     */
    public static List<Marca> listarPermisos(Connection connection, String idEmpleado, Date fecha)
            throws SQLException {
        String sql = "SELECT id_marca, hora_marca, tipo_marca FROM Marca"
                + " WHERE id_empleado = ? AND fecha_marca = ? AND comentario LIKE CAST(? AS BINARY)"
                + " AND tipo_marca IN (?, ?)"
                + " ORDER BY hora_marca ASC, CASE WHEN tipo_marca = ? THEN 0 ELSE 1 END, id_marca ASC";
        List<Marca> marcas = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, idEmpleado);
            ps.setDate(2, fecha);
            ps.setString(3, Permiso.PREFIJO + "%");
            ps.setString(4, Permiso.TIPO_INICIO);
            ps.setString(5, Permiso.TIPO_FIN);
            ps.setString(6, Permiso.TIPO_FIN);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Marca marca = new Marca();
                    marca.setIdMarca(rs.getInt("id_marca"));
                    marca.setIdEmpleado(idEmpleado);
                    marca.setFechaMarca(fecha);
                    marca.setHoraMarca(rs.getTime("hora_marca"));
                    marca.setTipoMarca(rs.getString("tipo_marca"));
                    marcas.add(marca);
                }
            }
        }
        return marcas;
    }

    /** La fecha y la hora las pone la base con DEFAULT (CURRENT_DATE) / (CURRENT_TIME). */
    public static int insertarMarca(DataManager dataManager, Marca marca) throws SQLException {
        String sql = "INSERT INTO Marca (tipo_marca, comentario, id_empleado) VALUES (?, ?, ?)";
        try (Connection connection = dataManager.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, marca.getTipoMarca());
            ps.setString(2, marca.getComentario());
            ps.setString(3, marca.getIdEmpleado());
            int filasAfectadas = ps.executeUpdate();
            int idMarca = -1;
            if (filasAfectadas > 0) {
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        idMarca = keys.getInt(1);
                    }
                }
            }
            return idMarca;
        }
    }

    public static int contarDeHoy(DataManager dataManager) throws SQLException {
        try (Connection connection = dataManager.getConnection();
             Statement s = connection.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM Marca WHERE fecha_marca = CURRENT_DATE")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    public static Marca getMarcaPorId(DataManager dataManager, int idMarca) throws SQLException {
        String sql = "SELECT id_marca, fecha_marca, hora_marca, tipo_marca, comentario, id_empleado"
                + " FROM marca WHERE id_marca = ?";
        try (Connection connection = dataManager.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, String.valueOf(idMarca));
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                Marca ans = new Marca(
                        rs.getString("id_empleado"),
                        rs.getString("tipo_marca"),
                        rs.getString("comentario")
                );
                ans.setIdMarca(rs.getInt("id_marca"));
                ans.setHoraMarca(rs.getTime("hora_marca"));
                ans.setFechaMarca(rs.getDate("fecha_marca")); // CORRECCIÓN: antes rs.getTime (columna DATE)
                return ans;
            }
        }
    }
}
