package sv.edu.udb.rbo.model;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Base de datos de mentira para probar los Peer y el DataManager sin MySQL.
 *
 * <p>Las conexiones, sentencias y resultados son {@link Proxy} de las interfaces de JDBC. Cada
 * sentencia preparada la responden {@link Consulta} (executeQuery) y {@link Actualizacion}
 * (executeUpdate) según su SQL. Lo que pasa en las conexiones queda anotado en
 * {@link #eventos}, en orden. El ResultSet respeta la regla de JDBC de que {@code wasNull()}
 * habla de la última columna leída.</p>
 */
final class JdbcFalso {

    /** Filas que devuelve un executeQuery (columna → valor; un valor null es un NULL). */
    @FunctionalInterface
    interface Consulta {
        List<Map<String, Object>> filas(String sql) throws SQLException;
    }

    /** Filas afectadas por un executeUpdate. */
    @FunctionalInterface
    interface Actualizacion {
        int filas(String sql) throws SQLException;
    }

    @FunctionalInterface
    private interface Manejador {
        Object atender(String metodo, Object[] args) throws Throwable;
    }

    /**
     * En orden: "setAutoCommit(x)", "commit", "rollback", "close", "consulta: SQL" y
     * "actualizacion: SQL". Las sentencias del esquema (EsquemaPeer) no se anotan.
     */
    final List<String> eventos = new ArrayList<>();

    private final Consulta consulta;
    private final Actualizacion actualizacion;
    private int siguienteId = 100;

    JdbcFalso(Consulta consulta, Actualizacion actualizacion) {
        this.consulta = consulta;
        this.actualizacion = actualizacion;
    }

    /** Una fila: pares columna, valor. */
    static Map<String, Object> fila(Object... columnaValor) {
        Map<String, Object> fila = new LinkedHashMap<>();
        for (int i = 0; i < columnaValor.length; i += 2) {
            fila.put((String) columnaValor[i], columnaValor[i + 1]);
        }
        return fila;
    }

    /** Un DataManager que usa esta base en lugar del pool JNDI. */
    DataManager dataManager() {
        return new DataManager() {
            @Override
            public Connection getConnection() {
                return conexion();
            }
        };
    }

    /** Posición del primer evento igual a {@code evento}, o -1. */
    int primero(String evento) {
        return eventos.indexOf(evento);
    }

    /** Posición del último evento igual a {@code evento}, o -1. */
    int ultimo(String evento) {
        return eventos.lastIndexOf(evento);
    }

    private Connection conexion() {
        boolean[] autoCommit = {true};
        return proxy(Connection.class, (metodo, args) -> {
            switch (metodo) {
                case "getAutoCommit":
                    return autoCommit[0];
                case "setAutoCommit":
                    autoCommit[0] = (Boolean) args[0];
                    eventos.add("setAutoCommit(" + args[0] + ")");
                    return null;
                case "commit":
                case "rollback":
                case "close":
                    eventos.add(metodo);
                    return null;
                case "createStatement":
                    return esquema();
                case "prepareStatement":
                    return sentencia((String) args[0]);
                default:
                    throw new UnsupportedOperationException("Connection." + metodo);
            }
        });
    }

    /** El Statement con que EsquemaPeer ejecuta rbo_create.sql: acepta todo y no anota nada. */
    private static Statement esquema() {
        return proxy(Statement.class, (metodo, args) -> {
            switch (metodo) {
                case "execute":
                    return false;
                case "close":
                    return null;
                default:
                    throw new UnsupportedOperationException("Statement." + metodo);
            }
        });
    }

    private PreparedStatement sentencia(String sql) {
        return proxy(PreparedStatement.class, (metodo, args) -> {
            switch (metodo) {
                case "executeQuery":
                    eventos.add("consulta: " + sql);
                    return resultado(consulta.filas(sql));
                case "executeUpdate":
                    eventos.add("actualizacion: " + sql);
                    return actualizacion.filas(sql);
                case "getGeneratedKeys":
                    return resultado(List.of(fila("GENERATED_KEY", siguienteId++)));
                case "close":
                    return null;
                default:
                    if (metodo.startsWith("set")) {
                        return null; // parámetros: no hacen falta para estas pruebas
                    }
                    throw new UnsupportedOperationException("PreparedStatement." + metodo);
            }
        });
    }

    /** ResultSet sobre las filas dadas. Acepta columnas por nombre (sin importar mayúsculas) o por número. */
    static ResultSet resultado(List<Map<String, Object>> filas) {
        int[] actual = {-1};
        boolean[] ultimoNulo = {false};
        return proxy(ResultSet.class, (metodo, args) -> {
            switch (metodo) {
                case "next":
                    actual[0]++;
                    return actual[0] < filas.size();
                case "wasNull":
                    return ultimoNulo[0];
                case "close":
                    return null;
                case "getString":
                case "getInt":
                case "getDouble":
                case "getTime":
                case "getDate":
                    Object valor = valor(filas.get(actual[0]), args[0]);
                    ultimoNulo[0] = (valor == null);
                    if (valor == null) {
                        // Lo que devuelve JDBC ante un NULL en una columna numérica.
                        return "getInt".equals(metodo) ? (Object) 0 : "getDouble".equals(metodo) ? (Object) 0.0 : null;
                    }
                    return valor;
                default:
                    throw new UnsupportedOperationException("ResultSet." + metodo);
            }
        });
    }

    private static Object valor(Map<String, Object> fila, Object columna) throws SQLException {
        if (columna instanceof Integer) {
            return new ArrayList<>(fila.values()).get((Integer) columna - 1);
        }
        for (Map.Entry<String, Object> entrada : fila.entrySet()) {
            if (entrada.getKey().equalsIgnoreCase((String) columna)) {
                return entrada.getValue();
            }
        }
        throw new SQLException("Columna desconocida en la prueba: " + columna);
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> tipo, Manejador manejador) {
        return (T) Proxy.newProxyInstance(JdbcFalso.class.getClassLoader(), new Class<?>[]{tipo},
                (instancia, metodo, args) -> {
                    switch (metodo.getName()) {
                        case "toString":
                            return tipo.getSimpleName() + " de prueba";
                        case "hashCode":
                            return System.identityHashCode(instancia);
                        case "equals":
                            return instancia == args[0];
                        default:
                            return manejador.atender(metodo.getName(), args);
                    }
                });
    }
}
