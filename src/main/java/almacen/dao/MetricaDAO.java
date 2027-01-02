package almacen.dao;

import almacen.conexion.ConexionBD;
import almacen.modelo.ResumenMetricaDia;
import almacen.modelo.ResumenProductoVenta;
import almacen.util.MonedaUtil;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * DAO especializado en consultas analíticas y métricas de negocio con redondeo {@link BigDecimal}.
 */
public class MetricaDAO {

    private static final Logger LOGGER = LoggerFactory.getLogger(MetricaDAO.class);

    private static final String[] NOMBRES_DIAS = new String[] {
        "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"
    };

    private BigDecimal obtenerMontoEnIntervaloDecimal(Timestamp inicioInclusivo, Timestamp finExclusivo) {
        BigDecimal montoTotal = MonedaUtil.CERO_MONEDA;
        String sql = "SELECT COALESCE(SUM(monto_total), 0) AS total FROM VENTA "
                   + "WHERE estado_pago <> 'ANULADA' AND fecha_hora >= ? AND fecha_hora < ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setTimestamp(1, inicioInclusivo);
                ps.setTimestamp(2, finExclusivo);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        montoTotal = MonedaUtil.redondearMoneda(rs.getDouble("total"));
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al consultar monto en intervalo [{} - {})", inicioInclusivo, finExclusivo, e);
        }
        return montoTotal;
    }

    public double obtenerMontoEnRango(Timestamp inicio, Timestamp fin) {
        BigDecimal montoTotal = MonedaUtil.CERO_MONEDA;
        String sql = "SELECT COALESCE(SUM(monto_total), 0) AS total FROM VENTA "
                   + "WHERE estado_pago <> 'ANULADA' AND fecha_hora >= ? AND fecha_hora <= ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setTimestamp(1, inicio);
                ps.setTimestamp(2, fin);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        montoTotal = MonedaUtil.redondearMoneda(rs.getDouble("total"));
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al consultar monto en rango", e);
        }
        return montoTotal.doubleValue();
    }

    private BigDecimal obtenerGananciaEnIntervaloDecimal(Timestamp inicioInclusivo, Timestamp finExclusivo) {
        BigDecimal gananciaTotal = MonedaUtil.CERO_MONEDA;
        String sql = "SELECT COALESCE(SUM(d.subtotal - d.costo_total), 0) AS ganancia "
                   + "FROM DETALLE_VENTA d "
                   + "INNER JOIN VENTA v ON d.id_venta = v.id_venta "
                   + "WHERE v.estado_pago <> 'ANULADA' AND v.fecha_hora >= ? AND v.fecha_hora < ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setTimestamp(1, inicioInclusivo);
                ps.setTimestamp(2, finExclusivo);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        gananciaTotal = MonedaUtil.redondearMoneda(rs.getDouble("ganancia"));
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al consultar ganancia neta en intervalo [{} - {})", inicioInclusivo, finExclusivo, e);
        }
        return gananciaTotal;
    }

    public double obtenerGananciaNetaDiaria(LocalDate fecha) {
        Timestamp inicio = Timestamp.valueOf(fecha.atStartOfDay());
        Timestamp finExclusivo = Timestamp.valueOf(fecha.plusDays(1).atStartOfDay());
        return obtenerGananciaEnIntervaloDecimal(inicio, finExclusivo).doubleValue();
    }

    public double obtenerGananciaNetaSemanal(LocalDate fechaReferencia) {
        LocalDate lunesSemana = fechaReferencia.minusDays(fechaReferencia.getDayOfWeek().getValue() - 1);
        Timestamp inicio = Timestamp.valueOf(lunesSemana.atStartOfDay());
        Timestamp finExclusivo = Timestamp.valueOf(lunesSemana.plusDays(7).atStartOfDay());
        return obtenerGananciaEnIntervaloDecimal(inicio, finExclusivo).doubleValue();
    }

    public double obtenerGananciaNetaMensual(LocalDate fechaReferencia) {
        LocalDate primerDiaMes = LocalDate.of(fechaReferencia.getYear(), fechaReferencia.getMonthValue(), 1);
        Timestamp inicio = Timestamp.valueOf(primerDiaMes.atStartOfDay());
        Timestamp finExclusivo = Timestamp.valueOf(primerDiaMes.plusMonths(1).atStartOfDay());
        return obtenerGananciaEnIntervaloDecimal(inicio, finExclusivo).doubleValue();
    }

    public double obtenerMontoTotalDiario(LocalDate fecha) {
        Timestamp inicio = Timestamp.valueOf(fecha.atStartOfDay());
        Timestamp finExclusivo = Timestamp.valueOf(fecha.plusDays(1).atStartOfDay());
        return obtenerMontoEnIntervaloDecimal(inicio, finExclusivo).doubleValue();
    }

    public double obtenerMontoTotalSemanal(LocalDate fechaReferencia) {
        LocalDate lunesSemana = fechaReferencia.minusDays(fechaReferencia.getDayOfWeek().getValue() - 1);
        Timestamp inicio = Timestamp.valueOf(lunesSemana.atStartOfDay());
        Timestamp finExclusivo = Timestamp.valueOf(lunesSemana.plusDays(7).atStartOfDay());
        return obtenerMontoEnIntervaloDecimal(inicio, finExclusivo).doubleValue();
    }

    public double obtenerMontoTotalMensual(LocalDate fechaReferencia) {
        LocalDate primerDiaMes = LocalDate.of(fechaReferencia.getYear(), fechaReferencia.getMonthValue(), 1);
        Timestamp inicio = Timestamp.valueOf(primerDiaMes.atStartOfDay());
        Timestamp finExclusivo = Timestamp.valueOf(primerDiaMes.plusMonths(1).atStartOfDay());
        return obtenerMontoEnIntervaloDecimal(inicio, finExclusivo).doubleValue();
    }

    public double obtenerTotalCuentasPorCobrarFiado() {
        BigDecimal totalPendiente = MonedaUtil.CERO_MONEDA;
        String sql = "SELECT COALESCE(SUM(saldo_pendiente), 0) AS total_fiado "
                   + "FROM VENTA WHERE estado_pago = 'PENDIENTE_PAGO' AND saldo_pendiente > 0";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    totalPendiente = MonedaUtil.redondearMoneda(rs.getDouble("total_fiado"));
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al consultar total de fiado pendiente", e);
        }
        return totalPendiente.doubleValue();
    }

    public List<ResumenProductoVenta> obtenerProductosMenosVendidos(int limite) {
        return obtenerProductosMenosVendidosEnPeriodo(null, null, limite);
    }

    /**
     * Obtiene el ranking de productos MÁS vendidos dentro del período indicado
     * {@code [fechaInicio 00:00:00, fechaFinInclusiva 23:59:59.999]} (o histórico completo si las fechas son null).
     */
    public List<ResumenProductoVenta> obtenerProductosMasVendidosEnPeriodo(LocalDate fechaInicio,
                                                                            LocalDate fechaFinInclusiva,
                                                                            int limite) {
        List<ResumenProductoVenta> resultado = new ArrayList<>();
        if (limite <= 0) {
            return resultado;
        }
        boolean filtrarFechas = (fechaInicio != null && fechaFinInclusiva != null);
        String filtroJoin = filtrarFechas ? "AND v.fecha_hora >= ? AND v.fecha_hora < ? " : "";

        String sql = "SELECT p.codigo_barras, p.nombre, p.categoria, p.precio_unitario, p.stock_actual, "
                   + "COALESCE(SUM(d.cantidad), 0) AS unidades_vendidas, "
                   + "COALESCE(SUM(d.subtotal), 0) AS monto_generado, "
                   + "COALESCE(SUM(d.costo_total), 0) AS costo_generado, "
                   + "COALESCE(SUM(d.subtotal - d.costo_total), 0) AS ganancia_generada "
                   + "FROM PRODUCTO p "
                   + "INNER JOIN DETALLE_VENTA d ON p.codigo_barras = d.codigo_barras "
                   + "INNER JOIN VENTA v ON d.id_venta = v.id_venta AND v.estado_pago <> 'ANULADA' " + filtroJoin
                   + "WHERE p.activo = TRUE "
                   + "GROUP BY p.codigo_barras, p.nombre, p.categoria, p.precio_unitario, p.stock_actual "
                   + "HAVING COALESCE(SUM(d.subtotal), 0) > 0 "
                   + "ORDER BY unidades_vendidas DESC, monto_generado DESC, p.nombre ASC "
                   + "LIMIT ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                int idx = 1;
                if (filtrarFechas) {
                    ps.setTimestamp(idx++, Timestamp.valueOf(fechaInicio.atStartOfDay()));
                    ps.setTimestamp(idx++, Timestamp.valueOf(fechaFinInclusiva.plusDays(1).atStartOfDay()));
                }
                ps.setInt(idx, limite);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        resultado.add(mapearResumenProducto(rs));
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al obtener ranking de productos más vendidos", e);
        }
        return resultado;
    }

    /**
     * Obtiene el ranking de productos MÁS RENTABLES (mayor ganancia neta real) dentro del período.
     */
    public List<ResumenProductoVenta> obtenerProductosMasRentablesEnPeriodo(LocalDate fechaInicio,
                                                                            LocalDate fechaFinInclusiva,
                                                                            int limite) {
        List<ResumenProductoVenta> resultado = new ArrayList<>();
        if (limite <= 0) {
            return resultado;
        }
        boolean filtrarFechas = (fechaInicio != null && fechaFinInclusiva != null);
        String filtroJoin = filtrarFechas ? "AND v.fecha_hora >= ? AND v.fecha_hora < ? " : "";

        String sql = "SELECT p.codigo_barras, p.nombre, p.categoria, p.precio_unitario, p.stock_actual, "
                   + "COALESCE(SUM(d.cantidad), 0) AS unidades_vendidas, "
                   + "COALESCE(SUM(d.subtotal), 0) AS monto_generado, "
                   + "COALESCE(SUM(d.costo_total), 0) AS costo_generado, "
                   + "COALESCE(SUM(d.subtotal - d.costo_total), 0) AS ganancia_generada "
                   + "FROM PRODUCTO p "
                   + "INNER JOIN DETALLE_VENTA d ON p.codigo_barras = d.codigo_barras "
                   + "INNER JOIN VENTA v ON d.id_venta = v.id_venta AND v.estado_pago <> 'ANULADA' " + filtroJoin
                   + "WHERE p.activo = TRUE "
                   + "GROUP BY p.codigo_barras, p.nombre, p.categoria, p.precio_unitario, p.stock_actual "
                   + "HAVING COALESCE(SUM(d.subtotal), 0) > 0 "
                   + "ORDER BY ganancia_generada DESC, monto_generado DESC, p.nombre ASC "
                   + "LIMIT ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                int idx = 1;
                if (filtrarFechas) {
                    ps.setTimestamp(idx++, Timestamp.valueOf(fechaInicio.atStartOfDay()));
                    ps.setTimestamp(idx++, Timestamp.valueOf(fechaFinInclusiva.plusDays(1).atStartOfDay()));
                }
                ps.setInt(idx, limite);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        resultado.add(mapearResumenProducto(rs));
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al obtener ranking de productos más rentables", e);
        }
        return resultado;
    }

    /**
     * Obtiene el ranking de productos MENOS vendidos dentro del período indicado
     * (incluyendo productos activos con 0 ventas en ese período).
     */
    public List<ResumenProductoVenta> obtenerProductosMenosVendidosEnPeriodo(LocalDate fechaInicio,
                                                                              LocalDate fechaFinInclusiva,
                                                                              int limite) {
        List<ResumenProductoVenta> resultado = new ArrayList<>();
        if (limite <= 0) {
            return resultado;
        }
        boolean filtrarFechas = (fechaInicio != null && fechaFinInclusiva != null);
        String sql;
        if (filtrarFechas) {
            sql = "SELECT p.codigo_barras, p.nombre, p.categoria, p.precio_unitario, p.stock_actual, "
                + "COALESCE(SUM(CASE WHEN v.id_venta IS NOT NULL THEN d.cantidad ELSE 0 END), 0) AS unidades_vendidas, "
                + "COALESCE(SUM(CASE WHEN v.id_venta IS NOT NULL THEN d.subtotal ELSE 0 END), 0) AS monto_generado, "
                + "COALESCE(SUM(CASE WHEN v.id_venta IS NOT NULL THEN d.costo_total ELSE 0 END), 0) AS costo_generado, "
                + "COALESCE(SUM(CASE WHEN v.id_venta IS NOT NULL THEN (d.subtotal - d.costo_total) ELSE 0 END), 0) AS ganancia_generada "
                + "FROM PRODUCTO p "
                + "LEFT JOIN DETALLE_VENTA d ON p.codigo_barras = d.codigo_barras "
                + "LEFT JOIN VENTA v ON d.id_venta = v.id_venta AND v.estado_pago <> 'ANULADA' AND v.fecha_hora >= ? AND v.fecha_hora < ? "
                + "WHERE p.activo = TRUE "
                + "GROUP BY p.codigo_barras, p.nombre, p.categoria, p.precio_unitario, p.stock_actual "
                + "ORDER BY unidades_vendidas ASC, monto_generado ASC, p.nombre ASC "
                + "LIMIT ?";
        } else {
            sql = "SELECT p.codigo_barras, p.nombre, p.categoria, p.precio_unitario, p.stock_actual, "
                + "COALESCE(SUM(CASE WHEN v.id_venta IS NOT NULL THEN d.cantidad ELSE 0 END), 0) AS unidades_vendidas, "
                + "COALESCE(SUM(CASE WHEN v.id_venta IS NOT NULL THEN d.subtotal ELSE 0 END), 0) AS monto_generado, "
                + "COALESCE(SUM(CASE WHEN v.id_venta IS NOT NULL THEN d.costo_total ELSE 0 END), 0) AS costo_generado, "
                + "COALESCE(SUM(CASE WHEN v.id_venta IS NOT NULL THEN (d.subtotal - d.costo_total) ELSE 0 END), 0) AS ganancia_generada "
                + "FROM PRODUCTO p "
                + "LEFT JOIN DETALLE_VENTA d ON p.codigo_barras = d.codigo_barras "
                + "LEFT JOIN VENTA v ON d.id_venta = v.id_venta AND v.estado_pago <> 'ANULADA' "
                + "WHERE p.activo = TRUE "
                + "GROUP BY p.codigo_barras, p.nombre, p.categoria, p.precio_unitario, p.stock_actual "
                + "ORDER BY unidades_vendidas ASC, monto_generado ASC, p.nombre ASC "
                + "LIMIT ?";
        }
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                int idx = 1;
                if (filtrarFechas) {
                    ps.setTimestamp(idx++, Timestamp.valueOf(fechaInicio.atStartOfDay()));
                    ps.setTimestamp(idx++, Timestamp.valueOf(fechaFinInclusiva.plusDays(1).atStartOfDay()));
                }
                ps.setInt(idx, limite);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        resultado.add(mapearResumenProducto(rs));
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al obtener ranking de productos menos vendidos", e);
        }
        return resultado;
    }

    private ResumenProductoVenta mapearResumenProducto(ResultSet rs) throws SQLException {
        return new ResumenProductoVenta(
                rs.getString("codigo_barras"),
                rs.getString("nombre"),
                rs.getString("categoria"),
                MonedaUtil.redondearMoneda(rs.getDouble("precio_unitario")).doubleValue(),
                MonedaUtil.redondearPeso(rs.getDouble("stock_actual")).doubleValue(),
                rs.getInt("unidades_vendidas"),
                MonedaUtil.redondearMoneda(rs.getDouble("monto_generado")).doubleValue(),
                MonedaUtil.redondearMoneda(rs.getDouble("costo_generado")).doubleValue(),
                MonedaUtil.redondearMoneda(rs.getDouble("ganancia_generada")).doubleValue()
        );
    }

    public List<ResumenMetricaDia> obtenerDesgloseSemanal(LocalDate lunesDeLaSemana) {
        int valorDia = lunesDeLaSemana.getDayOfWeek().getValue();
        LocalDate lunesReal = lunesDeLaSemana.minusDays(valorDia - 1);

        List<ResumenMetricaDia> desglose = new ArrayList<>();
        String sqlDia = "SELECT COUNT(*) AS tickets, COALESCE(SUM(cantidad_items), 0) AS unidades, "
                      + "COALESCE(SUM(monto_total), 0) AS monto "
                      + "FROM VENTA WHERE estado_pago <> 'ANULADA' AND fecha_hora >= ? AND fecha_hora < ?";
        String sqlGananciaDia = "SELECT COALESCE(SUM(d.subtotal - d.costo_total), 0) AS ganancia "
                              + "FROM DETALLE_VENTA d INNER JOIN VENTA v ON d.id_venta = v.id_venta "
                              + "WHERE v.estado_pago <> 'ANULADA' AND v.fecha_hora >= ? AND v.fecha_hora < ?";

        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sqlDia);
                 PreparedStatement psGan = conn.prepareStatement(sqlGananciaDia)) {
                for (int i = 0; i < 7; i++) {
                    LocalDate fechaDia = lunesReal.plusDays(i);
                    Timestamp inicioDia = Timestamp.valueOf(fechaDia.atStartOfDay());
                    Timestamp finDiaExclusivo = Timestamp.valueOf(fechaDia.plusDays(1).atStartOfDay());

                    ps.setTimestamp(1, inicioDia);
                    ps.setTimestamp(2, finDiaExclusivo);
                    int tickets = 0;
                    int unidades = 0;
                    BigDecimal monto = MonedaUtil.CERO_MONEDA;
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            tickets = rs.getInt("tickets");
                            unidades = rs.getInt("unidades");
                            monto = MonedaUtil.redondearMoneda(rs.getDouble("monto"));
                        }
                    }

                    psGan.setTimestamp(1, inicioDia);
                    psGan.setTimestamp(2, finDiaExclusivo);
                    BigDecimal ganancia = MonedaUtil.CERO_MONEDA;
                    try (ResultSet rsGan = psGan.executeQuery()) {
                        if (rsGan.next()) {
                            ganancia = MonedaUtil.redondearMoneda(rsGan.getDouble("ganancia"));
                        }
                    }

                    ResumenMetricaDia resumenDia = new ResumenMetricaDia(
                            i + 1,
                            NOMBRES_DIAS[i],
                            fechaDia,
                            tickets,
                            unidades,
                            monto.doubleValue(),
                            ganancia.doubleValue()
                    );
                    desglose.add(resumenDia);
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al analizar desglose semanal desde {}", lunesReal, e);
        }
        return desglose;
    }

    public List<LocalDate> listarLunesDeSemanasExistentes() {
        Set<LocalDate> lunesUnicos = new LinkedHashSet<>();
        String sql = "SELECT fecha_hora FROM VENTA WHERE estado_pago <> 'ANULADA' ORDER BY fecha_hora DESC";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp ts = rs.getTimestamp("fecha_hora");
                    if (ts != null) {
                        LocalDate fecha = ts.toLocalDateTime().toLocalDate();
                        DayOfWeek dow = fecha.getDayOfWeek();
                        lunesUnicos.add(fecha.minusDays(dow.getValue() - 1));
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al listar semanas existentes", e);
        }

        if (lunesUnicos.isEmpty()) {
            LocalDate hoy = LocalDate.now();
            lunesUnicos.add(hoy.minusDays(hoy.getDayOfWeek().getValue() - 1));
        }
        return new ArrayList<>(lunesUnicos);
    }
}
