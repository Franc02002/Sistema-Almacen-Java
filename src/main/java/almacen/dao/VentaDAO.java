package almacen.dao;

import almacen.conexion.ConexionBD;
import almacen.modelo.DetalleVenta;
import almacen.modelo.Venta;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO encargado de persistir las transacciones de Venta y sus renglones (DETALLE_VENTA)
 * en una única transacción SQL atómica (ACID: Commit / Rollback).
 * Soporta ventas al contado, cobros aprobados por QR de Mercado Pago y ventas al "FIADO",
 * descontando tanto unidades enteras como las fracciones de Kilos calculadas en productos pesables.
 */
public class VentaDAO {

    private final ProductoDAO productoDAO;

    public VentaDAO() {
        this.productoDAO = new ProductoDAO();
    }

    /**
     * Registra una venta completa y actualiza el inventario dentro de una única transacción SQL (ACID):
     * 1) Desactiva el auto-commit ({@code conn.setAutoCommit(false)}).
     * 2) Inserta la cabecera del ticket en la tabla {@code VENTA} (incluyendo {@code referencia_mp} si aplica).
     * 3) Por cada {@link DetalleVenta}, descuenta del stock la cantidad exacta (unidades o fracción en Kilos
     *    inferida como {@code Monto / PrecioPorKilo}) e inserta el renglón en {@code DETALLE_VENTA}.
     * 4) Si todas las operaciones tienen éxito, ejecuta {@code conn.commit()}.
     * 5) Ante cualquier falta de stock o excepción SQL, ejecuta {@code conn.rollback()} garantizando
     *    que no queden datos inconsistentes.
     *
     * @param venta Objeto Venta con sus detalles ya calculados.
     * @return El ID de la venta generada (&gt; 0), o -1 si la transacción fue revertida (Rollback).
     */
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
            double saldoPendiente = esFiado ? venta.getMontoTotal() : 0.0;
            venta.setEstadoPago(estadoPago);
            venta.setSaldoPendiente(saldoPendiente);

