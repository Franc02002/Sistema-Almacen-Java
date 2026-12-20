package almacen.dao;

import almacen.conexion.ConexionBD;
import almacen.modelo.DetalleVenta;
import almacen.modelo.Venta;
import almacen.util.MonedaUtil;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * DAO encargado de persistir las transacciones de Venta y sus renglones
 * (DETALLE_VENTA)
 * en una única transacción SQL atómica (ACID: Commit / Rollback), usando
 * {@link Statement#RETURN_GENERATED_KEYS} y precisión {@link BigDecimal}.
 */
public class VentaDAO {

    private static final Logger LOGGER = LoggerFactory.getLogger(VentaDAO.class);
    private final ProductoDAO productoDAO;

    public VentaDAO() {
        this.productoDAO = new ProductoDAO();
    }

    public int registrarVentaTransaccional(Venta venta) {
        Connection conn = null;
        try {
            conn = ConexionBD.obtenerConexion();
            conn.setAutoCommit(false);

            boolean esFiado = "FIADO".equalsIgnoreCase(venta.getMetodoPago());
            if (esFiado && (venta.getIdCliente() == null || venta.getIdCliente().intValue() <= 0)) {
                conn.rollback();
                conn.setAutoCommit(true);
                return -1;
            }

            String estadoPago = esFiado ? "PENDIENTE_PAGO" : "PAGADA";
            BigDecimal montoTotal = venta.getMontoTotalDecimal();
            BigDecimal saldoPendiente = esFiado ? montoTotal : MonedaUtil.CERO_MONEDA;
            venta.setEstadoPago(estadoPago);
            venta.setSaldoPendienteDecimal(saldoPendiente);

            int idVentaGenerado = -1;
            String sqlVenta = "INSERT INTO VENTA (fecha_hora, monto_total, cantidad_items, metodo_pago, "
                    + "estado_pago, id_cliente, saldo_pendiente, referencia_mp) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement psVenta = conn.prepareStatement(sqlVenta, Statement.RETURN_GENERATED_KEYS)) {
                psVenta.setTimestamp(1, venta.getFechaHora());
                psVenta.setDouble(2, montoTotal.doubleValue());
                psVenta.setInt(3, venta.getCantidadItems());
                psVenta.setString(4, venta.getMetodoPago());
                psVenta.setString(5, estadoPago);
                if (venta.getIdCliente() != null && venta.getIdCliente().intValue() > 0) {
                    psVenta.setInt(6, venta.getIdCliente().intValue());
                } else {
                    psVenta.setNull(6, Types.INTEGER);
                }
                psVenta.setDouble(7, saldoPendiente.doubleValue());
                psVenta.setString(8, venta.getReferenciaExternaMP() != null ? venta.getReferenciaExternaMP() : "");
                psVenta.executeUpdate();

                try (ResultSet rsKeys = psVenta.getGeneratedKeys()) {
                    if (rsKeys.next()) {
                        idVentaGenerado = rsKeys.getInt(1);
                    }
                }
            }

            if (idVentaGenerado <= 0) {
                conn.rollback();
                conn.setAutoCommit(true);
                return -1;
            }

            String sqlDet = "INSERT INTO DETALLE_VENTA (id_venta, codigo_barras, descripcion_item, "
                    + "cantidad, peso_kilos, gramos_vendidos, precio_unitario_historico, subtotal) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

            try (PreparedStatement psDet = conn.prepareStatement(sqlDet)) {
                List<DetalleVenta> detalles = venta.getDetalles();
                for (int i = 0; i < detalles.size(); i++) {
                    DetalleVenta d = detalles.get(i);
                    BigDecimal cantidadDescontar = d.getCantidadParaDescuentoStockDecimal();

                    boolean stockDescontado = productoDAO.descontarStockTransaccional(
                            conn, d.getCodigoBarras(), cantidadDescontar);
                    if (!stockDescontado) {
                        conn.rollback();
                        conn.setAutoCommit(true);
                        return -1;
                    }

                    psDet.setInt(1, idVentaGenerado);
                    psDet.setString(2, d.getCodigoBarras());
                    psDet.setString(3, d.getNombreProducto() != null ? d.getNombreProducto() : "");
                    psDet.setInt(4, d.getCantidad());
                    psDet.setDouble(5, d.getKilosVendidosDecimal().doubleValue());
                    psDet.setInt(6, d.getGramosVendidos());
                    psDet.setDouble(7, d.getPrecioUnitarioHistoricoDecimal().doubleValue());
                    psDet.setDouble(8, d.getSubtotalDecimal().doubleValue());
                    psDet.executeUpdate();
                }
            }

            conn.commit();
            conn.setAutoCommit(true);
            venta.setIdVenta(idVentaGenerado);
            return idVentaGenerado;

        } catch (SQLException e) {
            LOGGER.error("Error en transacción de venta (ejecutando Rollback)", e);
            if (conn != null) {
                try {
                    conn.rollback();
                    conn.setAutoCommit(true);
                } catch (SQLException exRoll) {
                    LOGGER.error("Error en rollback de venta", exRoll);
                }
            }
            return -1;
        }
    }

    public List<DetalleVenta> obtenerDetallesDeVenta(int idVenta) {
        List<DetalleVenta> detalles = new ArrayList<>();
        String sql = "SELECT d.id_detalle, d.id_venta, d.codigo_barras, d.descripcion_item, p.nombre, "
                + "d.cantidad, d.peso_kilos, d.gramos_vendidos, d.precio_unitario_historico, d.subtotal "
                + "FROM DETALLE_VENTA d "
                + "INNER JOIN PRODUCTO p ON d.codigo_barras = p.codigo_barras "
                + "WHERE d.id_venta = ? ORDER BY d.id_detalle ASC";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, idVenta);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        detalles.add(mapearDetalle(rs));
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al obtener detalles de la venta #{}", idVenta, e);
        }
        return detalles;
    }

    /**
     * Lista las últimas ventas aplicando {@code LIMIT ?} en SQL y cargando sus
     * renglones en bloque
     * (evitando lecturas completas de tabla y consultas N+1).
     */
    public List<Venta> listarUltimasVentas(int limite) {
        List<Venta> ventas = new ArrayList<>();
        if (limite <= 0) {
            return ventas;
        }
        String sql = "SELECT v.id_venta, v.fecha_hora, v.monto_total, v.cantidad_items, "
                + "v.metodo_pago, v.estado_pago, v.id_cliente, v.saldo_pendiente, v.referencia_mp, "
                + "COALESCE(c.nombre_completo, '') AS nombre_cliente "
                + "FROM VENTA v "
                + "LEFT JOIN CLIENTE_DEUDOR c ON v.id_cliente = c.id_cliente "
                + "ORDER BY v.fecha_hora DESC, v.id_venta DESC "
                + "LIMIT ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            Map<Integer, Venta> mapaPorId = new HashMap<>();
            List<Integer> ids = new ArrayList<>();

            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, limite);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Venta v = new Venta();
                        v.setIdVenta(rs.getInt("id_venta"));
                        v.setFechaHora(rs.getTimestamp("fecha_hora"));
                        v.setMontoTotalDecimal(MonedaUtil.redondearMoneda(rs.getDouble("monto_total")));
                        v.setCantidadItems(rs.getInt("cantidad_items"));
                        v.setMetodoPago(rs.getString("metodo_pago"));
                        v.setEstadoPago(rs.getString("estado_pago"));
                        int idCli = rs.getInt("id_cliente");
                        if (!rs.wasNull() && idCli > 0) {
                            v.setIdCliente(Integer.valueOf(idCli));
                        }
                        v.setNombreCliente(rs.getString("nombre_cliente"));
                        v.setSaldoPendienteDecimal(MonedaUtil.redondearMoneda(rs.getDouble("saldo_pendiente")));
                        v.setReferenciaExternaMP(rs.getString("referencia_mp"));
                        ventas.add(v);
                        Integer key = Integer.valueOf(v.getIdVenta());
                        mapaPorId.put(key, v);
                        ids.add(key);
                    }
                }
            }

            cargarDetallesEnLote(conn, ids, mapaPorId);
        } catch (SQLException e) {
            LOGGER.error("Error al listar últimas {} ventas", Integer.valueOf(limite), e);
        }
        return ventas;
    }

    /**
     * Recupera TODOS los tickets emitidos en una fecha específica (sin recorte de LIMIT),
     * usando el intervalo exacto {@code [fecha 00:00:00, fecha+1 00:00:00)} y cargando sus detalles en lote.
     */
    public List<Venta> listarVentasPorFecha(LocalDate fecha) {
        List<Venta> ventas = new ArrayList<>();
        if (fecha == null) {
            return ventas;
        }
        Timestamp inicio = Timestamp.valueOf(fecha.atStartOfDay());
        Timestamp finExclusivo = Timestamp.valueOf(fecha.plusDays(1).atStartOfDay());

        String sql = "SELECT v.id_venta, v.fecha_hora, v.monto_total, v.cantidad_items, "
                   + "v.metodo_pago, v.estado_pago, v.id_cliente, v.saldo_pendiente, v.referencia_mp, "
                   + "COALESCE(c.nombre_completo, '') AS nombre_cliente "
                   + "FROM VENTA v "
                   + "LEFT JOIN CLIENTE_DEUDOR c ON v.id_cliente = c.id_cliente "
                   + "WHERE v.fecha_hora >= ? AND v.fecha_hora < ? "
                   + "ORDER BY v.fecha_hora DESC, v.id_venta DESC";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            Map<Integer, Venta> mapaPorId = new HashMap<>();
            List<Integer> ids = new ArrayList<>();

            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setTimestamp(1, inicio);
                ps.setTimestamp(2, finExclusivo);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Venta v = mapearCabeceraVenta(rs);
                        ventas.add(v);
                        Integer key = Integer.valueOf(v.getIdVenta());
                        mapaPorId.put(key, v);
                        ids.add(key);
                    }
                }
            }
            cargarDetallesEnLote(conn, ids, mapaPorId);
        } catch (SQLException e) {
            LOGGER.error("Error al listar ventas de la fecha {}", fecha, e);
        }
        return ventas;
    }

    /**
     * Lista el historial completo de compras asociadas a un cliente (pendientes y ya saldadas).
     */
    public List<Venta> listarHistorialVentasPorCliente(int idCliente) {
        List<Venta> ventas = new ArrayList<>();
        if (idCliente <= 0) {
            return ventas;
        }
        String sql = "SELECT v.id_venta, v.fecha_hora, v.monto_total, v.cantidad_items, "
                   + "v.metodo_pago, v.estado_pago, v.id_cliente, v.saldo_pendiente, v.referencia_mp, "
                   + "COALESCE(c.nombre_completo, '') AS nombre_cliente "
                   + "FROM VENTA v "
                   + "LEFT JOIN CLIENTE_DEUDOR c ON v.id_cliente = c.id_cliente "
                   + "WHERE v.id_cliente = ? "
                   + "ORDER BY v.fecha_hora DESC, v.id_venta DESC";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            Map<Integer, Venta> mapaPorId = new HashMap<>();
            List<Integer> ids = new ArrayList<>();

            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, idCliente);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Venta v = mapearCabeceraVenta(rs);
                        ventas.add(v);
                        Integer key = Integer.valueOf(v.getIdVenta());
                        mapaPorId.put(key, v);
                        ids.add(key);
                    }
                }
            }
            cargarDetallesEnLote(conn, ids, mapaPorId);
        } catch (SQLException e) {
            LOGGER.error("Error al listar historial de ventas del cliente #{}", Integer.valueOf(idCliente), e);
        }
        return ventas;
    }

    private Venta mapearCabeceraVenta(ResultSet rs) throws SQLException {
        Venta v = new Venta();
        v.setIdVenta(rs.getInt("id_venta"));
        v.setFechaHora(rs.getTimestamp("fecha_hora"));
        v.setMontoTotalDecimal(MonedaUtil.redondearMoneda(rs.getDouble("monto_total")));
        v.setCantidadItems(rs.getInt("cantidad_items"));
        v.setMetodoPago(rs.getString("metodo_pago"));
        v.setEstadoPago(rs.getString("estado_pago"));
        int idCli = rs.getInt("id_cliente");
        if (!rs.wasNull() && idCli > 0) {
            v.setIdCliente(Integer.valueOf(idCli));
        }
        v.setNombreCliente(rs.getString("nombre_cliente"));
        v.setSaldoPendienteDecimal(MonedaUtil.redondearMoneda(rs.getDouble("saldo_pendiente")));
        v.setReferenciaExternaMP(rs.getString("referencia_mp"));
        return v;
    }

    void cargarDetallesEnLote(Connection conn, List<Integer> idsVenta, Map<Integer, Venta> mapaVentas)
            throws SQLException {
        if (idsVenta == null || idsVenta.isEmpty()) {
            return;
        }
        StringBuilder placeholders = new StringBuilder();
        for (int i = 0; i < idsVenta.size(); i++) {
            if (i > 0) {
                placeholders.append(',');
            }
            placeholders.append('?');
        }
        String sql = "SELECT d.id_detalle, d.id_venta, d.codigo_barras, d.descripcion_item, p.nombre, "
                + "d.cantidad, d.peso_kilos, d.gramos_vendidos, d.precio_unitario_historico, d.subtotal "
                + "FROM DETALLE_VENTA d "
                + "INNER JOIN PRODUCTO p ON d.codigo_barras = p.codigo_barras "
                + "WHERE d.id_venta IN (" + placeholders + ") "
                + "ORDER BY d.id_venta ASC, d.id_detalle ASC";

        Map<Integer, List<DetalleVenta>> detallesAgrupados = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < idsVenta.size(); i++) {
                ps.setInt(i + 1, idsVenta.get(i).intValue());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    DetalleVenta d = mapearDetalle(rs);
                    detallesAgrupados
                            .computeIfAbsent(Integer.valueOf(d.getIdVenta()), k -> new ArrayList<>())
                            .add(d);
                }
            }
        }

        for (Map.Entry<Integer, Venta> entry : mapaVentas.entrySet()) {
            Venta v = entry.getValue();
            BigDecimal totalGuardado = v.getMontoTotalDecimal();
            int itemsGuardados = v.getCantidadItems();
            List<DetalleVenta> lista = detallesAgrupados.getOrDefault(entry.getKey(), new ArrayList<>());
            v.setDetalles(lista);
            v.setMontoTotalDecimal(totalGuardado);
            v.setCantidadItems(itemsGuardados);
        }
    }

    private DetalleVenta mapearDetalle(ResultSet rs) throws SQLException {
        DetalleVenta d = new DetalleVenta();
        d.setIdDetalle(rs.getInt("id_detalle"));
        d.setIdVenta(rs.getInt("id_venta"));
        d.setCodigoBarras(rs.getString("codigo_barras"));
        String descGuardada = rs.getString("descripcion_item");
        String nombreProd = rs.getString("nombre");
        d.setNombreProducto((descGuardada != null && !descGuardada.trim().isEmpty()) ? descGuardada : nombreProd);
        d.setCantidad(rs.getInt("cantidad"));
        d.setKilosVendidosDecimal(MonedaUtil.redondearPeso(rs.getDouble("peso_kilos")));
        d.setGramosVendidos(rs.getInt("gramos_vendidos"));
        d.setPrecioUnitarioHistoricoDecimal(MonedaUtil.redondearMoneda(rs.getDouble("precio_unitario_historico")));
        d.setSubtotalDecimal(MonedaUtil.redondearMoneda(rs.getDouble("subtotal")));
        return d;
    }
}
