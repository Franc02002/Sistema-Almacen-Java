package almacen.dao;

import almacen.conexion.ConexionBD;
import almacen.modelo.DetalleVenta;
import almacen.modelo.PagoVenta;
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

            List<PagoVenta> pagos = venta.getPagos();
            BigDecimal totalFiado = MonedaUtil.CERO_MONEDA;
            if (pagos != null && !pagos.isEmpty()) {
                for (int i = 0; i < pagos.size(); i++) {
                    PagoVenta pv = pagos.get(i);
                    if ("FIADO".equalsIgnoreCase(pv.getMetodoPago())) {
                        totalFiado = totalFiado.add(pv.getMontoDecimal());
                    }
                }
            } else if ("FIADO".equalsIgnoreCase(venta.getMetodoPago())) {
                totalFiado = venta.getMontoTotalDecimal();
            }

            boolean tieneFiado = totalFiado.compareTo(BigDecimal.ZERO) > 0;
            if (tieneFiado && (venta.getIdCliente() == null || venta.getIdCliente().intValue() <= 0)) {
                conn.rollback();
                conn.setAutoCommit(true);
                return -1;
            }

            String estadoPago = tieneFiado ? Venta.ESTADO_PENDIENTE_PAGO : Venta.ESTADO_PAGADA;
            BigDecimal montoTotal = venta.getMontoTotalDecimal();
            BigDecimal saldoPendiente = tieneFiado ? MonedaUtil.redondearMoneda(totalFiado) : MonedaUtil.CERO_MONEDA;
            venta.setEstadoPago(estadoPago);
            venta.setSaldoPendienteDecimal(saldoPendiente);

            int idVentaGenerado = -1;
            String sqlVenta = "INSERT INTO VENTA (fecha_hora, monto_total, cantidad_items, metodo_pago, "
                    + "estado_pago, id_cliente, saldo_pendiente, referencia_mp, "
                    + "monto_recibido, vuelto, id_usuario, usuario_nombre, id_turno) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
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
                psVenta.setDouble(9, venta.getMontoRecibidoDecimal().doubleValue());
                psVenta.setDouble(10, venta.getVueltoDecimal().doubleValue());
                if (venta.getIdUsuario() != null && venta.getIdUsuario().intValue() > 0) {
                    psVenta.setInt(11, venta.getIdUsuario().intValue());
                } else {
                    psVenta.setNull(11, Types.INTEGER);
                }
                psVenta.setString(12, venta.getUsuarioNombre() != null ? venta.getUsuarioNombre() : "");
                if (venta.getIdTurno() != null && venta.getIdTurno().intValue() > 0) {
                    psVenta.setInt(13, venta.getIdTurno().intValue());
                } else {
                    psVenta.setNull(13, Types.INTEGER);
                }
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
                    + "cantidad, peso_kilos, gramos_vendidos, precio_unitario_historico, "
                    + "costo_unitario_historico, costo_total, subtotal) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

            try (PreparedStatement psDet = conn.prepareStatement(sqlDet)) {
                List<DetalleVenta> detalles = venta.getDetalles();
                for (int i = 0; i < detalles.size(); i++) {
                    DetalleVenta d = detalles.get(i);
                    BigDecimal cantidadDescontar = d.getCantidadParaDescuentoStockDecimal();

                    boolean stockDescontado = productoDAO.descontarStockTransaccional(conn, d.getCodigoBarras(),
                            cantidadDescontar);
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
                    psDet.setDouble(8, d.getCostoUnitarioHistoricoDecimal().doubleValue());
                    psDet.setDouble(9, d.getCostoTotalDecimal().doubleValue());
                    psDet.setDouble(10, d.getSubtotalDecimal().doubleValue());
                    psDet.executeUpdate();
                }
            }

            // Persistir desglose de medios de pago en PAGO_VENTA (soporta pago simple y
            // mixto)
            String sqlPago = "INSERT INTO PAGO_VENTA (id_venta, metodo_pago, monto, referencia_mp) VALUES (?, ?, ?, ?)";
            try (PreparedStatement psPago = conn.prepareStatement(sqlPago)) {
                if (pagos != null && !pagos.isEmpty()) {
                    for (int i = 0; i < pagos.size(); i++) {
                        PagoVenta pv = pagos.get(i);
                        if (pv.getMontoDecimal().compareTo(BigDecimal.ZERO) <= 0) {
                            continue;
                        }
                        psPago.setInt(1, idVentaGenerado);
                        psPago.setString(2, pv.getMetodoPago());
                        psPago.setDouble(3, pv.getMontoDecimal().doubleValue());
                        psPago.setString(4, pv.getReferenciaMp());
                        psPago.executeUpdate();
                        pv.setIdVenta(idVentaGenerado);
                    }
                } else {
                    psPago.setInt(1, idVentaGenerado);
                    psPago.setString(2, venta.getMetodoPago());
                    psPago.setDouble(3, montoTotal.doubleValue());
                    psPago.setString(4, venta.getReferenciaExternaMP() != null ? venta.getReferenciaExternaMP() : "");
                    psPago.executeUpdate();
                    List<PagoVenta> pagoUnico = new ArrayList<>();
                    pagoUnico.add(new PagoVenta(0, idVentaGenerado, venta.getMetodoPago(),
                            montoTotal, venta.getReferenciaExternaMP()));
                    venta.setPagos(pagoUnico);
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

    /**
     * Anula una venta de forma atómica (ACID): marca el ticket como
     * {@code ANULADA},
     * pone en $0.00 su saldo pendiente (si era fiado), reintegra el stock de todos
     * sus renglones en {@code PRODUCTO} y registra la trazabilidad en
     * {@code MOVIMIENTO_STOCK}.
     */
    public boolean anularVentaTransaccional(int idVenta, String motivo, String usuarioAnulacion) {
        if (idVenta <= 0 || motivo == null || motivo.trim().isEmpty()) {
            return false;
        }
        Connection conn = null;
        try {
            conn = ConexionBD.obtenerConexion();
            conn.setAutoCommit(false);

            String estadoActual = null;
            try (PreparedStatement psEst = conn.prepareStatement("SELECT estado_pago FROM VENTA WHERE id_venta = ?")) {
                psEst.setInt(1, idVenta);
                try (ResultSet rs = psEst.executeQuery()) {
                    if (rs.next()) {
                        estadoActual = rs.getString("estado_pago");
                    }
                }
            }

            if (estadoActual == null || Venta.ESTADO_ANULADA.equalsIgnoreCase(estadoActual)) {
                conn.rollback();
                conn.setAutoCommit(true);
                return false;
            }

            // Reintegrar stock de cada renglón de la venta
            List<DetalleVenta> detalles = new ArrayList<>();
            String sqlDet = "SELECT d.id_detalle, d.id_venta, d.codigo_barras, d.descripcion_item, p.nombre, "
                    + "d.cantidad, d.peso_kilos, d.gramos_vendidos, d.precio_unitario_historico, "
                    + "d.costo_unitario_historico, d.costo_total, d.subtotal "
                    + "FROM DETALLE_VENTA d INNER JOIN PRODUCTO p ON d.codigo_barras = p.codigo_barras "
                    + "WHERE d.id_venta = ?";
            try (PreparedStatement psDet = conn.prepareStatement(sqlDet)) {
                psDet.setInt(1, idVenta);
                try (ResultSet rs = psDet.executeQuery()) {
                    while (rs.next()) {
                        detalles.add(mapearDetalle(rs));
                    }
                }
            }

            String obsStock = "Anulación Ticket #" + idVenta + " (" + motivo.trim() + ")";
            for (int i = 0; i < detalles.size(); i++) {
                DetalleVenta d = detalles.get(i);
                BigDecimal cantDevolver = d.getCantidadParaDescuentoStockDecimal();
                if (cantDevolver.compareTo(BigDecimal.ZERO) > 0) {
                    boolean reintegrado = productoDAO.sumarStockEnConexion(
                            conn, d.getCodigoBarras(), cantDevolver, "ANULACION_VENTA", obsStock);
                    if (!reintegrado) {
                        conn.rollback();
                        conn.setAutoCommit(true);
                        return false;
                    }
                }
            }

            String sqlAnular = "UPDATE VENTA SET estado_pago = 'ANULADA', saldo_pendiente = 0.00, "
                    + "motivo_anulacion = ?, fecha_anulacion = ?, usuario_anulacion = ? WHERE id_venta = ?";
            try (PreparedStatement psAnu = conn.prepareStatement(sqlAnular)) {
                psAnu.setString(1, motivo.trim());
                psAnu.setTimestamp(2, new Timestamp(System.currentTimeMillis()));
                psAnu.setString(3, usuarioAnulacion != null ? usuarioAnulacion.trim() : "");
                psAnu.setInt(4, idVenta);
                if (psAnu.executeUpdate() <= 0) {
                    conn.rollback();
                    conn.setAutoCommit(true);
                    return false;
                }
            }

            conn.commit();
            conn.setAutoCommit(true);
            return true;
        } catch (SQLException e) {
            LOGGER.error("Error al anular venta #{} (ejecutando Rollback)", Integer.valueOf(idVenta), e);
            if (conn != null) {
                try {
                    conn.rollback();
                    conn.setAutoCommit(true);
                } catch (SQLException exRoll) {
                    LOGGER.error("Error en rollback de anulación", exRoll);
                }
            }
            return false;
        }
    }

    public Venta buscarVentaPorId(int idVenta) {
        String sql = "SELECT v.id_venta, v.fecha_hora, v.monto_total, v.cantidad_items, "
                + "v.metodo_pago, v.estado_pago, v.id_cliente, v.saldo_pendiente, v.referencia_mp, "
                + "v.monto_recibido, v.vuelto, v.id_usuario, v.usuario_nombre, v.id_turno, "
                + "v.motivo_anulacion, v.fecha_anulacion, v.usuario_anulacion, "
                + "COALESCE(c.nombre_completo, '') AS nombre_cliente "
                + "FROM VENTA v "
                + "LEFT JOIN CLIENTE_DEUDOR c ON v.id_cliente = c.id_cliente "
                + "WHERE v.id_venta = ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, idVenta);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        Venta v = mapearCabeceraVenta(rs);
                        List<Integer> ids = new ArrayList<>();
                        ids.add(Integer.valueOf(idVenta));
                        Map<Integer, Venta> mapa = new HashMap<>();
                        mapa.put(Integer.valueOf(idVenta), v);
                        cargarDetallesEnLote(conn, ids, mapa);
                        cargarPagosEnLote(conn, ids, mapa);
                        return v;
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al buscar venta #{}", Integer.valueOf(idVenta), e);
        }
        return null;
    }

    public List<DetalleVenta> obtenerDetallesDeVenta(int idVenta) {
        List<DetalleVenta> detalles = new ArrayList<>();
        String sql = "SELECT d.id_detalle, d.id_venta, d.codigo_barras, d.descripcion_item, p.nombre, "
                + "d.cantidad, d.peso_kilos, d.gramos_vendidos, d.precio_unitario_historico, "
                + "d.costo_unitario_historico, d.costo_total, d.subtotal "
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
                + "v.monto_recibido, v.vuelto, v.id_usuario, v.usuario_nombre, v.id_turno, "
                + "v.motivo_anulacion, v.fecha_anulacion, v.usuario_anulacion, "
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
                        Venta v = mapearCabeceraVenta(rs);
                        ventas.add(v);
                        Integer key = Integer.valueOf(v.getIdVenta());
                        mapaPorId.put(key, v);
                        ids.add(key);
                    }
                }
            }

            cargarDetallesEnLote(conn, ids, mapaPorId);
            cargarPagosEnLote(conn, ids, mapaPorId);
        } catch (SQLException e) {
            LOGGER.error("Error al listar últimas {} ventas", Integer.valueOf(limite), e);
        }
        return ventas;
    }

    /**
     * Recupera TODOS los tickets emitidos en una fecha específica (sin recorte de
     * LIMIT),
     * usando el intervalo exacto {@code [fecha 00:00:00, fecha+1 00:00:00)} y
     * cargando sus detalles en lote.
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
                + "v.monto_recibido, v.vuelto, v.id_usuario, v.usuario_nombre, v.id_turno, "
                + "v.motivo_anulacion, v.fecha_anulacion, v.usuario_anulacion, "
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
            cargarPagosEnLote(conn, ids, mapaPorId);
        } catch (SQLException e) {
            LOGGER.error("Error al listar ventas de la fecha {}", fecha, e);
        }
        return ventas;
    }

    /**
     * Lista el historial completo de compras asociadas a un cliente (pendientes y
     * ya saldadas).
     */
    public List<Venta> listarHistorialVentasPorCliente(int idCliente) {
        List<Venta> ventas = new ArrayList<>();
        if (idCliente <= 0) {
            return ventas;
        }
        String sql = "SELECT v.id_venta, v.fecha_hora, v.monto_total, v.cantidad_items, "
                + "v.metodo_pago, v.estado_pago, v.id_cliente, v.saldo_pendiente, v.referencia_mp, "
                + "v.monto_recibido, v.vuelto, v.id_usuario, v.usuario_nombre, v.id_turno, "
                + "v.motivo_anulacion, v.fecha_anulacion, v.usuario_anulacion, "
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
            cargarPagosEnLote(conn, ids, mapaPorId);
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
        v.setMontoRecibidoDecimal(MonedaUtil.redondearMoneda(rs.getDouble("monto_recibido")));
        v.setVueltoDecimal(MonedaUtil.redondearMoneda(rs.getDouble("vuelto")));
        int idUsr = rs.getInt("id_usuario");
        if (!rs.wasNull() && idUsr > 0) {
            v.setIdUsuario(Integer.valueOf(idUsr));
        }
        v.setUsuarioNombre(rs.getString("usuario_nombre"));
        int idTrn = rs.getInt("id_turno");
        if (!rs.wasNull() && idTrn > 0) {
            v.setIdTurno(Integer.valueOf(idTrn));
        }
        v.setMotivoAnulacion(rs.getString("motivo_anulacion"));
        v.setFechaAnulacion(rs.getTimestamp("fecha_anulacion"));
        v.setUsuarioAnulacion(rs.getString("usuario_anulacion"));
        return v;
    }

    void cargarPagosEnLote(Connection conn, List<Integer> idsVenta, Map<Integer, Venta> mapaVentas)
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
        String sql = "SELECT id_pago_venta, id_venta, metodo_pago, monto, referencia_mp "
                + "FROM PAGO_VENTA WHERE id_venta IN (" + placeholders + ") ORDER BY id_pago_venta ASC";
        Map<Integer, List<PagoVenta>> pagosPorVenta = new HashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < idsVenta.size(); i++) {
                ps.setInt(i + 1, idsVenta.get(i).intValue());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    PagoVenta pv = new PagoVenta(
                            rs.getInt("id_pago_venta"),
                            rs.getInt("id_venta"),
                            rs.getString("metodo_pago"),
                            MonedaUtil.redondearMoneda(rs.getDouble("monto")),
                            rs.getString("referencia_mp"));
                    pagosPorVenta.computeIfAbsent(Integer.valueOf(pv.getIdVenta()), k -> new ArrayList<>()).add(pv);
                }
            }
        }
        for (Map.Entry<Integer, Venta> entry : mapaVentas.entrySet()) {
            entry.getValue().setPagos(pagosPorVenta.getOrDefault(entry.getKey(), new ArrayList<>()));
        }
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
                + "d.cantidad, d.peso_kilos, d.gramos_vendidos, d.precio_unitario_historico, "
                + "d.costo_unitario_historico, d.costo_total, d.subtotal "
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
        d.setCostoUnitarioHistoricoDecimal(MonedaUtil.redondearMoneda(rs.getDouble("costo_unitario_historico")));
        d.setCostoTotalDecimal(MonedaUtil.redondearMoneda(rs.getDouble("costo_total")));
        d.setSubtotalDecimal(MonedaUtil.redondearMoneda(rs.getDouble("subtotal")));
        return d;
    }
}
