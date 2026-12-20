package almacen.dao;

import almacen.conexion.ConexionBD;
import almacen.modelo.ResumenMetricaDia;
import almacen.modelo.ResumenProductoVenta;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO especializado en consultas analíticas y métricas de negocio.
 */
public class MetricaDAO {

    private static final String[] NOMBRES_DIAS = new String[] {
        "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"
    };

    private double obtenerMontoEnIntervalo(Timestamp inicioInclusivo, Timestamp finExclusivo) {
        double montoTotal = 0.0;
        String sql = "SELECT COALESCE(SUM(monto_total), 0) AS total FROM VENTA WHERE fecha_hora >= ? AND fecha_hora < ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setTimestamp(1, inicioInclusivo);
                ps.setTimestamp(2, finExclusivo);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        montoTotal = rs.getDouble("total");
                    }
                }
            }
        } catch (SQLException e) {
            System.err.println("Error al consultar monto en intervalo: " + e.getMessage());
        }
        return Math.round(montoTotal * 100.0) / 100.0;
    }

    public double obtenerMontoEnRango(Timestamp inicio, Timestamp fin) {
        double montoTotal = 0.0;
        String sql = "SELECT COALESCE(SUM(monto_total), 0) AS total FROM VENTA WHERE fecha_hora >= ? AND fecha_hora <= ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setTimestamp(1, inicio);
                ps.setTimestamp(2, fin);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        montoTotal = rs.getDouble("total");
                    }
                }
            }
        } catch (SQLException e) {
            System.err.println("Error al consultar monto en rango: " + e.getMessage());
        }
        return Math.round(montoTotal * 100.0) / 100.0;
    }

    public double obtenerMontoTotalDiario(LocalDate fecha) {
        Timestamp inicio = Timestamp.valueOf(fecha.atStartOfDay());
        Timestamp finExclusivo = Timestamp.valueOf(fecha.plusDays(1).atStartOfDay());
        return obtenerMontoEnIntervalo(inicio, finExclusivo);
    }

    public double obtenerMontoTotalSemanal(LocalDate fechaReferencia) {
        LocalDate haceSieteDias = fechaReferencia.minusDays(6);
        Timestamp inicio = Timestamp.valueOf(haceSieteDias.atStartOfDay());
        Timestamp finExclusivo = Timestamp.valueOf(fechaReferencia.plusDays(1).atStartOfDay());
        return obtenerMontoEnIntervalo(inicio, finExclusivo);
    }

    public double obtenerMontoTotalMensual(LocalDate fechaReferencia) {
        LocalDate primerDiaMes = LocalDate.of(fechaReferencia.getYear(), fechaReferencia.getMonthValue(), 1);
        Timestamp inicio = Timestamp.valueOf(primerDiaMes.atStartOfDay());
        Timestamp finExclusivo = Timestamp.valueOf(primerDiaMes.plusMonths(1).atStartOfDay());
        return obtenerMontoEnIntervalo(inicio, finExclusivo);
    }

    public double obtenerTotalCuentasPorCobrarFiado() {
        double totalPendiente = 0.0;
        String sql = "SELECT COALESCE(SUM(saldo_pendiente), 0) AS total_fiado "
                   + "FROM VENTA WHERE estado_pago = 'PENDIENTE_PAGO' AND saldo_pendiente > 0";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    totalPendiente = rs.getDouble("total_fiado");
                }
            }
        } catch (SQLException e) {
            System.err.println("Error al consultar total de fiado pendiente: " + e.getMessage());
        }
        return Math.round(totalPendiente * 100.0) / 100.0;
    }

    public List<ResumenProductoVenta> obtenerProductosMenosVendidos(int limite) {
        List<ResumenProductoVenta> resultado = new ArrayList<>();
        String sql = "SELECT p.codigo_barras, p.nombre, p.categoria, p.precio_unitario, p.stock_actual, "
                   + "COALESCE(SUM(d.cantidad), 0) AS unidades_vendidas, "
                   + "COALESCE(SUM(d.subtotal), 0) AS monto_generado "
                   + "FROM PRODUCTO p "
                   + "LEFT JOIN DETALLE_VENTA d ON p.codigo_barras = d.codigo_barras "
                   + "WHERE p.activo = TRUE "
                   + "GROUP BY p.codigo_barras, p.nombre, p.categoria, p.precio_unitario, p.stock_actual "
                   + "ORDER BY unidades_vendidas ASC, monto_generado ASC, p.nombre ASC";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                int contador = 0;
                while (rs.next() && contador < limite) {
                    ResumenProductoVenta item = new ResumenProductoVenta(
                            rs.getString("codigo_barras"),
                            rs.getString("nombre"),
                            rs.getString("categoria"),
                            rs.getDouble("precio_unitario"),
                            rs.getDouble("stock_actual"),
                            rs.getInt("unidades_vendidas"),
                            rs.getDouble("monto_generado")
                    );
                    resultado.add(item);
                    contador = contador + 1;
                }
            }
        } catch (SQLException e) {
            System.err.println("Error al obtener productos menos vendidos: " + e.getMessage());
        }
        return resultado;
    }

    public List<ResumenMetricaDia> obtenerDesgloseSemanal(LocalDate lunesDeLaSemana) {
        int valorDia = lunesDeLaSemana.getDayOfWeek().getValue();
        LocalDate lunesReal = lunesDeLaSemana.minusDays(valorDia - 1);

        List<ResumenMetricaDia> desglose = new ArrayList<>();
        String sqlDia = "SELECT COUNT(*) AS tickets, COALESCE(SUM(cantidad_items), 0) AS unidades, "
                      + "COALESCE(SUM(monto_total), 0) AS monto "
                      + "FROM VENTA WHERE fecha_hora >= ? AND fecha_hora < ?";

        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sqlDia)) {
                for (int i = 0; i < 7; i++) {
                    LocalDate fechaDia = lunesReal.plusDays(i);
                    Timestamp inicioDia = Timestamp.valueOf(fechaDia.atStartOfDay());
                    Timestamp finDiaExclusivo = Timestamp.valueOf(fechaDia.plusDays(1).atStartOfDay());

                    ps.setTimestamp(1, inicioDia);
                    ps.setTimestamp(2, finDiaExclusivo);
                    int tickets = 0;
                    int unidades = 0;
                    double monto = 0.0;
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            tickets = rs.getInt("tickets");
                            unidades = rs.getInt("unidades");
                            monto = rs.getDouble("monto");
                        }
                    }

                    ResumenMetricaDia resumenDia = new ResumenMetricaDia(
                            i + 1,
                            NOMBRES_DIAS[i],
                            fechaDia,
                            tickets,
                            unidades,
                            Math.round(monto * 100.0) / 100.0
                    );
                    desglose.add(resumenDia);
                }
            }
        } catch (SQLException e) {
            System.err.println("Error al analizar desglose semanal: " + e.getMessage());
        }
        return desglose;
    }

    public List<LocalDate> listarLunesDeSemanasExistentes() {
        List<LocalDate> lunesSemanas = new ArrayList<>();
        String sql = "SELECT fecha_hora FROM VENTA ORDER BY fecha_hora DESC";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp ts = rs.getTimestamp("fecha_hora");
                    if (ts != null) {
                        LocalDate fecha = ts.toLocalDateTime().toLocalDate();
                        DayOfWeek dow = fecha.getDayOfWeek();
                        LocalDate lunes = fecha.minusDays(dow.getValue() - 1);

                        if (!lunesSemanas.contains(lunes)) {
                            lunesSemanas.add(lunes);
                        }
                    }
                }
            }
        } catch (SQLException e) {
            System.err.println("Error al listar semanas existentes: " + e.getMessage());
        }

        if (lunesSemanas.isEmpty()) {
            LocalDate hoy = LocalDate.now();
            LocalDate lunesActual = hoy.minusDays(hoy.getDayOfWeek().getValue() - 1);
            lunesSemanas.add(lunesActual);
        }
        return lunesSemanas;
    }
}
