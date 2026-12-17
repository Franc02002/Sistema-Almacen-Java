package almacen.dao;

import almacen.conexion.ConexionBD;
import almacen.modelo.ClienteDeudor;
import almacen.modelo.PagoDeuda;
import almacen.modelo.Venta;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO encargado de gestionar Clientes/Deudores (Cuentas Corrientes / "Fiado"),
 * consultar la deuda total acumulada por persona (suma de saldos pendientes de tickets)
 * y procesar transaccionalmente (ACID) los pagos parciales o totales.
 */
public class ClienteDeudorDAO {

    private VentaDAO ventaDAO;

    public ClienteDeudorDAO() {
        this.ventaDAO = new VentaDAO();
    }

    /**
     * Registra un nuevo cliente para cuentas corrientes ("Fiado").
     *
     * @return ID del cliente creado (> 0), o -1 en caso de error.
     */
    public int insertarCliente(ClienteDeudor cliente) {
        String sql = "INSERT INTO CLIENTE_DEUDOR (nombre_completo, documento_dni, telefono, direccion, activo) "
                   + "VALUES (?, ?, ?, ?, TRUE)";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            PreparedStatement ps = conn.prepareStatement(sql);
            ps.setString(1, cliente.getNombreCompleto().trim());
            ps.setString(2, cliente.getDocumentoDni() != null ? cliente.getDocumentoDni().trim() : "");
            ps.setString(3, cliente.getTelefono() != null ? cliente.getTelefono().trim() : "");
            ps.setString(4, cliente.getDireccion() != null ? cliente.getDireccion().trim() : "");
            int filas = ps.executeUpdate();
            ps.close();

            if (filas > 0) {
                Statement stMax = conn.createStatement();
                ResultSet rs = stMax.executeQuery("SELECT MAX(id_cliente) FROM CLIENTE_DEUDOR");
                int idGenerado = -1;
                if (rs.next()) {
                    idGenerado = rs.getInt(1);
                }
                rs.close();
                stMax.close();
                cliente.setIdCliente(idGenerado);
                return idGenerado;
            }
        } catch (SQLException e) {
            System.err.println("Error al insertar cliente deudor: " + e.getMessage());
        }
        return -1;
    }

    /**
     * Actualiza los datos de contacto de un cliente existente.
     */
    public boolean actualizarCliente(ClienteDeudor cliente) {
        String sql = "UPDATE CLIENTE_DEUDOR SET nombre_completo = ?, documento_dni = ?, "
                   + "telefono = ?, direccion = ? WHERE id_cliente = ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            PreparedStatement ps = conn.prepareStatement(sql);
            ps.setString(1, cliente.getNombreCompleto().trim());
            ps.setString(2, cliente.getDocumentoDni() != null ? cliente.getDocumentoDni().trim() : "");
            ps.setString(3, cliente.getTelefono() != null ? cliente.getTelefono().trim() : "");
            ps.setString(4, cliente.getDireccion() != null ? cliente.getDireccion().trim() : "");
            ps.setInt(5, cliente.getIdCliente());
            int filas = ps.executeUpdate();
            ps.close();
            return filas > 0;
        } catch (SQLException e) {
            System.err.println("Error al actualizar cliente deudor: " + e.getMessage());
            return false;
        }
    }

    /**
     * Lista todos los clientes activos calculando en la consulta SQL la deuda total actual
     * (suma de saldo_pendiente de sus tickets pendientes) y la cantidad de tickets impagos.
     */
    public List<ClienteDeudor> listarClientesConDeuda() {
        List<ClienteDeudor> lista = new ArrayList<ClienteDeudor>();
        String sql = "SELECT c.id_cliente, c.nombre_completo, c.documento_dni, c.telefono, c.direccion, c.activo, "
                   + "COALESCE(SUM(CASE WHEN v.estado_pago = 'PENDIENTE_PAGO' THEN v.saldo_pendiente ELSE 0 END), 0) AS deuda_total, "
                   + "SUM(CASE WHEN v.estado_pago = 'PENDIENTE_PAGO' AND v.saldo_pendiente > 0 THEN 1 ELSE 0 END) AS tickets_pendientes "
                   + "FROM CLIENTE_DEUDOR c "
                   + "LEFT JOIN VENTA v ON c.id_cliente = v.id_cliente "
                   + "WHERE c.activo = TRUE "
                   + "GROUP BY c.id_cliente, c.nombre_completo, c.documento_dni, c.telefono, c.direccion, c.activo "
                   + "ORDER BY deuda_total DESC, c.nombre_completo ASC";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            PreparedStatement ps = conn.prepareStatement(sql);
            ResultSet rs = ps.executeQuery();

            while (rs.next()) {
                ClienteDeudor c = new ClienteDeudor(
                        rs.getInt("id_cliente"),
                        rs.getString("nombre_completo"),
                        rs.getString("documento_dni"),
                        rs.getString("telefono"),
                        rs.getString("direccion"),
                        rs.getBoolean("activo")
                );
                c.setDeudaTotalActual(Math.round(rs.getDouble("deuda_total") * 100.0) / 100.0);
                c.setCantidadTicketsPendientes(rs.getInt("tickets_pendientes"));
                lista.add(c);
            }
            rs.close();
            ps.close();
        } catch (SQLException e) {
            System.err.println("Error al listar clientes con deuda: " + e.getMessage());
        }
        return lista;
    }

    public ClienteDeudor buscarPorId(int idCliente) {
        List<ClienteDeudor> todos = listarClientesConDeuda();
        for (int i = 0; i < todos.size(); i++) {
            if (todos.get(i).getIdCliente() == idCliente) {
                return todos.get(i);
            }
        }
        return null;
    }

    /**
     * Obtiene la lista de tickets con saldo pendiente de pago asociados a un cliente específico,
     * ordenados desde el más antiguo al más reciente (FIFO).
     */
    public List<Venta> listarTicketsPendientesPorCliente(int idCliente) {
        List<Venta> tickets = new ArrayList<Venta>();
        String sql = "SELECT id_venta, fecha_hora, monto_total, cantidad_items, "
                   + "metodo_pago, estado_pago, id_cliente, saldo_pendiente "
                   + "FROM VENTA "
                   + "WHERE id_cliente = ? AND estado_pago = 'PENDIENTE_PAGO' AND saldo_pendiente > 0 "
                   + "ORDER BY fecha_hora ASC, id_venta ASC";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            PreparedStatement ps = conn.prepareStatement(sql);
            ps.setInt(1, idCliente);
            ResultSet rs = ps.executeQuery();

            while (rs.next()) {
                Venta v = new Venta();
                v.setIdVenta(rs.getInt("id_venta"));
                v.setFechaHora(rs.getTimestamp("fecha_hora"));
                v.setMontoTotal(rs.getDouble("monto_total"));
                v.setCantidadItems(rs.getInt("cantidad_items"));
                v.setMetodoPago(rs.getString("metodo_pago"));
                v.setEstadoPago(rs.getString("estado_pago"));
                v.setIdCliente(Integer.valueOf(rs.getInt("id_cliente")));
                v.setSaldoPendiente(Math.round(rs.getDouble("saldo_pendiente") * 100.0) / 100.0);
                v.setDetalles(ventaDAO.obtenerDetallesDeVenta(v.getIdVenta()));
                tickets.add(v);
            }
            rs.close();
            ps.close();
        } catch (SQLException e) {
            System.err.println("Error al listar tickets pendientes del cliente: " + e.getMessage());
        }
        return tickets;
    }

    /**
     * Obtiene el historial de pagos parciales y cancelaciones realizados por un cliente.
     */
    public List<PagoDeuda> listarHistorialPagosCliente(int idCliente) {
        List<PagoDeuda> pagos = new ArrayList<PagoDeuda>();
        String sql = "SELECT p.id_pago, p.id_cliente, c.nombre_completo, p.fecha_hora, "
                   + "p.monto_entregado, p.metodo_pago, p.saldo_anterior, p.saldo_restante, p.observacion "
                   + "FROM PAGO_DEUDA p "
                   + "INNER JOIN CLIENTE_DEUDOR c ON p.id_cliente = c.id_cliente "
                   + "WHERE p.id_cliente = ? "
                   + "ORDER BY p.fecha_hora DESC, p.id_pago DESC";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            PreparedStatement ps = conn.prepareStatement(sql);
            ps.setInt(1, idCliente);
            ResultSet rs = ps.executeQuery();

            while (rs.next()) {
                PagoDeuda pago = new PagoDeuda();
                pago.setIdPago(rs.getInt("id_pago"));
                pago.setIdCliente(rs.getInt("id_cliente"));
                pago.setNombreCliente(rs.getString("nombre_completo"));
                pago.setFechaHora(rs.getTimestamp("fecha_hora"));
                pago.setMontoEntregado(rs.getDouble("monto_entregado"));
                pago.setMetodoPago(rs.getString("metodo_pago"));
                pago.setSaldoAnterior(rs.getDouble("saldo_anterior"));
                pago.setSaldoRestante(rs.getDouble("saldo_restante"));
                pago.setObservacion(rs.getString("observacion"));
                pagos.add(pago);
            }
            rs.close();
            ps.close();
        } catch (SQLException e) {
            System.err.println("Error al listar historial de pagos del cliente: " + e.getMessage());
        }
        return pagos;
    }

    /**
     * Registra un pago parcial o total sobre la deuda de un cliente de forma transaccional (ACID):
     * 1) Obtiene los tickets pendientes del cliente ordenados por antigüedad (FIFO).
     * 2) Descuenta el monto entregado sobre cada ticket pendiente:
     *    - Si el pago alcanza para cubrir todo el saldo del ticket, su saldo_pendiente pasa a 0.00
     *      y su estado_pago pasa a 'PAGADA'.
     *    - Si el pago solo cubre parte del ticket, su saldo_pendiente disminuye en el monto entregado
     *      y el ticket continúa en estado 'PENDIENTE_PAGO' por el saldo restante.
     * 3) Registra el recibo en PAGO_DEUDA y el detalle de imputación en IMPUTACION_PAGO_TICKET.
     * Si ocurre cualquier error, ejecuta ROLLBACK completo.
     *
     * @return Objeto PagoDeuda registrado con éxito, o null si la transacción fue revertida.
     */
    public PagoDeuda registrarPagoParcialTransaccional(int idCliente, double montoEntregado,
                                                       String metodoPago, String notaAdicional) {
        if (montoEntregado <= 0) {
            return null;
        }

        Connection conn = null;
        try {
            conn = ConexionBD.obtenerConexion();
            conn.setAutoCommit(false);

            // 1. Consultar los tickets pendientes de pago dentro de la transacción (orden FIFO)
            String sqlTickets = "SELECT id_venta, saldo_pendiente FROM VENTA "
                              + "WHERE id_cliente = ? AND estado_pago = 'PENDIENTE_PAGO' AND saldo_pendiente > 0 "
                              + "ORDER BY fecha_hora ASC, id_venta ASC";
            PreparedStatement psTickets = conn.prepareStatement(sqlTickets);
            psTickets.setInt(1, idCliente);
            ResultSet rs = psTickets.executeQuery();

            List<Integer> idsTickets = new ArrayList<Integer>();
            List<Double> saldosTickets = new ArrayList<Double>();
            double deudaTotalAnterior = 0.0;

            while (rs.next()) {
                int idV = rs.getInt("id_venta");
                double saldoV = Math.round(rs.getDouble("saldo_pendiente") * 100.0) / 100.0;
                idsTickets.add(Integer.valueOf(idV));
                saldosTickets.add(Double.valueOf(saldoV));
                deudaTotalAnterior = deudaTotalAnterior + saldoV;
            }
            rs.close();
            psTickets.close();

            deudaTotalAnterior = Math.round(deudaTotalAnterior * 100.0) / 100.0;
            double montoRedondeado = Math.round(montoEntregado * 100.0) / 100.0;

            if (deudaTotalAnterior <= 0 || montoRedondeado > (deudaTotalAnterior + 0.01)) {
                conn.rollback();
                conn.setAutoCommit(true);
                return null;
            }

            // 2. Aplicar el monto entregado sobre los tickets pendientes (FIFO)
            double remanentePorAplicar = montoRedondeado;
            List<Integer> ticketsImputados = new ArrayList<Integer>();
            List<Double> montosAplicados = new ArrayList<Double>();
            StringBuilder sbDetalleImputacion = new StringBuilder();

            String sqlUpdateTicket = "UPDATE VENTA SET saldo_pendiente = ?, estado_pago = ? WHERE id_venta = ?";
            PreparedStatement psUpdTicket = conn.prepareStatement(sqlUpdateTicket);

            for (int i = 0; i < idsTickets.size(); i++) {
                if (remanentePorAplicar <= 0.004) {
                    break;
                }
                int idVentaActual = idsTickets.get(i).intValue();
                double saldoTicketActual = saldosTickets.get(i).doubleValue();

                double aplicarEnEsteTicket = Math.min(remanentePorAplicar, saldoTicketActual);
                aplicarEnEsteTicket = Math.round(aplicarEnEsteTicket * 100.0) / 100.0;

                double nuevoSaldoTicket = Math.round((saldoTicketActual - aplicarEnEsteTicket) * 100.0) / 100.0;
                String nuevoEstadoTicket = "PENDIENTE_PAGO";
                if (nuevoSaldoTicket <= 0.009) {
                    nuevoSaldoTicket = 0.0;
                    nuevoEstadoTicket = "PAGADA";
                }

                psUpdTicket.setDouble(1, nuevoSaldoTicket);
                psUpdTicket.setString(2, nuevoEstadoTicket);
                psUpdTicket.setInt(3, idVentaActual);
                psUpdTicket.executeUpdate();

                ticketsImputados.add(Integer.valueOf(idVentaActual));
                montosAplicados.add(Double.valueOf(aplicarEnEsteTicket));

                if (sbDetalleImputacion.length() > 0) {
                    sbDetalleImputacion.append("; ");
                }
                sbDetalleImputacion.append("Ticket #").append(idVentaActual)
                        .append(": -$").append(String.format("%.2f", aplicarEnEsteTicket));
                if ("PAGADA".equals(nuevoEstadoTicket)) {
                    sbDetalleImputacion.append(" (SALDADO)");
                } else {
                    sbDetalleImputacion.append(" (Resta $").append(String.format("%.2f", nuevoSaldoTicket)).append(")");
                }

                remanentePorAplicar = Math.round((remanentePorAplicar - aplicarEnEsteTicket) * 100.0) / 100.0;
            }
            psUpdTicket.close();

            double saldoTotalRestante = Math.round((deudaTotalAnterior - montoRedondeado) * 100.0) / 100.0;
            if (saldoTotalRestante < 0.009) {
                saldoTotalRestante = 0.0;
            }

            String observacionFinal = sbDetalleImputacion.toString();
            if (notaAdicional != null && !notaAdicional.trim().isEmpty()) {
                observacionFinal = notaAdicional.trim() + " | " + observacionFinal;
            }
            if (observacionFinal.length() > 245) {
                observacionFinal = observacionFinal.substring(0, 245);
            }

            // 3. Insertar registro maestro en PAGO_DEUDA
            Timestamp ahora = new Timestamp(System.currentTimeMillis());
            String medio = (metodoPago != null && !metodoPago.trim().isEmpty()) ? metodoPago.trim() : "EFECTIVO";
            String sqlInsertPago = "INSERT INTO PAGO_DEUDA (id_cliente, fecha_hora, monto_entregado, metodo_pago, "
                                 + "saldo_anterior, saldo_restante, observacion) VALUES (?, ?, ?, ?, ?, ?, ?)";
            PreparedStatement psPago = conn.prepareStatement(sqlInsertPago);
            psPago.setInt(1, idCliente);
            psPago.setTimestamp(2, ahora);
            psPago.setDouble(3, montoRedondeado);
            psPago.setString(4, medio);
            psPago.setDouble(5, deudaTotalAnterior);
            psPago.setDouble(6, saldoTotalRestante);
            psPago.setString(7, observacionFinal);
            psPago.executeUpdate();
            psPago.close();

            int idPagoGenerado = -1;
            Statement stMaxPago = conn.createStatement();
            ResultSet rsMaxPago = stMaxPago.executeQuery("SELECT MAX(id_pago) FROM PAGO_DEUDA");
            if (rsMaxPago.next()) {
                idPagoGenerado = rsMaxPago.getInt(1);
            }
            rsMaxPago.close();
            stMaxPago.close();

            // 4. Insertar trazabilidad en IMPUTACION_PAGO_TICKET
            if (idPagoGenerado > 0) {
                String sqlImp = "INSERT INTO IMPUTACION_PAGO_TICKET (id_pago, id_venta, monto_aplicado) VALUES (?, ?, ?)";
                PreparedStatement psImp = conn.prepareStatement(sqlImp);
                for (int i = 0; i < ticketsImputados.size(); i++) {
                    psImp.setInt(1, idPagoGenerado);
                    psImp.setInt(2, ticketsImputados.get(i).intValue());
                    psImp.setDouble(3, montosAplicados.get(i).doubleValue());
                    psImp.executeUpdate();
                }
                psImp.close();
            }

            conn.commit();
            conn.setAutoCommit(true);

            PagoDeuda recibo = new PagoDeuda();
            recibo.setIdPago(idPagoGenerado);
            recibo.setIdCliente(idCliente);
            recibo.setFechaHora(ahora);
            recibo.setMontoEntregado(montoRedondeado);
            recibo.setMetodoPago(medio);
            recibo.setSaldoAnterior(deudaTotalAnterior);
            recibo.setSaldoRestante(saldoTotalRestante);
            recibo.setObservacion(observacionFinal);
            return recibo;

        } catch (SQLException e) {
            System.err.println("Error en transacción de pago parcial de deuda: " + e.getMessage());
            if (conn != null) {
                try {
                    conn.rollback();
                    conn.setAutoCommit(true);
                } catch (SQLException exRoll) {
                    System.err.println("Error en rollback de pago parcial: " + exRoll.getMessage());
                }
            }
            return null;
        }
    }
}