            // 1. Insertar cabecera de la venta
            String sqlVenta = "INSERT INTO VENTA (fecha_hora, monto_total, cantidad_items, metodo_pago, "
                            + "estado_pago, id_cliente, saldo_pendiente, referencia_mp) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement psVenta = conn.prepareStatement(sqlVenta)) {
                psVenta.setTimestamp(1, venta.getFechaHora());
                psVenta.setDouble(2, venta.getMontoTotal());
                psVenta.setInt(3, venta.getCantidadItems());
                psVenta.setString(4, venta.getMetodoPago());
                psVenta.setString(5, estadoPago);
                if (venta.getIdCliente() != null && venta.getIdCliente().intValue() > 0) {
                    psVenta.setInt(6, venta.getIdCliente().intValue());
                } else {
                    psVenta.setNull(6, Types.INTEGER);
                }
                psVenta.setDouble(7, saldoPendiente);
                psVenta.setString(8, venta.getReferenciaExternaMP() != null ? venta.getReferenciaExternaMP() : "");
                psVenta.executeUpdate();
            }

            int idVentaGenerado = -1;
            try (Statement stMax = conn.createStatement();
                 ResultSet rsMax = stMax.executeQuery("SELECT MAX(id_venta) FROM VENTA")) {
                if (rsMax.next()) {
                    idVentaGenerado = rsMax.getInt(1);
                }
            }

            if (idVentaGenerado <= 0) {
                conn.rollback();
                conn.setAutoCommit(true);
                return -1;
            }

            // 2. Insertar cada renglón de detalle y descontar el stock (unidades o fracción en Kilos)
            String sqlDet = "INSERT INTO DETALLE_VENTA (id_venta, codigo_barras, descripcion_item, "
                          + "cantidad, peso_kilos, gramos_vendidos, precio_unitario_historico, subtotal) "
                          + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

            try (PreparedStatement psDet = conn.prepareStatement(sqlDet)) {
                List<DetalleVenta> detalles = venta.getDetalles();
                for (int i = 0; i < detalles.size(); i++) {
                    DetalleVenta d = detalles.get(i);

                    // Cantidad exacta a descontar: fracción en Kilos si es pesable, o unidades si es unitario
                    double cantidadDescontar = d.getCantidadParaDescuentoStock();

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
                    psDet.setDouble(5, d.getKilosVendidos());
                    psDet.setInt(6, d.getGramosVendidos());
                    psDet.setDouble(7, d.getPrecioUnitarioHistorico());
                    psDet.setDouble(8, d.getSubtotal());
                    psDet.executeUpdate();
                }
            }

            // 3. Confirmar la transacción atómica (Commit)
            conn.commit();
            conn.setAutoCommit(true);
            venta.setIdVenta(idVentaGenerado);
            return idVentaGenerado;

        } catch (SQLException e) {
            System.err.println("Error en transacción de venta (ejecutando Rollback): " + e.getMessage());
            if (conn != null) {
                try {
                    conn.rollback();
                    conn.setAutoCommit(true);
                } catch (SQLException exRoll) {
                    System.err.println("Error en rollback de venta: " + exRoll.getMessage());
                }
            }
            return -1;
        }
    }

    /**
     * Recupera los productos que conformaron una venta específica, incluyendo los kilos y gramos vendidos.
     */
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
                        DetalleVenta d = new DetalleVenta();
                        d.setIdDetalle(rs.getInt("id_detalle"));
                        d.setIdVenta(rs.getInt("id_venta"));
                        d.setCodigoBarras(rs.getString("codigo_barras"));
                        String descGuardada = rs.getString("descripcion_item");
                        String nombreProd = rs.getString("nombre");
                        if (descGuardada != null && !descGuardada.trim().isEmpty()) {
                            d.setNombreProducto(descGuardada);
                        } else {
                            d.setNombreProducto(nombreProd);
                        }
                        d.setCantidad(rs.getInt("cantidad"));
                        d.setKilosVendidos(rs.getDouble("peso_kilos"));
                        d.setGramosVendidos(rs.getInt("gramos_vendidos"));
                        d.setPrecioUnitarioHistorico(rs.getDouble("precio_unitario_historico"));
                        d.setSubtotal(rs.getDouble("subtotal"));
                        detalles.add(d);
                    }
                }
            }
        } catch (SQLException e) {
            System.err.println("Error al obtener detalles de venta: " + e.getMessage());
        }
        return detalles;
    }

    /**
     * Lista las últimas ventas registradas en el almacén incluyendo información de estado, cliente y referencia MP.
     */
    public List<Venta> listarUltimasVentas(int limite) {
        List<Venta> ventas = new ArrayList<>();
        String sql = "SELECT v.id_venta, v.fecha_hora, v.monto_total, v.cantidad_items, "
                   + "v.metodo_pago, v.estado_pago, v.id_cliente, v.saldo_pendiente, v.referencia_mp, "
                   + "COALESCE(c.nombre_completo, '') AS nombre_cliente "
                   + "FROM VENTA v "
                   + "LEFT JOIN CLIENTE_DEUDOR c ON v.id_cliente = c.id_cliente "
                   + "ORDER BY v.fecha_hora DESC, v.id_venta DESC";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                int contador = 0;
                while (rs.next() && contador < limite) {
                    Venta v = new Venta();
                    v.setIdVenta(rs.getInt("id_venta"));
                    v.setFechaHora(rs.getTimestamp("fecha_hora"));
                    v.setMontoTotal(rs.getDouble("monto_total"));
                    v.setCantidadItems(rs.getInt("cantidad_items"));
                    v.setMetodoPago(rs.getString("metodo_pago"));
                    v.setEstadoPago(rs.getString("estado_pago"));
                    int idCli = rs.getInt("id_cliente");
                    if (!rs.wasNull() && idCli > 0) {
                        v.setIdCliente(Integer.valueOf(idCli));
                    }
                    v.setNombreCliente(rs.getString("nombre_cliente"));
                    v.setSaldoPendiente(rs.getDouble("saldo_pendiente"));
                    v.setReferenciaExternaMP(rs.getString("referencia_mp"));
                    v.setDetalles(obtenerDetallesDeVenta(v.getIdVenta()));
                    ventas.add(v);
                    contador = contador + 1;
                }
            }
        } catch (SQLException e) {
            System.err.println("Error al listar últimas ventas: " + e.getMessage());
        }
        return ventas;
    }
}
